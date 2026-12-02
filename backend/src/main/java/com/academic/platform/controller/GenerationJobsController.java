package com.academic.platform.controller;

import com.academic.platform.service.GenerationJobs;
import com.academic.platform.service.GenerationJobs.Job;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/generation-jobs")
public class GenerationJobsController {
    private final GenerationJobs jobs;

    public GenerationJobsController(GenerationJobs jobs) { this.jobs = jobs; }

    public record Submission(@NotNull UUID id, @Size(max=120) String context, @NotNull JsonNode input) {}

    @PostMapping("/{kind:slides|speech|polish|thesis}")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Job submit(@RequestHeader("X-Cnki-Owner") String owner, @PathVariable String kind,
                      @Valid @RequestBody Submission request) {
        return jobs.submit(owner, kind, request.id(), request.context(), request.input());
    }

    @GetMapping("/latest")
    public ResponseEntity<Job> latest(@RequestHeader("X-Cnki-Owner") String owner, @RequestParam String kind,
                                      @RequestParam(required=false) String context) {
        return jobs.latest(owner, kind, context).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/{id}")
    public Job get(@RequestHeader("X-Cnki-Owner") String owner, @PathVariable UUID id) {
        return jobs.get(owner, id);
    }

    @PostMapping("/{id}/retry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Job retry(@RequestHeader("X-Cnki-Owner") String owner, @PathVariable UUID id) {
        return jobs.retry(owner, id);
    }
}
