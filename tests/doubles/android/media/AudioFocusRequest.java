package android.media;
import android.os.Handler;
public class AudioFocusRequest{
    AudioManager.OnAudioFocusChangeListener listener;
    public static class Builder{
        final AudioFocusRequest r=new AudioFocusRequest();
        public Builder(int gain){}
        public Builder setAudioAttributes(AudioAttributes attrs){return this;}
        public Builder setWillPauseWhenDucked(boolean b){return this;}
        public Builder setOnAudioFocusChangeListener(AudioManager.OnAudioFocusChangeListener listener,Handler h){r.listener=listener;return this;}
        public AudioFocusRequest build(){return r;}
    }
}
