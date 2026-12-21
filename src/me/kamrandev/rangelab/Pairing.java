package me.kamrandev.rangelab;

import android.Manifest;
import android.app.AlertDialog;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.widget.*;
import java.util.*;

/** Foreground discovery only. Android owns pairing confirmation and audio routing. */
final class Pairing {
    final MainActivity host;
    private BluetoothAdapter adapter;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final ArrayList<BluetoothDevice> devices=new ArrayList<>();
    private ArrayAdapter<String> labels;
    private AlertDialog dialog;
    private boolean listening, scanning;
    private BluetoothDevice pending;
    private long deadline;
    private boolean sawBonding;
    Pairing(MainActivity host){this.host=host;}
    boolean granted(){
        return Build.VERSION.SDK_INT>=31 && host.permission() &&
            host.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)==PackageManager.PERMISSION_GRANTED;
    }
    void launch(){
        if(host.busy())return;
        if(Build.VERSION.SDK_INT<31){host.bluetoothSettings();return;}
        if(!granted()){
            host.requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN},41);
            return;
        }
        scan();
    }
    void scan(){
        if(host.isFinishing()||host.isDestroyed()||host.busy()||dialog!=null)return;
        if(!granted()){
            new AlertDialog.Builder(host).setTitle("Nearby devices permission")
                .setMessage("Allow Nearby devices in Settings > Apps > RangeLab > Permissions. You can also pair directly in Android settings.")
                .setPositiveButton("Bluetooth settings",(d,i)->host.bluetoothSettings())
                .setNegativeButton("Close",null).show();return;
        }
        try{
            BluetoothManager bm=host.getSystemService(BluetoothManager.class);
            adapter=bm==null?null:bm.getAdapter();
            if(adapter==null||!adapter.isEnabled()){host.bluetoothSettings();return;}
            if(pending!=null){note("Pairing in progress. Check Android's Pair prompt.");return;}
            devices.clear();
            labels=new ArrayAdapter<>(host,android.R.layout.simple_list_item_1);
            ListView list=new ListView(host);
            list.setAdapter(labels);
            list.setOnItemClickListener((parent,v,pos,id)->{
                if(pos<0||pos>=devices.size())return;
                BluetoothDevice selected=devices.get(pos);
                shut();
                choose(selected);
            });
            dialog=new AlertDialog.Builder(host).setTitle("Searching nearby...")
                .setView(list).setNegativeButton("Close",null)
                .setNeutralButton("Settings",(dlg,i)->host.bluetoothSettings()).create();
            dialog.setOnDismissListener(d->{if(d==dialog)shut();});
            dialog.show();
            for(BluetoothDevice d:adapter.getBondedDevices())add(d,null);
            IntentFilter f=new IntentFilter(BluetoothDevice.ACTION_FOUND);
            f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
            if(Build.VERSION.SDK_INT>=33)host.registerReceiver(receiver,f,Context.RECEIVER_EXPORTED);
            else host.registerReceiver(receiver,f);
            listening=true;
            if(!adapter.isDiscovering()){
                scanning=adapter.startDiscovery();
                if(!scanning){finishSearch();return;}
            }
            timer.postDelayed(end,18000);
        }catch(RuntimeException e){shut();note("Scan unavailable. Try Bluetooth settings.");}
    }
    void add(BluetoothDevice d,String advertised){
        if(d==null||devices.contains(d))return;
        String n=d.getName();
        if(n==null||n.trim().isEmpty())n=advertised;
        if(n==null||n.trim().isEmpty())n="Unnamed device";
        String address=d.getAddress();
        String suffix=address==null||address.length()<5?"":address.substring(address.length()-5);
        devices.add(d);
        labels.add(n.replaceAll("[\\p{Cntrl}\\p{Cf}]"," ")+"  "+suffix+"\n"+
            (d.getBondState()==BluetoothDevice.BOND_BONDED?"Paired - tap for options":"Nearby - tap to pair"));
    }
    final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(!listening||dialog==null)return;
            try{
                if(BluetoothDevice.ACTION_FOUND.equals(i.getAction())){
                    BluetoothDevice d=i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    add(d,i.getStringExtra(BluetoothDevice.EXTRA_NAME));
                }else if(BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(i.getAction()))finishSearch();
            }catch(RuntimeException e){finishSearch();}
        }
    };
    final Runnable end=this::finishSearch;
    void finishSearch(){
        timer.removeCallbacks(end);
        if(listening){host.unregisterReceiver(receiver);listening=false;}
        if(scanning){
            try{adapter.cancelDiscovery();}catch(RuntimeException ignored){}
            scanning=false;
        }
        if(dialog!=null)dialog.setTitle(devices.isEmpty()?"No devices. Try pairing mode.":"Select your device");
    }
    void shut(){
        finishSearch();
        AlertDialog d=dialog;dialog=null;
        if(d!=null)d.dismiss();
        devices.clear();labels=null;
    }
    void note(String msg){
        Toast.makeText(host,msg,Toast.LENGTH_LONG).show();
        if(host.tab==0&&!host.busy())host.status.setText(msg);
    }
    void choose(BluetoothDevice device){
        try{
            int state=device.getBondState();
            if(state==BluetoothDevice.BOND_BONDED){
                host.refreshAudio();
                new AlertDialog.Builder(host).setTitle("Already paired")
                    .setMessage("For sound, open Bluetooth settings, tap this device and enable Media audio. For a data sensor, select it in BLE lab.")
                    .setPositiveButton("Bluetooth settings",(d,i)->host.bluetoothSettings())
                    .setNeutralButton("BLE lab",(d,i)->host.showTab(1))
                    .setNegativeButton("Close",null).show();
                return;
            }
            sawBonding=state==BluetoothDevice.BOND_BONDING;
            if(!sawBonding&&!device.createBond()){note("Could not start pairing. Try Bluetooth settings.");return;}
            pending=device;deadline=SystemClock.elapsedRealtime()+45000;
            note("Pairing requested. Confirm Pair on your phone.");
            timer.postDelayed(check,800);
        }catch(RuntimeException e){note("Pairing unavailable. Check Nearby devices access.");}
    }
    final Runnable check=this::checkBond;
    void checkBond(){
        timer.removeCallbacks(check);
        if(pending==null||host.isFinishing()||host.isDestroyed())return;
        try{
            int state=pending.getBondState();
            if(state==BluetoothDevice.BOND_BONDED){
                pending=null;
                host.refreshAudio();host.inventory();
                note("Paired. For audio, check Media audio in Bluetooth settings.");return;
            }
            if(state==BluetoothDevice.BOND_BONDING)sawBonding=true;
            if((sawBonding&&state==BluetoothDevice.BOND_NONE)||SystemClock.elapsedRealtime()>=deadline){
                pending=null;note("Pairing not confirmed. Put the device in pairing mode and retry nearby.");return;
            }
            timer.postDelayed(check,800);
        }catch(RuntimeException e){pending=null;note("Check pairing status in Bluetooth settings.");}
    }
    void pause(){shut();timer.removeCallbacks(check);}
}
