package com.academic.platform.controller;

import com.academic.platform.service.ModelGateway;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/writing")
public class WritingController {
    private final ModelGateway gateway;
    public WritingController(ModelGateway gateway) { this.gateway = gateway; }

    public record SectionRequest(@NotBlank @Size(max=300) String title,
                                 @NotBlank @Size(max=160) String section,
                                 @NotBlank @Size(max=4000) String instructions) {}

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
}
