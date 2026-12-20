package org.girdenia.twilight;

import android.app.Activity;
import android.hardware.*;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Surface;

// Convert Android's display-relative axes to SDL pad space before fusion.
final class DdsMotion implements SensorEventListener {
    private static native void active(boolean enabled);
    private static native void sample(long ns,float x,float y,float z,float ax,float ay,float az);
    private final SensorManager manager;
    private final HandlerThread thread=new HandlerThread("DDS motion");
    private final Handler handler;
    private final Sensor accel,gyro;
    private boolean running,ready;
    private int rotation;
    private float ax,ay,az,gravity=SensorManager.GRAVITY_EARTH;
    private float speed2;
    DdsMotion(Activity app){
        manager=app.getSystemService(SensorManager.class);
        accel=manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        gyro=manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        thread.start();
        handler=new Handler(thread.getLooper());
    }
    synchronized void resume(int orientation){
        if(running || accel==null || gyro==null)return;
        rotation=orientation;
        ready=false;
        if(!manager.registerListener(this,accel,10000,0,handler) ||
           !manager.registerListener(this,gyro,5000,0,handler)){
            manager.unregisterListener(this);return;
        }
        active(true);
        running=true;
    }
    synchronized void pause(){
        if(!running)return;
        running=false;
        manager.unregisterListener(this);
        active(false);
    }
    void close(){pause();thread.quitSafely();}
    @Override public synchronized void onSensorChanged(SensorEvent event){
        if(!running)return;
        float x=event.values[0],y=event.values[1],z=event.values[2],u=x;
        switch(rotation){
            case Surface.ROTATION_90:x=-y;y=u;break;
            case Surface.ROTATION_180:x=-x;y=-y;break;
            case Surface.ROTATION_270:x=y;y=-u;break;
        }
        if(event.sensor==accel){
            // The DDS reports about 1.16 g on the desk. Learn a slow scale
            // at rest, preserving transient acceleration for shake rejection.
            float g=(float)Math.sqrt(x*x+y*y+z*z);
            if(speed2<0.0009f && g>7.8f && g<12.2f)gravity+=.025f*(g-gravity);
            float k=SensorManager.GRAVITY_EARTH/gravity;
            ax=x*k;ay=z*k;az=-y*k;ready=true;
        }else if(ready && event.sensor==gyro){
            speed2=x*x+y*y+z*z;
            sample(event.timestamp,x,z,-y,ax,ay,az);
        }
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
}
