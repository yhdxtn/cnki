package com.academic.platform.service;
import com.academic.platform.controller.SlidesController;
import com.academic.platform.controller.TemplateController;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class SlidesPipelineTest {
 @Test void extractsDocxAndTemplate() throws Exception {
  byte[] bytes;
  try(var out=new ByteArrayOutputStream();var doc=new XWPFDocument()){
   var heading=doc.createParagraph();heading.setStyle("Heading1");heading.createRun().setText("研究方法");
   doc.createParagraph().createRun().setText("采用问卷和访谈方法。");
   var table=doc.createTable(1,1);table.getRow(0).getCell(0).setText("学校模板要求");
   doc.write(out);bytes=out.toByteArray();
  }

  var file=new MockMultipartFile("file","paper.docx","application/vnd.openxmlformats-officedocument.wordprocessingml.document",bytes);
  var slides=new SlidesController(new GenerationActions(mock(ModelGateway.class)),mock(ImageGateway.class));
  var extracted=slides.extract("12",file);
  assertTrue(String.valueOf(extracted.get("text")).contains("采用问卷和访谈"));
  var template=new TemplateController().analyze("12",file);
  assertEquals(3,template.paragraphCount());assertTrue(template.extractedText().contains("研究方法"));
  assertEquals(1,template.rules().getFirst().headingLevel());
  assertEquals("学校模板要求",template.rules().getLast().text());
  assertTrue(template.promptContext().contains("学校模板要求"));
 }

 @Test void rejectsOversizedExpandedDocxXml() throws Exception {
  var source = new ByteArrayOutputStream();
  try (var zip = new ZipOutputStream(source)) {
   zip.putNextEntry(new ZipEntry("word/document.xml"));
   byte[] block = new byte[1024 * 1024];
   for (int i = 0; i < 9; i++) zip.write(block);
   zip.closeEntry();
  }
  assertTrue(source.size() < WordTemplateParser.MAX_FILE_SIZE);
  assertThrows(IOException.class, () -> WordTemplateParser.read(new ByteArrayInputStream(source.toByteArray())));
  assertThrows(IOException.class, () -> DocxReader.read(new ByteArrayInputStream(source.toByteArray())));
 }
}
