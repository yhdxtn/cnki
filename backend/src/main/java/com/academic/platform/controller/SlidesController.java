package com.academic.platform.controller;

import com.academic.platform.service.ModelGateway;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.apache.poi.xwpf.usermodel.*;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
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
        if(file.isEmpty() || file.getSize()>30L*1024*1024) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"文件为空或超过30MB");
        String name=Objects.toString(file.getOriginalFilename(),"paper.docx");
        String lowerName=name.toLowerCase(Locale.ROOT);
        if(!lowerName.endsWith(".docx") && !lowerName.endsWith(".doc")) throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"请上传 DOC 或 DOCX 格式的 Word 文件");
        if(lowerName.endsWith(".doc")) {
            try(HWPFDocument legacy=new HWPFDocument(file.getInputStream()); WordExtractor extractor=new WordExtractor(legacy)) {
                String text=Objects.toString(extractor.getText(),"").strip();
                if(text.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Word 文件中没有可提取的正文");
                if(text.length()>60000) text=text.substring(0,60000);
                return Map.of("fileName",name,"characters",text.length(),"text",text,"embeddedImageCount",0,
                    "notice","已读取旧版 DOC 正文。旧版 DOC 的表格、图片、公式及复杂版式提取能力有限，建议另存为 DOCX 后上传。");
            } catch(ResponseStatusException e){ throw e; }
            catch(Exception e){ throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"旧版 DOC 解析失败，请尝试另存为 DOCX",e); }
        }
        try(XWPFDocument doc=new XWPFDocument(file.getInputStream())) {
            StringBuilder out=new StringBuilder();
            int imageCount = 0;
            for(XWPFParagraph p:doc.getParagraphs()) {
                String text=p.getText();
                if(text!=null&&!text.isBlank()) {
                    String style=Objects.toString(p.getStyle(), "");
                    boolean heading=style.toLowerCase(Locale.ROOT).startsWith("heading") || style.contains("标题");
                    out.append(heading ? "\n## " : "").append(text.strip()).append('\n');
                }
                for(XWPFRun run:p.getRuns()) imageCount += run.getEmbeddedPictures().size();
            }
            for(XWPFTable table:doc.getTables()) {
                out.append("\n[表格]\n");
                for(XWPFTableRow row:table.getRows()) out.append(String.join(" | ",row.getTableCells().stream().map(XWPFTableCell::getText).toList())).append('\n');
            }
            String text=out.toString().strip();
            if(text.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Word 文件中没有可提取的正文");
            if(text.length()>60000) text=text.substring(0,60000);
            return Map.of("fileName",name,"characters",text.length(),"text",text,"embeddedImageCount",imageCount,
                "notice","已提取段落、标题样式和表格文本。检测到的嵌入图片数量仅作提示，当前不会将图片内容自动识别为数据；请检查图表、公式、脚注及图片中的数值。生成内容以原文为依据，不会推测缺失数据。");
        } catch(ResponseStatusException e){ throw e; }
        catch(Exception e){ throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"DOCX 解析失败，请检查文件是否损坏",e); }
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
        String prompt="请严格根据下列原始论文材料，生成可用于学术答辩的结构化演示内容。任务类型："+mode+"。\n"
            +"演讲时长："+r.minutes()+"分钟；目标页数："+r.slideCount()+"页；输出语言："+Objects.toString(r.language(),"中文")+"。\n"
            +"生成档位："+(detail.equals("FAST")?"快速初稿，优先结构完整和重点准确，控制每页要点简短":"DEEP".equals(detail)?"深度版，充分组织论证、图表建议和答辩逻辑":"标准版，兼顾速度与内容质量")+"。\n"
            +"额外要求："+Objects.toString(r.requirements(),"无")+"。\n"
            +"必须先提取研究背景、研究问题、研究目标、理论/文献基础、研究对象、方法、数据来源、结果、讨论、结论、局限与创新。"
            +"只能陈述源文档支持的事实。原文没有的数据、样本量、统计值、实验结果、文献和创新点必须标记为【待补充/原文未提供】，不得编造。"
            +"PPT内容精炼，每页一个核心观点，避免整段堆字。为每页提供 speakerNotes（口头讲解稿），但不要在本步骤生成完整 speech；完整演讲稿由独立步骤生成，以缩短首轮等待时间。"
            +"每页最多 3-5 个要点，标题必须表达结论而不是泛泛主题；尽量提供可视化类型建议（流程图、时间轴、对比表、数据图），不可伪造原文未提供的数据。"
            +"返回严格 JSON，不要 Markdown 代码围栏，格式：{\"title\":\"...\",\"summary\":\"...\",\"slides\":[{\"kind\":\"cover|content|chart|method|result|conclusion\",\"title\":\"...\",\"subtitle\":\"...\",\"bullets\":[\"...\"],\"speakerNotes\":\"...\",\"visualSuggestion\":\"...\"}],\"speech\":\"\",\"qaQuestions\":[{\"question\":\"...\",\"answerPoints\":[\"...\"]}],\"missingEvidence\":[\"...\"]}."
            +"\n\n原始材料：\n"+r.sourceText();
        String raw=model.generate(r.title(),mode,prompt,maxTokens);
        return Map.of("title",r.title(),"task",r.task(),"raw",raw,"format","json","generationMode",detail,"sourceCharacters",r.sourceText().length());
    }

    @PostMapping("/generate-speech")
    public Map<String,Object> generateSpeech(@RequestHeader("X-Cnki-Owner") String owner,
                                               @Valid @RequestBody SpeechRequest r) {
        String prompt="请基于论文原文和已确认的PPT提纲，撰写可直接用于学术答辩的完整中文演讲稿。\n"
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
