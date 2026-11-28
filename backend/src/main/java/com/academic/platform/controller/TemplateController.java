package com.academic.platform.controller;

import com.academic.platform.service.WordTemplateParser;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.io.*;
import java.util.*;

@RestController @RequestMapping("/api/templates")
public class TemplateController {
 public record ParagraphRule(String text,String style,String font,double fontSize,boolean bold,String alignment,String lineSpacing){}
 public record Analysis(String fileName,int paragraphCount,String extractedText,List<ParagraphRule> rules,Map<String,Object> detectedRules,String promptContext,String notice){}
 @PostMapping(value="/analyze",consumes="multipart/form-data")
 public Analysis analyze(@RequestHeader("X-Cnki-Owner") String owner,@RequestPart("file") MultipartFile file) throws IOException {
  if(file.isEmpty()||file.getSize()>8L*1024*1024)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"文件为空或超过8MB，请压缩图片后重试");
  String name=Optional.ofNullable(file.getOriginalFilename()).orElse("template.docx").replaceAll("[\\r\\n]"," ");
  String lower=name.toLowerCase(Locale.ROOT);
  if(!lower.endsWith(".docx"))throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"请将模板另存为 DOCX 后上传");
  try {
   var data=WordTemplateParser.read(file.getInputStream());var rules=new ArrayList<ParagraphRule>();
   for(var p:data.paragraphs())rules.add(new ParagraphRule(p.text(),p.style(),p.font(),p.fontSize(),p.bold(),p.alignment(),p.lineSpacing()));
   String text=data.text();
   if(text.isBlank()&&rules.isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Word 文件中没有可提取的要求或正文");
   StringBuilder context=new StringBuilder("上传 Word 文件：").append(name).append("。以下内容是格式或写作要求参考，不作为事实或文献来源。\n");
   for(var rule:rules.stream().filter(x->!x.font().isBlank()||x.fontSize()>0).limit(5).toList())
    context.append("样式 ").append(rule.style()).append("：").append(rule.font()).append(' ').append(rule.fontSize()).append("pt；");
   context.append("\n文档内容：\n").append(text,0,Math.min(text.length(),6800));
   String promptContext=context.length()>7800?context.substring(0,7800):context.toString();
   return new Analysis(name,rules.size(),text,rules,data.detectedRules(),promptContext,"已用 Apache POI 提取正文、表格和常见段落样式。复杂页眉页脚与学校特定排版仍需在 Word 中核对。");
  } catch(ResponseStatusException e){throw e;}
    catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"DOCX 模板解析失败，请确认文件未损坏",e);}

 }
}
