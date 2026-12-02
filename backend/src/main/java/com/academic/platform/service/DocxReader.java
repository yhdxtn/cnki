package com.academic.platform.service;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;

/** Bounded, dependency-free DOCX paragraph reader. Ignores external XML entities. */
public final class DocxReader {
 private static final String W="http://schemas.openxmlformats.org/wordprocessingml/2006/main";
 public record Paragraph(String text,String style,String font,double fontSize,boolean bold,String alignment) {}
 public record Result(List<Paragraph> paragraphs,int imageCount) {
  public String text(){StringBuilder b=new StringBuilder();for(var p:paragraphs){if(p.text().isBlank())continue;if(p.style().toLowerCase(Locale.ROOT).startsWith("heading")||p.style().contains("标题"))b.append("\n## ");b.append(p.text()).append('\n');}return b.toString().strip();}
 }
 private DocxReader(){}
 public static Result read(InputStream source) throws Exception {
  byte[] document=null;int images=0,entries=0;
  try(var zip=new ZipInputStream(new ByteArrayInputStream(WordTemplateParser.boundedPackage(source)))){
   ZipEntry e;while((e=zip.getNextEntry())!=null){if(++entries>3000)throw new IOException("Too many DOCX entries");String n=e.getName();
    if(n.startsWith("word/media/")&&!e.isDirectory())images++;
    if(n.equals("word/document.xml")){var out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int count,total=0;while((count=zip.read(buf))!=-1){total+=count;if(total>15_000_000)throw new IOException("DOCX text too large");out.write(buf,0,count);}document=out.toByteArray();}
    zip.closeEntry();
   }
  }
  if(document==null)throw new IOException("Missing DOCX document.xml");
  var factory=DocumentBuilderFactory.newInstance();factory.setNamespaceAware(true);factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);factory.setFeature("http://xml.org/sax/features/external-general-entities",false);factory.setFeature("http://xml.org/sax/features/external-parameter-entities",false);factory.setXIncludeAware(false);factory.setExpandEntityReferences(false);
  Document doc=factory.newDocumentBuilder().parse(new ByteArrayInputStream(document));
  var nodes=doc.getElementsByTagNameNS(W,"p");List<Paragraph> result=new ArrayList<>();
  for(int i=0;i<nodes.getLength()&&i<20000;i++){
   Element p=(Element)nodes.item(i);StringBuilder text=new StringBuilder();var all=p.getElementsByTagNameNS(W,"t");for(int j=0;j<all.getLength();j++)text.append(all.item(j).getTextContent());
   String value=text.toString().strip();if(value.isEmpty())continue;
   String style="",font="",alignment="";double size=0;boolean bold=false;
   var styles=p.getElementsByTagNameNS(W,"pStyle");if(styles.getLength()>0)style=((Element)styles.item(0)).getAttributeNS(W,"val");
   var jc=p.getElementsByTagNameNS(W,"jc");if(jc.getLength()>0)alignment=((Element)jc.item(0)).getAttributeNS(W,"val");
   var fonts=p.getElementsByTagNameNS(W,"rFonts");if(fonts.getLength()>0){var f=(Element)fonts.item(0);font=f.getAttributeNS(W,"eastAsia");if(font.isEmpty())font=f.getAttributeNS(W,"ascii");}
   var sizes=p.getElementsByTagNameNS(W,"sz");if(sizes.getLength()>0)try{size=Integer.parseInt(((Element)sizes.item(0)).getAttributeNS(W,"val"))/2.0;}catch(NumberFormatException ignored){}
   bold=p.getElementsByTagNameNS(W,"b").getLength()>0;
   result.add(new Paragraph(value,style,font,size,bold,alignment));
  }
  return new Result(List.copyOf(result),images);
 }
}
