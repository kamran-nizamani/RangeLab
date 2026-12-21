package android.media;
public class AudioDeviceInfo{
    public static final int TYPE_BLUETOOTH_A2DP=8,TYPE_BLE_HEADSET=26,TYPE_BLE_SPEAKER=27;
    final int id,type;
    public AudioDeviceInfo(int id,int type){this.id=id;this.type=type;}
    public int getId(){return id;} public int getType(){return type;}
}
