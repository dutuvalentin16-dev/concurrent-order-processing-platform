import example.orders.core.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.file.*;
/** Reproducible aggregates, even though the winning order IDs may vary. */
public class GenerateDemo {
 record Product(String sku,String label,int stock,int price,int orders,int quantity){}
 public static void main(String[] args)throws Exception{
   var products=List.of(new Product("DESK-01","Standing desk",240,24900,180,2),new Product("CHAIR-01","Office chair",320,15900,200,2),new Product("LAMP-01","Task lamp",480,4900,230,3),new Product("MAT-01","Desk mat",560,2900,260,2));
   var stock=new TreeMap<String,Integer>();products.forEach(p->stock.put(p.sku,p.stock));var engine=new MemoryEngine(stock);
   int submissions=0;
   try(var pool=Executors.newFixedThreadPool(16)){var tasks=new ArrayList<Callable<MemoryEngine.Result>>();for(var p:products)for(int i=0;i<p.orders;i++){var o=new MemoryEngine.Order(p.sku+"-"+i,p.sku,p.quantity);tasks.add(()->engine.submit(o));if(i%3==0)tasks.add(()->engine.submit(o));}submissions=tasks.size();Collections.shuffle(tasks,new Random(42));for(var f:pool.invokeAll(tasks))f.get();}
   int total=engine.results().size();long fulfilled=engine.results().stream().filter(r->r.status().equals("FULFILLED")).count();
   var inventory=new StringJoiner(",","[","]");var controls=new StringJoiner(",","[","]");var breakdown=new StringJoiner(",","[","]");
   for(var p:products){int available=engine.available(p.sku);int used=p.stock-available;long good=engine.results().stream().filter(r->r.order().sku().equals(p.sku)&&r.status().equals("FULFILLED")).count();if(good*p.quantity!=used)throw new AssertionError("Stock conservation");inventory.add("{\"sku\":\"%s\",\"label\":\"%s\",\"initial_stock\":%d,\"available\":%d,\"price_cents\":%d}".formatted(p.sku,p.label,p.stock,available,p.price));controls.add("{\"sku\":\"%s\",\"consumed\":%d,\"fulfilled\":%d}".formatted(p.sku,used,good*p.quantity));breakdown.add("{\"sku\":\"%s\",\"fulfilled\":%d,\"rejected\":%d}".formatted(p.sku,good,p.orders-good));}
   String json="{\"mode\":\"synthetic Java reference run\",\"submissions\":%d,\"replays\":%d,\"threads\":16,\"status\":[{\"status\":\"FULFILLED\",\"count\":%d},{\"status\":\"REJECTED\",\"count\":%d}],\"inventory\":%s,\"controls\":%s,\"breakdown\":%s,\"queue\":[],\"orders\":[],\"events\":[]}".formatted(submissions,submissions-total,fulfilled,total-fulfilled,inventory,controls,breakdown);
   Files.writeString(Path.of(args[0]),json+"\n");System.out.println("Demo: "+submissions+" submissions, "+total+" unique, "+fulfilled+" fulfilled");
 }
}
