package com.academic.platform.controller;

import com.academic.platform.service.GenerationActions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import com.academic.platform.service.DocxReader;


import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.util.*;


@RestController
@RequestMapping("/api/slides")
public class SlidesController {
    private final GenerationActions actions; private final com.academic.platform.service.ImageGateway image;
    public SlidesController(GenerationActions actions, com.academic.platform.service.ImageGateway image) { this.actions = actions; this.image=image; }

    public record GenerateRequest(@NotBlank @Size(max=300) String title,
        @NotBlank @Size(max=60000) String sourceText,
        @Pattern(regexp="DEFENSE|PROPOSAL|PAPER_TALK|SPEECH") @NotNull String task,
        @Min(3) @Max(60) int minutes, @Min(5) @Max(40) int slideCount,
        @Size(max=2000) String requirements, @Size(max=80) String language,
        @Pattern(regexp="FAST|STANDARD|DEEP") String detailMode) {}
    public record SpeechRequest(@NotBlank @Size(max=300) String title,
        @NotBlank @Size(max=60000) String sourceText, @Size(max=16000) String deckOutline,
        @Min(3) @Max(60) int minutes, @Size(max=80) String language,
        @Size(max=2000) String requirements) {}

    @PostMapping(value="/extract-docx", consumes="multipart/form-data")
    public Map<String,Object> extract(@RequestHeader("X-Cnki-Owner") String owner,
                                      @RequestPart("file") MultipartFile file) throws IOException {
        if(file.isEmpty() || file.getSize()>8L*1024*1024) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"文件为空或超过 8 MB");
        String name=Objects.toString(file.getOriginalFilename(),"paper.docx");
        String lowerName=name.toLowerCase(Locale.ROOT);
        if(!lowerName.endsWith(".docx")) throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"请将文件另存为 DOCX 后上传");
        try {
            var result=DocxReader.read(file.getInputStream());String text=result.text();
            if(text.isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Word 文件中没有可提取的正文");
            if(text.length()>60000)text=text.substring(0,60000);
            return Map.of("fileName",name,"characters",text.length(),"text",text,"embeddedImageCount",result.imageCount(),
                "notice","已提取段落、标题和表格文本。图片仅统计数量，不会自动识别图片内容；请核对公式、脚注与图表中的数值。");
        } catch(ResponseStatusException e){throw e;}
        catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"DOCX 解析失败，请检查文件是否损坏",e);}

    }

    @PostMapping("/generate")
    public Map<String,Object> generate(@RequestHeader("X-Cnki-Owner") String owner,
                                       @Valid @RequestBody GenerateRequest r) {
        return actions.slides(r);
    }

    @PostMapping("/generate-speech")
    public Map<String,Object> generateSpeech(@RequestHeader("X-Cnki-Owner") String owner,
                                               @Valid @RequestBody SpeechRequest r) {
        return actions.speech(r);
    }

    public record ImageRequest(@NotBlank @Size(max=2000) String prompt,@Pattern(regexp="1024x1024|1536x1024|1024x1536") String size){}
    @PostMapping("/image") public Map<String,Object> image(@RequestHeader("X-Cnki-Owner") String owner,@Valid @RequestBody ImageRequest r){return image.generate(r.prompt(),r.size()==null?"1024x1024":r.size());}
    @GetMapping("/image/config") public Map<String,Object> imageConfig(@RequestHeader("X-Cnki-Owner") String owner){return image.configuration();}

}
