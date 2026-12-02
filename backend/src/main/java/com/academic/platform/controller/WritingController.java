package com.academic.platform.controller;

import com.academic.platform.service.GenerationActions;
import com.academic.platform.service.ModelGateway;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/writing")
public class WritingController {
    private final ModelGateway gateway;
    private final GenerationActions actions;
    public WritingController(ModelGateway gateway, GenerationActions actions) { this.gateway = gateway; this.actions = actions; }

    public record SectionRequest(@NotBlank @Size(max=300) String title,
                                 @NotBlank @Size(max=160) String section,
                                 @NotBlank @Size(max=4000) String instructions) {}
    public record PolishRequest(@NotNull @Pattern(regexp="DRAFT|POLISH") String mode,
                                @NotNull @Pattern(regexp="ZH|EN") String language,
                                @NotBlank @Size(max=2000) String requirements,
                                @Size(max=6000) String sourceText) {}

    @GetMapping("/model")
    public Map<String,Object> model(@RequestHeader("X-Cnki-Owner") String owner) {
        return gateway.configuration();
    }

    @PostMapping("/generate")
    public Map<String,String> generate(@RequestHeader("X-Cnki-Owner") String owner,
                                       @Valid @RequestBody SectionRequest request) {
        throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.GONE,
            "请使用开题报告工作台，购买报告后生成或使用积分修改");
    }

    @PostMapping("/polish")
    public Map<String,String> polish(@RequestHeader("X-Cnki-Owner") String owner,
                                     @Valid @RequestBody PolishRequest request) {
        return actions.polish(request);
    }
}
