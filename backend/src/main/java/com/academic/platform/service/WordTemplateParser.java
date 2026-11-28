package com.academic.platform.service;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

/** Reads user supplied DOCX requirements with Apache POI XWPF. */
public final class WordTemplateParser {
    public record Paragraph(String text,String style,String font,double fontSize,boolean bold,String alignment,String lineSpacing) {}
    public record Result(String text,List<Paragraph> paragraphs,Map<String,Object> detectedRules) {}
    private WordTemplateParser() {}

    public static Result read(InputStream source) throws Exception {
        try (var document=new XWPFDocument(source);var extractor=new XWPFWordExtractor(document)) {
            var paragraphs=new ArrayList<Paragraph>();
            for(var p:document.getParagraphs()) {
                if(paragraphs.size()>=120)break;
                String text=Objects.toString(p.getText(),"").strip();
                if(text.isEmpty())continue;
                String font="";double size=0;boolean bold=false;
                for(var run:p.getRuns()) {
                    if(font.isBlank())font=Objects.toString(run.getFontFamily(),"");
                    if(size==0&&run.getFontSizeAsDouble()!=null)size=run.getFontSizeAsDouble();
                    if(run.isBold())bold=true;
                }
                paragraphs.add(new Paragraph(text.length()>100?text.substring(0,100):text,
                    Objects.toString(p.getStyle(),""),font,size,bold,p.getAlignment().name(),
                    String.valueOf(p.getSpacingBetween())));
            }
            String text=Objects.toString(extractor.getText(),"").strip();
            if(text.length()>50000)text=text.substring(0,50000);
            var detected=new LinkedHashMap<String,Object>();
            detected.put("paragraphCount",paragraphs.size());
            detected.put("tableCount",document.getTables().size());
            detected.put("headerCount",document.getHeaderList().size());
            detected.put("footerCount",document.getFooterList().size());
            detected.put("styles",paragraphs.stream().map(Paragraph::style).filter(x->!x.isBlank()).distinct().toList());
            detected.put("fonts",paragraphs.stream().map(Paragraph::font).filter(x->!x.isBlank()).distinct().limit(10).toList());
            return new Result(text,List.copyOf(paragraphs),detected);
        }
    }
}
