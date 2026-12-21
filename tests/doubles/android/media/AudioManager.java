package android.media;
public class AudioManager{
    public static final int AUDIOFOCUS_GAIN_TRANSIENT=2,AUDIOFOCUS_REQUEST_GRANTED=1;
    public interface OnAudioFocusChangeListener{void onAudioFocusChange(int change);}
    public boolean deny;
    public int abandoned;
    public AudioFocusRequest request;
    public int requestAudioFocus(AudioFocusRequest f){request=f;return deny?0:1;}
    public int abandonAudioFocusRequest(AudioFocusRequest f){request=null;abandoned++;return 1;}
    public void lose(){request.listener.onAudioFocusChange(-1);}
}
