package me.kamrandev.rangelab;

/** Conservative controller preference heuristic; RSSI thresholds are research defaults, not range guarantees. */
final class AdaptivePolicy {
    static final int WEAK_DBM=-80, STRONG_DBM=-62;
    static final int WEAK_COUNT=3, STRONG_COUNT=5;
    static final long HOLD_MS=30000L;
    boolean enabled;
    int weak,strong;
    long nextRequestAt;
    private long lastSample;
    private int lastTx,lastRx;
    void reset(){enabled=false;weak=strong=0;nextRequestAt=0;}
    void toggle(boolean value){enabled=value;weak=strong=0;nextRequestAt=0;}
    private void attempted(long now){weak=strong=0;nextRequestAt=now+HOLD_MS;}
    int observe(Integer rssi,int tx,int rx,long now){
        if(!enabled||rssi==null||!Core.validRssi(rssi)||tx==0||rx==0){
            weak=strong=0;return 0;
        }
        if(now<nextRequestAt){weak=strong=0;return 0;}
        // Polling is every two seconds. Restart the streak after a stall or a PHY change.
        if(now-lastSample>6000L || now<lastSample || tx!=lastTx || rx!=lastRx) weak=strong=0;
        lastSample=now;lastTx=tx;lastRx=rx;
        if(rssi<=WEAK_DBM){
            strong=0;weak=Math.min(WEAK_COUNT,weak+1);
            if(weak>=WEAK_COUNT&&!Core.confirmed(3,tx,rx)){attempted(now);return 3;}
        }else if(rssi>=STRONG_DBM){
            weak=0;strong=Math.min(STRONG_COUNT,strong+1);
            if(strong>=STRONG_COUNT&&Core.confirmed(3,tx,rx)){attempted(now);return 1;}
        }else weak=strong=0;
        return 0;
    }
}
