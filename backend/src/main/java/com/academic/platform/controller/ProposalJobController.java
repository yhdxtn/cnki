package com.academic.platform.controller;

import com.academic.platform.service.ProposalWritingJobs;
import com.academic.platform.service.ProposalWritingJobs.Job;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/proposals/{id}/jobs")
public class ProposalJobController {
    private final ProposalWritingJobs jobs;

    public ProposalJobController(ProposalWritingJobs jobs) {
        this.jobs = jobs;
    }

    public record Submission(@NotNull @Pattern(regexp="GENERATE|REVISE|REVISE_SELECTION") String operation,
                             @NotNull @Size(max=4000) String instructions, @NotNull @Min(0) Integer version,
                             @NotNull UUID requestId, @Min(0) Integer start, @Min(1) Integer end) {}

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Job submit(@RequestHeader("X-Cnki-Owner") String owner, @PathVariable UUID id, @Valid @RequestBody Submission request) {
        return jobs.enqueue(owner, id.toString(), request.operation(), request.instructions().strip(), request.version(),
            request.requestId().toString(), request.start(), request.end());
    }

    @GetMapping("/latest")
    public ResponseEntity<Job> latest(@RequestHeader("X-Cnki-Owner") String owner, @PathVariable UUID id) {
        return jobs.latest(owner, id.toString()).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/{requestId}")
    public Job status(@RequestHeader("X-Cnki-Owner") String owner, @PathVariable UUID id, @PathVariable UUID requestId) {
        return jobs.get(owner, id.toString(), requestId.toString());
    }

    @PostMapping("/{requestId}/retry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Job retry(@RequestHeader("X-Cnki-Owner") String owner, @PathVariable UUID id, @PathVariable UUID requestId) {
        return jobs.retry(owner, id.toString(), requestId.toString());
    }
}
