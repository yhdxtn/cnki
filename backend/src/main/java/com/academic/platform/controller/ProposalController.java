package com.academic.platform.controller;

import com.academic.platform.service.ProposalService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/proposals")
public class ProposalController {
    private final ProposalService service;
    public ProposalController(ProposalService service) { this.service=service; }
    public record Brief(@NotBlank @Size(max=300) String title,@NotBlank @Size(max=120) String discipline,
        @NotBlank @Size(max=40) String degree,@Min(1500) @Max(8000) int targetWords,
        @NotBlank @Size(max=8000) String brief,@NotNull @Size(max=12000) String sources) {}
    public record Write(@Pattern(regexp="GENERATE|REVISE|SAVE") @NotNull String operation,
        @NotNull @Size(max=4000) String instructions,@NotNull @Size(max=100000) String content,
        @Min(0) int version,@NotNull UUID requestId) {}
    public record Grant(@Pattern(regexp="[0-9]{1,19}") @NotNull String owner,@Min(1) @Max(100000) int points,
        @NotBlank @Size(max=300) String reason,@NotNull UUID requestId) {}
    @GetMapping public Object list(@RequestHeader("X-Cnki-Owner") String owner) { return service.list(owner); }
    @PostMapping public Object create(@RequestHeader("X-Cnki-Owner") String owner,@Valid @RequestBody Brief b) {
        return service.create(owner,b.title(),b.discipline(),b.degree(),b.targetWords(),b.brief(),b.sources());
    }
    @GetMapping("/{id}") public Object get(@RequestHeader("X-Cnki-Owner") String owner,@PathVariable UUID id) { return service.get(owner,id.toString()); }
    @GetMapping("/{id}/versions") public Object versions(@RequestHeader("X-Cnki-Owner") String owner,@PathVariable UUID id) { return service.history(owner,id.toString()); }
    @PostMapping("/{id}/write") public Object write(@RequestHeader("X-Cnki-Owner") String owner,@PathVariable UUID id,@Valid @RequestBody Write w) {
        if("REVISE".equals(w.operation())&&w.instructions().isBlank())throw ProposalService.error(org.springframework.http.HttpStatus.BAD_REQUEST,"请填写修改要求");
        return service.write(owner,id.toString(),w.operation(),w.instructions(),w.content(),w.version(),w.requestId().toString());
    }
    @GetMapping("/wallet") public Object wallet(@RequestHeader("X-Cnki-Owner") String owner) { return service.wallet(owner); }
    @PostMapping("/credits/grant") public Object grant(@RequestHeader("X-Cnki-Owner") String owner,@Valid @RequestBody Grant g) {
        return service.grant(owner,g.owner(),g.points(),g.reason(),g.requestId().toString());
    }
}
