package com.academic.platform.controller;

import com.academic.platform.service.AdministrationService;
import com.academic.platform.service.EpayGateway;
import com.academic.platform.service.ImageGateway;
import com.academic.platform.service.ModelGateway;
import com.academic.platform.service.ProposalService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin")
public class AdministrationController {
    private final AdministrationService admin;
    private final ProposalService proposals;
    private final ModelGateway model;
    private final ImageGateway images;
    private final EpayGateway payments;

    public AdministrationController(AdministrationService admin, ProposalService proposals,
                                    ModelGateway model, ImageGateway images, EpayGateway payments) {
        this.admin = admin;
        this.proposals = proposals;
        this.model = model;
        this.images = images;
        this.payments = payments;
    }

    private static void requireAdmin(String owner) {
        if (!"admin".equals(owner)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "需要管理员权限");
    }

    @GetMapping("/overview")
    public Map<String, Object> overview(@RequestHeader("X-Cnki-Owner") String owner) {
        requireAdmin(owner);
        return admin.overview();
    }

    @GetMapping("/lists/{section}")
    public AdministrationService.Page list(@RequestHeader("X-Cnki-Owner") String owner, @PathVariable String section,
                                            @RequestParam(defaultValue = "") String search,
                                            @RequestParam(defaultValue = "1") int page) {
        requireAdmin(owner);
        return admin.list(section, search, page);
    }

    @GetMapping("/configuration")
    public Map<String, Object> configuration(@RequestHeader("X-Cnki-Owner") String owner) {
        requireAdmin(owner);
        return Map.of("textModel", model.configuration(), "imageModel", images.configuration(),
            "paymentConfigured", payments.configured(), "paymentChannels", payments.channels(),
            "settings", admin.settings(), "changes", admin.settingChanges());
    }

    public record SettingsChange(@NotNull @Min(10) @Max(50) Integer pageSize,
                                 @NotNull @Min(0) Integer version) {}

    @PostMapping("/settings")
    public Map<String, Object> updateSettings(@RequestHeader("X-Cnki-Owner") String owner,
                                              @RequestBody @Valid SettingsChange change) {
        requireAdmin(owner);
        return admin.updateSettings(owner, change.pageSize(), change.version());
    }

    public record CreditGrant(@NotBlank @Pattern(regexp = "[0-9]{1,19}") String owner,
                              @NotNull @Min(1) @Max(100000) Integer points,
                              @NotBlank @Size(max = 300) String reason, @NotNull UUID requestId) {}

    @PostMapping("/credits/grant")
    public Map<String, Object> grant(@RequestHeader("X-Cnki-Owner") String owner,
                                    @RequestBody @Valid CreditGrant grant) {
        requireAdmin(owner);
        if (!admin.registeredUser(grant.owner())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "用户不存在");
        return proposals.grant(owner, grant.owner(), grant.points(), grant.reason().strip(), grant.requestId().toString());
    }
}
