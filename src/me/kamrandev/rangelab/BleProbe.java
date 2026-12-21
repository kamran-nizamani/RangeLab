package me.kamrandev.rangelab;
import android.bluetooth.*;
import android.os.*;

final class BleProbe {
    interface Listener {
        void state(boolean active,boolean connected,boolean busy,int requested,int tx,int rx,String message);
        void sample(long elapsed,int requested,int tx,int rx,Integer rssi,int status);
    }
    enum Op{IDLE,CONNECT,SET,READ,RSSI}
    final Listener out;
    final android.content.Context context;
    final AdaptivePolicy policy=new AdaptivePolicy();
    final Handler timer=new Handler(Looper.getMainLooper());
    BluetoothGatt gatt;
    boolean connected,coded;
    int requested,tx,rx,queued,retries;
    long started;
    Op op=Op.IDLE;
    final Runnable timeout=()->{
        if(op==Op.SET){read();return;}
        if(op==Op.READ){signalOnly();return;}
        close(op==Op.CONNECT?"No BLE data reply. For music use Audio walk. For a sensor, wake it and try nearby.":"Signal read timed out. Reconnect nearby.");
    };
    final Runnable poll=this::next;
    BleProbe(android.content.Context ctx,Listener out){context=ctx;this.out=out;}
    boolean active(){return gatt!=null;}
    void deadline(Op next){
        timer.removeCallbacks(timeout);op=next;
        if(op!=Op.IDLE)timer.postDelayed(timeout,op==Op.CONNECT?18000:8000);
    }
    void report(String s){out.state(active(),connected,op==Op.CONNECT||op==Op.SET||op==Op.READ||queued!=0,requested,tx,rx,s);}
    void open(BluetoothDevice device,boolean supports){
        if(active())return;
        retries=0;coded=supports;policy.reset();requested=tx=rx=queued=0;started=SystemClock.elapsedRealtime();
        try{
            gatt=device.connectGatt(context,false,events,BluetoothDevice.TRANSPORT_LE);
            if(gatt==null){close("Could not open a BLE data connection.");return;}
            deadline(Op.CONNECT);report("Connecting to a paired device…");
        }catch(RuntimeException e){close("BLE connection unavailable. Check permission or pairing.");}
    }
    void setAdaptive(boolean value){
        if(value&&(!connected||!coded||!active()))return;
        policy.toggle(value);
        if(!value&&queued!=0&&op==Op.RSSI)queued=0;
        report(value?"Adaptive PHY active · monitoring valid RSSI":summary());
    }
    void prefer(int mode){
        if(!connected||!active()||mode!=1&&mode!=3||mode==3&&!coded){report("Mode unavailable.");return;}
        if(op==Op.SET||op==Op.READ)return;
        policy.toggle(false);
        queued=mode;
        report("Waiting for the controller…");
        if(op==Op.IDLE)next();
    }
    private void read(){
        try{deadline(Op.READ);gatt.readPhy();}
        catch(UnsupportedOperationException e){signalOnly();}
        catch(RuntimeException e){close("Cannot read Bluetooth mode. Check Nearby devices access.");}
    }
    private void signalOnly(){
        deadline(Op.IDLE);tx=rx=0;policy.reset();
        report("Connected. Mode unknown, measuring signal only.");next();
    }
    private void next(){
        timer.removeCallbacks(poll);
        if(!active()||!connected||op!=Op.IDLE)return;
        try{
            if(queued!=0){
                requested=queued;queued=0;tx=rx=0;
                int mask=requested==3?BluetoothDevice.PHY_LE_CODED_MASK:BluetoothDevice.PHY_LE_1M_MASK;
                int options=requested==3?BluetoothDevice.PHY_OPTION_S8:BluetoothDevice.PHY_OPTION_NO_PREFERRED;
                deadline(Op.SET);
                gatt.setPreferredPhy(mask,mask,options);
                report("Preference sent. Awaiting readback…");
            }else{
                deadline(Op.RSSI);
                if(!gatt.readRemoteRssi()){
                    deadline(Op.IDLE);
                    if(++retries>2){close("Signal unavailable after 3 tries. Reconnect your BLE device.");return;}
                    report("Controller busy. Retrying signal read...");timer.postDelayed(poll,1000);
                }else if(retries>0){retries=0;report(summary());}
            }
        }catch(RuntimeException e){close("Controller operation failed. Reconnect nearby.");}
    }
    String summary(){
        if(tx==0||rx==0)return "Connected. Mode unknown, measuring signal only.";
        if(requested==0)return "Connected to BLE device";
        if(!Core.confirmed(requested,tx,rx))return "Preference unmet in both directions";
        return requested==3?"Coded both ways · S=8 not verified":"1M both ways";
    }
    void close(String message){
        timer.removeCallbacksAndMessages(null);
        BluetoothGatt old=gatt;gatt=null;connected=false;op=Op.IDLE;queued=0;policy.reset();
        if(old!=null){
            try{old.disconnect();}catch(RuntimeException ignored){}
            try{old.close();}catch(RuntimeException ignored){}
        }
        report(message);
    }
    final BluetoothGattCallback events=new BluetoothGattCallback(){
        @Override public void onConnectionStateChange(BluetoothGatt client,int status,int state){
            timer.post(()->{if(client!=gatt)return;
                if(status!=BluetoothGatt.GATT_SUCCESS||state==BluetoothProfile.STATE_DISCONNECTED){
                    close("Disconnected · status "+status);return;
                }
                if(state==BluetoothProfile.STATE_CONNECTED&&op==Op.CONNECT){
                    connected=true;started=SystemClock.elapsedRealtime();read();
                    if(connected)report("Reading current PHY…");
                }
            });
        }
        @Override public void onPhyUpdate(BluetoothGatt client,int outPhy,int inPhy,int status){
            timer.post(()->{if(client!=gatt||!connected)return;
                if(op==Op.SET){read();if(connected)report("Verifying the negotiated PHY…");}
                else if(op!=Op.READ&&status==BluetoothGatt.GATT_SUCCESS){tx=outPhy;rx=inPhy;report(summary());}
            });
        }
        @Override public void onPhyRead(BluetoothGatt client,int outPhy,int inPhy,int status){
            timer.post(()->{if(client!=gatt||op!=Op.READ)return;
                deadline(Op.IDLE);
                tx=status==BluetoothGatt.GATT_SUCCESS?outPhy:0;
                rx=status==BluetoothGatt.GATT_SUCCESS?inPhy:0;
                report(summary());next();
            });
        }
        @Override public void onReadRemoteRssi(BluetoothGatt client,int value,int status){
            timer.post(()->{if(client!=gatt||op!=Op.RSSI)return;
                deadline(Op.IDLE);
                long now=SystemClock.elapsedRealtime();
                Integer measured=status==BluetoothGatt.GATT_SUCCESS&&Core.validRssi(value)?Integer.valueOf(value):null;
                out.sample(now-started,requested,tx,rx,measured,status);
                if(queued==0){
                    int decision=policy.observe(measured,tx,rx,now);
                    if(decision!=0){
                        queued=decision;
                        report("Adaptive request: "+Core.phy(decision)+" · observed "+measured+" dBm");
                    }
                }
                if(queued!=0)next();else timer.postDelayed(poll,2000);
            });
        }
    };
}
