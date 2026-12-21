package me.kamrandev.rangelab;
import android.bluetooth.*;
import android.media.*;
import android.content.Context;
import android.os.Handler;
import java.nio.*;
import java.nio.file.*;
public final class Checks {
    static int count;
    static void expect(boolean b,String m){if(!b)throw new AssertionError(m);++count;}
    static final class State implements BleProbe.Listener{
        String message;boolean active,connected,busy;Integer signal;int tx,rx;
        public void state(boolean a,boolean c,boolean b,int r,int t,int x,String m){active=a;connected=c;busy=b;message=m;tx=t;rx=x;}
        public void sample(long time,int req,int t,int x,Integer rssi,int status){signal=rssi;}
    }
    public static void main(String[] args)throws Exception{
        expect(RangeSummary.audioHint("AirPods Pro",false),"recognize earbuds");
        expect(RangeSummary.audioHint("BT-12",true),"generic audio class");
        expect(!RangeSummary.audioHint("Sensor",false),"data device");
        expect(!RangeSummary.audioHint(null,false),"unknown device");
        RangeSummary ranges=new RangeSummary();
        java.util.List<String> row=java.util.Arrays.asList("audio","id","123","Buds","Table","9","","","","","","","Invalid test");
        ranges.add(row);expect(ranges.results().isEmpty(),"invalid test excluded");
        row.set(12,"Clear to farthest marker");ranges.add(row);
        expect(ranges.results().get(0).contains("Farthest clear: 9 m"),"observed clear");
        expect(ranges.results().get(0).contains("skip: none yet"),"one trial is not three");
        ranges.add(row);ranges.add(row);
        expect(ranges.results().get(0).contains("skip: 9 m"),"three clear trials");
        row.set(5,"10.5");row.set(12,"First audible skip");ranges.add(row);
        expect(ranges.results().get(0).contains("cut: 10.5 m"),"nearest dropout");
        row.set(5,"7");row.set(12,"Audio cut out");ranges.add(row);
        expect(ranges.results().get(0).contains("Mixed results")&&ranges.results().get(0).contains("skip: none yet"),"conflicting trial");
        row.set(4,"Wall");ranges.add(row);row.set(3,"Speaker");ranges.add(row);
        expect(ranges.results().size()==3,"group separately by output and position");
        row.set(3,"Ignored");row.set(5,"NaN");ranges.add(row);
        row.set(0,"ble_sample");row.set(5,"500");ranges.add(row);
        expect(ranges.results().size()==3,"do not derive metres from data samples");
        short[] pcm=Core.chime();
        expect(pcm.length==96000,"duration");expect(pcm[0]==0&&pcm[pcm.length-1]==0,"seam");
        int peak=0;ByteBuffer buf=ByteBuffer.allocate(pcm.length*2).order(ByteOrder.LITTLE_ENDIAN);
        for(short s:pcm){peak=Math.max(peak,Math.abs((int)s));buf.putShort(s);}
        expect(peak>2000&&peak<3300,"peak");
        Files.write(Paths.get(args[0]),buf.array());
        expect(Core.validDistance(500),"target");expect(Core.validDistance(0),"zero");
        expect(!Core.validDistance(-1)&&!Core.validDistance(Double.NaN)&&!Core.validDistance(Double.POSITIVE_INFINITY)&&!Core.validDistance(10001),"bounds");
        expect(Core.validRssi(-70)&&!Core.validRssi(127),"RSSI");
        expect(Core.phy(3).equals("Coded")&&Core.phy(0).equals("Unknown"),"PHY");
        expect(Core.confirmed(3,3,3)&&!Core.confirmed(3,3,1)&&!Core.confirmed(0,0,0),"readback");
        expect(Core.clock(600).equals("10:00"),"timer");
        expect(Core.csv("x,y","z\"w",null).equals("\"x,y\",\"z\"\"w\",\"\"\n"),"CSV");
        expect(Core.csv("=2+2","-60","\t@foo","a\nb").equals("\"'=2+2\",\"-60\",\"' @foo\",\"a b\"\n"),"CSV safe values");
        State state=new State();BleProbe link=new BleProbe(new Context(),state);BluetoothDevice dev=new BluetoothDevice();
        link.open(dev,true);BluetoothGatt first=dev.client;
        Handler.advance(18000);expect(first.closed&&!state.active,"connect timeout");
        link.open(dev,true);BluetoothGatt g=dev.client;
        first.connect();expect(g.reads==0,"stale callback");
        g.connect();expect(g.reads==1&&state.connected&&state.busy,"initial read");
        g.phy(1,1,0);expect(g.signals==1&&state.tx==1,"sample starts");
        link.prefer(3);expect(g.mask==0&&state.busy,"queued request");
        g.reply(-66);expect(state.signal==-66&&g.mask==4&&g.option==2,"coded request");
        g.updated(3,3,0);expect(g.reads==2&&state.busy,"read after update");
        g.phy(1,1,0);expect(state.message.contains("unmet"),"denied preference");
        g.reply(127);expect(state.signal==null,"missing measurement");
        Handler.advance(1999);expect(g.signals==2,"wait");
        Handler.advance(1);expect(g.signals==3,"next");
        g.reply(-77);link.prefer(3);g.updated(3,3,0);g.phy(3,3,0);
        expect(state.message.contains("S=8 not verified")&&state.tx==3&&state.rx==3,"coded readback no S8 guarantee");
        g.reply(-80);link.prefer(1);expect(g.mask==1&&g.option==0,"baseline request");
        Handler.advance(8000);expect(!g.closed&&state.active&&state.busy,"verify mode when update callback missing");
        Handler.advance(8000);expect(!g.closed&&g.signals==5&&!state.busy,"missing PHY still reads signal");
        g.reply(-71);expect(state.signal==-71&&state.tx==0,"signal without fake mode");link.close("done");
        link.open(dev,false);BluetoothGatt last=dev.client;last.connect();last.phy(1,1,0);last.reply(-72);
        link.prefer(3);expect(last.mask==0,"unsupported mode");
        last.refuse=true;Handler.advance(2000);expect(!last.closed,"temporary rejection");
        last.refuse=false;Handler.advance(1000);last.reply(-61);expect(state.signal==-61,"retry succeeds");
        last.refuse=true;Handler.advance(4000);expect(last.closed,"bounded retry");
        link.open(dev,true);g=dev.client;g.connect();g.phy(1,1,0);
        g.events.onConnectionStateChange(g,0,0);Handler.advance(20000);expect(g.closed&&!state.active&&g.signals==1,"disconnect cleanup");
        AdaptivePolicy fresh=new AdaptivePolicy();
        fresh.toggle(true);
        fresh.observe(-90,1,1,0);fresh.observe(-90,1,1,2000);
        expect(fresh.observe(-90,1,1,12000)==0 && fresh.weak==1,"ignore stale signal streak");
        fresh.observe(-90,1,1,14000);
        expect(fresh.observe(-90,2,1,16000)==0 && fresh.weak==1,"restart after PHY change");
        expect(fresh.observe(-90,2,1,18000)==0 && fresh.observe(-90,2,1,20000)==3,"fresh streak after change");
        AdaptivePolicy policy=new AdaptivePolicy();
        expect(policy.observe(-99,1,1,0)==0,"auto must be opted in");
        policy.toggle(true);
        expect(policy.observe(-80,1,1,100)==0&&policy.observe(-83,1,1,2100)==0,"weak hysteresis");
        expect(policy.observe(null,1,1,4100)==0&&policy.weak==0,"missing reading resets");
        expect(policy.observe(-82,1,1,6100)==0&&policy.observe(-90,1,1,8100)==0&&policy.observe(-84,1,1,10100)==3,"three valid weak samples");
        expect(policy.observe(-99,1,1,12000)==0,"cooldown");
        expect(policy.observe(-99,1,1,40100)==0&&policy.observe(-99,1,1,42100)==0&&policy.observe(-99,1,1,44100)==3,"retry after cooldown with fresh evidence");
        expect(policy.observe(-58,3,3,74100)==0&&policy.observe(-57,3,3,76100)==0&&policy.observe(-60,3,3,78100)==0&&policy.observe(-50,3,3,80100)==0&&policy.observe(-61,3,3,82100)==1,"five strong readings return to 1M");
        policy.toggle(false);expect(policy.observe(-95,1,1,120000)==0,"manual mode");
        policy.toggle(true);expect(policy.observe(-95,0,1,123000)==0,"unknown PHY");
        link.open(dev,true);g=dev.client;g.connect();g.phy(1,1,0);
        link.setAdaptive(true);g.reply(-88);Handler.advance(2000);g.reply(-88);Handler.advance(2000);g.reply(-88);
        expect(g.mask==4&&g.option==2&&link.policy.enabled,"adaptive issues real controller request");
        g.updated(3,3,0);g.phy(3,3,0);
        expect(state.message.contains("S=8 not verified"),"adaptive readback");
        link.close("manual stop");expect(!link.policy.enabled,"auto disabled on disconnect");
        link.open(dev,false);g=dev.client;g.connect();g.phy(1,1,0);link.setAdaptive(true);
        expect(!link.policy.enabled,"adaptive rejected on unsupported phone");link.close("test end");
        AudioManager manager=new AudioManager();
        AudioDeviceInfo headphones=new AudioDeviceInfo(7,8),speaker=new AudioDeviceInfo(8,2);
        final String[] result={""};final int[] time={-1},plays={0};
        AudioProbe audio=new AudioProbe(manager,new AudioProbe.Listener(){
            public void playing(String route){plays[0]++;}
            public void tick(int seconds){}
            public void ended(String reason,int elapsed){result[0]=reason;time[0]=elapsed;}
            public void error(String description){result[0]=description;}
        });
        AudioTrack.acceptPreference=false;AudioTrack.route=speaker;audio.begin(headphones,30);
        expect(AudioTrack.last.volume==0&&plays[0]==0,"muted pending route");
        Handler.advance(6100);expect(AudioTrack.last.released&&!audio.active()&&plays[0]==0,"wrong route rejected");
        AudioTrack.route=null;audio.begin(headphones,30);Handler.advance(3200);
        expect(audio.active()&&AudioTrack.last.volume==0,"wait muted on slow route");
        AudioTrack.route=headphones;Handler.advance(100);AudioTrack.acceptPreference=true;
        expect(plays[0]==1&&AudioTrack.last.volume==1,"verified route playback");
        Handler.advance(1000);AudioTrack.route=speaker;Handler.advance(100);
        expect(!audio.active()&&AudioTrack.last.volume==0&&result[0].equals("Output route changed"),"fallback stopped");
        AudioTrack.route=headphones;audio.begin(headphones,30);Handler.advance(30175);
        expect(result[0].equals("Timer finished")&&time[0]==30000&&!audio.active(),"auto timer");
        audio.begin(headphones,60);Handler.advance(1500);manager.lose();
        expect(result[0].equals("Audio focus lost")&&!audio.active(),"focus loss");
        manager.deny=true;audio.begin(headphones,30);expect(!audio.active()&&result[0].contains("Other audio"),"denied focus");
        expect(!AudioProbe.type(speaker).equals("Classic A2DP"),"speaker excluded");
        System.out.println(count+" core, BLE and audio checks passed (radio/audio callbacks simulated).");
    }
}
