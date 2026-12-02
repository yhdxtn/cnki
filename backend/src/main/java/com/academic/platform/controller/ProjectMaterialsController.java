package com.academic.platform.controller;

import com.academic.platform.service.ProjectMaterials;
import com.academic.platform.service.ProjectMaterials.Parent;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/{scope:projects|proposals}/{parentId}/materials")
public class ProjectMaterialsController {
    private final ProjectMaterials materials;
    public ProjectMaterialsController(ProjectMaterials materials) { this.materials = materials; }

    @GetMapping
    public List<Map<String, Object>> list(@PathVariable String scope, @PathVariable String parentId,
            @RequestHeader("X-Cnki-Owner") String owner) {
        Parent parent = parent(scope);
        return materials.list(parent, id(parent, parentId), owner);
    }

    @GetMapping("/bundle")
    public ProjectMaterials.Bundle bundle(@PathVariable String scope, @PathVariable String parentId,
            @RequestHeader("X-Cnki-Owner") String owner) {
        Parent parent = parent(scope);
        return materials.readBundle(parent, id(parent, parentId), owner);
    }

    @PutMapping("/bundle")
    public ProjectMaterials.Bundle saveBundle(@PathVariable String scope, @PathVariable String parentId,
            @RequestHeader("X-Cnki-Owner") String owner, @Valid @RequestBody ProjectMaterials.BundleSave bundle) {
        Parent parent = parent(scope);
        return materials.saveBundle(parent, id(parent, parentId), owner, bundle);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> save(@PathVariable String scope, @PathVariable String parentId,
            @RequestHeader("X-Cnki-Owner") String owner, @RequestParam UUID clientId,
            @RequestPart MultipartFile file) {
        Parent parent = parent(scope);
        return materials.save(parent, id(parent, parentId), owner, clientId, file);
    }

    @GetMapping("/{fileId}")
    public Map<String, Object> read(@PathVariable String scope, @PathVariable String parentId,
            @RequestHeader("X-Cnki-Owner") String owner, @PathVariable long fileId) {
        Parent parent = parent(scope);
        return materials.read(parent, id(parent, parentId), owner, fileId);
    }

    @GetMapping("/{fileId}/original")
    public ResponseEntity<byte[]> download(@PathVariable String scope, @PathVariable String parentId,
            @RequestHeader("X-Cnki-Owner") String owner, @PathVariable long fileId) {
        Parent parent = parent(scope);
        var original = materials.download(parent, id(parent, parentId), owner, fileId);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
            .cacheControl(CacheControl.noStore())
            .header("X-Content-Type-Options", "nosniff")
            .headers(headers -> headers.setContentDisposition(ContentDisposition.attachment()
                .filename(original.name(), StandardCharsets.UTF_8).build()))
            .body(original.data());
    }

    private static Parent parent(String scope) {
        return "projects".equals(scope) ? Parent.PROJECT : Parent.PROPOSAL;
    }

    private static Object id(Parent parent, String input) {
        try {
            if (parent == Parent.PROJECT) return Long.valueOf(input);
            return UUID.fromString(input).toString();
        } catch (IllegalArgumentException failure) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "项目不存在");
        }
    }
}
