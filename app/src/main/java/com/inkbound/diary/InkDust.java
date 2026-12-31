package com.inkbound.diary;

import android.graphics.*;
import java.util.*;

/** Bounded particles sampled from actual ink pixels. Transient, never persisted. */
final class InkDust {
    private static final int MAX=1100;
    private int color=Color.rgb(66,50,34);
    void color(int value){color=value;}
    private final List<float[]> seeds=new ArrayList<>();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    void clear(){seeds.clear();}
    void capture(Bitmap transparent,float density,float renderScale){
        seeds.clear();Random random=new Random(1942);int step=Math.max(2,(int)(density*renderScale*2));int candidates=0;
        int[] row=new int[transparent.getWidth()];
        for(int y=0;y<transparent.getHeight();y+=step){transparent.getPixels(row,0,row.length,0,y,row.length,1);
            for(int x=0;x<row.length;x+=step){int alpha=Color.alpha(row[x]);if(alpha<45)continue;candidates++;
                float[] seed={x/renderScale,y/renderScale,(random.nextFloat()-.25f)*density*58,-(18+random.nextFloat()*55)*density,random.nextFloat()*6.28f,(.45f+random.nextFloat()*.9f)*density,alpha/255f};
                if(seeds.size()<MAX)seeds.add(seed);else {int j=random.nextInt(candidates);if(j<MAX)seeds.set(j,seed);}
            }
        }
    }
    void draw(Canvas c,float progress){
        if(progress<=0||progress>=1)return;float strength=(float)Math.sin(Math.PI*progress)*.62f;
        paint.setColor(color);paint.setStyle(Paint.Style.FILL);
        for(float[] s:seeds){float drift=progress*progress;paint.setAlpha((int)(180*strength*s[6]));float x=s[0]+s[2]*drift+(float)Math.sin(s[4]+progress*4)*progress*s[5]*4,y=s[1]+s[3]*drift;
            c.drawCircle(x,y,s[5]*(1-progress*.75f),paint);}
    }
}
