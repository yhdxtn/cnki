package com.academic.platform.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import static com.academic.platform.service.ProposalService.error;

@Service
public class ProposalWritingJobs {
    public static final int BASE_CHARACTERS = 2000;
    public static final int BASE_POINTS = 10;
    public static final int STEP_CHARACTERS = 1000;
    public static final int STEP_POINTS = 20;
    private static final Logger LOG = LoggerFactory.getLogger(ProposalWritingJobs.class);
    private static final int MAX_REPORT_LENGTH = 100_000;
    private static final String MODEL_FAILURE = "模型服务暂时不可用，可以重试。";
    private static final String VERSION_CONFLICT = "报告已在其他窗口更新，请重新载入正文后再试。";
    private static final String RUNNING_CONFLICT = "本篇报告已有进行中的写作任务，请查看任务状态。";
    private static final String VIEW_FIELDS = "id, operation, status, expected_version, points, characters, created_at, "
        + "started_at, finished_at, result_version, error_message, retryable";

    private final JdbcTemplate db;
    private final ModelGateway model;
    private final ProjectMaterials materials;
    private final TransactionTemplate transactions;

    public ProposalWritingJobs(JdbcTemplate db, ModelGateway model, PlatformTransactionManager transactionManager, ProjectMaterials materials) {
        this.db = db;
        this.model = model;
        this.materials = materials;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setTimeout(10);
    }

    public record Job(String id, String operation, String status, int expectedVersion, int points, int characters,
                      Instant createdAt, Instant startedAt, Instant finishedAt, Integer resultVersion,
                      String error, boolean retryable) {}

    public Job enqueue(String owner, String proposalId, String operation, String instructions, int expectedVersion,
                       String requestId, Integer start, Integer end) {
        try {
            return transactions.execute(tx -> {
                var proposal = proposal(owner, proposalId, true);
                validateRequest(operation, instructions, start, end);
                String hash = fingerprint(proposalId, operation, expectedVersion, instructions, "", start, end);
                var existing = findJob(proposalId, requestId);
                if (existing.isPresent()) {
                    String previousHash = db.queryForObject("SELECT request_hash FROM proposal_writing_jobs WHERE id=?", String.class, requestId);
                    if (!hash.equals(previousHash)) throw error(HttpStatus.CONFLICT, "请求编号已用于其他操作");
                    return existing.get();
                }
                verifyVersion(proposal, operation, expectedVersion);
                if (versionExists(requestId) || jobIdExists(requestId)) throw error(HttpStatus.CONFLICT, "请求编号已用于其他操作");
                if (activeJobExists(proposalId)) throw error(HttpStatus.CONFLICT, RUNNING_CONFLICT);
                String original = (String) proposal.get("content");
                String selection = start == null ? null : select(original, start, end);
                int characters = "GENERATE".equals(operation) ? 0 : chargedCharacters(selection == null ? original : selection);
                int points = "GENERATE".equals(operation) ? 0 : revisionPoints(characters);
                checkBalance(owner, points);
                String prompt = ProposalPrompt.forJob(proposal, operation, instructions, selection,
                    referenceContext(owner, proposalId), materialContext(proposalId));
                db.update("""
                    INSERT INTO proposal_writing_jobs
                        (id,proposal_id,operation,request_hash,expected_version,instructions,model_prompt,selection_start,selection_end,points,characters)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?)
                    """, requestId, proposalId, operation, hash, expectedVersion, instructions, prompt, start, end, points, characters);
                return findJob(proposalId, requestId).orElseThrow();
            });
        } catch (DuplicateKeyException e) {
            throw error(HttpStatus.CONFLICT, "请求编号已用于其他操作");
        }
    }

    public Job get(String owner, String proposalId, String requestId) {
        proposal(owner, proposalId, false);
        return findJob(proposalId, requestId).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "写作任务不存在"));
    }

    public Optional<Job> latest(String owner, String proposalId) {
        proposal(owner, proposalId, false);
        return db.query("SELECT " + VIEW_FIELDS + " FROM proposal_writing_jobs WHERE proposal_id=? "
            + "ORDER BY CASE WHEN status IN ('QUEUED','RUNNING') THEN 0 ELSE 1 END, COALESCE(finished_at,started_at,created_at) DESC LIMIT 1",
            ProposalWritingJobs::jobRow, proposalId).stream().findFirst();
    }

    public Job retry(String owner, String proposalId, String requestId) {
        return transactions.execute(tx -> {
            var proposal = proposal(owner, proposalId, true);
            Job job = findJob(proposalId, requestId).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "写作任务不存在"));
            if (!"FAILED".equals(job.status())) return job;
            if (!job.retryable()) throw error(HttpStatus.CONFLICT, job.error());
            verifyVersion(proposal, job.operation(), job.expectedVersion());
            if (activeJobExists(proposalId)) throw error(HttpStatus.CONFLICT, RUNNING_CONFLICT);
            checkBalance(owner, job.points());
            db.update("""
                UPDATE proposal_writing_jobs SET status='QUEUED',started_at=NULL,finished_at=NULL,error_message=NULL,retryable=FALSE
                WHERE id=? AND status='FAILED'
                """, requestId);
            return findJob(proposalId, requestId).orElseThrow();
        });
    }

    void save(String owner, String proposalId, String instructions, String content, int expectedVersion, String requestId) {
        try {
            transactions.executeWithoutResult(tx -> {
                var proposal = proposal(owner, proposalId, true);
                if (completedVersion(proposalId, "SAVE", instructions, content, expectedVersion, requestId, null, null)) return;
                if (jobIdExists(requestId)) throw error(HttpStatus.CONFLICT, "请求编号已用于其他操作");
                verifyVersion(proposal, "SAVE", expectedVersion);
                if (content == null || content.isBlank() || content.length() > MAX_REPORT_LENGTH)
                    throw error(HttpStatus.BAD_REQUEST, "请输入有效的报告正文");
                saveVersion(proposalId, requestId, expectedVersion + 1, "SAVE", instructions, content,
                    fingerprint(proposalId, "SAVE", expectedVersion, instructions, content, null, null));
            });
        } catch (DuplicateKeyException e) {
            throw error(HttpStatus.CONFLICT, "请求编号已用于其他操作");
        }
    }

    void writeSynchronously(String owner, String proposalId, String operation, String instructions, int expectedVersion,
                            String requestId, Integer start, Integer end) {
        proposal(owner, proposalId, false);
        if (completedVersion(proposalId, operation, instructions, "", expectedVersion, requestId, start, end)) return;
        Job job = enqueue(owner, proposalId, operation, instructions, expectedVersion, requestId, start, end);
        if ("FAILED".equals(job.status()) && job.retryable()) job = retry(owner, proposalId, requestId);
        if ("QUEUED".equals(job.status())) run(requestId, true);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(119);
        for (;;) {
            job = get(owner, proposalId, requestId);
            if ("SUCCEEDED".equals(job.status())) return;
            if ("FAILED".equals(job.status())) throw error(job.retryable() ? HttpStatus.BAD_GATEWAY : HttpStatus.CONFLICT, job.error());
            if (System.nanoTime() >= deadline) throw error(HttpStatus.CONFLICT, RUNNING_CONFLICT);
            try {
                Thread.sleep(350);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw error(HttpStatus.CONFLICT, RUNNING_CONFLICT);
            }
        }
    }

    List<String> nextJobs(int limit) {
        return db.queryForList("SELECT id FROM proposal_writing_jobs WHERE status='QUEUED' ORDER BY created_at,id LIMIT ?", String.class, limit);
    }

    void expireLeases() {
        db.update("""
            UPDATE proposal_writing_jobs SET status='FAILED',retryable=TRUE,error_message=?,finished_at=CURRENT_TIMESTAMP(6),lease_token=NULL
            WHERE status='RUNNING' AND started_at < ?
            """, "任务运行超时或服务已重启，可以重试。", java.sql.Timestamp.from(Instant.now().minusSeconds(240)));
    }

    void run(String requestId, boolean propagateError) {
        String lease = UUID.randomUUID().toString();
        if (db.update("""
            UPDATE proposal_writing_jobs SET status='RUNNING',started_at=CURRENT_TIMESTAMP(6),lease_token=?
            WHERE id=? AND status='QUEUED'
            """, lease, requestId) == 0) return;
        try {
            var job = db.queryForMap("""
                SELECT j.*,p.title,p.owner FROM proposal_writing_jobs j JOIN writing_proposals p ON p.id=j.proposal_id
                WHERE j.id=? AND j.lease_token=?
                """, requestId, lease);
            String prompt = (String) job.get("model_prompt");
            String title = (String) job.get("title");
            boolean isSelection = "REVISE_SELECTION".equals(job.get("operation"));
            String generated = ProposalService.normalizeModelText(isSelection
                ? model.generate(title, "选中片段修改", prompt, 12000)
                : model.generate(title, "完整开题报告", prompt));
            if (generated.isBlank() || generated.length() > MAX_REPORT_LENGTH)
                throw error(HttpStatus.BAD_GATEWAY, "模型返回内容为空或过长，可以重试。");
            finish(job, lease, generated);
        } catch (RuntimeException e) {
            if (!(e instanceof ResponseStatusException)) LOG.warn("Proposal writing job {} failed ({})", requestId, e.getClass().getSimpleName());
            markFailed(requestId, lease, MODEL_FAILURE, true);
            if (propagateError) throw e;
        }
    }

    private void finish(Map<String,Object> job, String lease, String generated) {
        transactions.executeWithoutResult(tx -> {
            String requestId = (String) job.get("id");
            String proposalId = (String) job.get("proposal_id");
            String owner = (String) job.get("owner");
            var proposal = proposal(owner, proposalId, true);
            var claims = db.queryForList("SELECT lease_token,status FROM proposal_writing_jobs WHERE id=? FOR UPDATE", requestId);
            if (claims.isEmpty() || !lease.equals(claims.getFirst().get("lease_token")) || !"RUNNING".equals(claims.getFirst().get("status"))) return;
            int expectedVersion = (int) job.get("expected_version");
            if (!paid(proposal) || expectedVersion != (int) proposal.get("version")) {
                markFailed(requestId, lease, VERSION_CONFLICT, false);
                return;
            }
            Integer start = (Integer) job.get("selection_start");
            Integer end = (Integer) job.get("selection_end");
            String result = start == null ? generated : mergeSelection((String) proposal.get("content"), start, end, generated);
            if (result.length() > MAX_REPORT_LENGTH) {
                markFailed(requestId, lease, "修改后的正文超过长度上限，可以重试。", true);
                return;
            }
            int points = (int) job.get("points");
            if (points > 0) {
                if (db.update("UPDATE writing_wallets SET balance=balance-? WHERE owner=? AND balance>=?", points, owner, points) == 0) {
                    markFailed(requestId, lease, insufficient(points), false);
                    return;
                }
                db.update("INSERT INTO writing_ledger(id,owner,delta,reason) VALUES(?,?,?,?)", requestId, owner, -points,
                    "REVISE_SELECTION".equals(job.get("operation")) ? "AI片段修改" : "AI修改");
            }
            int version = expectedVersion + 1;
            saveVersion(proposalId, requestId, version, (String) job.get("operation"), (String) job.get("instructions"), result, (String) job.get("request_hash"));
            db.update("""
                UPDATE proposal_writing_jobs SET status='SUCCEEDED',result_version=?,finished_at=CURRENT_TIMESTAMP(6),lease_token=NULL,model_prompt=NULL
                WHERE id=?
                """, version, requestId);
        });
    }

    private void markFailed(String requestId, String lease, String message, boolean retryable) {
        db.update("""
            UPDATE proposal_writing_jobs SET status='FAILED',error_message=?,retryable=?,finished_at=CURRENT_TIMESTAMP(6),lease_token=NULL,
                model_prompt=CASE WHEN ? THEN model_prompt ELSE NULL END
            WHERE id=? AND status='RUNNING' AND lease_token=?
            """, message, retryable, retryable, requestId, lease);
    }

    private void saveVersion(String proposalId, String id, int version, String operation, String instructions, String content, String hash) {
        db.update("UPDATE writing_proposals SET content=?,version=?,updated_at=CURRENT_TIMESTAMP WHERE id=?", content, version, proposalId);
        db.update("INSERT INTO writing_versions(id,proposal_id,version,operation,instructions,content,request_hash) VALUES(?,?,?,?,?,?,?)",
            id, proposalId, version, operation, instructions, content, hash);
    }

    private boolean completedVersion(String proposalId, String operation, String instructions, String content, int version,
                                     String requestId, Integer start, Integer end) {
        var versions = db.queryForList("SELECT proposal_id,operation,instructions,version,content,request_hash FROM writing_versions WHERE id=?", requestId);
        if (versions.isEmpty()) return false;
        var prior = versions.getFirst();
        String hash = (String) prior.get("request_hash");
        boolean same = hash != null ? hash.equals(fingerprint(proposalId, operation, version, instructions, content, start, end))
            : proposalId.equals(prior.get("proposal_id")) && operation.equals(prior.get("operation"))
                && version + 1 == (int) prior.get("version") && instructions.equals(prior.get("instructions"))
                && (!"SAVE".equals(operation) || content.equals(prior.get("content")));
        if (!same) throw error(HttpStatus.CONFLICT, "请求编号已用于其他操作");
        return true;
    }

    private Optional<Job> findJob(String proposalId, String requestId) {
        return db.query("SELECT " + VIEW_FIELDS + " FROM proposal_writing_jobs WHERE proposal_id=? AND id=?",
            ProposalWritingJobs::jobRow, proposalId, requestId).stream().findFirst();
    }

    private static Job jobRow(ResultSet row, int ignored) throws SQLException {
        return new Job(row.getString("id"), row.getString("operation"), row.getString("status"), row.getInt("expected_version"),
            row.getInt("points"), row.getInt("characters"), timestamp(row, "created_at"), timestamp(row, "started_at"), timestamp(row, "finished_at"),
            row.getObject("result_version", Integer.class), row.getString("error_message"), row.getBoolean("retryable"));
    }

    private static Instant timestamp(ResultSet row, String column) throws SQLException {
        var value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private Map<String,Object> proposal(String owner, String id, boolean lock) {
        var records = db.queryForList("SELECT * FROM writing_proposals WHERE id=? AND owner=?" + (lock ? " FOR UPDATE" : ""), id, owner);
        if (records.isEmpty()) throw error(HttpStatus.NOT_FOUND, "报告不存在");
        return records.getFirst();
    }

    private static boolean paid(Map<String,Object> p) {
        return Boolean.TRUE.equals(p.get("purchased")) || "1".equals(String.valueOf(p.get("purchased")));
    }

    private static void verifyVersion(Map<String,Object> proposal, String operation, int expectedVersion) {
        if (!paid(proposal)) throw error(HttpStatus.PAYMENT_REQUIRED, "请先购买此报告");
        int actualVersion = (int) proposal.get("version");
        if (actualVersion != expectedVersion) throw error(HttpStatus.CONFLICT, VERSION_CONFLICT);
        if ("GENERATE".equals(operation) && actualVersion != 0) throw error(HttpStatus.CONFLICT, "全文已生成，请使用积分修改");
        if (!"GENERATE".equals(operation) && actualVersion == 0) throw error(HttpStatus.CONFLICT, "请先生成全文");
    }

    private static void validateRequest(String operation, String instructions, Integer start, Integer end) {
        switch (operation) {
            case "GENERATE" -> { }
            case "REVISE", "REVISE_SELECTION" -> {
                if (instructions == null || instructions.isBlank()) throw error(HttpStatus.BAD_REQUEST, "请填写修改要求");
            }
            default -> throw error(HttpStatus.BAD_REQUEST, "无效写作操作");
        }
        if ("REVISE_SELECTION".equals(operation) ? start == null || end == null : start != null || end != null)
            throw error(HttpStatus.BAD_REQUEST, "请重新选择正文片段");
    }

    private void checkBalance(String owner, int points) {
        if (points == 0) return;
        int balance = db.queryForList("SELECT balance FROM writing_wallets WHERE owner=?", Integer.class, owner).stream().findFirst().orElse(0);
        if (balance < points) throw error(HttpStatus.PAYMENT_REQUIRED, insufficient(points));
    }

    private static String insufficient(int points) {
        return "积分不足，本次修改需要 " + points + " 积分。";
    }

    private boolean activeJobExists(String proposalId) {
        return !db.queryForList("SELECT id FROM proposal_writing_jobs WHERE proposal_id=? AND status IN ('QUEUED','RUNNING') LIMIT 1",
            String.class, proposalId).isEmpty();
    }

    private boolean jobIdExists(String requestId) {
        return !db.queryForList("SELECT id FROM proposal_writing_jobs WHERE id=?", String.class, requestId).isEmpty();
    }

    private boolean versionExists(String requestId) {
        return !db.queryForList("SELECT id FROM writing_versions WHERE id=?", String.class, requestId).isEmpty();
    }

    private String materialContext(String proposalId) {
        String bundle = materials.bundleEvidence(ProjectMaterials.Parent.PROPOSAL, proposalId, 8000);
        var files = db.queryForList("SELECT file_name,SUBSTRING(extracted_text,1,2500) AS excerpt FROM proposal_materials WHERE proposal_id=? ORDER BY id LIMIT 12", proposalId);
        var excerpts = new ArrayList<String>();
        int remaining = 16000 - bundle.length();
        if (!bundle.isEmpty()) excerpts.add(bundle);
        for (var file : files) {
            String excerpt = "\n资料文件「" + file.get("file_name") + "」\n" + file.get("excerpt");
            int length = Math.min(remaining, excerpt.length());
            if (splitsSurrogate(excerpt, length)) length--;
            if (length <= 0) break;
            excerpts.add(excerpt.substring(0, length));
            remaining -= length;
        }
        return String.join("\n", excerpts);
    }

    private String referenceContext(String owner, String proposalId) {
        var references = db.queryForList("""
            SELECT lr.title,lr.authors,lr.`year`,lr.source,lr.doi,lr.url,lr.type,lr.volume,lr.issue,lr.pages,lr.publisher
            FROM proposal_library_links pl JOIN library_references lr ON lr.id=pl.reference_id
            WHERE pl.proposal_id=? AND lr.owner=? ORDER BY lr.title,lr.id LIMIT 20
            """, proposalId, owner);
        var entries = new ArrayList<String>();
        var labels = Map.ofEntries(Map.entry("title","题名"),Map.entry("authors","作者"),Map.entry("year","年份"),
            Map.entry("source","来源"),Map.entry("doi","DOI"),Map.entry("url","URL"),Map.entry("type","类型"),
            Map.entry("volume","卷"),Map.entry("issue","期"),Map.entry("pages","页码"),Map.entry("publisher","出版者"));
        int remaining = 10000;
        for (var reference : references) {
            var fields = new ArrayList<String>();
            for (var entry : reference.entrySet()) {
                String value = Objects.toString(entry.getValue(), "").strip();
                if (!value.isEmpty()) fields.add(labels.get(entry.getKey()) + "：" + value);
            }
            String line = String.join("；", fields);
            if (line.length() > remaining) break;
            entries.add(line);
            remaining -= line.length() + 1;
        }
        return String.join("\n", entries);
    }

    private static String select(String text, int start, int end) {
        if (start < 0 || end <= start || end > text.length() || splitsSurrogate(text, start) || splitsSurrogate(text, end))
            throw error(HttpStatus.BAD_REQUEST, "请重新选择正文片段");
        return text.substring(start,end);
    }

    private static boolean splitsSurrogate(String text, int index) {
        return index > 0 && index < text.length() && Character.isSurrogatePair(text.charAt(index - 1), text.charAt(index));
    }

    private static String mergeSelection(String text, int start, int end, String replacement) {
        int first = start;
        int last = end;
        while (first < last && isWhitespace(text.codePointAt(first))) first += Character.charCount(text.codePointAt(first));
        while (last > first && isWhitespace(text.codePointBefore(last))) last -= Character.charCount(text.codePointBefore(last));
        return text.substring(0, first) + replacement + text.substring(last);
    }

    public static int chargedCharacters(String text) {
        return (int) text.codePoints().filter(c -> !isWhitespace(c)).count();
    }

    private static boolean isWhitespace(int c) {
        // Unicode White_Space, shared with the frontend's Unicode property escape.
        return (c >= 0x09 && c <= 0x0D) || c == 0x20 || c == 0x85 || c == 0xA0 || c == 0x1680
            || (c >= 0x2000 && c <= 0x200A) || c == 0x2028 || c == 0x2029 || c == 0x202F || c == 0x205F || c == 0x3000;
    }

    static int revisionPoints(int characters) {
        if (characters < 1) throw error(HttpStatus.BAD_REQUEST, "请选择有文字的正文片段");
        int extra = Math.max(0, characters - BASE_CHARACTERS);
        return BASE_POINTS + STEP_POINTS * Math.ceilDiv(extra, STEP_CHARACTERS);
    }

    private static String fingerprint(Object... parts) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            for (Object part : parts) {
                String value = Objects.toString(part, "");
                digest.update((value.length() + ":" + value).getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
