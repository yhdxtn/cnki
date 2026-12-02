package com.academic.platform.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ModelGateway {
    private final RestClient client;
    private final String model;
    private final boolean configured;
    private final ModelCallLog callLog;

    public ModelGateway(@Value("${app.model.base-url}") String url,
                        @Value("${app.model.api-key}") String key,
                        @Value("${app.model.model}") String model, ModelCallLog callLog) {
        this.model = model;
        this.callLog = callLog;
        this.configured = !key.isBlank();
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(110));
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory)
                .defaultHeader("Authorization", "Bearer " + key).build();
    }

    public Map<String,Object> configuration() {
        return Map.of("model", model, "configured", configured);
    }

    public String generate(String title, String section, String instructions) {
        return generate(title, section, instructions, 7000);
    }

    public String generate(String title, String section, String instructions, int maxTokens) {
        long startedAt = System.nanoTime();
        String failureCode = "INTERNAL_ERROR";
        try {
            String text = complete(title, section, instructions, maxTokens);
            failureCode = null;
            return text;
        } catch (ResponseStatusException failure) {
            failureCode = switch (failure.getStatusCode().value()) {
                case 429 -> "RATE_LIMITED";
                case 502 -> "UPSTREAM_FAILURE";
                case 503 -> "NOT_CONFIGURED";
                default -> "INTERNAL_ERROR";
            };
            throw failure;
        } finally {
            callLog.record(model, operation(section), failureCode, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt));
        }
    }

    private static String operation(String section) {
        return switch (section) {
            case null -> "WRITING";
            case "完整开题报告" -> "PROPOSAL_DRAFT";
            case "选中片段修改", "修改开题报告" -> "PROPOSAL_REVISION";
            case "原文润色" -> "POLISH";
            case "按要求写作" -> "DRAFT";
            case "本科/研究生毕业论文答辩PPT", "开题报告答辩PPT", "学术论文汇报PPT" -> "PRESENTATION";
            case "学术答辩完整演讲稿", "答辩演讲稿" -> "SPEECH";
            case "论文章节建议" -> "THESIS_DRAFT";
            default -> "WRITING";
        };
    }

    private String complete(String title, String section, String instructions, int maxTokens) {
        if (!configured) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "请先在服务端配置文本模型 API Key");
        int safeMaxTokens = Math.max(512, Math.min(maxTokens, 12000));
        String system = "你是学术写作助手，按任务要求使用中文或英文。论述要具体、连贯、符合学科写作习惯，避免套话与重复的自我说明。"
                + "严格遵循指定的输出格式；如要求 JSON，必须输出可解析的纯 JSON。"
                + "不得虚构文献、引文、数据、样本量或研究结论；缺失信息只在必要位置简洁标明。";
        String prompt = "题目：" + title + "\n章节：" + section + "\n写作要求：" + instructions;
        var request = Map.of("model", model, "messages", List.of(
                Map.of("role","system","content",system), Map.of("role","user","content",prompt)),
                "temperature", 0.25, "max_tokens", safeMaxTokens);
        try {
            JsonNode result = client.post().uri("/chat/completions")
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .body(request).retrieve().body(JsonNode.class);
            String text = result == null ? "" : result.path("choices").path(0)
                    .path("message").path("content").asText("").strip();
            if (text.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
            return text;
        } catch (RestClientResponseException ex) {
            throw new ResponseStatusException(ex.getStatusCode().value() == 429
                    ? HttpStatus.TOO_MANY_REQUESTS : HttpStatus.BAD_GATEWAY);
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        }
    }
}
