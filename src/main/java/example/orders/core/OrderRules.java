package example.orders.core;
import java.util.regex.Pattern;
public final class OrderRules {
    private static final Pattern KEY=Pattern.compile("[A-Za-z0-9._:-]{1,100}");
    private static final Pattern SKU=Pattern.compile("[A-Z0-9-]{1,30}");
    public static final int MAX_ATTEMPTS=4;
    private OrderRules() {}
    public static void validate(String key,String sku,int quantity) {
        if(key==null || !KEY.matcher(key).matches() || sku==null || !SKU.matcher(sku).matches() || quantity<1 || quantity>100)
            throw new IllegalArgumentException("Invalid key, SKU or quantity");
    }
    public static long retrySeconds(int attempt) {
        if(attempt<1 || attempt>=MAX_ATTEMPTS) throw new IllegalArgumentException("No further retry");
        return 1L << (attempt-1);
    }
    public static boolean matches(String oldSku,int oldQuantity,String sku,int quantity) {return oldSku.equals(sku)&&oldQuantity==quantity;}
}
