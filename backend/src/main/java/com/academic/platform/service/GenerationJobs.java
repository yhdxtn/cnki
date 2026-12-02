package com.academic.platform.service;

import com.academic.platform.controller.SlidesController.GenerateRequest;
import com.academic.platform.controller.SlidesController.SpeechRequest;
import com.academic.platform.controller.WritingController.PolishRequest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GenerationJobs {
    private static final Logger LOG = LoggerFactory.getLogger(GenerationJobs.class);
    private static final Set<String> KINDS = Set.of("slides", "speech", "polish", "thesis");
    private static final int APP_ACTIVE_LIMIT = 100;
    private static final int OWNER_ACTIVE_LIMIT = 2;
    private static final String VIEW = "id,kind,context_key,status,created_at,started_at,finished_at,retryable,error_message,result_json";
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final Validator validator;
    private final GenerationActions actions;
    private final ThesisSuggestions thesis;
    private final TransactionTemplate tx;

    public GenerationJobs(JdbcTemplate db, ObjectMapper json, Validator validator, GenerationActions actions,
                          ThesisSuggestions thesis, PlatformTransactionManager transactionManager) {
        this.db = db;
        this.json = json;
        this.validator = validator;
        this.actions = actions;
        this.thesis = thesis;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setTimeout(10);
    }

    public record Job(String id, String kind, String context, String status, Instant createdAt, Instant startedAt,
                      Instant finishedAt, boolean retryable, String error, JsonNode result) {}

    public Job submit(String owner, String kind, UUID id, String context, JsonNode input) {
        verifyKind(kind);
        Object request = validateInput(kind, input);
        if (request instanceof ThesisSuggestions.Request draft) {
            if (context != null && !context.isBlank() && !draft.context().equals(context)) throw invalidContext();
            context = draft.context();
        }
        String normalizedContext = contextKey(context);
        String canonical = serialize(request);
        String hash = fingerprint(kind + "\n" + normalizedContext + "\n" + canonical);
        var existing = replay(owner,id,hash);
        if (existing.isPresent()) return existing.get();

        // Resolve the thesis snapshot before acquiring the short queue admission lock.
        String storedInput = request instanceof ThesisSuggestions.Request draft ? serialize(thesis.prepare(owner,draft)) : canonical;
        return tx.execute(status -> {
            lockQueueAdmission();
            var previous = replay(owner,id,hash);
            if (previous.isPresent()) return previous.get();
            enforceCapacity(owner,kind,normalizedContext);
            db.update("""
                INSERT INTO generated_content_jobs(id, owner, kind, context_key, request_hash, input_json)
                VALUES(?,?,?,?,?,?)
                """, id.toString(), owner, kind, normalizedContext, hash, storedInput);
            return get(owner,id);
        });
    }

    public Job get(String owner, UUID id) {
        return db.query("SELECT " + VIEW + " FROM generated_content_jobs WHERE owner=? AND id=?", this::row, owner, id.toString())
            .stream().findFirst().orElseThrow(GenerationJobs::missing);
    }

    public Optional<Job> latest(String owner, String kind, String context) {
        verifyKind(kind);
        return db.query("SELECT " + VIEW + " FROM generated_content_jobs WHERE owner=? AND kind=? AND context_key=? "
            + "ORDER BY queued_at DESC, id DESC LIMIT 1", this::row, owner,kind,contextKey(context)).stream().findFirst();
    }

    public Job retry(String owner, UUID id) {
        return tx.execute(status -> {
            lockQueueAdmission();
            Job job = get(owner,id);
            if (!"FAILED".equals(job.status())) return job;
            if (!job.retryable()) throw error(HttpStatus.CONFLICT,"任务已结束，请使用原材料重新提交。");
            enforceCapacity(owner,job.kind(),job.context());
            db.update("""
                UPDATE generated_content_jobs SET status='QUEUED',queued_at=CURRENT_TIMESTAMP(6),started_at=NULL,
                    finished_at=NULL,retryable=FALSE,error_message=NULL WHERE id=? AND status='FAILED'
                """, id.toString());
            return get(owner,id);
        });
    }

    private Optional<Job> replay(String owner, UUID id, String hash) {
        var requests = db.queryForList("SELECT owner,request_hash FROM generated_content_jobs WHERE id=?", id.toString());
        if (requests.isEmpty()) return Optional.empty();
        var prior = requests.getFirst();
        if (!owner.equals(prior.get("owner")) || !hash.equals(prior.get("request_hash")))
            throw error(HttpStatus.CONFLICT,"请求编号已被使用，请重新提交。");
        return Optional.of(get(owner,id));
    }

    private void lockQueueAdmission() {
        db.queryForObject("SELECT id FROM generation_queue_control WHERE id=1 FOR UPDATE", Integer.class);
    }

    private void enforceCapacity(String owner, String kind, String context) {
        int active = count("SELECT COUNT(*) FROM generated_content_jobs WHERE owner=? AND status IN ('QUEUED','RUNNING')", owner);
        if (active > 0 && count("""
                SELECT COUNT(*) FROM generated_content_jobs WHERE owner=? AND kind=? AND context_key=? AND status IN ('QUEUED','RUNNING')
                """, owner,kind,context) > 0)
            throw error(HttpStatus.CONFLICT,"此处已有进行中的任务，请查看任务状态。");
        if (active >= OWNER_ACTIVE_LIMIT) throw error(HttpStatus.TOO_MANY_REQUESTS,"已有两项生成任务进行中，请等待完成。");
        if (count("SELECT COUNT(*) FROM generated_content_jobs WHERE status IN ('QUEUED','RUNNING')") >= APP_ACTIVE_LIMIT)
            throw error(HttpStatus.TOO_MANY_REQUESTS,"生成任务较多，请稍后重试。");
    }

    List<String> next(int limit) {
        return db.queryForList("SELECT id FROM generated_content_jobs WHERE status='QUEUED' ORDER BY queued_at,id LIMIT ?", String.class,limit);
    }

    void run(String id) {
        String lease = UUID.randomUUID().toString();
        int claimed = db.update("""
            UPDATE generated_content_jobs SET status='RUNNING',started_at=CURRENT_TIMESTAMP(6),lease_token=?
            WHERE id=? AND status='QUEUED'
            """, lease,id);
        if (claimed != 1) return;
        try {
            var job = db.queryForMap("SELECT kind,input_json FROM generated_content_jobs WHERE id=? AND lease_token=?", id,lease);
            String result = serialize(generate((String) job.get("kind"),(String) job.get("input_json")));
            if (result.length() > 240000) throw error(HttpStatus.BAD_GATEWAY,"生成结果过长，请缩减内容后重试。");
            db.update("""
                UPDATE generated_content_jobs SET status='SUCCEEDED',result_json=?,input_json=NULL,finished_at=CURRENT_TIMESTAMP(6),lease_token=NULL
                WHERE id=? AND status='RUNNING' AND lease_token=?
                """, result,id,lease);
        } catch (RuntimeException failure) {
            if (!(failure instanceof ResponseStatusException))
                LOG.warn("Generation job {} failed ({})", id,failure.getClass().getSimpleName());
            String message = switch (failure) {
                case ResponseStatusException e when e.getStatusCode().value() == 429 -> "模型服务繁忙，可以稍后重试。";
                case ResponseStatusException e when e.getStatusCode().value() == 503 -> "文本模型服务暂未配置，请联系管理员后重试。";
                case ResponseStatusException e when e.getReason() != null && e.getStatusCode().value() == 502 -> e.getReason();
                default -> "暂时无法完成生成任务，可以重试。";
            };
            db.update("""
                UPDATE generated_content_jobs SET status='FAILED',retryable=TRUE,error_message=?,finished_at=CURRENT_TIMESTAMP(6),lease_token=NULL
                WHERE id=? AND status='RUNNING' AND lease_token=?
                """, message,id,lease);
        }
    }

    private Map<String,?> generate(String kind, String input) {
        JsonNode request = deserialize(input);
        return switch (kind) {
            case "slides" -> {
                var result = actions.slides(convert(request,GenerateRequest.class));
                actions.verifySlidesResult(json,result);
                yield result;
            }
            case "speech" -> {
                SpeechRequest data = convert(request,SpeechRequest.class);
                var result = new java.util.HashMap<>(actions.speech(data));
                result.put("deckFingerprint", fingerprint(data.deckOutline() == null ? "" : data.deckOutline()));
                yield result;
            }
            case "polish" -> {
                PolishRequest data = convert(request,PolishRequest.class);
                yield Map.of("text",actions.polish(data).get("text"),"language",data.language());
            }
            case "thesis" -> thesis.generate(convert(request,ThesisSuggestions.Prepared.class));
            default -> throw new IllegalStateException("Unrecognized stored task kind");
        };
    }

    void expire() {
        var late = java.sql.Timestamp.from(Instant.now().minusSeconds(240));
        db.update("""
            UPDATE generated_content_jobs SET status='FAILED',retryable=TRUE,error_message=?,finished_at=CURRENT_TIMESTAMP(6),lease_token=NULL
            WHERE status='RUNNING' AND started_at < ?
            """, "任务执行超时或服务重启，可以重试。",late);
        var queuedTooLong = java.sql.Timestamp.from(Instant.now().minusSeconds(86400));
        db.update("""
            UPDATE generated_content_jobs SET status='FAILED',retryable=FALSE,error_message=?,input_json=NULL,finished_at=CURRENT_TIMESTAMP(6)
            WHERE status='QUEUED' AND queued_at < ?
            """, "任务等待过久，请重新提交。",queuedTooLong);
    }

    void purge() {
        var cutoff = java.sql.Timestamp.from(Instant.now().minusSeconds(7*86400));
        var ids = db.queryForList("SELECT id FROM generated_content_jobs WHERE finished_at < ? LIMIT 500",String.class,cutoff);
        if (!ids.isEmpty()) db.batchUpdate("DELETE FROM generated_content_jobs WHERE id=? AND finished_at < ?",
            ids.stream().map(id -> new Object[] {id,cutoff}).toList());
    }

    private Object validateInput(String kind, JsonNode input) {
        if (input == null || !input.isObject()) throw error(HttpStatus.BAD_REQUEST,"请检查生成任务输入。");
        Object data = switch (kind) {
            case "slides" -> convert(input,GenerateRequest.class);
            case "speech" -> convert(input,SpeechRequest.class);
            case "polish" -> convert(input,PolishRequest.class);
            case "thesis" -> convert(input,ThesisSuggestions.Request.class);
            default -> throw new IllegalArgumentException(kind);
        };
        if (!validator.validate(data).isEmpty()) throw error(HttpStatus.BAD_REQUEST,"请检查必填项及输入长度。");
        if (data instanceof PolishRequest polish) actions.validatePolish(polish);
        return data;
    }

    private <T> T convert(JsonNode node, Class<T> type) {
        try { return json.treeToValue(node,type); }
        catch (JsonProcessingException failure) { throw error(HttpStatus.BAD_REQUEST,"请检查生成任务输入。"); }
    }

    private String serialize(Object value) {
        try { return json.writeValueAsString(value); }
        catch (JsonProcessingException failure) { throw new IllegalStateException("Could not serialize a generation task", failure); }
    }

    private JsonNode deserialize(String value) {
        if (value == null) return null;
        try { return json.readTree(value); }
        catch (JsonProcessingException failure) { throw new IllegalStateException("Could not read a stored generation task", failure); }
    }

    static String fingerprint(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException failure) { throw new IllegalStateException("SHA-256 unavailable", failure); }
    }

    private Job row(ResultSet row, int index) throws SQLException {
        return new Job(row.getString("id"),row.getString("kind"),row.getString("context_key"),row.getString("status"),
            timestamp(row,"created_at"),timestamp(row,"started_at"),timestamp(row,"finished_at"),row.getBoolean("retryable"),
            row.getString("error_message"),deserialize(row.getString("result_json")));
    }

    private static Instant timestamp(ResultSet row, String column) throws SQLException {
        var time = row.getTimestamp(column);
        return time == null ? null : time.toInstant();
    }

    private int count(String query, Object... args) { return db.queryForObject(query,Integer.class,args); }

    private static String contextKey(String context) {
        if (context == null || context.isBlank()) return "default";
        if (!context.matches("[a-z0-9_-]{1,120}")) throw invalidContext();
        return context;
    }

    private static void verifyKind(String kind) {
        if (!KINDS.contains(kind)) throw error(HttpStatus.NOT_FOUND,"任务类型不存在。");
    }

    private static ResponseStatusException invalidContext() { return error(HttpStatus.BAD_REQUEST,"任务上下文无效。"); }
    private static ResponseStatusException missing() { return error(HttpStatus.NOT_FOUND,"生成任务不存在或保存期限已满。"); }
    private static ResponseStatusException error(HttpStatus code, String reason) { return new ResponseStatusException(code,reason); }
}
