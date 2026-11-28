package com.academic.platform.controller;

import org.apache.poi.xwpf.usermodel.*;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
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
  if(lower.endsWith(".doc")){
   try(HWPFDocument doc=new HWPFDocument(file.getInputStream());WordExtractor extractor=new WordExtractor(doc)){
    String content=extractor.getText();int count=(int)Arrays.stream(content.split("\\R")).filter(x->!x.isBlank()).count();
    return new Analysis(name,count,content,List.of(),Map.of("legacyDoc",true,"paragraphCount",count),"已从旧版 DOC 文件提取文本。旧版格式无法稳定提取完整样式，建议另存为 DOCX 后重新上传以分析字体和段落规则。");
   }catch(Exception ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"无法解析该 DOC 文件",ex);}
  }
  if(!lower.endsWith(".docx"))throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"仅支持 .docx 或 .doc 格式的 Word 文件");
  try(XWPFDocument doc=new XWPFDocument(file.getInputStream())){
   List<ParagraphRule> rules=new ArrayList<>();StringBuilder text=new StringBuilder();
   for(XWPFParagraph p:doc.getParagraphs()){
    String value=p.getText();if(value==null||value.isBlank())continue;if(text.length()<50000)text.append(value).append('\n');
    XWPFRun run=p.getRuns().isEmpty()?null:p.getRuns().get(0);String font=run==null?"":Objects.toString(run.getFontFamily(),"");double size=run==null||run.getFontSize()<0?0:run.getFontSize();
    rules.add(new ParagraphRule(value.length()>100?value.substring(0,100):value,Objects.toString(p.getStyle(),""),font,size,run!=null&&run.isBold(),Objects.toString(p.getAlignment(),"LEFT"),p.getSpacingBetween()<0?"":String.valueOf(p.getSpacingBetween())));
   }
   Map<String,Object> detected=new LinkedHashMap<>();detected.put("pageSize","请人工确认页面尺寸");detected.put("margins","请人工确认页边距");detected.put("paragraphCount",rules.size());detected.put("styles",rules.stream().map(ParagraphRule::style).filter(s->!s.isBlank()).distinct().toList());
   return new Analysis(name,rules.size(),text.toString(),rules.stream().limit(120).toList(),detected,"已读取 DOCX 段落及可识别的字体、字号、粗体和段落样式。页边距、页眉页脚、表格及复杂样式仍需在 Word 格式预览中核对，未识别项不会自动猜测。");
  }catch(Exception ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"无法解析该 DOCX 文件，请确认文件未损坏",ex);}
 }
}
