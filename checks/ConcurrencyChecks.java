import example.orders.core.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
public class ConcurrencyChecks {
 static int checks=0;
 static void check(boolean b){checks++;if(!b)throw new AssertionError("Check "+checks);}
 static void reject(Runnable r){boolean bad=false;try{r.run();}catch(IllegalArgumentException|IllegalStateException e){bad=true;}check(bad);}
 static void parallel(int n,java.util.function.IntConsumer task)throws Exception{
   try(var pool=Executors.newFixedThreadPool(16)){var start=new CountDownLatch(1);var futures=new ArrayList<Future<?>>();for(int i=0;i<n;i++){int j=i;futures.add(pool.submit(()->{try{start.await();}catch(InterruptedException e){Thread.currentThread().interrupt();throw new RuntimeException(e);}task.accept(j);}));}start.countDown();for(var f:futures)f.get(20,TimeUnit.SECONDS);}
 }
 public static void main(String[] args)throws Exception{
   reject(()->OrderRules.validate("","A",1));reject(()->OrderRules.validate("a","a",1));reject(()->OrderRules.validate("a","A",0));reject(()->OrderRules.validate("a","A",101));reject(()->OrderRules.validate(null,"A",1));check(OrderRules.retrySeconds(1)==1);check(OrderRules.retrySeconds(2)==2);check(OrderRules.retrySeconds(3)==4);reject(()->OrderRules.retrySeconds(4));
   var e=new MemoryEngine(Map.of("A",100));parallel(800,i->e.submit(new MemoryEngine.Order("o"+i,"A",1)));check(e.available("A")==0);check(e.results().size()==800);check(e.results().stream().filter(r->r.status().equals("FULFILLED")).count()==100);check(e.results().stream().filter(r->r.status().equals("REJECTED")).count()==700);
   var d=new MemoryEngine(Map.of("A",50));parallel(500,i->d.submit(new MemoryEngine.Order("same","A",5)));check(d.available("A")==45);check(d.results().size()==1);reject(()->d.submit(new MemoryEngine.Order("same","A",6)));check(d.available("A")==45);reject(()->d.submit(new MemoryEngine.Order("new","UNKNOWN",1)));
   var m=new MemoryEngine(Map.of("A",101,"B",77));parallel(600,i->m.submit(new MemoryEngine.Order("mix"+(i%300),i%2==0?"A":"B",3)));check(m.results().size()==300);check(m.available("A")==2);check(m.available("B")==2);for(String sku:List.of("A","B")){int initial=sku.equals("A")?101:77;check(m.results().stream().filter(r->r.order().sku().equals(sku)&&r.status().equals("FULFILLED")).mapToInt(r->r.order().quantity()).sum()+m.available(sku)==initial);}
   System.out.println("Java reference engine: "+checks+" checks passed");
 }
}
