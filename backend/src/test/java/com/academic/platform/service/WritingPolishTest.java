package com.academic.platform.service;

import com.academic.platform.controller.WritingController;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WritingPolishTest {
    @Test void standaloneWritingUsesRequirementsAndProfessionalConstraints() {
        var gateway=mock(ModelGateway.class);
        when(gateway.generate(anyString(),anyString(),anyString(),anyInt())).thenReturn("具体、审慎的写作结果。");
        var controller=new WritingController(gateway,new GenerationActions(gateway));
        var result=controller.polish("owner",new WritingController.PolishRequest("DRAFT","ZH","写一段关于问卷设计的说明",null));
        assertEquals("具体、审慎的写作结果。",result.get("text"));
        var prompt=ArgumentCaptor.forClass(String.class);
        verify(gateway).generate(eq("独立学术写作"),eq("按要求写作"),prompt.capture(),eq(2500));
        assertTrue(prompt.getValue().contains("写一段关于问卷设计的说明"));
        assertTrue(prompt.getValue().contains("不得编造文献"));
    }

    @Test void polishingRequiresOriginalAndPreservesItsClaims() {
        var gateway=mock(ModelGateway.class);
        var controller=new WritingController(gateway,new GenerationActions(gateway));
        assertThrows(ResponseStatusException.class,()->controller.polish("owner",
            new WritingController.PolishRequest("POLISH","ZH","写得专业"," ")));
        verifyNoInteractions(gateway);
        when(gateway.generate(anyString(),anyString(),anyString(),anyInt())).thenReturn("计划访谈 12 人。");
        controller.polish("owner",new WritingController.PolishRequest("POLISH","ZH","改善句式","计划访谈 12 人。"));
        var prompt=ArgumentCaptor.forClass(String.class);
        verify(gateway).generate(eq("独立学术写作"),eq("原文润色"),prompt.capture(),eq(2500));
        assertTrue(prompt.getValue().contains("保留其论点、事实、专有名词、数字、引用"));
        assertTrue(prompt.getValue().contains("计划访谈 12 人。"));
    }
    @Test void englishOutputIsExplicitlyRequested() {
        var gateway=mock(ModelGateway.class);
        when(gateway.generate(anyString(),anyString(),anyString(),anyInt())).thenReturn("The study will use interviews.");
        var controller=new WritingController(gateway,new GenerationActions(gateway));
        controller.polish("owner",new WritingController.PolishRequest("DRAFT","EN","Describe interview sampling",null));
        var prompt=ArgumentCaptor.forClass(String.class);
        verify(gateway).generate(anyString(),anyString(),prompt.capture(),anyInt());
        assertTrue(prompt.getValue().contains("Write the final passage entirely in academic English"));
    }
}
