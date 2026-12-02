package com.academic.platform.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProjectMaterials {
    private static final int MIB = 1024 * 1024;
    private static final int MAX_FILES = 12;
    private static final String METADATA = "id, client_id, file_name, media_type, file_size, created_at";
    private final JdbcTemplate database;
    private final TransactionTemplate transaction;
    private final ObjectMapper mapper;

    public enum Parent {
        PROJECT("projects", "project_materials", "project_material_bundles", "project_id"),
        PROPOSAL("writing_proposals", "proposal_materials", "proposal_material_bundles", "proposal_id");

        final String parentTable;
        final String fileTable;
        final String bundleTable;
        final String linkColumn;

        Parent(String parentTable, String fileTable, String bundleTable, String linkColumn) {
            this.parentTable = parentTable;
            this.fileTable = fileTable;
            this.bundleTable = bundleTable;
            this.linkColumn = linkColumn;
        }
    }

    public record Original(String name, byte[] data) {}

    public record BundleSource(@NotNull UUID id, @NotBlank @Size(max=255) String name,
                               @NotNull @Size(max=50000) String text) {}
    public record BundleContent(@NotNull @Size(max=160) String title, @NotNull @Size(max=12000) String draft,
                                @NotNull @Size(max=12) List<@Valid @NotNull BundleSource> sources) {}
    public record BundleSave(@PositiveOrZero int revision, @Valid @NotNull BundleContent content) {}
    public record Bundle(int revision, BundleContent content, Instant updatedAt) {}

    private static final Bundle EMPTY_BUNDLE = new Bundle(0, new BundleContent("", "", List.of()), null);

    public ProjectMaterials(JdbcTemplate database, TransactionTemplate transaction, ObjectMapper mapper) {
        this.database = database;
        this.transaction = transaction;
        this.mapper = mapper;
    }

    private void requireOwner(Parent parent, Object id, String owner, boolean lock) {
        String sql = "SELECT id FROM " + parent.parentTable + " WHERE id=?";
        List<?> rows;
        if (parent == Parent.PROPOSAL) {
            rows = database.queryForList(sql + " AND owner=?" + (lock ? " FOR UPDATE" : ""), id, owner);
        } else if ("admin".equals(owner)) {
            rows = database.queryForList(sql + (lock ? " FOR UPDATE" : ""), id);
        } else {
            rows = database.queryForList(sql + " AND owner_id=?" + (lock ? " FOR UPDATE" : ""), id, Long.valueOf(owner));
        }
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "项目不存在");
    }

    public List<Map<String, Object>> list(Parent parent, Object id, String owner) {
        requireOwner(parent, id, owner, false);
        return database.queryForList("SELECT " + METADATA + ", CHAR_LENGTH(extracted_text) AS text_length FROM "
            + parent.fileTable + " WHERE " + parent.linkColumn + "=? ORDER BY id", id);
    }

    public Bundle readBundle(Parent parent, Object id, String owner) {
        requireOwner(parent, id, owner, false);
        return bundle(parent, id);
    }

    public Bundle saveBundle(Parent parent, Object id, String owner, BundleSave input) {
        BundleContent content = input.content();
        if (content.sources().stream().map(BundleSource::id).distinct().count() != content.sources().size()) {
            throw invalid("整合稿中存在重复的资料编号");
        }
        return transaction.execute(status -> {
            requireOwner(parent, id, owner, true);
            Bundle prior = bundle(parent, id);
            if (prior.content().equals(content)) return prior;
            if (prior.revision() != input.revision()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "整合稿已在其他页面更新，请重新载入云端版本");
            }
            String sources;
            try { sources = mapper.writeValueAsString(content.sources()); }
            catch (JsonProcessingException failure) { throw new IllegalStateException(failure); }
            if (prior.revision() == 0) {
                database.update("INSERT INTO " + parent.bundleTable + "(" + parent.linkColumn
                    + ",revision,title,draft,sources_json) VALUES (?,1,?,?,?)", id, content.title(), content.draft(), sources);
            } else {
                database.update("UPDATE " + parent.bundleTable
                    + " SET revision=revision+1,title=?,draft=?,sources_json=? WHERE " + parent.linkColumn + "=?",
                    content.title(), content.draft(), sources, id);
            }
            return bundle(parent, id);
        });
    }

    Bundle bundle(Parent parent, Object id) {
        return database.query("SELECT revision,title,draft,sources_json,updated_at FROM " + parent.bundleTable
            + " WHERE " + parent.linkColumn + "=?", (row, index) -> {
            try {
                var sources = mapper.readValue(row.getString("sources_json"), new TypeReference<List<BundleSource>>() {});
                Timestamp updated = row.getTimestamp("updated_at");
                return new Bundle(row.getInt("revision"), new BundleContent(row.getString("title"), row.getString("draft"), sources),
                    updated == null ? null : updated.toInstant());
            } catch (JsonProcessingException failure) { throw new IllegalStateException("Unable to read material bundle", failure); }
        }, id).stream().findFirst().orElse(EMPTY_BUNDLE);
    }

    String bundleEvidence(Parent parent, Object id, int quota) {
        Bundle bundle = bundle(parent, id);
        if (bundle.revision() == 0) return "";
        StringBuilder evidence = new StringBuilder();
        appendExcerpt(evidence, "\n整合稿补充说明\n", bundle.content().draft(), quota);
        for (BundleSource source : bundle.content().sources()) {
            appendExcerpt(evidence, "\n整合稿中的资料「" + source.name() + "」\n", source.text(), quota);
        }
        return evidence.toString();
    }

    private static void appendExcerpt(StringBuilder evidence, String header, String text, int quota) {
        int count = Math.min(2500, Math.min(text.length(), quota - evidence.length() - header.length()));
        if (count <= 0 || text.isBlank()) return;
        if (Character.isHighSurrogate(text.charAt(count - 1))) count--;
        if (count > 0) evidence.append(header).append(text, 0, count).append('\n');
    }

    public Map<String, Object> read(Parent parent, Object id, String owner, long fileId) {
        requireOwner(parent, id, owner, false);
        return getFile(parent, id, fileId, METADATA + ", extracted_text");
    }

    public Original download(Parent parent, Object id, String owner, long fileId) {
        requireOwner(parent, id, owner, false);
        var file = getFile(parent, id, fileId, "file_name, file_data");
        return new Original((String) file.get("file_name"), (byte[]) file.get("file_data"));
    }

    private Map<String, Object> getFile(Parent parent, Object id, long fileId, String columns) {
        var rows = database.queryForList("SELECT " + columns + " FROM " + parent.fileTable
            + " WHERE " + parent.linkColumn + "=? AND id=?", id, fileId);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "资料不存在");
        return rows.getFirst();
    }

    public Map<String, Object> save(Parent parent, Object id, String owner, UUID clientId, MultipartFile file) {
        requireOwner(parent, id, owner, false);
        var existing = findUpload(parent, id, clientId);
        if (!existing.isEmpty()) return existing.getFirst();

        String originalName = file.getOriginalFilename();
        if (originalName == null) throw invalid("文件名称不可用");
        String name = originalName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "").strip();
        if (name.length() > 255 || name.isBlank()) throw invalid("文件名称为空或超过 255 字符");
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        boolean word = lower.endsWith(".docx");
        boolean csv = lower.endsWith(".csv");
        boolean markdown = lower.endsWith(".md");
        if (!word && !csv && !markdown && !lower.endsWith(".txt")) {
            throw invalid("请选择 DOCX、TXT、Markdown 或 UTF-8 CSV 文件");
        }
        if (file.isEmpty() || file.getSize() > (word ? 8L : 2L) * MIB) {
            throw invalid("文件为空或超过大小限制");
        }

        byte[] data;
        String extractedText;
        try {
            data = file.getBytes();
            extractedText = word ? WordTemplateParser.read(new ByteArrayInputStream(data)).text()
                : StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString().replaceFirst("^\\uFEFF", "");
        } catch (Exception failure) {
            throw invalid(word ? "无法解析 DOCX，请确认文件可在 Word 中打开" : "无法读取文件，请另存为 UTF-8 编码");
        }
        if (extractedText.isBlank() || extractedText.indexOf('\0') >= 0) throw invalid("文件没有可读取的文字");
        if (extractedText.length() > 50000) {
            int end = Character.isHighSurrogate(extractedText.charAt(49999)) ? 49999 : 50000;
            extractedText = extractedText.substring(0, end);
        }
        String text = extractedText;
        String mediaType = word ? "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            : csv ? "text/csv" : markdown ? "text/markdown" : "text/plain";
        String fileName = name;
        return transaction.execute(status -> {
            requireOwner(parent, id, owner, true);
            var stored = findUpload(parent, id, clientId);
            if (!stored.isEmpty()) return stored.getFirst();
            Integer count = database.queryForObject("SELECT COUNT(*) FROM " + parent.fileTable + " WHERE "
                + parent.linkColumn + "=?", Integer.class, id);
            if (count != null && count >= MAX_FILES) throw invalid("每个项目最多保存 12 份资料");
            database.update("INSERT INTO " + parent.fileTable + "(" + parent.linkColumn
                + ",client_id,file_name,media_type,file_size,extracted_text,file_data) VALUES (?,?,?,?,?,?,?)",
                id, clientId.toString(), fileName, mediaType, data.length, text, data);
            return findUpload(parent, id, clientId).getFirst();
        });
    }

    private List<Map<String, Object>> findUpload(Parent parent, Object id, UUID clientId) {
        return database.queryForList("SELECT " + METADATA + ", CHAR_LENGTH(extracted_text) AS text_length FROM "
            + parent.fileTable + " WHERE " + parent.linkColumn + "=? AND client_id=?", id, clientId.toString());
    }

    private static ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
