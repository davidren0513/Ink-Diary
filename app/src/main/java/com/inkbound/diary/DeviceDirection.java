package com.inkbound.diary;

import android.app.Activity;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;

/** Sensor readings never rotate UI; they only feed the current handwriting capture. */
final class DeviceDirection implements SensorEventListener {
    interface Listener {void direction(int degrees);}
    private final Activity activity;
    private final SensorManager manager;
    private final Sensor sensor;
    private final Listener listener;
    private boolean filtered;
    private float x,y,z;
    private int candidate=WritingDirection.UNKNOWN;
    private long candidateAt;
    DeviceDirection(Activity activity,Listener listener){
        this.activity=activity;this.listener=listener;
        manager=(SensorManager)activity.getSystemService(Activity.SENSOR_SERVICE);
        sensor=manager==null?null:manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
    }
    void start(){
        filtered=false;candidate=WritingDirection.UNKNOWN;listener.direction(WritingDirection.UNKNOWN);
        if(sensor!=null)manager.registerListener(this,sensor,SensorManager.SENSOR_DELAY_GAME);
    }
    void stop(){if(manager!=null)manager.unregisterListener(this);listener.direction(WritingDirection.UNKNOWN);}
    @Override public void onSensorChanged(SensorEvent event){
        long now=SystemClock.uptimeMillis();
        if(!filtered){x=event.values[0];y=event.values[1];z=event.values[2];filtered=true;}
        else{x=x*.75f+event.values[0]*.25f;y=y*.75f+event.values[1]*.25f;z=z*.75f+event.values[2]*.25f;}
        int reading=WritingDirection.fromGravity(x,y,z,activity.getWindowManager().getDefaultDisplay().getRotation());
        if(reading!=candidate){candidate=reading;candidateAt=now;}
        listener.direction(now-candidateAt>=250?candidate:WritingDirection.UNKNOWN);
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){if(accuracy==SensorManager.SENSOR_STATUS_UNRELIABLE)listener.direction(WritingDirection.UNKNOWN);}
}
