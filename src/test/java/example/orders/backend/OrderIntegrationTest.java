package example.orders.backend;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(properties="orders.worker-enabled=false")
class OrderIntegrationTest {
 @Autowired OrderService service; @Autowired JdbcTemplate db;
 @BeforeEach void reset(){db.update("DELETE FROM order_events");db.update("DELETE FROM jobs");db.update("DELETE FROM orders");db.update("UPDATE inventory SET available=initial_stock");}
 void parallel(int count,java.util.function.IntConsumer action)throws Exception{try(var pool=Executors.newFixedThreadPool(12)){var futures=new ArrayList<Future<?>>();for(int i=0;i<count;i++){int j=i;futures.add(pool.submit(()->action.accept(j)));}for(var f:futures)f.get(45,TimeUnit.SECONDS);}}
 int number(String sql){return db.queryForObject(sql,Integer.class);}
 @Test void idempotencyAndAtomicJob(){var a=service.submit("same","DESK-01",2);var b=service.submit("same","DESK-01",2);assertEquals(a.id(),b.id());assertTrue(b.replayed());assertEquals(1,number("SELECT count(*) FROM jobs"));assertEquals(1,number("SELECT count(*) FROM order_events"));assertEquals(409,assertThrows(ResponseStatusException.class,()->service.submit("same","DESK-01",3)).getStatusCode().value());}
 @Test void concurrentReplay()throws Exception{parallel(80,i->service.submit("duplicate","DESK-01",1));assertEquals(1,number("SELECT count(*) FROM orders"));assertEquals(1,number("SELECT count(*) FROM jobs"));}
 @Test void concurrentClaimAndInventory()throws Exception{parallel(160,i->service.submit("o"+i,"DESK-01",3));parallel(12,i->{while(true){var c=service.claim();if(c.isEmpty())return;assertTrue(service.process(c.get()));}});assertEquals(0,number("SELECT available FROM inventory WHERE sku='DESK-01'"));assertEquals(80,number("SELECT count(*) FROM orders WHERE status='FULFILLED'"));assertEquals(80,number("SELECT count(*) FROM orders WHERE status='REJECTED'"));assertEquals(160,number("SELECT count(*) FROM jobs WHERE state='DONE'"));assertEquals(240,number("SELECT sum(quantity) FROM orders WHERE status='FULFILLED'"));}
 @Test void staleWorkerCannotCommit(){service.submit("a","LAMP-01",2);var a=service.claim().orElseThrow();db.update("UPDATE jobs SET lease_until=clock_timestamp()-interval '1 second'");var b=service.claim().orElseThrow();assertEquals(2,b.attempt());assertFalse(service.process(a));assertTrue(service.process(b));assertFalse(service.process(b));assertEquals(478,number("SELECT available FROM inventory WHERE sku='LAMP-01'"));}
 @Test void retryAndDeadLetter(){var r=service.submit("a","MAT-01",1);for(int i=1;i<=4;i++){var c=service.claim().orElseThrow();assertEquals(i,c.attempt());service.fail(c);if(i<4){assertTrue(service.claim().isEmpty());db.update("UPDATE jobs SET available_at=clock_timestamp()-interval '1 second'");}}assertEquals("DEAD_LETTER",service.detail(r.id()).get("status"));assertEquals(560,number("SELECT available FROM inventory WHERE sku='MAT-01'"));assertEquals(1,number("SELECT count(*) FROM jobs WHERE state='DEAD'"));}
 @Test void expiredFinalAttempt(){var r=service.submit("a","MAT-01",1);for(int i=1;i<=4;i++){assertEquals(i,service.claim().orElseThrow().attempt());db.update("UPDATE jobs SET lease_until=clock_timestamp()-interval '1 second'");}assertTrue(service.claim().isEmpty());assertEquals("DEAD_LETTER",service.detail(r.id()).get("status"));}
 @Test void unknownAndInvalid(){assertEquals(404,assertThrows(ResponseStatusException.class,()->service.submit("a","UNKNOWN",1)).getStatusCode().value());assertThrows(IllegalArgumentException.class,()->service.submit("a","DESK-01",0));assertEquals(0,number("SELECT count(*) FROM orders"));}
 @Test void transactionRollsBackOnFailure(){var r=service.submit("a","MAT-01",1);var c=service.claim().orElseThrow();db.execute("ALTER TABLE order_events ADD CONSTRAINT test_no_reserve CHECK(kind <> 'STOCK_RESERVED')");try{assertThrows(RuntimeException.class,()->service.process(c));assertEquals(560,number("SELECT available FROM inventory WHERE sku='MAT-01'"));assertEquals("QUEUED",service.detail(r.id()).get("status"));}finally{db.execute("ALTER TABLE order_events DROP CONSTRAINT test_no_reserve");}assertTrue(service.process(c));}
 @Test void snapshotConservation(){service.submit("a","MAT-01",5);service.process(service.claim().orElseThrow());var snapshot=service.snapshot();assertEquals("local PostgreSQL",snapshot.get("mode"));assertEquals(1,number("SELECT count(*) FROM order_events WHERE kind='STOCK_RESERVED'"));assertEquals(555,number("SELECT available FROM inventory WHERE sku='MAT-01'"));}
}
