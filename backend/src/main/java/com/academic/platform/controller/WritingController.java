package com.academic.platform.controller;

import com.academic.platform.service.ModelGateway;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/writing")
public class WritingController {
    private final ModelGateway gateway;
    public WritingController(ModelGateway gateway) { this.gateway = gateway; }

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
        String source=request.sourceText()==null?"":request.sourceText().strip();
        if("POLISH".equals(request.mode())&&source.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"润色模式请先粘贴原文");
        boolean english="EN".equals(request.language());
        String shared=(english?"Write the final passage entirely in academic English, with English headings only if needed. Do not translate the user's requirements as an answer. ":"仅输出可直接使用的中文正文，")
            +"不输出解释、评分、改写说明或 Markdown 围栏。每次处理一个段落或短文，约300至1000字；保持学术与专业语域，具体、审慎、流畅。"
            +"避免套话、空泛形容、重复排比、机械的‘首先/其次/最后’和没有依据的宏大结论；句式可自然变化，但不承诺任何检测结果。"
            +"不得编造文献、数据、样本量、引文、已完成的研究或结论；必要处写［待补充］。";
        String task="POLISH".equals(request.mode())
            ?"润色以下原文。保留其论点、事实、专有名词、数字、引用和不确定性，不添加新事实；修正语病与冗余，理顺句间关系。\n原文：\n"+source
            :"根据要求写一段可独立使用的专业文字。要求不充分时明确保留待补充信息，不编造背景。";
        String prompt=shared+"\n写作语言："+(english?"英文（English）":"中文")+"。如果原文是另一种语言，请在保留事实的前提下转换为所选语言。\n用户要求：\n"+request.requirements().strip()+"\n任务：\n"+task;
        String result=gateway.generate("独立学术写作","POLISH".equals(request.mode())?"原文润色":"按要求写作",prompt,2500).strip();
        return Map.of("text",result);
    }
}
