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
 public record ParagraphRule(String text,String style,String font,double fontSize,boolean bold,String alignment,
                             String lineSpacing,String latinFont,int headingLevel,Double firstLineIndentMm,
                             Double firstLineIndentCharacters){}
 public record Analysis(String fileName,int paragraphCount,String extractedText,List<ParagraphRule> rules,Map<String,Object> detectedRules,String promptContext,String notice){}
 @PostMapping(value="/analyze",consumes="multipart/form-data")
 public Analysis analyze(@RequestHeader("X-Cnki-Owner") String owner,@RequestPart("file") MultipartFile file) throws IOException {
  if(file.isEmpty()||file.getSize()>WordTemplateParser.MAX_FILE_SIZE)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"文件为空或超过 8 MB，请压缩图片后重试");
  String name=Optional.ofNullable(file.getOriginalFilename()).orElse("template.docx").replaceAll("[\\r\\n]"," ");
  String lower=name.toLowerCase(Locale.ROOT);
  if(!lower.endsWith(".docx"))throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"请将模板另存为 DOCX 后上传");
  try {
   var data=WordTemplateParser.read(file.getInputStream());var rules=new ArrayList<ParagraphRule>();
   for(var p:data.paragraphs())rules.add(new ParagraphRule(p.text(),p.style(),p.font(),p.fontSize(),p.bold(),p.alignment(),
       p.lineSpacing(),p.latinFont(),p.headingLevel(),p.firstLineIndentMm(),p.firstLineIndentCharacters()));
   String text=data.text();
   if(text.isBlank()&&rules.isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Word 文件中没有可提取的要求或正文");
   StringBuilder context=new StringBuilder("上传 Word 文件：").append(name).append("。以下内容是格式或写作要求参考，不作为事实或文献来源。\n");
   if(data.detectedRules().get("pageMarginsMm") instanceof Map<?,?> margins && !margins.isEmpty())
    context.append("末节页边距（毫米）：").append(margins).append('\n');
   for(var rule:rules.stream().filter(x->!x.font().isBlank()||x.fontSize()>0).limit(5).toList()) {
    context.append("样式 ").append(rule.style()).append("：");
    if(!rule.font().isBlank())context.append(rule.font()).append(' ');
    if(!rule.latinFont().isBlank()&&!rule.latinFont().equals(rule.font()))context.append(rule.latinFont()).append(' ');
    if(rule.fontSize()>0)context.append(rule.fontSize()).append("pt ");
    if(!rule.lineSpacing().isBlank())context.append("行距 ").append(rule.lineSpacing()).append(' ');
    if(rule.firstLineIndentMm()!=null)context.append("首行 ").append(rule.firstLineIndentMm()).append(" 毫米 ");
    if(rule.firstLineIndentCharacters()!=null)context.append("首行 ").append(rule.firstLineIndentCharacters()).append(" 字符 ");
    context.append('\n');
   }
   context.append("\n文档内容：\n").append(bounded(text,6800));
   String promptContext=bounded(context.toString(),7800);
   String notice="已提取正文、表格中的文字和常见段落样式。分节页边距以末节为准，图片、公式、浮动对象、复杂页眉页脚请在原文件核对。";
   if(Boolean.TRUE.equals(data.detectedRules().get("textTruncated")))notice+=" 提取结果已截取前 50,000 字符。";
   return new Analysis(name,rules.size(),text,rules,data.detectedRules(),promptContext,notice);
  } catch(ResponseStatusException e){throw e;}
    catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"DOCX 模板解析失败。请检查文件是否损坏，或拆分包含大量文字和图片的文件后重试。",e);}

 }

 private static String bounded(String text,int limit){
  if(text.length()<=limit)return text;
  return text.substring(0,Character.isHighSurrogate(text.charAt(limit-1))?limit-1:limit);
 }
}
