package com.academic.platform.controller;

import com.academic.platform.model.Project;
import com.academic.platform.repository.ProjectRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/projects/{id}/presentation")
public class PresentationController {
    private final ProjectRepository projects;
    private final JdbcTemplate database;
    private final ObjectMapper json;

    public PresentationController(ProjectRepository projects, JdbcTemplate database, ObjectMapper json) {
        this.projects = projects;
        this.database = database;
        this.json = json;
    }

    public record Change(@PositiveOrZero int revision, @NotNull JsonNode document) {}

    private Project own(long id, String owner) {
        return ("admin".equals(owner) ? projects.findById(id)
            : projects.findByIdAndOwnerId(id, Long.valueOf(owner)))
            .filter(project -> "PRESENTATION".equals(project.getProjectType()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "演示项目不存在"));
    }

    @GetMapping
    public Map<String, Object> load(@PathVariable long id, @RequestHeader("X-Cnki-Owner") String owner)
            throws JsonProcessingException {
        Project project = own(id, owner);
        var rows = database.queryForList("SELECT revision,document FROM project_presentations WHERE project_id=?", id);
        if (rows.isEmpty()) return Map.of("project", project, "revision", 0);
        var saved = rows.getFirst();
        return Map.of("project", project, "revision", saved.get("revision"),
            "document", json.readTree((String) saved.get("document")));
    }

    @PutMapping
    @Transactional
    public Map<String, Integer> save(@PathVariable long id, @RequestHeader("X-Cnki-Owner") String owner,
            @Valid @RequestBody Change change) {
        own(id, owner);
        JsonNode slides = change.document().path("slides");
        String document = change.document().toString();
        if (!slides.isArray() || slides.isEmpty() || slides.size() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "演示文稿需要 1 至 100 页");
        }
        if (document.getBytes(StandardCharsets.UTF_8).length > 7 * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "演示文稿超过 7 MB，请减少或压缩配图");
        }
        database.queryForObject("SELECT id FROM projects WHERE id=? FOR UPDATE", Long.class, id);
        var rows = database.queryForList("SELECT revision,document FROM project_presentations WHERE project_id=?", id);
        int revision = rows.isEmpty() ? 0 : ((Number) rows.getFirst().get("revision")).intValue();
        if (!rows.isEmpty() && document.equals(rows.getFirst().get("document"))) {
            return Map.of("revision", revision);
        }
        if (change.revision() != revision) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "演示文稿已有新的云端版本，请保留本地内容后重新打开");
        }
        if (rows.isEmpty()) {
            database.update("INSERT INTO project_presentations(project_id,revision,document) VALUES(?,1,?)", id, document);
        } else {
            database.update("UPDATE project_presentations SET revision=?,document=? WHERE project_id=?", revision + 1, document, id);
        }
        return Map.of("revision", revision + 1);
    }
}
