package com.academic.platform.service;
import com.academic.platform.controller.SlidesController;
import com.academic.platform.controller.TemplateController;
import java.io.ByteArrayOutputStream;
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
  var slides=new SlidesController(mock(ModelGateway.class),mock(ImageGateway.class));
  var extracted=slides.extract("12",file);
  assertTrue(String.valueOf(extracted.get("text")).contains("采用问卷和访谈"));
  var template=new TemplateController().analyze("12",file);
  assertEquals(2,template.paragraphCount());assertTrue(template.extractedText().contains("研究方法"));
  assertTrue(template.promptContext().contains("学校模板要求"));
 }
}
