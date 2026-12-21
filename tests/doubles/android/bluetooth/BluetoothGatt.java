package android.bluetooth;
public final class BluetoothGatt {
    public static final int GATT_SUCCESS=0;
    public final BluetoothGattCallback events;
    public int reads,signals,mask,option;public boolean closed,refuse;
    BluetoothGatt(BluetoothGattCallback ev){events=ev;}
    public void disconnect(){}
    public void close(){closed=true;}
    public void readPhy(){reads++;}
    public boolean readRemoteRssi(){signals++;return !refuse;}
    public void setPreferredPhy(int tx,int rx,int o){if(tx!=rx)throw new AssertionError();mask=tx;option=o;}
    public void connect(){events.onConnectionStateChange(this,0,2);}
    public void reply(int r){events.onReadRemoteRssi(this,r,0);}
    public void phy(int tx,int rx,int s){events.onPhyRead(this,tx,rx,s);}
    public void updated(int tx,int rx,int s){events.onPhyUpdate(this,tx,rx,s);}
}
