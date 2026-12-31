package com.inkbound.diary;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;

/** The cover uses a solid background and independently animated text. */
final class OpeningScene {
    private final Typeface typeface;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final InkDust dust=new InkDust();
    private final float density;
    private long began=SystemClock.uptimeMillis(),opened;
    private boolean pageSound;
    private static final long DISSOLVE_MS=1000,TURN_MS=2531;
    OpeningScene(Context context,Typeface face){
        typeface=face;dust.color(0xffedc786);density=context.getResources().getDisplayMetrics().density;
    }
    boolean opening(){return opened!=0;}
    boolean begin(int width,int height){
        if(opened!=0)return false;
        Bitmap layer=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        text(new Canvas(layer),width,height,1);dust.capture(layer,density,1);layer.recycle();opened=SystemClock.uptimeMillis();return true;
    }
    /** Return true after the last page fold is gone. */
    boolean draw(Canvas c,int w,int h,long now,DiaryAudio audio){
        float elapsed=opened==0?0:now-opened;
        if(elapsed>DISSOLVE_MS&&!pageSound){pageSound=true;audio.page();}
        float turn=Math.max(0,Math.min(1,(elapsed-DISSOLVE_MS)/TURN_MS));
        if(turn>=1)return true;
        // Fold starts at the right edge; the guide is already painted underneath.
        float eased=turn*turn*(3-2*turn),edge=w*(1-eased);
        c.save();c.clipRect(0,0,edge,h);paint.setAlpha(255);
        c.drawColor(0xff101b2b);
        if(turn==0){
            float appear=Math.min(1,Math.max(0,(now-began-250)/1700f));
            float alpha=opened==0?appear:(float)Math.pow(Math.max(0,1-elapsed/DISSOLVE_MS),2);
            text(c,w,h,alpha);
            if(opened!=0)dust.draw(c,Math.min(1,elapsed/DISSOLVE_MS));
        }
        c.restore();
        if(turn>0){
            float fold=(float)Math.sin(Math.PI*turn)*w*.19f;
            Path back=new Path();back.moveTo(edge,0);back.cubicTo(edge-fold*.25f,h*.28f,edge-fold*.25f,h*.72f,edge,h);
            back.lineTo(edge-fold,h*.94f);back.quadTo(edge-fold*1.38f,h*.5f,edge-fold,h*.06f);back.close();
            paint.setShader(new LinearGradient(edge-fold,0,edge,0,new int[]{0xffaf8a52,0xffead2a3,0xffffedc9},null,Shader.TileMode.CLAMP));c.drawPath(back,paint);paint.setShader(null);
            paint.setShader(new LinearGradient(edge,0,edge+Math.max(2,fold*.5f),0,0x80332417,0x00332417,Shader.TileMode.CLAMP));c.drawRect(edge,0,edge+fold*.5f,h,paint);paint.setShader(null);
        }
        return false;
    }
    private void text(Canvas c,int w,int h,float opacity){
        paint.setTypeface(typeface);paint.setColor(0xfff6dfae);paint.setAlpha((int)(255*opacity));paint.setTextAlign(Paint.Align.CENTER);
        // All coordinates follow the approved 853 × 1844 composition.
        paint.setTextSize(w*.215f);c.drawText("墨契",w*.5f,h*.183f,paint);
        paint.setTextSize(w*.064f);c.drawText("无昼书库",w*.5f,h*.251f,paint);
        paint.setTextSize(w*.045f);c.drawText("有些门，只为落笔的人开启。",w*.5f,h*.816f,paint);
        c.drawText("书页那端，有个声音等你很久。",w*.5f,h*.849f,paint);
        paint.setColor(0xffedbe7c);paint.setAlpha((int)(255*opacity));paint.setTextSize(w*.070f);c.drawText("开启此书",w*.5f,h*.926f,paint);
        paint.setAlpha((int)(155*opacity));paint.setTextSize(w*.028f);c.drawText("仅供娱乐，AI回答不一定真实",w*.5f,h*.959f,paint);
        paint.setTextAlign(Paint.Align.LEFT);paint.setAlpha(255);
    }
    void shiftTime(long paused){began+=paused;if(opened!=0)opened+=paused;}
}
