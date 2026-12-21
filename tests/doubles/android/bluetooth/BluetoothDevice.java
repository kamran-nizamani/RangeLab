package android.bluetooth;
import android.content.Context;
public final class BluetoothDevice {
    public static final int TRANSPORT_LE=2,PHY_LE_CODED_MASK=4,PHY_LE_1M_MASK=1,PHY_OPTION_S8=2,PHY_OPTION_NO_PREFERRED=0;
    public BluetoothGatt client;
    public BluetoothGatt connectGatt(Context c,boolean auto,BluetoothGattCallback cb,int transport){
        if(auto||transport!=TRANSPORT_LE)throw new AssertionError("direct BLE expected");
        return client=new BluetoothGatt(cb);
    }
}
