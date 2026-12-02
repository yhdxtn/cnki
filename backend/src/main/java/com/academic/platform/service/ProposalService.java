package com.academic.platform.service;

import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
public class ProposalService {
    public static final int PRICE_FEN = 1990;
    private final JdbcTemplate db;
    private final ProposalWritingJobs jobs;
    public ProposalService(JdbcTemplate db, ProposalWritingJobs jobs) { this.db=db; this.jobs=jobs; }
    public static ResponseStatusException error(HttpStatus status, String message) { return new ResponseStatusException(status,message); }
    public List<Map<String,Object>> list(String owner) {
        return db.queryForList("SELECT id,title,discipline,purchased,version,updated_at FROM writing_proposals WHERE owner=? ORDER BY updated_at DESC LIMIT 100",owner);
    }
    public Map<String,Object> get(String owner,String id) {
        var result=new LinkedHashMap<>(row(owner,id,false));
        var pending=db.queryForList("SELECT amount_fen FROM writing_orders WHERE proposal_id=? AND status='PENDING' LIMIT 1",id);
        result.put("price_fen",pending.isEmpty()?PRICE_FEN:pending.getFirst().get("amount_fen"));
        return result;
    }
    private Map<String,Object> row(String owner,String id,boolean lock) {
        var rows=db.queryForList("SELECT * FROM writing_proposals WHERE id=? AND owner=?"+(lock?" FOR UPDATE":""),id,owner);
        if(rows.isEmpty())throw error(HttpStatus.NOT_FOUND,"报告不存在");
        return rows.getFirst();
    }
    private boolean paid(Map<String,Object> p) { return Boolean.TRUE.equals(p.get("purchased")) || "1".equals(String.valueOf(p.get("purchased"))); }
    public Map<String,Object> create(String owner,String title,String discipline,String degree,int words,String brief,String sources) {
        return create(owner,title,"ZH",discipline,degree,words,brief,sources);
    }
    public Map<String,Object> create(String owner,String title,String language,String discipline,String degree,int words,String brief,String sources) {
        return create(owner,title,language,discipline,degree,words,brief,sources,null,null);
    }
    public Map<String,Object> create(String owner,String title,String language,String discipline,String degree,int words,
            String brief,String sources,String templateRequirements,UUID requestId) {
        String id=(requestId==null?UUID.randomUUID():requestId).toString();
        try {
            if(templateRequirements==null) {
                db.update("INSERT INTO writing_proposals(id,owner,title,language,discipline,degree,target_words,brief,sources,content) VALUES(?,?,?,?,?,?,?,?,?,?)",id,owner,title,language,discipline,degree,words,brief,sources,"");
            } else {
                db.update("""
                    INSERT INTO writing_proposals(id,owner,title,language,discipline,degree,target_words,brief,sources,content,template_requirements)
                    VALUES(?,?,?,?,?,?,?,?,?,?,?)
                    """,id,owner,title,language,discipline,degree,words,brief,sources,"",templateRequirements);
            }
        } catch(org.springframework.dao.DuplicateKeyException failure) {
            if(requestId==null)throw failure;
            var prior=row(owner,id,false);
            if(!Objects.equals(prior.get("title"),title)||!Objects.equals(prior.get("language"),language)
                    ||!Objects.equals(prior.get("discipline"),discipline)||!Objects.equals(prior.get("degree"),degree)
                    ||!Objects.equals(prior.get("target_words"),words)||!Objects.equals(prior.get("brief"),brief)
                    ||!Objects.equals(prior.get("sources"),sources)||!Objects.equals(prior.get("template_requirements"),templateRequirements))
                throw error(HttpStatus.CONFLICT,"创建请求已被使用，请重新提交");
        }
        return get(owner,id);
    }
    @Transactional
    public Map<String,Object> order(String owner,String id,String payType) {
        var p=row(owner,id,true);
        if(paid(p))throw error(HttpStatus.CONFLICT,"已购买，无需再次付款");
        var existing=db.queryForList("SELECT * FROM writing_orders WHERE proposal_id=?",id);
        if(!existing.isEmpty())return existing.getFirst();
        String order=UUID.randomUUID().toString();
        db.update("INSERT INTO writing_orders(id,proposal_id,owner,amount_fen,pay_type) VALUES(?,?,?,?,?)",order,id,owner,PRICE_FEN,payType);
        return db.queryForMap("SELECT * FROM writing_orders WHERE id=?",order);
    }
    public Map<String,Object> orderStatus(String owner,String id) {
        var rows=db.queryForList("SELECT * FROM writing_orders WHERE id=? AND owner=?",id,owner);
        if(rows.isEmpty())throw error(HttpStatus.NOT_FOUND,"订单不存在");
        return rows.getFirst();
    }
    @Transactional
    public void acceptPayment(String orderId,String trade,int amount,String payType) {
        var rows=db.queryForList("SELECT * FROM writing_orders WHERE id=? FOR UPDATE",orderId);
        if(rows.isEmpty())throw error(HttpStatus.BAD_REQUEST,"未知订单");
        var order=rows.getFirst();
        if(((Number)order.get("amount_fen")).intValue()!=amount)throw error(HttpStatus.BAD_REQUEST,"金额不匹配");
        if(!payType.equals(order.get("pay_type")))throw error(HttpStatus.BAD_REQUEST,"支付方式不匹配");
        String kind=(String)order.get("kind");
        boolean proposal="PROPOSAL".equals(kind);
        int points=((Number)order.get("points")).intValue();
        if(proposal ? order.get("proposal_id")==null||points!=0 : !"CREDITS".equals(kind)||order.get("proposal_id")!=null||points<=0)
            throw error(HttpStatus.CONFLICT,"订单用途无法核实");
        if("PAID".equals(order.get("status"))) {
            if(!trade.equals(order.get("provider_trade")))throw error(HttpStatus.CONFLICT,"交易号冲突");
            return;
        }
        if(!"PENDING".equals(order.get("status")))throw error(HttpStatus.CONFLICT,"订单当前状态不可入账");
        try {
            db.update("UPDATE writing_orders SET status='PAID',provider_trade=?,paid_at=CURRENT_TIMESTAMP WHERE id=?",trade,orderId);
        } catch(DuplicateKeyException e) {
            throw error(HttpStatus.CONFLICT,"交易号已用于其他订单");
        }
        if(proposal) {
            if(db.update("UPDATE writing_proposals SET purchased=TRUE WHERE id=? AND owner=?",order.get("proposal_id"),order.get("owner"))!=1)
                throw error(HttpStatus.CONFLICT,"订单与报告所属账号不匹配");
        }
        else {
            db.update("INSERT INTO writing_wallets(owner,balance) VALUES(?,?) ON DUPLICATE KEY UPDATE balance=balance+?",order.get("owner"),points,points);
            db.update("INSERT INTO writing_ledger(id,owner,delta,reason) VALUES(?,?,?,?)",orderId,order.get("owner"),points,"积分充值");
        }
    }
    @Transactional
    public Map<String,Object> recharge(String owner,int yuan,String payType,String requestId) {
        db.update("INSERT INTO writing_wallets(owner,balance) VALUES(?,0) ON DUPLICATE KEY UPDATE owner=owner",owner);
        db.queryForMap("SELECT balance FROM writing_wallets WHERE owner=? FOR UPDATE",owner);
        var existing=db.queryForList("SELECT * FROM writing_orders WHERE id=?",requestId);
        if(!existing.isEmpty()) {
            var order=existing.getFirst();
            if(!owner.equals(order.get("owner"))||!"CREDITS".equals(order.get("kind"))||((Number)order.get("amount_fen")).intValue()!=yuan*100
                ||!payType.equals(order.get("pay_type")))throw error(HttpStatus.CONFLICT,"订单编号冲突");
            return order;
        }
        db.update("INSERT INTO writing_orders(id,owner,amount_fen,kind,points,pay_type) VALUES(?,?,?,'CREDITS',?,?)",requestId,owner,yuan*100,yuan*10,payType);
        return orderStatus(owner,requestId);
    }
    public Object orders(String owner) {
        return db.queryForList("SELECT id,proposal_id,amount_fen,status,kind,points,pay_type,created_at,paid_at FROM writing_orders WHERE owner=? ORDER BY created_at DESC LIMIT 50",owner);
    }
    public Map<String,Object> wallet(String owner) {
        var rows=db.queryForList("SELECT balance FROM writing_wallets WHERE owner=?",owner);
        return Map.of("balance",rows.isEmpty()?0:rows.getFirst().get("balance"),"ledger",db.queryForList("SELECT delta,reason,created_at FROM writing_ledger WHERE owner=? ORDER BY created_at DESC LIMIT 30",owner));
    }
    @Transactional
    public Map<String,Object> grant(String admin,String owner,int points,String reason,String requestId) {
        if(!"admin".equals(admin))throw error(HttpStatus.FORBIDDEN,"需要管理员权限");
        // Serializing on the wallet makes replayed grants idempotent.
        db.update("INSERT INTO writing_wallets(owner,balance) VALUES(?,0) ON DUPLICATE KEY UPDATE owner=owner",owner);
        db.queryForMap("SELECT balance FROM writing_wallets WHERE owner=? FOR UPDATE",owner);
        var existing=db.queryForList("SELECT * FROM writing_ledger WHERE id=?",requestId);
        if(!existing.isEmpty()) {
            var e=existing.getFirst();
            if(!owner.equals(e.get("owner"))||((Number)e.get("delta")).intValue()!=points||!reason.equals(e.get("reason"))||!admin.equals(e.get("actor")))throw error(HttpStatus.CONFLICT,"请求编号已用于其他操作");
            return wallet(owner);
        }
        db.update("UPDATE writing_wallets SET balance=balance+? WHERE owner=?",points,owner);
        db.update("INSERT INTO writing_ledger(id,owner,delta,reason,actor) VALUES(?,?,?,?,?)",requestId,owner,points,reason,admin);
        return wallet(owner);
    }
    public List<Map<String,Object>> history(String owner,String id) {
        row(owner,id,false);
        return db.queryForList("SELECT version,operation,instructions,content,created_at FROM writing_versions WHERE proposal_id=? ORDER BY version DESC LIMIT 30",id);
    }
    public Map<String,Object> write(String owner,String id,String operation,String instructions,String content,int expectedVersion,String requestId) {
        if ("SAVE".equals(operation)) jobs.save(owner,id,instructions,content,expectedVersion,requestId);
        else jobs.writeSynchronously(owner,id,operation,instructions,expectedVersion,requestId,null,null);
        return get(owner,id);
    }
    public Map<String,Object> reviseSelection(String owner,String id,String instructions,int start,int end,int expectedVersion,String requestId) {
        jobs.writeSynchronously(owner,id,"REVISE_SELECTION",instructions,expectedVersion,requestId,start,end);
        return get(owner,id);
    }
    public static int revisionPoints(int characters) {
        return ProposalWritingJobs.revisionPoints(characters);
    }
    static String normalizeModelText(String text) {
        if(text==null)return "";
        var lines=new ArrayList<String>();
        String[] sourceLines=text.split("\\R",-1);
        for(int i=0;i<sourceLines.length;i++) {
            String line=sourceLines[i];
            String clean=line.strip().replaceFirst("^#{1,6}\\s+","").replaceFirst("^>\\s*","").replace("**","");
            if(clean.matches("\\|[\\s:|\\-]+\\|"))continue;
            if(clean.startsWith("|")&&clean.endsWith("|")) {
                if(i+1<sourceLines.length&&sourceLines[i+1].strip().matches("\\|[\\s:|\\-]+\\|"))continue;
                clean=String.join("　",Arrays.stream(clean.substring(1,clean.length()-1).split("\\|"))
                    .map(String::strip).filter(part->!part.isEmpty()).toList());
            }
            lines.add(clean);
        }
        return String.join("\n",lines).strip();
    }
}
