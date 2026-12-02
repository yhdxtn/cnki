package com.academic.platform.service;

import com.academic.platform.controller.SlidesController.GenerateRequest;
import com.academic.platform.controller.SlidesController.SpeechRequest;
import com.academic.platform.controller.WritingController.PolishRequest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GenerationActions {
    private final ModelGateway model;

    public GenerationActions(ModelGateway model) { this.model = model; }

    public Map<String,Object> slides(GenerateRequest r) {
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

    void verifySlidesResult(ObjectMapper json, Map<String,Object> result) {
        String output = ((String) result.get("raw")).strip();
        int start = output.indexOf('{');
        int end = output.lastIndexOf('}');
        try {
            if (start >= 0 && end > start) {
                JsonNode slides = json.readTree(output.substring(start, end + 1)).path("slides");
                if (slides.isArray() && !slides.isEmpty() && slides.size() <= 100) {
                    boolean valid = true;
                    for (JsonNode slide : slides) {
                        if (!slide.isObject() || !slide.path("title").isTextual() || slide.path("title").asText().isBlank()) {
                            valid = false;
                            break;
                        }
                    }
                    if (valid) return;
                }
            }
        } catch (JsonProcessingException ignored) {
            // Return a clear retryable job state when a model emits malformed JSON.
        }
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "模型没有生成可预览的幻灯片，请重试");
    }

    public Map<String,Object> speech(SpeechRequest r) {
        String prompt="请基于论文原文和已确认的PPT提纲，按指定语言撰写可直接用于学术答辩的完整演讲稿。\n"
            +"目标时长："+r.minutes()+"分钟；语言："+Objects.toString(r.language(),"中文")+"。\n"
            +"要求：开场简洁；按PPT页序组织并标注【第X页】；每页提供自然口语化但专业的讲解；页间有过渡；结尾总结并致谢。\n"
            +"不能编造样本量、统计值、实验结果、文献或创新点。缺失证据明确写【待补充】。演讲内容要符合实际答辩语境，避免机械复述论文。\n"
            +"额外要求："+Objects.toString(r.requirements(),"无")+"\nPPT提纲：\n"+Objects.toString(r.deckOutline(),"未提供")
            +"\n论文原文：\n"+r.sourceText();
        String result=model.generate(r.title(),"学术答辩完整演讲稿",prompt,6500);
        return Map.of("title",r.title(),"speech",result,"minutes",r.minutes(),"sourceCharacters",r.sourceText().length());
    }

    public Map<String,String> polish(PolishRequest request) {
        String source=request.sourceText()==null?"":request.sourceText().strip();
        validatePolish(request);
        boolean english="EN".equals(request.language());
        String shared=(english?"Write the final passage entirely in academic English, with English headings only if needed. Do not translate the user's requirements as an answer. ":"仅输出可直接使用的中文正文，")
            +"不输出解释、评分、改写说明或 Markdown 围栏。每次处理一个段落或短文，约300至1000字；保持学术与专业语域，具体、审慎、流畅。"
            +"避免套话、空泛形容、重复排比、机械的‘首先/其次/最后’和没有依据的宏大结论；句式可自然变化，但不承诺任何检测结果。"
            +"不得编造文献、数据、样本量、引文、已完成的研究或结论；必要处写［待补充］。";
        String task="POLISH".equals(request.mode())
            ?"润色以下原文。保留其论点、事实、专有名词、数字、引用和不确定性，不添加新事实；修正语病与冗余，理顺句间关系。\n原文：\n"+source
            :"根据要求写一段可独立使用的专业文字。要求不充分时明确保留待补充信息，不编造背景。";
        String prompt=shared+"\n写作语言："+(english?"英文（English）":"中文")+"。如果原文是另一种语言，请在保留事实的前提下转换为所选语言。\n用户要求：\n"+request.requirements().strip()+"\n任务：\n"+task;
        String result=model.generate("独立学术写作","POLISH".equals(request.mode())?"原文润色":"按要求写作",prompt,2500).strip();
        return Map.of("text",result);
    }

    void validatePolish(PolishRequest request) {
        if ("POLISH".equals(request.mode()) && (request.sourceText() == null || request.sourceText().isBlank()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"润色模式请先粘贴原文");
    }
}
