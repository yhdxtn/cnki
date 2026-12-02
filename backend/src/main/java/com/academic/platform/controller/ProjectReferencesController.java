package com.academic.platform.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/{scope:projects|proposals}/{parentId}/references")
public class ProjectReferencesController {
    private final JdbcTemplate database;
    public ProjectReferencesController(JdbcTemplate database) { this.database = database; }
    public record Selection(@NotNull @Size(max=50) List<@NotNull UUID> ids) {}

    private record Target(String table, String column, Object id) {}

    @GetMapping
    public List<Map<String, Object>> list(@PathVariable String scope, @PathVariable String parentId,
            @RequestHeader("X-Cnki-Owner") String owner) {
        return linked(owned(scope, parentId, owner, false), owner);
    }

    @PutMapping
    @Transactional
    public List<Map<String, Object>> select(@PathVariable String scope, @PathVariable String parentId,
            @RequestHeader("X-Cnki-Owner") String owner, @Valid @RequestBody Selection selection) {
        Target target = owned(scope, parentId, owner, true);
        var ids = selection.ids().stream().distinct().sorted().map(UUID::toString).toList();
        for (String ref : ids) {
            if (database.queryForList("SELECT id FROM library_references WHERE id=? AND owner=? FOR SHARE", ref, owner).isEmpty()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "所选文献不存在或不属于当前账号");
            }
        }
        database.update("DELETE FROM " + target.table() + " WHERE " + target.column() + "=?", target.id());
        for (String ref : ids) {
            database.update("INSERT INTO " + target.table() + "(" + target.column() + ", reference_id) VALUES(?,?)", target.id(), ref);
        }
        return linked(target, owner);
    }

    private List<Map<String, Object>> linked(Target target, String owner) {
        return database.queryForList("""
            SELECT r.id,r.title,r.authors,r.year,r.source,r.doi,r.url,r.type,r.volume,r.issue,r.pages,r.publisher
            FROM %s l JOIN library_references r ON r.id=l.reference_id
            WHERE l.%s=? AND r.owner=? ORDER BY r.title,r.id
            """.formatted(target.table(), target.column()), target.id(), owner);
    }

    private Target owned(String scope, String parentId, String owner, boolean lock) {
        String clause = lock ? " FOR UPDATE" : "";
        try {
            if ("proposals".equals(scope)) {
                String id = UUID.fromString(parentId).toString();
                if (!database.queryForList("SELECT id FROM writing_proposals WHERE id=? AND owner=?" + clause, id, owner).isEmpty()) {
                    return new Target("proposal_library_links", "proposal_id", id);
                }
            } else {
                Long id = Long.valueOf(parentId);
                var rows = "admin".equals(owner)
                    ? database.queryForList("SELECT id FROM projects WHERE id=? AND owner_id IS NULL" + clause, id)
                    : database.queryForList("SELECT id FROM projects WHERE id=? AND owner_id=?" + clause, id, Long.valueOf(owner));
                if (!rows.isEmpty()) return new Target("project_library_links", "project_id", id);
            }
        } catch (IllegalArgumentException ignored) {
            // Malformed identifiers receive the same response as an inaccessible project.
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "项目不存在");
    }
}
