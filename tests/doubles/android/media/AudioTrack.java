package android.media;
public class AudioTrack{
    public static final int MODE_STATIC=0,SUCCESS=0;
    public static boolean acceptPreference=true;
    public static AudioTrack last;
    public static AudioDeviceInfo route;
    public float volume=-1;
    public boolean released,playing;
    public static class Builder{
        public Builder setAudioAttributes(AudioAttributes a){return this;}
        public Builder setAudioFormat(AudioFormat f){return this;}
        public Builder setTransferMode(int m){return this;}
        public Builder setBufferSizeInBytes(int b){return this;}
        public AudioTrack build(){return last=new AudioTrack();}
    }
    public boolean setPreferredDevice(AudioDeviceInfo d){return acceptPreference;}
    public int write(short[] p,int off,int count){return count;}
    public int setLoopPoints(int start,int end,int loops){return SUCCESS;}
    public int setVolume(float v){volume=v;return SUCCESS;}
    public void play(){playing=true;}
    public AudioDeviceInfo getRoutedDevice(){return route;}
    public void stop(){playing=false;}
    public void release(){released=true;}
}
