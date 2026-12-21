package android.os;
import java.util.*;
public final class Handler {
    static long now;
    static final Map<Runnable,Long> tasks=new LinkedHashMap<>();
    public Handler(Looper l){}
    public boolean post(Runnable r){r.run();return true;}
    public boolean postDelayed(Runnable r,long delay){tasks.put(r,now+delay);return true;}
    public void removeCallbacks(Runnable r){tasks.remove(r);}
    public void removeCallbacksAndMessages(Object token){tasks.clear();}
    public static void advance(long millis){
        long end=now+millis;
        while(!tasks.isEmpty()){
            Map.Entry<Runnable,Long> entry=Collections.min(tasks.entrySet(),Map.Entry.comparingByValue());
            if(entry.getValue()>end)break;
            now=entry.getValue();Runnable r=entry.getKey();tasks.remove(r);r.run();
        }
        now=end;
    }
}
