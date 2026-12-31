package com.inkbound.diary;

import android.content.Context;
import android.media.*;
import android.os.*;

/** Local sound, tied to visual pen progress and Activity lifetime, never to network arrival timing. */
final class DiaryAudio {
    private final Context context;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final AudioManager manager;
    private final boolean available;
    private MediaPlayer music,page;
    private MediaPlayer[] pens=new MediaPlayer[2];
    private int primary;
    private long crossfadeStart;
    private boolean resumed,focused=true,cover,writing,closed,resumePage;
    private float musicLevel,penLevel;
    private final AudioManager.OnAudioFocusChangeListener focus=change->{
        focused=change==AudioManager.AUDIOFOCUS_GAIN;
        if(!focused)pausePlayers();else if(resumed)restartTick();
    };
    private void restartTick(){handler.removeCallbacks(tick);tick.run();}
    DiaryAudio(Context context){
        this.context=context;
        manager=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
        String[] files=null;
        try{files=context.getAssets().list("audio");}catch(java.io.IOException ignored){}
        available=files!=null && java.util.Arrays.asList(files).containsAll(
                java.util.Arrays.asList("background.m4a","page.m4a","writing.m4a"));
    }
    private MediaPlayer load(String file){
        try(android.content.res.AssetFileDescriptor fd=context.getAssets().openFd("audio/"+file)){
            MediaPlayer player=new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());player.prepare();player.setVolume(0,0);return player;
        }catch(Exception e){android.util.Log.w("InkboundAudio","Unable to prepare "+file,e);return null;}
    }
    void resume(){if(closed||!available)return;resumed=true;focused=manager.requestAudioFocus(focus,AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;handler.removeCallbacks(tick);tick.run();}
    void pause(){if(!available)return;resumed=false;handler.removeCallbacks(tick);pausePlayers();manager.abandonAudioFocus(focus);}
    private void pausePlayers(){resumePage=resumePage||(page!=null&&page.isPlaying());if(music!=null&&music.isPlaying())music.pause();if(page!=null&&page.isPlaying())page.pause();for(MediaPlayer p:pens)if(p!=null&&p.isPlaying())p.pause();}
    void cover(boolean active){cover=active;}
    void writing(boolean active){writing=active;}
    void page(){
        if(!resumed||!focused)return;
        if(page==null)page=load("page.m4a");
        if(page!=null){page.seekTo(0);page.setVolume(.65f,.65f);page.start();}
    }
    boolean isWritingAudible(){return penLevel>.03f&&resumed&&focused&&pens[primary]!=null&&pens[primary].isPlaying();}
    boolean isMusicPlaying(){return music!=null&&music.isPlaying();}
    boolean isPagePlaying(){return page!=null&&page.isPlaying();}
    private final Runnable tick=new Runnable(){public void run(){
        if(closed||!resumed||!focused)return;
        if(resumePage&&page!=null){page.start();resumePage=false;}
        if(cover&&music==null){music=load("background.m4a");if(music!=null)music.setLooping(true);}
        float target=cover?.42f:0;musicLevel=approach(musicLevel,target,.016f);
        if(music!=null){music.setVolume(musicLevel,musicLevel);if(musicLevel>0&&!music.isPlaying())music.start();if(musicLevel==0&&music.isPlaying())music.pause();}
        if(writing&&pens[0]==null){pens[0]=load("writing.m4a");pens[1]=load("writing.m4a");}
        penLevel=approach(penLevel,writing?.50f:0,writing?.10f:.17f);
        MediaPlayer a=pens[primary],b=pens[1-primary];
        if(a!=null&&b!=null){
            if(penLevel==0){if(a.isPlaying())a.pause();if(b.isPlaying())b.pause();crossfadeStart=0;}
            else {
                if(!a.isPlaying()){if(a.getCurrentPosition()>=a.getDuration()-30)a.seekTo(0);a.start();}
                if(crossfadeStart==0&&a.getDuration()-a.getCurrentPosition()<360){b.seekTo(0);b.setVolume(0,0);b.start();crossfadeStart=SystemClock.uptimeMillis();}
                float blend=crossfadeStart==0?0:Math.min(1,(SystemClock.uptimeMillis()-crossfadeStart)/320f);
                a.setVolume(penLevel*(1-blend),penLevel*(1-blend));b.setVolume(penLevel*blend,penLevel*blend);
                if(blend>=1){a.pause();a.seekTo(0);primary=1-primary;crossfadeStart=0;}
            }
        }
        handler.postDelayed(this,40);
    }};
    private static float approach(float value,float target,float step){return value<target?Math.min(target,value+step):Math.max(target,value-step);}
    void close(){closed=true;pause();if(music!=null)music.release();if(page!=null)page.release();for(MediaPlayer p:pens)if(p!=null)p.release();}
}
