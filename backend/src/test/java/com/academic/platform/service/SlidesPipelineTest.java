package com.academic.platform.service;
import com.academic.platform.controller.SlidesController;
import com.academic.platform.controller.TemplateController;
import java.io.ByteArrayOutputStream;
import java.util.zip.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class SlidesPipelineTest {
 @Test void extractsDocxAndTemplate() throws Exception {
  byte[] bytes;
  try(var out=new ByteArrayOutputStream();var zip=new ZipOutputStream(out)){
   zip.putNextEntry(new ZipEntry("word/document.xml"));
   zip.write(("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>"+
    "<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>研究方法</w:t></w:r></w:p>"+
    "<w:p><w:r><w:t>采用问卷和访谈方法。</w:t></w:r></w:p></w:body></w:document>").getBytes(java.nio.charset.StandardCharsets.UTF_8));
   zip.closeEntry();zip.finish();bytes=out.toByteArray();
  }

  var file=new MockMultipartFile("file","paper.docx","application/vnd.openxmlformats-officedocument.wordprocessingml.document",bytes);
  var slides=new SlidesController(mock(ModelGateway.class),mock(ImageGateway.class));
  var extracted=slides.extract("12",file);
  assertTrue(String.valueOf(extracted.get("text")).contains("采用问卷和访谈"));
  var template=new TemplateController().analyze("12",file);
  assertEquals(2,template.paragraphCount());assertTrue(template.extractedText().contains("研究方法"));
 }
}
