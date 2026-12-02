package example.orders.core;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
/** Independent in-memory reference model. Not the persistent service. */
public final class MemoryEngine {
    public record Order(String key,String sku,int quantity) {}
    public record Result(Order order,String status) {}
    private final Map<String,AtomicInteger> stock=new ConcurrentHashMap<>();
    private final Map<String,Result> results=new ConcurrentHashMap<>();
    public MemoryEngine(Map<String,Integer> initial) {initial.forEach((k,v)->{if(v<0)throw new IllegalArgumentException();stock.put(k,new AtomicInteger(v));});}
    public Result submit(Order order) {
        OrderRules.validate(order.key(),order.sku(),order.quantity());
        AtomicInteger units=stock.get(order.sku());if(units==null)throw new IllegalArgumentException("Unknown SKU");
        return results.compute(order.key(),(key,existing)->{
            if(existing!=null){if(!existing.order().equals(order))throw new IllegalStateException("Key conflict");return existing;}
            while(true){int before=units.get();if(before<order.quantity())return new Result(order,"REJECTED");
                if(units.compareAndSet(before,before-order.quantity()))return new Result(order,"FULFILLED");}
        });
    }
    public int available(String sku){return stock.get(sku).get();}
    public List<Result> results(){return List.copyOf(results.values());}
}
