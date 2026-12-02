package com.academic.platform.controller;

import com.academic.platform.service.AdministrationService;
import com.academic.platform.service.EpayGateway;
import com.academic.platform.service.ImageGateway;
import com.academic.platform.service.ModelGateway;
import com.academic.platform.service.ProposalService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdministrationControllerTest {
    private final AdministrationService admin = mock(AdministrationService.class);
    private final ProposalService proposals = mock(ProposalService.class);
    private final ModelGateway model = mock(ModelGateway.class);
    private final ImageGateway images = mock(ImageGateway.class);
    private final EpayGateway payments = mock(EpayGateway.class);
    private MockMvc mvc;

    @BeforeEach void setup() {
        mvc = MockMvcBuilders.standaloneSetup(new AdministrationController(admin, proposals, model, images, payments))
            .setControllerAdvice(new ApiErrorHandler()).build();
    }

    @Test void allAdminRoutesRejectOrdinaryUsersBeforeDatabaseOrConfigurationAccess() throws Exception {
        for (String route : List.of("/overview", "/lists/users", "/configuration"))
            mvc.perform(get("/api/admin" + route).header("X-Cnki-Owner", "1")).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/settings").header("X-Cnki-Owner", "1").contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"pageSize": 10, "version": 0}
                """)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/credits/grant").header("X-Cnki-Owner", "1").contentType(MediaType.APPLICATION_JSON)
            .content(grant(UUID.randomUUID()))).andExpect(status().isForbidden());
        verifyNoInteractions(admin, proposals, model, images, payments);
    }

    @Test void creditGrantRequiresRegisteredRecipientAndDelegatesWithUnchangedRequestId() throws Exception {
        UUID requestId = UUID.randomUUID();
        var endpoint = post("/api/admin/credits/grant").header("X-Cnki-Owner", "admin").contentType(MediaType.APPLICATION_JSON)
            .content(grant(requestId));
        mvc.perform(endpoint).andExpect(status().isNotFound());
        verifyNoInteractions(proposals);
        when(admin.registeredUser("1")).thenReturn(true);
        when(proposals.grant("admin", "1", 15, "验收", requestId.toString())).thenReturn(Map.of("balance", 15));
        mvc.perform(endpoint).andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(15));
        verify(proposals).grant("admin", "1", 15, "验收", requestId.toString());
    }

    private static String grant(UUID requestId) {
        return """
            {"owner": "1", "points": 15, "reason": "验收", "requestId": "%s"}
            """.formatted(requestId);
    }
}
