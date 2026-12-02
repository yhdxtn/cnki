package com.academic.platform.service;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdministrationService {
    private final JdbcTemplate jdbc;

    public AdministrationService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Map<String, Object> overview() {
        Instant measuredAt = Instant.now();
        Timestamp recent = Timestamp.from(measuredAt.minus(Duration.ofDays(7)));
        var totals = jdbc.queryForMap("""
            SELECT
                (SELECT COUNT(*) FROM cnki_site_users) AS users,
                (SELECT COUNT(*) FROM writing_proposals) AS proposals,
                (SELECT COUNT(*) FROM projects WHERE project_type = 'THESIS') AS theses,
                (SELECT COUNT(*) FROM projects WHERE project_type = 'PRESENTATION') AS presentations,
                (SELECT COUNT(*) FROM writing_orders) AS orders,
                (SELECT COUNT(*) FROM writing_orders WHERE status = 'PAID') AS paid_orders,
                (SELECT COUNT(*) FROM writing_versions WHERE operation = 'GENERATE') AS generated_reports
            """);
        var lastSevenDays = jdbc.queryForMap("""
            SELECT
                (SELECT COUNT(*) FROM cnki_site_users WHERE created_at >= ?) AS users,
                (SELECT COUNT(*) FROM model_call_log WHERE created_at >= ?) AS model_calls,
                (SELECT COUNT(*) FROM model_call_log WHERE created_at >= ? AND status = 'FAILED') AS failed_model_calls,
                (SELECT COUNT(*) FROM writing_orders WHERE status = 'PAID' AND paid_at >= ?) AS paid_orders
            """, recent, recent, recent, recent);
        return Map.of("allTime", totals, "lastSevenDays", lastSevenDays, "measuredAt", measuredAt);
    }

    public record Page(List<Map<String, Object>> rows, int page, int pageSize, boolean hasMore) {}

    public Page list(String section, String search, int page) {
        if (page < 1 || page > 10000 || search.length() > 120)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "搜索条件或页码无效");
        int limit = ((Number) settings().get("page_size")).intValue();
        int offset = (page - 1) * limit;
        String query = "%" + search.strip().toLowerCase(Locale.ROOT)
            .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        var rows = switch (section) {
            case "users" -> jdbc.queryForList("""
                SELECT CAST(u.id AS CHAR) AS owner, u.email, u.created_at,
                    COALESCE(w.balance, 0) AS balance
                FROM cnki_site_users u LEFT JOIN writing_wallets w ON w.owner = CAST(u.id AS CHAR)
                WHERE LOWER(u.email) LIKE ? ESCAPE '!' OR CAST(u.id AS CHAR) LIKE ? ESCAPE '!'
                ORDER BY u.id DESC LIMIT ? OFFSET ?
                """, query, query, limit + 1, offset);
            case "projects" -> jdbc.queryForList("""
                SELECT entries.id, entries.owner, entries.kind, entries.title, entries.status,
                    entries.updated_at, u.email
                FROM (
                    SELECT p.id, p.owner, 'PROPOSAL' AS kind, p.title,
                        CASE WHEN p.version > 0 THEN 'GENERATED' WHEN p.purchased THEN 'PURCHASED'
                             ELSE 'DRAFT' END AS status, p.updated_at
                    FROM writing_proposals p
                    UNION ALL
                    SELECT CAST(p.id AS CHAR), CAST(p.owner_id AS CHAR), p.project_type, p.title,
                        COALESCE(p.status, 'DRAFT'), p.updated_at
                    FROM projects p WHERE p.project_type IN ('THESIS', 'PRESENTATION')
                ) entries LEFT JOIN cnki_site_users u ON CAST(u.id AS CHAR) = entries.owner
                WHERE LOWER(entries.title) LIKE ? ESCAPE '!' OR LOWER(u.email) LIKE ? ESCAPE '!'
                    OR LOWER(entries.id) LIKE ? ESCAPE '!'
                ORDER BY entries.updated_at DESC, entries.kind, entries.id DESC LIMIT ? OFFSET ?
                """, query, query, query, limit + 1, offset);
            case "orders" -> jdbc.queryForList("""
                SELECT o.id, o.owner, u.email, o.kind, o.amount_fen, o.status, o.pay_type,
                    o.points, o.created_at, o.paid_at
                FROM writing_orders o LEFT JOIN cnki_site_users u ON CAST(u.id AS CHAR) = o.owner
                WHERE LOWER(o.id) LIKE ? ESCAPE '!' OR LOWER(u.email) LIKE ? ESCAPE '!'
                    OR LOWER(o.owner) LIKE ? ESCAPE '!'
                ORDER BY o.created_at DESC, o.id DESC LIMIT ? OFFSET ?
                """, query, query, query, limit + 1, offset);
            case "ledger" -> jdbc.queryForList("""
                SELECT l.id, l.owner, u.email, l.delta, l.reason, l.actor, l.created_at
                FROM writing_ledger l LEFT JOIN cnki_site_users u ON CAST(u.id AS CHAR) = l.owner
                WHERE LOWER(l.id) LIKE ? ESCAPE '!' OR LOWER(u.email) LIKE ? ESCAPE '!'
                    OR LOWER(l.owner) LIKE ? ESCAPE '!'
                ORDER BY l.created_at DESC, l.id DESC LIMIT ? OFFSET ?
                """, query, query, query, limit + 1, offset);
            case "jobs" -> jdbc.queryForList("""
                SELECT j.id, j.proposal_id, j.operation, j.status, j.points, j.characters,
                    CASE WHEN j.finished_at IS NULL OR j.started_at IS NULL THEN NULL
                         ELSE CAST(TIMESTAMPDIFF(MICROSECOND, j.started_at, j.finished_at) / 1000 AS SIGNED)
                         END AS duration_ms,
                    j.error_message, j.retryable, j.created_at, j.started_at, j.finished_at
                FROM (
                    SELECT id,proposal_id,operation,status,points,characters,error_message,retryable,created_at,started_at,finished_at
                    FROM proposal_writing_jobs
                    UNION ALL
                    SELECT id,NULL,UPPER(kind),status,NULL,NULL,error_message,retryable,created_at,started_at,finished_at
                    FROM generated_content_jobs
                ) j
                WHERE LOWER(j.id) LIKE ? ESCAPE '!' OR LOWER(j.proposal_id) LIKE ? ESCAPE '!'
                ORDER BY j.created_at DESC, j.id DESC LIMIT ? OFFSET ?
                """, query, query, limit + 1, offset);
            case "calls" -> jdbc.queryForList("""
                SELECT id, model, operation, status, error_code, duration_ms, created_at
                FROM model_call_log
                WHERE LOWER(model) LIKE ? ESCAPE '!' OR LOWER(operation) LIKE ? ESCAPE '!'
                    OR LOWER(status) LIKE ? ESCAPE '!'
                ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?
                """, query, query, query, limit + 1, offset);
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND, "管理列表不存在");
        };
        return new Page(rows.subList(0, Math.min(rows.size(), limit)), page, limit, rows.size() > limit);
    }

    public boolean registeredUser(String owner) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM cnki_site_users WHERE CAST(id AS CHAR) = ?)",
            Boolean.class, owner));
    }

    public Map<String, Object> settings() {
        return jdbc.queryForMap("SELECT page_size, version, updated_at FROM admin_settings WHERE id = 1");
    }

    public List<Map<String, Object>> settingChanges() {
        return jdbc.queryForList("""
            SELECT actor, old_page_size, new_page_size, created_at
            FROM admin_setting_changes ORDER BY id DESC LIMIT 25
            """);
    }

    @Transactional
    public Map<String, Object> updateSettings(String actor, int pageSize, int expectedVersion) {
        if (!List.of(10, 25, 50).contains(pageSize))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "每页条数只能为 10、25 或 50");
        var current = jdbc.queryForMap("SELECT page_size, version FROM admin_settings WHERE id = 1 FOR UPDATE");
        int previousSize = ((Number) current.get("page_size")).intValue();
        if (pageSize == previousSize) return settings();
        if (expectedVersion != ((Number) current.get("version")).intValue())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "设置已在其他窗口更新，请重新加载后再修改");
        jdbc.update("UPDATE admin_settings SET page_size = ?, version = version + 1, updated_at = CURRENT_TIMESTAMP WHERE id = 1", pageSize);
        jdbc.update("INSERT INTO admin_setting_changes (actor, old_page_size, new_page_size) VALUES (?, ?, ?)", actor, previousSize, pageSize);
        return settings();
    }
}
