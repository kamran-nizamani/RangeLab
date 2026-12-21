package me.kamrandev.rangelab;

import android.media.*;
import android.os.*;

final class AudioProbe {
    interface Listener {
        void playing(String route);
        void tick(int seconds);
        void ended(String reason,int elapsed);
        void error(String description);
    }
    final AudioManager manager;
    final Listener listener;
    final Handler timer=new Handler(Looper.getMainLooper());
    AudioTrack track;
    AudioFocusRequest focus;
    int output, planned;
    long start, prepared;
    boolean confirmed;
    AudioProbe(AudioManager manager,Listener listener){this.manager=manager;this.listener=listener;}
    boolean active(){return track!=null;}
    static String type(AudioDeviceInfo d){
        if(d==null)return "";
        switch(d.getType()){
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:return "Classic A2DP";
            case AudioDeviceInfo.TYPE_BLE_HEADSET:return "LE headset";
            case AudioDeviceInfo.TYPE_BLE_SPEAKER:return "LE speaker";
            default:return "";
        }
    }
    void begin(AudioDeviceInfo selected,int seconds){
        if(active())return;
        if(type(selected).isEmpty()||seconds<30||seconds>600){listener.error("Select a connected Bluetooth media output.");return;}
        output=selected.getId();planned=seconds;confirmed=false;
        try{
            AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs).setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener(c->{if(c<0&&active())stop("Audio focus lost");},timer).build();
            if(manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){fail("Other audio is active. Try again.");return;}
            short[] pcm=Core.chime();
            AudioFormat format=new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(Core.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build();
            track=new AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.length*2).build();
            // Some vendors reject explicit routing even when the correct output is active.
            // Keep the track muted until Android confirms the exact device ID.
            try{track.setPreferredDevice(selected);}catch(UnsupportedOperationException ignored){}
            if(track.write(pcm,0,pcm.length)!=pcm.length
                ||track.setLoopPoints(0,pcm.length,-1)!=AudioTrack.SUCCESS
                ||track.setVolume(0)!=AudioTrack.SUCCESS){fail("Unable to prepare Bluetooth playback.");return;}
            prepared=SystemClock.elapsedRealtime();
            track.play();timer.postDelayed(this::inspect,75);
        }catch(RuntimeException ex){fail("Audio setup failed. Refresh your paired output.");}
    }
    private void inspect(){
        if(!active())return;
        try{
            AudioDeviceInfo routed=track.getRoutedDevice();
            boolean match=routed!=null&&routed.getId()==output&&!type(routed).isEmpty();
            long now=SystemClock.elapsedRealtime();
            if(!confirmed){
                if(match){
                    confirmed=true;start=now;
                    if(track.setVolume(1f)!=AudioTrack.SUCCESS){fail("Could not start playback.");return;}
                    listener.playing(type(routed));
                }else if(now-prepared>=6000){fail("Select this device in Android Media output, enable Media audio, then retry.");return;}
            }else{
                if(!match){stop("Output route changed");return;}
                if(now-start>=planned*1000L){stop("Timer finished");return;}
                listener.tick(Math.max(0,planned-(int)((now-start)/1000)));
            }
            if(active())timer.postDelayed(this::inspect,100);
        }catch(RuntimeException ex){stop("Audio route error");}
    }
    void stop(String reason){
        if(!active())return;
        int ms=confirmed?(int)Math.min(planned*1000L,SystemClock.elapsedRealtime()-start):0;
        release();
        if(ms>=800)listener.ended(reason,ms);
        else listener.error("No usable playback interval. Reconnect and try again.");
    }
    void fail(String text){release();listener.error(text);}
    void release(){
        timer.removeCallbacksAndMessages(null);
        if(track!=null){
            try{track.setVolume(0);track.stop();}catch(RuntimeException ignored){}
            track.release();track=null;
        }
        if(focus!=null){manager.abandonAudioFocusRequest(focus);focus=null;}
        confirmed=false;
    }
}
