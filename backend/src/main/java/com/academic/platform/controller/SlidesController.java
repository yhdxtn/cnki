package com.academic.platform.controller;

import com.academic.platform.service.ModelGateway;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import com.academic.platform.service.DocxReader;


import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.util.*;


@RestController
@RequestMapping("/api/slides")
public class SlidesController {
    private final ModelGateway model; private final com.academic.platform.service.ImageGateway image;
    public SlidesController(ModelGateway model, com.academic.platform.service.ImageGateway image) { this.model = model; this.image=image; }

    public record GenerateRequest(@NotBlank @Size(max=300) String title,
        @NotBlank @Size(max=60000) String sourceText,
        @Pattern(regexp="DEFENSE|PROPOSAL|PAPER_TALK|SPEECH") @NotNull String task,
        @Min(3) @Max(60) int minutes, @Min(5) @Max(40) int slideCount,
        @Size(max=2000) String requirements, @Size(max=80) String language,
        @Pattern(regexp="FAST|STANDARD|DEEP") String detailMode) {}
    public record SpeechRequest(@NotBlank @Size(max=300) String title,
        @NotBlank @Size(max=60000) String sourceText, @Size(max=16000) String deckOutline,
        @Min(3) @Max(60) int minutes, @Size(max=80) String language,
        @Size(max=2000) String requirements) {}

    @PostMapping(value="/extract-docx", consumes="multipart/form-data")
    public Map<String,Object> extract(@RequestHeader("X-Cnki-Owner") String owner,
                                      @RequestPart("file") MultipartFile file) throws IOException {
        if(file.isEmpty() || file.getSize()>8L*1024*1024) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"文件为空或超过 8 MB");
        String name=Objects.toString(file.getOriginalFilename(),"paper.docx");
        String lowerName=name.toLowerCase(Locale.ROOT);
        if(!lowerName.endsWith(".docx")) throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"请将文件另存为 DOCX 后上传");
        try {
            var result=DocxReader.read(file.getInputStream());String text=result.text();
            if(text.isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Word 文件中没有可提取的正文");
            if(text.length()>60000)text=text.substring(0,60000);
            return Map.of("fileName",name,"characters",text.length(),"text",text,"embeddedImageCount",result.imageCount(),
                "notice","已提取段落、标题和表格文本。图片仅统计数量，不会自动识别图片内容；请核对公式、脚注与图表中的数值。");
        } catch(ResponseStatusException e){throw e;}
        catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"DOCX 解析失败，请检查文件是否损坏",e);}

    }

    @PostMapping("/generate")
    public Map<String,Object> generate(@RequestHeader("X-Cnki-Owner") String owner,
                                       @Valid @RequestBody GenerateRequest r) {
        String mode=switch(r.task()) {
            case "DEFENSE" -> "本科/研究生毕业论文答辩PPT";
            case "PROPOSAL" -> "开题报告答辩PPT";
            case "PAPER_TALK" -> "学术论文汇报PPT";
            default -> "答辩演讲稿";
        };
        String detail=Objects.toString(r.detailMode(), "STANDARD");
        int maxTokens=switch(detail){case "FAST" -> 4500; case "DEEP" -> 10500; default -> 7000;};
        String outline=switch(r.task()) {
            case "PROPOSAL" -> "封面、研究背景与问题、相关研究与缺口、研究目标、材料与方法、研究计划、预期产出、参考文献。将未开展的方法与分析写作未来计划，不能写成已完成结果。";
            case "PAPER_TALK" -> "封面、研究问题、文献与研究设计、结果与解释、局限、结论及参考文献。";
            default -> "封面、研究背景、问题与目标、文献综述、研究设计、真实结果、讨论与局限、结论和参考文献。";
        };
        String prompt="请严格根据下列原始论文材料，生成可用于学术答辩的结构化演示内容。任务类型："+mode+"。\n"
            +"演讲时长："+r.minutes()+"分钟；目标页数："+r.slideCount()+"页；输出语言："+Objects.toString(r.language(),"中文")+"。\n"
            +"生成档位："+(detail.equals("FAST")?"快速初稿，优先结构完整和重点准确，控制每页要点简短":"DEEP".equals(detail)?"深度版，充分组织论证、图表建议和答辩逻辑":"标准版，兼顾速度与内容质量")+"。\n"
            +"额外要求："+Objects.toString(r.requirements(),"无")+"。\n"
            +"根据任务类型采用以下结构："+outline+"\n"
            +"只能陈述源文档支持的事实。原文没有的数据、样本量、统计值、实验结果、文献和创新点必须标记为【待补充/原文未提供】，不得编造。"
            +"PPT内容精炼，每页一个核心观点，避免整段堆字。为每页提供 speakerNotes（口头讲解稿），但不要在本步骤生成完整 speech；完整演讲稿由独立步骤生成，以缩短首轮等待时间。"
            +"正文页最多 5 个短要点，每条尽量控制在约 35 个汉字或 14 个英文词以内。标题根据证据写明论点，证据不足时使用具体主题。"
            +"可提出图表建议，并标明需要核对的原始数据出处。概念插图标记为示意，不得作为档案、实物照片或研究结果。"
            +"返回严格 JSON，不要 Markdown 代码围栏，格式：{\"title\":\"...\",\"summary\":\"...\",\"slides\":[{\"kind\":\"cover|content|chart|method|result|conclusion\",\"title\":\"...\",\"subtitle\":\"...\",\"bullets\":[\"...\"],\"speakerNotes\":\"...\",\"visualSuggestion\":\"...\"}],\"speech\":\"\",\"qaQuestions\":[{\"question\":\"...\",\"answerPoints\":[\"...\"]}],\"missingEvidence\":[\"...\"]}."
            +"\n\n原始材料：\n"+r.sourceText();
        String raw=model.generate(r.title(),mode,prompt,maxTokens);
        return Map.of("title",r.title(),"task",r.task(),"raw",raw,"format","json","generationMode",detail,"sourceCharacters",r.sourceText().length());
    }

    @PostMapping("/generate-speech")
    public Map<String,Object> generateSpeech(@RequestHeader("X-Cnki-Owner") String owner,
                                               @Valid @RequestBody SpeechRequest r) {
        String prompt="请基于论文原文和已确认的PPT提纲，按指定语言撰写可直接用于学术答辩的完整演讲稿。\n"
            +"目标时长："+r.minutes()+"分钟；语言："+Objects.toString(r.language(),"中文")+"。\n"
            +"要求：开场简洁；按PPT页序组织并标注【第X页】；每页提供自然口语化但专业的讲解；页间有过渡；结尾总结并致谢。\n"
            +"不能编造样本量、统计值、实验结果、文献或创新点。缺失证据明确写【待补充】。演讲内容要符合实际答辩语境，避免机械复述论文。\n"
            +"额外要求："+Objects.toString(r.requirements(),"无")+"\nPPT提纲：\n"+Objects.toString(r.deckOutline(),"未提供")
            +"\n论文原文：\n"+r.sourceText();
        String result=model.generate(r.title(),"学术答辩完整演讲稿",prompt,6500);
        return Map.of("title",r.title(),"speech",result,"minutes",r.minutes(),"sourceCharacters",r.sourceText().length());
    }

    public record ImageRequest(@NotBlank @Size(max=2000) String prompt,@Pattern(regexp="1024x1024|1536x1024|1024x1536") String size){}
    @PostMapping("/image") public Map<String,Object> image(@RequestHeader("X-Cnki-Owner") String owner,@Valid @RequestBody ImageRequest r){return image.generate(r.prompt(),r.size()==null?"1024x1024":r.size());}
    @GetMapping("/image/config") public Map<String,Object> imageConfig(@RequestHeader("X-Cnki-Owner") String owner){return image.configuration();}

}
