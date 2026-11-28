package com.academic.platform.controller;

import com.academic.platform.service.DocxReader;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.io.*;
import java.util.*;

@RestController @RequestMapping("/api/templates")
public class TemplateController {
 public record ParagraphRule(String text,String style,String font,double fontSize,boolean bold,String alignment,String lineSpacing){}
 public record Analysis(String fileName,int paragraphCount,String extractedText,List<ParagraphRule> rules,Map<String,Object> detectedRules,String notice){}
 @PostMapping(value="/analyze",consumes="multipart/form-data")
 public Analysis analyze(@RequestHeader("X-Cnki-Owner") String owner,@RequestPart("file") MultipartFile file) throws IOException {
  if(file.isEmpty()||file.getSize()>20L*1024*1024)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"文件为空或超过20MB");
  String name=Optional.ofNullable(file.getOriginalFilename()).orElse("template.docx");
  String lower=name.toLowerCase(Locale.ROOT);
  if(!lower.endsWith(".docx"))throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"请将模板另存为 DOCX 后上传");
  try {
   var data=DocxReader.read(file.getInputStream());var rules=new ArrayList<ParagraphRule>();
   for(var p:data.paragraphs())rules.add(new ParagraphRule(p.text().length()>100?p.text().substring(0,100):p.text(),p.style(),p.font(),p.fontSize(),p.bold(),p.alignment(),""));
   var detected=new LinkedHashMap<String,Object>();detected.put("pageSize","请人工确认页面尺寸");detected.put("margins","请人工确认页边距");detected.put("paragraphCount",rules.size());detected.put("styles",rules.stream().map(ParagraphRule::style).filter(x->!x.isBlank()).distinct().toList());
   String text=data.text();if(text.length()>50000)text=text.substring(0,50000);
   return new Analysis(name,rules.size(),text,rules.stream().limit(120).toList(),detected,"已读取 DOCX 部分段落样式。页边距、页眉页脚、表格和复杂格式需在 Word 中人工核对。");
  } catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"DOCX 模板解析失败，请确认文件未损坏",e);}

 }
}
