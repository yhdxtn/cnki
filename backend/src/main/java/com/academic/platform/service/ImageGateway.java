package com.academic.platform.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ImageGateway {
 private final RestClient client; private final String model; private final boolean configured;
 public ImageGateway(@Value("${app.image.base-url}") String baseUrl,@Value("${app.image.api-key}") String key,@Value("${app.image.model}") String model){
  this.model=model;this.configured=key!=null&&!key.isBlank();var http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();var factory=new JdkClientHttpRequestFactory(http);factory.setReadTimeout(Duration.ofSeconds(150));this.client=RestClient.builder().baseUrl(baseUrl).requestFactory(factory).defaultHeader("Authorization","Bearer "+key).build();
 }
 public Map<String,Object> generate(String prompt,String size){
  if(!configured)throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"尚未配置图片中转 API Key");
  try{JsonNode data=client.post().uri("/images/generations").body(Map.of("model",model,"prompt",prompt,"size",size,"n",1)).retrieve().body(JsonNode.class);JsonNode first=data==null?null:data.path("data").path(0);if(first==null||first.isMissingNode())throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"图片服务未返回图像");String url=first.path("url").asText("");String b64=first.path("b64_json").asText("");if(!url.isBlank())return Map.of("url",url,"model",model);if(!b64.isBlank())return Map.of("dataUrl","data:image/png;base64,"+b64,"model",model);throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"图片服务返回格式不受支持");}
  catch(ResponseStatusException e){throw e;}catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"图片生成失败，请检查中转服务、模型名称及额度",e);}
 }
 public Map<String,Object> configuration(){return Map.of("configured",configured,"model",model);}
}
