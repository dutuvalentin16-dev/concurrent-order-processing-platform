package example.orders.backend;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.slf4j.LoggerFactory;
import java.util.concurrent.*;
@Component
@ConditionalOnProperty(name="orders.worker-enabled",havingValue="true",matchIfMissing=true)
public class Workers {
    private final OrderService service;private final ScheduledExecutorService pool;private final int count;
    private static final org.slf4j.Logger LOG=LoggerFactory.getLogger(Workers.class);
    public Workers(OrderService service,@Value("${orders.workers:4}") int count){if(count<1||count>16)throw new IllegalArgumentException("Worker count 1–16");this.service=service;this.count=count;pool=Executors.newScheduledThreadPool(count);}
    @PostConstruct void start(){for(int i=0;i<count;i++)pool.scheduleWithFixedDelay(this::tick,0,100,TimeUnit.MILLISECONDS);}
    void tick(){try{service.claim().ifPresent(c->{try{service.process(c);}catch(RuntimeException e){LOG.warn("Processing failed for synthetic order {}; retry policy applied",c.id());service.fail(c);}});}catch(RuntimeException e){LOG.warn("Queue temporarily unavailable: {}",e.getClass().getSimpleName());}}
    @PreDestroy void stop(){pool.shutdown();try{if(!pool.awaitTermination(5,TimeUnit.SECONDS))pool.shutdownNow();}catch(InterruptedException e){pool.shutdownNow();Thread.currentThread().interrupt();}}
}
