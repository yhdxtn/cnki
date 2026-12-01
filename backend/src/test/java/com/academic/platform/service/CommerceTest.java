package com.academic.platform.service;

import com.academic.platform.controller.PaymentController;
import com.academic.platform.controller.ProposalController;
import java.util.*;
import java.util.concurrent.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.util.LinkedMultiValueMap;

class CommerceTest {
    @Configuration @EnableTransactionManagement
    static class Config {
        @Bean DataSource dataSource(){return new DriverManagerDataSource("jdbc:h2:mem:commerce;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000","sa","");}
        @Bean JdbcTemplate jdbc(DataSource ds){return new JdbcTemplate(ds);}
        @Bean PlatformTransactionManager tx(DataSource ds){return new DataSourceTransactionManager(ds);}
        @Bean ModelGateway model(){return mock(ModelGateway.class);}
        @Bean ProposalService service(JdbcTemplate db,ModelGateway model){return new ProposalService(db,model);}
    }
    AnnotationConfigApplicationContext context;ProposalService service;ModelGateway model;JdbcTemplate db;
    static String uuid(){return UUID.randomUUID().toString();}
    @BeforeEach void setup(){
        context=new AnnotationConfigApplicationContext(Config.class);service=context.getBean(ProposalService.class);model=context.getBean(ModelGateway.class);db=context.getBean(JdbcTemplate.class);
        db.execute("DROP ALL OBJECTS");new ResourceDatabasePopulator(new ClassPathResource("db/migration/V3__proposal_commerce.sql"),new ClassPathResource("db/migration/V5__proposal_language.sql")).execute(context.getBean(DataSource.class));
        when(model.generate(anyString(),anyString(),anyString())).thenReturn("一、研究背景\n测试报告正文，实际生成内容由模型提供。");
    }
    @AfterEach void close(){context.close();}
    String proposal(){return (String)service.create("12","研究题目","管理学","硕士",3000,"研究方法与计划","").get("id");}
    String buy(String id){var order=service.order("12",id,"alipay");service.acceptPayment((String)order.get("id"),uuid(),ProposalService.PRICE_FEN,"alipay");return (String)order.get("id");}
    int balance(){return ((Number)service.wallet("12").get("balance")).intValue();}
    @Test void ownerAndPurchaseAreRequired(){
        String id=proposal();assertThrows(ResponseStatusException.class,()->service.get("13",id));
        assertThrows(ResponseStatusException.class,()->service.write("12",id,"GENERATE","","",0,uuid()));
        verifyNoInteractions(model);
    }
    @Test void titleOnlyCreationUsesWritingDefaults(){
        var result=(Map<String,Object>)new ProposalController(service).create("12",
            new ProposalController.Brief("仅有论文标题",null,null,null,null,null,null));
        assertEquals(1990,((Number)result.get("price_fen")).intValue());
        assertTrue(String.valueOf(result.get("brief")).contains("仅提供论文题目"));
        assertEquals(3000,((Number)result.get("target_words")).intValue());
    }
    @Test void englishProposalPersistsLanguageAndUsesEnglishHeadings(){
        String id=(String)service.create("12","Interview study","EN","Education","Master",3000,"Research plan","").get("id");
        assertEquals("EN",service.get("12",id).get("language"));
        buy(id);
        service.write("12",id,"GENERATE","","",0,uuid());
        var prompt=org.mockito.ArgumentCaptor.forClass(String.class);
        verify(model).generate(eq("Interview study"),eq("完整开题报告"),prompt.capture());
        assertTrue(prompt.getValue().contains("Write the entire report in academic English"));
        assertTrue(prompt.getValue().contains("Research Background and Significance"));
    }
    @Test void wrongAmountOrChannelCannotUnlock(){
        String id=proposal();String order=(String)service.order("12",id,"alipay").get("id");
        assertEquals(1990,((Number)service.orderStatus("12",order).get("amount_fen")).intValue());
        assertThrows(ResponseStatusException.class,()->service.acceptPayment(order,"trade",1,"alipay"));
        assertThrows(ResponseStatusException.class,()->service.acceptPayment(order,"trade",ProposalService.PRICE_FEN,"wxpay"));
        assertEquals("PENDING",service.orderStatus("12",order).get("status"));
    }
    @Test void existingPendingOrderKeepsItsOriginalAmount(){
        String id=proposal();String order=(String)service.order("12",id,"alipay").get("id");
        db.update("UPDATE writing_orders SET amount_fen=990 WHERE id=?",order);
        assertEquals(990,((Number)service.get("12",id).get("price_fen")).intValue());
        assertEquals(990,((Number)service.order("12",id,"alipay").get("amount_fen")).intValue());
        service.acceptPayment(order,"legacy-trade",990,"alipay");
        assertEquals(true,service.get("12",id).get("purchased"));
    }
    @Test void rechargeReplayCreditsOnlyOnce(){
        String id=uuid();service.recharge("12",10,"alipay",id);
        service.acceptPayment(id,"trade1",1000,"alipay");service.acceptPayment(id,"trade1",1000,"alipay");
        assertEquals(100,balance());assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM writing_ledger",Integer.class));
        assertThrows(ResponseStatusException.class,()->service.acceptPayment(id,"different",1000,"alipay"));
    }
    @Test void modificationDeductsOnceAndKeepsHistory(){
        String id=proposal();buy(id);String generate=uuid();service.write("12",id,"GENERATE","","",0,generate);
        service.write("12",id,"GENERATE","","",0,generate);
        service.grant("admin","12",20,"测试补偿",uuid());String change=uuid();
        service.write("12",id,"REVISE","完善方法","",1,change);service.write("12",id,"REVISE","完善方法","",1,change);
        assertEquals(10,balance());assertEquals(2,service.history("12",id).size());verify(model,times(2)).generate(anyString(),anyString(),anyString());
    }
    @Test void modelFailureRollsBackCreditsAndVersion(){
        String id=proposal();buy(id);service.write("12",id,"GENERATE","","",0,uuid());service.grant("admin","12",10,"测试",uuid());
        when(model.generate(anyString(),anyString(),anyString())).thenThrow(new IllegalStateException("model down"));
        assertThrows(IllegalStateException.class,()->service.write("12",id,"REVISE","完善方法","",1,uuid()));
        assertEquals(10,balance());assertEquals(1,service.history("12",id).size());
    }
    @Test void selectionRevisionUsesLengthTiersAndKeepsSurroundingText(){
        assertEquals(10,ProposalService.revisionPoints(1000));
        assertEquals(10,ProposalService.revisionPoints(2000));
        assertEquals(30,ProposalService.revisionPoints(2001));
        assertEquals(30,ProposalService.revisionPoints(3000));
        assertEquals(50,ProposalService.revisionPoints(3001));
        String id=proposal();buy(id);service.write("12",id,"GENERATE","","",0,uuid());
        String original="前"+"甲".repeat(2001)+"后";
        service.write("12",id,"SAVE","",original,1,uuid());
        service.grant("admin","12",50,"测试",uuid());
        when(model.generate(anyString(),eq("选中片段修改"),anyString(),anyInt())).thenReturn("**更具体的段落**");
        String requestId=uuid();
        service.reviseSelection("12",id,"细化论证",1,2002,2,requestId);
        service.reviseSelection("12",id,"细化论证",1,2002,2,requestId);
        assertEquals("前更具体的段落后",service.get("12",id).get("content"));
        assertEquals(20,balance());
        assertEquals(3,service.history("12",id).size());
        assertThrows(ResponseStatusException.class,()->service.reviseSelection("12",id,"再次修改",1,2,2,uuid()));
    }
    @Test void failedSelectionRevisionReturnsCredits(){
        String id=proposal();buy(id);service.write("12",id,"GENERATE","","",0,uuid());
        service.grant("admin","12",10,"测试",uuid());
        when(model.generate(anyString(),eq("选中片段修改"),anyString(),anyInt())).thenThrow(new IllegalStateException("model down"));
        String original=(String)service.get("12",id).get("content");
        assertThrows(IllegalStateException.class,()->service.reviseSelection("12",id,"重写",0,2,1,uuid()));
        assertEquals(10,balance());
        assertEquals(original,service.get("12",id).get("content"));
    }
    @Test void generatedMarkdownIsConvertedToEditablePlainText(){
        assertEquals("一、背景\n研究意义\n第一阶段　检索资料",ProposalService.normalizeModelText(
            "## 一、背景\n**研究意义**\n| 阶段 | 计划工作 |\n|---|---|\n| 第一阶段 | 检索资料 |"));
    }
    @Test void manualSaveIsFreeAndStaleSaveRejected(){
        String id=proposal();buy(id);service.write("12",id,"GENERATE","","",0,uuid());
        service.write("12",id,"SAVE","","自己修改的内容",1,uuid());assertEquals(0,balance());
        assertThrows(ResponseStatusException.class,()->service.write("12",id,"SAVE","","旧窗口",1,uuid()));
        assertEquals("自己修改的内容",service.get("12",id).get("content"));
        assertThrows(ResponseStatusException.class,()->service.write("12",id,"REVISE","要求","",2,uuid()));
    }
    @Test void grantRequiresAdminAndIsIdempotent(){
        String id=uuid();assertThrows(ResponseStatusException.class,()->service.grant("12","12",10,"原因",id));
        service.grant("admin","12",10,"原因",id);service.grant("admin","12",10,"原因",id);assertEquals(10,balance());
    }
    @Test void concurrentRevisionsCannotOverspend() throws Exception {
        String id=proposal();buy(id);service.write("12",id,"GENERATE","","",0,uuid());service.grant("admin","12",10,"测试",uuid());
        try(var pool=Executors.newFixedThreadPool(2)){
            var tasks=List.<Callable<Boolean>>of(()->revise(id),()->revise(id));var results=pool.invokeAll(tasks);
            int successes=0;for(var result:results)if(result.get())successes++;
            assertEquals(1,successes);assertEquals(0,balance());assertEquals(2,service.history("12",id).size());
        }
    }
    boolean revise(String id){try{service.write("12",id,"REVISE","修改","",1,uuid());return true;}catch(ResponseStatusException e){return false;}}
    @Test void signatureMatchesGatewayPublishedVector(){
        var p=new HashMap<String,String>();p.put("pid","M1234567890");p.put("type","alipay");p.put("out_trade_no","ORDER202608130001");
        p.put("notify_url","https://shop.example.com/pay/notify?channel=alipay&version=2");p.put("return_url","https://shop.example.com/pay/return?order=ORDER202608130001&source=pay");p.put("name","测试订单");p.put("money","1.00");
        assertEquals("beddd35092c3afea54c5218de0872502",EpayGateway.sign(p,"test_pay_key_20260813"));
        p.put("sign","ignored");p.put("s","ignored");p.put("sign_type","MD5");p.put("empty","");assertEquals("beddd35092c3afea54c5218de0872502",EpayGateway.sign(p,"test_pay_key_20260813"));
    }
    @Test void callbackRejectsForgeryAndAcceptsReplay(){
        String id=proposal(),order=(String)service.order("12",id,"alipay").get("id");
        var gateway=new EpayGateway("https://example.com","test-pid","test-key","https://example.org",true,"alipay");
        var controller=new PaymentController(service,gateway);var values=new HashMap<String,String>();
        values.put("pid","test-pid");values.put("sign_type","MD5");values.put("out_trade_no",order);values.put("trade_no","unique-trade");values.put("trade_status","TRADE_SUCCESS");values.put("money","19.90");values.put("type","alipay");
        values.put("sign","00000000000000000000000000000000");assertEquals(400,controller.notify(multi(values)).getStatusCode().value());
        values.put("sign",EpayGateway.sign(values,"test-key"));assertEquals("success",controller.notify(multi(values)).getBody());assertEquals("success",controller.notify(multi(values)).getBody());
        values.put("money","0.01");assertEquals(400,controller.notify(multi(values)).getStatusCode().value());
    }
    static LinkedMultiValueMap<String,String> multi(Map<String,String> p){var map=new LinkedMultiValueMap<String,String>();p.forEach(map::add);return map;}
    @Test void disabledChannelsCannotCreateOrders(){
        var gateway=new EpayGateway("https://example.com","test-pid","test-key","https://example.org",true,"alipay");
        assertEquals(List.of("alipay"),gateway.channels());
        var controller=new PaymentController(service,gateway);
        assertThrows(ResponseStatusException.class,()->controller.purchase("12",new PaymentController.Purchase(UUID.fromString(proposal()),"wxpay")));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM writing_orders",Integer.class));
    }
}
