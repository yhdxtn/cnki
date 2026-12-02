package com.academic.platform.controller;

import com.academic.platform.service.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.*;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final ProposalService service;
    private final EpayGateway gateway;
    public PaymentController(ProposalService service,EpayGateway gateway) { this.service=service;this.gateway=gateway; }
    public record Purchase(@NotNull UUID proposalId,@NotNull @Pattern(regexp="alipay|wxpay") String type) {}
    public record Recharge(@Min(10) @Max(1000) int yuan,@NotNull @Pattern(regexp="alipay|wxpay") String type,@NotNull UUID requestId) {}
    @GetMapping("/catalog") public Object catalog() {
        return Map.of("priceFen",ProposalService.PRICE_FEN,"revisionPoints",ProposalWritingJobs.BASE_POINTS,
            "revisionBaseCharacters",ProposalWritingJobs.BASE_CHARACTERS,"revisionBasePoints",ProposalWritingJobs.BASE_POINTS,
            "revisionStepCharacters",ProposalWritingJobs.STEP_CHARACTERS,"revisionStepPoints",ProposalWritingJobs.STEP_POINTS,
            "pointsPerYuan",10,"minimumYuan",10,"enabled",gateway.configured(),"channels",gateway.channels());
    }
    @GetMapping("/orders") public Object orders(@RequestHeader("X-Cnki-Owner") String owner) { return service.orders(owner); }
    @PostMapping("/proposal") public Object purchase(@RequestHeader("X-Cnki-Owner") String owner,@Valid @RequestBody Purchase request) {
        gateway.requireChannel(request.type());
        return gateway.checkout(service.order(owner,request.proposalId().toString(),request.type()));
    }
    @PostMapping("/recharge") public Object recharge(@RequestHeader("X-Cnki-Owner") String owner,@Valid @RequestBody Recharge request) {
        gateway.requireChannel(request.type());
        return gateway.checkout(service.recharge(owner,request.yuan(),request.type(),request.requestId().toString()));
    }
    @PostMapping("/orders/{id}/checkout") public Object checkout(@RequestHeader("X-Cnki-Owner") String owner,@PathVariable UUID id) {
        var order=service.orderStatus(owner,id.toString());
        if("PAID".equals(order.get("status")))throw ProposalService.error(HttpStatus.CONFLICT,"订单已支付");
        return gateway.checkout(order);
    }
    @GetMapping("/orders/{id}") public Object status(@RequestHeader("X-Cnki-Owner") String owner,@PathVariable UUID id) { return service.orderStatus(owner,id.toString()); }
    @PostMapping("/orders/{id}/refresh") public Object refresh(@RequestHeader("X-Cnki-Owner") String owner,@PathVariable UUID id) {
        var order=service.orderStatus(owner,id.toString());
        if("PAID".equals(order.get("status")))return order;
        var data=gateway.query(id.toString());
        if(data!=null&&data.path("code").asInt()==1&&data.path("status").asInt()==1) {
            if(!id.toString().equals(data.path("out_trade_no").asText()))throw ProposalService.error(HttpStatus.BAD_GATEWAY,"支付平台返回订单不匹配");
            if(!data.path("pid").isMissingNode()&&!gateway.matchesMerchant(data.path("pid").asText()))
                throw ProposalService.error(HttpStatus.BAD_GATEWAY,"支付平台返回商户不匹配");
            String trade=data.path("trade_no").asText();
            if(trade.isBlank()||trade.length()>100)throw ProposalService.error(HttpStatus.BAD_GATEWAY,"无效支付交易号");
            service.acceptPayment(id.toString(),trade,EpayGateway.fen(data.path("money").asText()),data.path("type").asText());
        }
        return service.orderStatus(owner,id.toString());
    }
    @RequestMapping(value="/notify",method={RequestMethod.GET,RequestMethod.POST},produces=MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> notify(@RequestParam MultiValueMap<String,String> raw) {
        // Reject ambiguous duplicate parameters instead of signing a potentially different interpretation.
        if(raw.values().stream().anyMatch(v->v.size()!=1))return ResponseEntity.badRequest().body("fail");
        Map<String,String> p=raw.toSingleValueMap();
        if(!gateway.verify(p)||!"TRADE_SUCCESS".equals(p.get("trade_status")))return ResponseEntity.badRequest().body("fail");
        try {
            String id=UUID.fromString(p.get("out_trade_no")).toString(),trade=p.get("trade_no");
            if(trade==null||trade.isBlank()||trade.length()>100)return ResponseEntity.badRequest().body("fail");
            service.acceptPayment(id,trade,EpayGateway.fen(p.get("money")),p.getOrDefault("type",""));
            return ResponseEntity.ok("success");
        } catch(Exception e) { return ResponseEntity.status(400).body("fail"); }
    }
}
