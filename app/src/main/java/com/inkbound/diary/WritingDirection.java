package com.inkbound.diary;

/** Capture posture only while a pen is down; one uncertain stroke makes the turn portrait. */
final class WritingDirection {
    static final int UNKNOWN=-1;
    private int current=UNKNOWN,captured=UNKNOWN;
    private long sampleAt;
    private boolean started,down,uncertain;
    void update(int direction,long now){current=direction;sampleAt=now;if(down)observe(now);}
    void begin(long now){down=true;observe(now);}
    void observe(long now){
        if(!down)return;
        int direction=now-sampleAt<=1500?current:UNKNOWN;
        if(!started){started=true;captured=direction;}
        if(direction==UNKNOWN||direction!=captured)uncertain=true;
    }
    void end(){down=false;}
    int result(){return started&&!uncertain&&captured!=UNKNOWN?captured:0;}
    void clear(){started=down=uncertain=false;captured=UNKNOWN;}

    /** Accelerometer coordinates stay native even when a landscape-native tablet locks to portrait. */
    static int fromGravity(float x,float y,float z,int displayRotation){
        float sx=x,sy=y;
        if(displayRotation==1){sx=-y;sy=x;}
        else if(displayRotation==2){sx=-x;sy=-y;}
        else if(displayRotation==3){sx=y;sy=-x;}
        float magnitude=(float)Math.sqrt(x*x+y*y+z*z),projection=(float)Math.hypot(sx,sy);
        if(!Float.isFinite(magnitude)||magnitude<6||magnitude>13||projection<3.5f)return UNKNOWN;
        if(Math.abs(sy)>Math.abs(sx)*1.6f)return sy>0?0:180;
        if(Math.abs(sx)>Math.abs(sy)*1.6f)return sx>0?90:270;
        return UNKNOWN;
    }
}
