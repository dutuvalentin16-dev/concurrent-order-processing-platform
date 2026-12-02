package example.orders.backend;
import example.orders.core.OrderRules;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.*;
@Service
public class OrderService {
    private final JdbcTemplate db;
    public OrderService(JdbcTemplate db){this.db=db;}
    public record Receipt(UUID id,String status,boolean replayed) {}
    public record Claim(UUID id,UUID token,int attempt) {}
    private void event(UUID id,String kind,int attempt){db.update("INSERT INTO order_events(order_id,kind,attempt) VALUES (?,?,?)",id,kind,attempt);}
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Receipt submit(String key,String sku,int quantity){
        OrderRules.validate(key,sku,quantity);
        var prices=db.queryForList("SELECT price_cents FROM inventory WHERE sku=?",Integer.class,sku);
        if(prices.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Unknown SKU");
        UUID id=UUID.randomUUID();
        int inserted=db.update("INSERT INTO orders(id,request_key,sku,quantity,unit_cents,status) VALUES (?,?,?,?,?,'QUEUED') ON CONFLICT(request_key) DO NOTHING",id,key,sku,quantity,prices.getFirst());
        if(inserted==1){db.update("INSERT INTO jobs(order_id,state) VALUES (?,'READY')",id);event(id,"ACCEPTED",0);return new Receipt(id,"QUEUED",false);}
        // READ COMMITTED: the next statement sees the committed winning insert.
        var old=db.queryForMap("SELECT id,sku,quantity,status FROM orders WHERE request_key=?",key);
        if(!OrderRules.matches((String)old.get("sku"),(Integer)old.get("quantity"),sku,quantity))throw new ResponseStatusException(HttpStatus.CONFLICT,"Idempotency key conflict");
        return new Receipt((UUID)old.get("id"),(String)old.get("status"),true);
    }
    @Transactional
    public Optional<Claim> claim(){
        // Expired final attempts are terminal. Lock only one row per transaction.
        var rows=db.queryForList("""
          SELECT order_id,attempts FROM jobs
          WHERE (state='READY' AND available_at<=clock_timestamp()) OR (state='RUNNING' AND lease_until<=clock_timestamp())
          ORDER BY available_at,order_id LIMIT 1 FOR UPDATE SKIP LOCKED
          """);
        if(rows.isEmpty())return Optional.empty();
        UUID id=(UUID)rows.getFirst().get("order_id");int n=(Integer)rows.getFirst().get("attempts");
        if(n>=OrderRules.MAX_ATTEMPTS){dead(id,n);return Optional.empty();}
        UUID token=UUID.randomUUID();
        db.update("UPDATE jobs SET state='RUNNING',attempts=?,token=?,lease_until=clock_timestamp()+interval '30 seconds' WHERE order_id=?",n+1,token,id);
        event(id,"CLAIMED",n+1);return Optional.of(new Claim(id,token,n+1));
    }
    private boolean owns(Claim c){
        return !db.queryForList("SELECT order_id FROM jobs WHERE order_id=? AND state='RUNNING' AND token=? AND lease_until>clock_timestamp() FOR UPDATE",UUID.class,c.id(),c.token()).isEmpty();
    }
    @Transactional
    public boolean process(Claim c){
        if(!owns(c))return false;
        var o=db.queryForMap("SELECT sku,quantity FROM orders WHERE id=? AND status='QUEUED'",c.id());
        int quantity=(Integer)o.get("quantity");
        // PostgreSQL rechecks the predicate after waiting for competing row writers.
        boolean fulfilled=db.update("UPDATE inventory SET available=available-? WHERE sku=? AND available>=?",quantity,o.get("sku"),quantity)==1;
        String status=fulfilled?"FULFILLED":"REJECTED";
        db.update("UPDATE orders SET status=?,completed_at=clock_timestamp() WHERE id=?",status,c.id());
        db.update("UPDATE jobs SET state='DONE',token=NULL,lease_until=NULL WHERE order_id=?",c.id());event(c.id(),fulfilled?"STOCK_RESERVED":"INSUFFICIENT_STOCK",c.attempt());return true;
    }
    @Transactional
    public void fail(Claim c){
        if(!owns(c))return;
        if(c.attempt()>=OrderRules.MAX_ATTEMPTS){dead(c.id(),c.attempt());return;}
        db.update("UPDATE jobs SET state='READY',token=NULL,lease_until=NULL,available_at=clock_timestamp()+(? * interval '1 second') WHERE order_id=?",OrderRules.retrySeconds(c.attempt()),c.id());event(c.id(),"RETRY_SCHEDULED",c.attempt());
    }
    private void dead(UUID id,int attempt){db.update("UPDATE jobs SET state='DEAD',token=NULL,lease_until=NULL WHERE order_id=?",id);db.update("UPDATE orders SET status='DEAD_LETTER',completed_at=clock_timestamp() WHERE id=?",id);event(id,"DEAD_LETTER",attempt);}
    @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Map<String,Object> snapshot(){
        return Map.of("mode","local PostgreSQL", "status",db.queryForList("SELECT status,count(*) AS count FROM orders GROUP BY status ORDER BY status"),
            "inventory",db.queryForList("SELECT sku,label,initial_stock,available,price_cents FROM inventory ORDER BY sku"),
            "queue",db.queryForList("SELECT state,count(*) AS count FROM jobs GROUP BY state ORDER BY state"),
            "orders",db.queryForList("SELECT id,sku,quantity,unit_cents,status,created_at,completed_at FROM orders ORDER BY created_at DESC,id LIMIT 100"),
            "events",db.queryForList("SELECT id,order_id,kind,attempt,occurred_at FROM order_events ORDER BY id DESC LIMIT 100"),
            "controls",db.queryForList("""
                SELECT i.sku,i.initial_stock-i.available AS consumed,COALESCE(SUM(o.quantity) FILTER (WHERE o.status='FULFILLED'),0) AS fulfilled
                FROM inventory i LEFT JOIN orders o ON i.sku=o.sku GROUP BY i.sku,i.initial_stock,i.available ORDER BY i.sku
                """));
    }
    public Map<String,Object> detail(UUID id){var rows=db.queryForList("SELECT id,sku,quantity,unit_cents,status,created_at,completed_at FROM orders WHERE id=?",id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);return rows.getFirst();}
    public List<Map<String,Object>> events(UUID id){detail(id);return db.queryForList("SELECT kind,attempt,occurred_at FROM order_events WHERE order_id=? ORDER BY id",id);}
}
