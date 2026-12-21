package me.kamrandev.rangelab;

import android.Manifest;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class MainActivity extends Activity {
    static final int INK=0xff14382f, BG=0xfff2f4ef, MUTED=0xff566d63, LINE=0xffd4e0d4,
        GREEN=0xff17664c,LIME=0xffc6fa78,WHITE=Color.WHITE, DARK=0xff10372f;
    static final String HEADER="type,session,utc_ms,device_label,position,distance_m,elapsed_ms,requested_phy,tx_phy,rx_phy,rssi_dbm,status,outcome\n";
    final String[] positions={"On a table","Raised, line of sight","Behind a wall","Near a window"};
    final int[] lengths={30,60,120,300,600};
    final String[] durations={"30 seconds","1 minute","2 minutes","5 minutes","10 minutes"};
    LinearLayout root,body,nav,controls;
    ScrollView scroll;
    TextView status,primary,detail,signal,readingCount,cap,history;
    Button run,base,coded,export,settings;
    boolean watching;
    final Pairing pairing=new Pairing(this);
    void connectHelp(){
        new AlertDialog.Builder(this).setTitle("Pairing help")
            .setMessage("1. Keep the device charged and near the phone. Disconnect it from other phones or laptops.\n\n2. Put it in pairing mode. For AirPods with a rear button, keep both buds in the open case and hold the button until the light flashes white.\n\n3. Tap Find & pair and choose your own device. Confirm the Android Pair prompt.\n\n4. Check Connected and Media audio in Bluetooth settings. Test a song, then return to Audio walk. BLE lab is for sensor data.")
            .setPositiveButton("Find & pair",(d,i)->pairing.launch())
            .setNeutralButton("Settings",(d,i)->bluetoothSettings())
            .setNegativeButton("Close",null).show();
    }
    final AudioDeviceCallback devices=new AudioDeviceCallback(){
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d){if(watching)refreshAudio();}
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d){if(watching)refreshAudio();}
    };
    void bluetoothSettings(){
        if(busy())return;
        try{startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));}
        catch(RuntimeException ex){status.setText("Open Settings > Bluetooth to connect a device.");}
    }
    @Override protected void onResume(){
        super.onResume();
        if(!watching){try{manager.registerAudioDeviceCallback(devices,main);watching=true;}catch(RuntimeException ignored){}}
        if(tab==0)refreshAudio();else if(tab==1)inventory();
        pairing.checkBond();
    }
    Switch adaptive;
    boolean syncingAdaptive;
    Spinner output,time,position,peer;
    EditText marker,deviceLabel;
    final ArrayList<AudioDeviceInfo> outputs=new ArrayList<>();
    final ArrayList<BluetoothDevice> peers=new ArrayList<>();
    AudioManager manager;
    AudioProbe audio;
    BleProbe ble;
    int tab=0,count=0,good=0;
    boolean supportsCoded=false,reviewOpen=false,bleRecording=false;
    String activeSession="",activeLabel="",activePosition="",bleDistance="",audioRoute="";
    int planned;
    String logName="rangelab-v2.csv";
    final Handler main=new Handler(Looper.getMainLooper());
    String utc(){return Long.toString(System.currentTimeMillis());}
    String session(){return UUID.randomUUID().toString().substring(0,12);}
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    LinearLayout stack(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView text(CharSequence s,int size,int color,boolean strong){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(strong)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
    GradientDrawable bg(int fill,int radius,int border){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1),border);return d;}
    void add(LinearLayout box,View v,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);box.addView(v,p);}
    void pad(View v,int a){v.setPadding(dp(a),dp(a),dp(a),dp(a));}
    LinearLayout panel(int color,int border){LinearLayout p=stack();pad(p,20);p.setBackground(bg(color,20,border));return p;}
    Button button(String title,int color,int txt,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setTextSize(15);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setTextColor(txt);b.setBackground(bg(color,12,0));b.setMinHeight(dp(48));b.setPadding(dp(9),dp(12),dp(9),dp(12));
        b.setOnClickListener(v->action.run());return b;
    }
    void hint(LinearLayout p,String s){add(p,text(s,14,MUTED,false),11);}
    void label(LinearLayout p,String s){add(p,text(s,14,INK,true),14);}
    Spinner choices(String[] options){
        Spinner v=new Spinner(this,Spinner.MODE_DROPDOWN);
        setOptions(v,Arrays.asList(options));v.setMinimumHeight(dp(50));return v;
    }
    void setOptions(Spinner s,List<String> names){
        ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);
    }
    void two(LinearLayout p, View a,View b){
        LinearLayout r=row();
        LinearLayout.LayoutParams x=new LinearLayout.LayoutParams(0,-2,1),y=new LinearLayout.LayoutParams(0,-2,1);y.leftMargin=dp(8);
        r.addView(a,x);r.addView(b,y);add(p,r,12);
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        manager=getSystemService(AudioManager.class);
        audio=new AudioProbe(manager,new AudioProbe.Listener(){
            public void playing(String route){audioRoute=route;status.setText("PLAYING · "+route);run.setText("Stop and record");run.setEnabled(true);}
            public void tick(int remaining){primary.setText(Core.clock(remaining));}
            public void ended(String why,int elapsed){unlock();status.setText(why);primary.setText(Core.clock(elapsed/1000));recordAudio(why,elapsed);}
            public void error(String description){unlock();primary.setText(Core.clock(planned));refreshAudio();status.setText(description);}
        });
        ble=new BleProbe(this,new BleProbe.Listener(){
            public void state(boolean active,boolean connected,boolean busy,int requested,int tx,int rx,String message){
                if(tab!=1)return;
                status.setText(message);
                detail.setText("TX "+Core.phy(tx)+"     RX "+Core.phy(rx)+"\nRequested: "+(requested==0?"None":Core.phy(requested)));
                run.setText(active?"Disconnect":"Connect data link");
                run.setEnabled(true);settings.setEnabled(!active);
                boolean auto=ble.policy.enabled;
                adaptive.setEnabled(connected&&!busy&&supportsCoded);
                syncingAdaptive=true;adaptive.setChecked(auto);syncingAdaptive=false;
                base.setEnabled(connected&&!busy&&!auto);coded.setEnabled(connected&&!busy&&supportsCoded&&!auto);
                base.setAlpha(base.isEnabled()?1f:.45f);coded.setAlpha(coded.isEnabled()?1f:.45f);
                if(bleRecording&&active&&message.startsWith("Adaptive request:")){
                    append(Core.csv("ble_event",activeSession,utc(),activeLabel,"",bleDistance,"",Core.phy(requested),Core.phy(tx),Core.phy(rx),"",message,""));
                }
                peer.setEnabled(!active);marker.setEnabled(!active);deviceLabel.setEnabled(!active);
                if(!active){
                    if(bleRecording){
                        append(Core.csv("ble_end",activeSession,utc(),activeLabel,"",bleDistance,"",Core.phy(requested),Core.phy(tx),Core.phy(rx),"",message,""));
                        bleRecording=false;
                    }
                    unlock();primary.setText("—");
                }
            }
            public void sample(long elapsed,int requested,int tx,int rx,Integer rssi,int readStatus){
                count++;if(rssi!=null)good++;
                primary.setText(rssi==null?"No reading":rssi+" dBm");
                readingCount.setText(good+" valid / "+count+" reads  ·  "+(elapsed/1000)+"s");
                append(Core.csv("ble_sample",activeSession,utc(),activeLabel,"",bleDistance,Long.toString(elapsed),requested==0?"None":Core.phy(requested),
                    Core.phy(tx),Core.phy(rx),rssi==null?"":rssi.toString(),Integer.toString(readStatus),""));
            }
        });
        root=stack();root.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=35){
            root.setOnApplyWindowInsetsListener((view,insets)->{
                android.graphics.Insets x=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                view.setPadding(x.left,x.top,x.right,x.bottom);return WindowInsets.CONSUMED;
            });
        }
        setContentView(root);
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        showTab(0);root.requestApplyInsets();
    }
    boolean busy(){return audio.active()||ble.active()||reviewOpen;}
    void lock(){
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        for(int i=0;i<nav.getChildCount();i++)nav.getChildAt(i).setEnabled(false);
    }
    void unlock(){
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        for(int i=0;i<nav.getChildCount();i++)nav.getChildAt(i).setEnabled(true);
        if(tab==0){
            controls.setVisibility(View.VISIBLE);run.setText("Start audio test");run.setEnabled(true);run.setText(outputs.isEmpty()?"Connect Bluetooth audio":"Start audio test");
        }
    }
    void showTab(int n){
        if(busy())return;
        tab=n;scroll.removeAllViews();body=stack();body.setPadding(dp(18),dp(16),dp(18),dp(28));scroll.addView(body);
        LinearLayout head=row();
        TextView brand=text("RangeLab",24,INK,true);
        TextView badge=text("●  OFFLINE",11,GREEN,true);badge.setGravity(Gravity.END);
        head.addView(brand,new LinearLayout.LayoutParams(0,-2,1));head.addView(badge);add(body,head,0);
        nav=row();
        String[] labels={"Audio walk","BLE lab","Logbook"};
        for(int i=0;i<labels.length;i++){
            final int index=i;Button btn=button(labels[i],i==n?GREEN:0xffe2e9df,i==n?WHITE:INK,()->showTab(index));
            LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,-2,1);q.rightMargin=dp(i==2?0:5);nav.addView(btn,q);
        }
        add(body,nav,18);
        if(n==0)buildAudio();else if(n==1)buildBle();else buildLogs();
        TextView footer=text("Kamran Khan  /  v0.4.0  ·  Range research",12,MUTED,false);add(body,footer,22);
        scroll.post(()->scroll.scrollTo(0,0));
    }
    void heading(String title,String desc){add(body,text(title,30,INK,true),24);add(body,text(desc,16,MUTED,false),8);}
    LinearLayout deck(String initial,String readout,String sub){
        LinearLayout card=panel(DARK,0);add(body,card,18);
        status=text(initial,14,0xffc2dfd0,true);add(card,status,0);
        primary=text(readout,48,WHITE,true);add(card,primary,16);
        detail=text(sub,14,0xffc1ded0,false);add(card,detail,7);
        return card;
    }
    void buildAudio(){
        heading("How far can you hear?","Pair earbuds or a speaker. Test near the phone first, then at measured distances.");
        LinearLayout d=deck("READY","01:00","Four-second repeating chime");
        run=button("Start audio test",LIME,DARK,()->{if(audio.active())audio.stop("Stopped by listener");else startAudio();});add(d,run,18);
        controls=panel(WHITE,LINE);add(body,controls,14);
        two(controls,button("Find & pair",GREEN,WHITE,pairing::launch),button("Pairing help",0xffe6eee4,GREEN,this::connectHelp));
        label(controls,"Connected media output");output=choices(new String[]{});add(controls,output,0);
        add(controls,button("Refresh outputs",0xffe6eee4,GREEN,this::refreshAudio),8);
        add(controls,button("Bluetooth settings",0xffe6eee4,GREEN,this::bluetoothSettings),8);
        label(controls,"Duration");time=choices(durations);time.setSelection(1);
        time.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> parent,View view,int i,long id){if(tab==0&&parent==time&&!audio.active()&&!reviewOpen)primary.setText(Core.clock(lengths[i]));}
            public void onNothingSelected(AdapterView<?> p){}
        });
        add(controls,time,0);
        label(controls,"Phone position");position=choices(positions);add(controls,position,0);
        hint(controls,"Pair in Android Bluetooth settings. Keep the phone app open at a comfortable low volume. The app checks the output route; only your ears can verify the audio.");
        LinearLayout guide=panel(0xffe7efe3,0);add(body,guide,14);
        add(guide,text("Field test",18,INK,true),0);
        hint(guide,"Try 1, 3, 5, 10 and 15 m on a safe path. Use smaller steps near the first interruption. Leave your phone in place. Listen near the phone first, then walk to a marker and return. Record the nearest interruption or farthest clear marker. Repeat three times.");
        refreshAudio();
    }
    void refreshAudio(){
        if(tab!=0||audio.active()||reviewOpen)return;
        int previous=output.getSelectedItemPosition();
        int keep=previous>=0&&previous<outputs.size()?outputs.get(previous).getId():-1;
        outputs.clear();
        ArrayList<String> names=new ArrayList<>();
        for(AudioDeviceInfo d:manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
            String kind=AudioProbe.type(d);
            if(!kind.isEmpty()){outputs.add(d);names.add(d.getProductName()+" · "+kind);}
        }
        setOptions(output,names.isEmpty()?Collections.singletonList("No Bluetooth audio output"):names);
        for(int i=0;i<outputs.size();i++)if(outputs.get(i).getId()==keep)output.setSelection(i);
        status.setText(outputs.isEmpty()?"No audio output. Use Find & pair below, then enable Media audio.":outputs.size()==1?"Audio output: "+outputs.get(0).getProductName():"Choose a device below");
        run.setEnabled(true);run.setText(outputs.isEmpty()?"Connect Bluetooth audio":"Start audio test");
    }
    void startAudio(){
        if(reviewOpen)return;
        if(outputs.isEmpty()){bluetoothSettings();return;}
        if(manager.getStreamVolume(AudioManager.STREAM_MUSIC)==0){status.setText("Media volume is muted. Raise it slightly and tap Start again.");return;}
        int idx=output.getSelectedItemPosition();if(idx<0||idx>=outputs.size())return;
        planned=lengths[time.getSelectedItemPosition()];activeSession=session();
        activePosition=positions[position.getSelectedItemPosition()];audioRoute="";
        activeLabel=outputs.get(idx).getProductName().toString();
        if(activeLabel.length()>80)activeLabel=activeLabel.substring(0,80);
        controls.setVisibility(View.GONE);status.setText("Confirming Bluetooth route…");run.setEnabled(false);lock();
        audio.begin(outputs.get(idx),planned);
    }
    ScrollView wrap(View child){ScrollView v=new ScrollView(this);v.addView(child);return v;}
    void recordAudio(String reason,int elapsed){
        reviewOpen=true;lock();run.setEnabled(false);
        LinearLayout fields=stack();pad(fields,18);
        add(fields,text(reason+" · "+(elapsed/1000)+" seconds",15,INK,false),0);
        hint(fields,"Use a real distance marker. If playback came from the phone or a call interrupted it, discard this test.");
        label(fields,"Listening result");
        boolean clean=reason.equals("Stopped by listener")||reason.equals("Timer finished");
        String[] values=clean?new String[]{"Clear to farthest marker","First audible skip","Audio cut out"}:new String[]{"First audible skip","Audio cut out","Invalid test"};
        Spinner observed=choices(values);add(fields,observed,0);
        label(fields,"Distance in metres");
        EditText metres=new EditText(this);metres.setSingleLine(true);metres.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);metres.setHint("e.g. 20");add(fields,metres,0);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Record measured result").setView(wrap(fields))
          .setNegativeButton("Discard",(d,w)->{reviewOpen=false;unlock();refreshAudio();})
          .setPositiveButton("Save",null).setCancelable(false).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(btn->{
            double distance;try{distance=Double.parseDouble(metres.getText().toString().trim().replace(',','.'));}catch(Exception e){distance=-1;}
            if(!Core.validDistance(distance)){metres.setError("Enter a measured distance from 0 to 10000 m.");return;}
            String result=values[observed.getSelectedItemPosition()];
            if(!append(Core.csv("audio",activeSession,utc(),activeLabel,activePosition,Double.toString(distance),Integer.toString(elapsed),"","","","",reason+" · "+audioRoute,result)))return;
            reviewOpen=false;dialog.dismiss();unlock();refreshAudio();showTab(2);
        }));
        dialog.show();
    }
    boolean permission(){return Build.VERSION.SDK_INT<31||checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;}
    void buildBle(){
        heading("BLE data link","For sensors and BLE data. Earbuds and speakers use Audio walk.");
        add(body,button("Use Audio walk for sound",0xffe2e9df,GREEN,()->{if(ble.active())ble.close("Switched to audio");showTab(0);}),10);
        LinearLayout d=deck("DISCONNECTED","—","TX Unknown     RX Unknown");
        readingCount=text("0 valid / 0 reads",14,0xffc2dfd0,false);add(d,readingCount,10);
        run=button("Connect data link",LIME,DARK,()->{if(ble.active())ble.close("Stopped by user");else startBle();});add(d,run,12);
        LinearLayout p=panel(WHITE,LINE);add(body,p,14);add(p,text("Experiment setup",20,INK,true),0);
        cap=text("",14,MUTED,false);add(p,cap,10);peer=choices(new String[]{"No device"});add(p,peer,8);
        add(p,button("Refresh / allow Bluetooth access",0xffe6eee4,GREEN,()->{
            if(ble.active())return;
            if(!permission()&&Build.VERSION.SDK_INT>=31)requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},12);else inventory();
        }),8);
        settings=button("Bluetooth settings",0xffe6eee4,GREEN,this::bluetoothSettings);add(p,settings,8);
        label(p,"Measured distance in metres (optional)");marker=new EditText(this);marker.setSingleLine(true);marker.setHint("e.g. 10");
        marker.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);add(p,marker,0);
        label(p,"Device label for your records");deviceLabel=new EditText(this);deviceLabel.setSingleLine(true);deviceLabel.setHint("e.g. Sensor A");add(p,deviceLabel,0);
        base=button("Request 1M",0xffe5eee3,GREEN,()->ble.prefer(1));
        coded=button("Request Coded",GREEN,WHITE,()->ble.prefer(3));two(p,base,coded);
        base.setEnabled(false);coded.setEnabled(false);base.setAlpha(.45f);coded.setAlpha(.45f);
        adaptive=new Switch(this);adaptive.setText("Adaptive long-range BLE");adaptive.setTextSize(15);adaptive.setTextColor(INK);
        adaptive.setMinHeight(dp(48));adaptive.setEnabled(false);
        adaptive.setOnCheckedChangeListener((v,checked)->{if(!syncingAdaptive)ble.setAdaptive(checked);});
        add(p,adaptive,12);
        hint(p,"Optional automatic mode requests Coded after three weak readings (−80 dBm or lower). Five strong readings (−62 dBm or higher) may return to 1M. Requests are at least 30 seconds apart. Turn it off to compare fixed modes.");
        hint(p,"The controller may refuse a PHY request. Check both TX and RX, and compare successful RSSI reads at the same distance. Coded readback does not establish S=8. RSSI is not distance.");
        inventory();
    }
    void inventory(){
        if(tab!=1||ble.active())return;
        int prior=peer.getSelectedItemPosition();
        BluetoothDevice selected=prior>=0&&prior<peers.size()?peers.get(prior):null;
        peers.clear();supportsCoded=false;ArrayList<String> names=new ArrayList<>();String message;
        if(!permission())message="Grant Nearby devices access to list already paired BLE devices.";
        else{
            try{
                BluetoothManager bm=getSystemService(BluetoothManager.class);BluetoothAdapter adapter=bm==null?null:bm.getAdapter();
                if(adapter==null||!adapter.isEnabled())message="Turn on Bluetooth and pair a BLE device in Android settings.";
                else{
                    supportsCoded=adapter.isLeCodedPhySupported();
                    for(BluetoothDevice d:adapter.getBondedDevices()){
                        if(d.getType()!=BluetoothDevice.DEVICE_TYPE_LE&&d.getType()!=BluetoothDevice.DEVICE_TYPE_DUAL)continue;
                        peers.add(d);names.add((d.getName()==null?"Paired device":d.getName())+" · "+peers.size());
                    }
                    message=peers.isEmpty()?"No paired BLE devices. For earbuds and speakers use Audio walk.":supportsCoded?"Phone supports Coded PHY. Peer capability remains unknown.":"Phone does not report Coded PHY support.";
                }
            }catch(RuntimeException e){message="Unable to list paired devices.";}
        }
        setOptions(peer,names.isEmpty()?Collections.singletonList("No available device"):names);cap.setText(message);run.setEnabled(true);
        if(selected!=null&&peers.contains(selected))peer.setSelection(peers.indexOf(selected));
        run.setText(!permission()?"Allow Nearby devices":peers.isEmpty()?"Open Bluetooth settings":"Connect data link");
        status.setText(peers.isEmpty()?message:"Select a paired BLE device below, then connect.");
    }
    @Override public void onRequestPermissionsResult(int request,String[] names,int[] results){super.onRequestPermissionsResult(request,names,results);if(request==41){pairing.scan();return;}if(request==12&&tab==1){inventory();if(!permission())status.setText("Allow Nearby devices in Settings > Apps > RangeLab > Permissions.");}}
    void startBle(){startBle(false);}
    void startBle(boolean confirmedData){
        if(!permission()){requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},12);return;}
        if(peers.isEmpty()){bluetoothSettings();return;}
        String mark=marker.getText().toString().trim().replace(',','.');
        bleDistance="";
        if(!mark.isEmpty()){
            double distance;try{distance=Double.parseDouble(mark);}catch(Exception e){distance=-1;}
            if(!Core.validDistance(distance)){marker.requestFocus();marker.setError("Enter 0 to 10000 m or leave blank.");return;}
            bleDistance=Double.toString(distance);
        }
        int idx=peer.getSelectedItemPosition();if(idx<0||idx>=peers.size())return;
        BluetoothDevice target=peers.get(idx);
        if(!confirmedData){
            try{
                BluetoothClass cls=target.getBluetoothClass();
                if(RangeSummary.audioHint(target.getName(),cls!=null&&cls.getMajorDeviceClass()==BluetoothClass.Device.Major.AUDIO_VIDEO)){
                    new AlertDialog.Builder(this).setTitle("Trying to hear audio?")
                        .setMessage("Audio walk tests your headphones or speaker. A BLE data request may time out even while music works.")
                        .setPositiveButton("Audio walk",(dlg,w)->showTab(0))
                        .setNegativeButton("Data only",(dlg,w)->{
                            int current=peer.getSelectedItemPosition();
                            if(tab==1&&!busy()&&current>=0&&current<peers.size()&&target.equals(peers.get(current)))startBle(true);
                        }).show();
                    return;
                }
            }catch(RuntimeException ex){inventory();return;}
        }
        activeSession=session();
        activeLabel=deviceLabel.getText().toString().trim();if(activeLabel.isEmpty())activeLabel="Device "+(idx+1);
        // Label limit bounds local storage and avoids line breaks in exports.
        if(activeLabel.length()>80)activeLabel=activeLabel.substring(0,80);
        activeLabel=activeLabel.replace('\r',' ').replace('\n',' ');
        count=good=0;readingCount.setText("0 valid / 0 reads");primary.setText("—");lock();
        bleRecording=true;
        if(!append(Core.csv("ble_start",activeSession,utc(),activeLabel,"",bleDistance,"","","","","","started",""))){
            bleRecording=false;unlock();return;
        }
        ble.open(peers.get(idx),supportsCoded);
    }
    boolean append(String line){
        File file=new File(getFilesDir(),logName);
        try(FileOutputStream out=new FileOutputStream(file,true)){
            if(file.length()==0)out.write(HEADER.getBytes(StandardCharsets.UTF_8));
            out.write(line.getBytes(StandardCharsets.UTF_8));
            return true;
        }catch(IOException e){Toast.makeText(this,"Unable to save the measurement.",Toast.LENGTH_LONG).show();return false;}
    }
    void buildLogs(){
        heading("Field log","Measurements stay on this phone. Export CSV to compare trials or share the research results.");
        LinearLayout p=panel(WHITE,LINE);add(body,p,14);
        add(p,text("Recorded measurements",20,INK,true),0);
        File file=new File(getFilesDir(),logName);
        history=text("",15,INK,false);add(p,history,12);
        int rows=0,walks=0,reads=0,runs=0;
        RangeSummary ranges=new RangeSummary();
        ArrayDeque<String> recent=new ArrayDeque<>();String lastBle=null;
        if(file.isFile()){
            try(BufferedReader r=new BufferedReader(new FileReader(file))){
                r.readLine();String line;
                while((line=r.readLine())!=null){
                    rows++;
                    if(line.startsWith("\"audio\",")){walks++;ranges.add(parse(line));recent.add(line);if(recent.size()>5)recent.remove();}
                    else if(line.startsWith("\"ble_sample\",")){reads++;lastBle=line;}
                    else if(line.startsWith("\"ble_start\","))runs++;
                }
            }catch(IOException e){Toast.makeText(this,"Failed to read the full log.",Toast.LENGTH_LONG).show();}
        }
        history.setText(walks+" audio tests  ·  "+runs+" BLE sessions\n"+reads+" RSSI readings");
        add(p,text("Audio range",18,GREEN,true),16);
        List<String> evidence=ranges.results();
        if(evidence.isEmpty())hint(p,"Save your first Audio walk result. Distances come from your own measured markers.");
        else{
            hint(p,"Grouped by output name and phone position. Tested markers only, not a guaranteed maximum.");
            for(String group:evidence)add(p,text(group,15,INK,false),12);
        }
        if(lastBle!=null){
            List<String> c=parse(lastBle);
            if(c.size()==13)add(p,text("Latest BLE: "+c.get(3)+" / "+(c.get(10).isEmpty()?"No reading":c.get(10)+" dBm")+" / TX "+c.get(8)+" / RX "+c.get(9),15,INK,true),12);
        }
        if(!recent.isEmpty()){
            add(p,text("Latest audio entries",15,INK,true),16);
            for(String line:recent){
                List<String> c=parse(line);
                if(c.size()==13){TextView t=text(c.get(5)+" m  ·  "+c.get(12)+"\n"+c.get(4)+" | "+c.get(11),14,MUTED,false);add(p,t,10);}
            }
        }else hint(p,"No audio observations yet. Start with a nearby marker and repeat the same setup.");
        export=button("Export CSV",GREEN,WHITE,this::saveCsv);add(p,export,18);export.setEnabled(rows>0);export.setAlpha(rows>0?1f:.5f);if(rows==0)hint(p,"Save an audio test or connect a BLE device to enable export.");
        hint(p,"When changing device pairs, use separate labels and record your phone model and accessory firmware with the exported data.");
    }
    static List<String> parse(String line){
        ArrayList<String> result=new ArrayList<>();StringBuilder b=new StringBuilder();boolean quoting=false;
        for(int i=0;i<line.length();i++){char ch=line.charAt(i);
            if(ch=='"'){if(quoting&&i+1<line.length()&&line.charAt(i+1)=='"'){b.append('"');i++;}else quoting=!quoting;}
            else if(ch==','&&!quoting){result.add(b.toString());b.setLength(0);}else b.append(ch);
        }
        result.add(b.toString());return result;
    }
    void saveCsv(){
        try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/csv")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"RangeLab-results.csv"),71);}
        catch(RuntimeException e){Toast.makeText(this,"No document picker available.",Toast.LENGTH_LONG).show();}
    }
    @Override protected void onActivityResult(int request,int result,Intent intent){
        super.onActivityResult(request,result,intent);
        if(request!=71||result!=RESULT_OK||intent==null||intent.getData()==null)return;
        android.net.Uri destination=intent.getData();
        new Thread(()->{
            boolean ok=true;
            try(InputStream in=new FileInputStream(new File(getFilesDir(),logName));OutputStream out=getContentResolver().openOutputStream(destination,"wt")){
                if(out==null)throw new IOException("No output stream");
                byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
            }catch(Exception e){ok=false;}
            final boolean success=ok;runOnUiThread(()->Toast.makeText(this,success?"CSV exported.":"CSV export failed.",Toast.LENGTH_LONG).show());
        },"CSV-export").start();
    }
    @Override protected void onPause(){
        pairing.pause();
        if(watching){watching=false;manager.unregisterAudioDeviceCallback(devices);}
        if(audio!=null&&audio.active())audio.stop("App left foreground");
        if(ble!=null&&ble.active())ble.close("App left foreground");
        super.onPause();
    }
    @Override protected void onDestroy(){
        if(audio!=null)audio.release();if(ble!=null&&ble.active())ble.close("App closed");main.removeCallbacksAndMessages(null);super.onDestroy();
    }
}
