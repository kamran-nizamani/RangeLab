package android.bluetooth;
public abstract class BluetoothGattCallback {
    public void onConnectionStateChange(BluetoothGatt g,int s,int state){}
    public void onPhyUpdate(BluetoothGatt g,int tx,int rx,int s){}
    public void onPhyRead(BluetoothGatt g,int tx,int rx,int s){}
    public void onReadRemoteRssi(BluetoothGatt g,int r,int s){}
}
