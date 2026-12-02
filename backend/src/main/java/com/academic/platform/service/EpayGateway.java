package com.academic.platform.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

@Service
public class EpayGateway {
    private final String base,pid,key,site;
    private final boolean enabled;
    private final List<String> channels;
    private final RestClient client;
    public EpayGateway(@Value("${app.payment.base-url}") String base,@Value("${app.payment.pid}") String pid,
        @Value("${app.payment.key}") String key,@Value("${app.payment.site-url}") String site,
        @Value("${app.payment.enabled:false}") boolean enabled,
        @Value("${app.payment.channels:alipay}") String channels) {
        this.base=base.replaceAll("/+$",""); this.pid=pid;this.key=key;this.site=site.replaceAll("/+$","");this.enabled=enabled;
        this.channels=Arrays.stream(channels.split(",")).map(String::strip).filter(Set.of("alipay","wxpay")::contains).distinct().toList();
        if(!"https".equals(URI.create(this.base).getScheme())||!"https".equals(URI.create(this.site).getScheme()))throw new IllegalArgumentException("Payment URLs must use HTTPS");
        var factory=new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build());
        factory.setReadTimeout(Duration.ofSeconds(12));
        this.client=RestClient.builder().baseUrl(this.base).requestFactory(factory).build();
    }
    public boolean configured() { return enabled&&!pid.isBlank()&&!key.isBlank()&&!channels.isEmpty(); }
    public boolean matchesMerchant(String merchant) { return pid.equals(merchant); }
    public List<String> channels() { return channels; }
    public void requireChannel(String type) {
        requireConfigured();
        if(!channels.contains(type))throw ProposalService.error(HttpStatus.SERVICE_UNAVAILABLE,"此支付方式暂未开通，请选择已开通的支付方式");
    }
    public void requireConfigured() { if(!configured())throw ProposalService.error(HttpStatus.SERVICE_UNAVAILABLE,"支付暂未开通，请稍后再试"); }
    public static String sign(Map<String,String> values,String key) {
        var skip=Set.of("sign","sign_type","a","c","m","s");
        String raw=new TreeMap<>(values).entrySet().stream().filter(e->!skip.contains(e.getKey())&&e.getValue()!=null&&!e.getValue().isEmpty())
            .map(e->e.getKey()+"="+e.getValue()).collect(Collectors.joining("&"));
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest((raw+key).getBytes(StandardCharsets.UTF_8))); }
        catch(Exception e) { throw new IllegalStateException("MD5 unavailable"); }
    }
    public Map<String,Object> checkout(Map<String,Object> order) {
        requireChannel(String.valueOf(order.get("pay_type")));
        var fields=new TreeMap<String,String>();
        fields.put("pid",pid);fields.put("type",String.valueOf(order.get("pay_type")));
        fields.put("out_trade_no",String.valueOf(order.get("id")));
        fields.put("notify_url",site+"/api/payments/notify");
        fields.put("return_url",site+"/workspace?order="+order.get("id"));
        fields.put("name","CREDITS".equals(order.get("kind"))?"写作积分充值":"开题报告一篇");
        fields.put("money",BigDecimal.valueOf(((Number)order.get("amount_fen")).intValue(),2).toPlainString());
        fields.put("sign",sign(fields,key));fields.put("sign_type","MD5");
        return Map.of("order",order,"action",base+"/submit.php","fields",fields);
    }
    public boolean verify(Map<String,String> params) {
        if(!configured()||!matchesMerchant(params.get("pid"))||!"MD5".equals(params.get("sign_type")))return false;
        String supplied=params.getOrDefault("sign","");
        return supplied.matches("[0-9a-f]{32}")&&MessageDigest.isEqual(sign(params,key).getBytes(StandardCharsets.US_ASCII),supplied.getBytes(StandardCharsets.US_ASCII));
    }
    public static int fen(String value) {
        if(value==null||!value.matches("[0-9]{1,8}(\\.[0-9]{1,2})?"))throw ProposalService.error(HttpStatus.BAD_REQUEST,"无效金额");
        return new BigDecimal(value).movePointRight(2).intValueExact();
    }
    public JsonNode query(String order) {
        requireConfigured();
        var fields=new LinkedMultiValueMap<String,String>();
        fields.add("act","order");fields.add("pid",pid);fields.add("key",key);fields.add("out_trade_no",order);
        try { return client.post().uri("/api.php").contentType(MediaType.APPLICATION_FORM_URLENCODED).body(fields).retrieve().body(JsonNode.class); }
        catch(Exception e) { throw ProposalService.error(HttpStatus.BAD_GATEWAY,"暂时无法查询支付平台，请稍后重试"); }
    }
}
