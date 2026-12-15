package io.github.fhldall.blueslate;

// Track travel in dp. A batch of historical input samples must not queue vibrations.
final class TouchPulse {
    private float distance;
    private long last;
    void begin(long time){last=time;distance=0;}
    boolean moved(float dx,float dy,long time){
        if(time<=last || (dx==0 && dy==0))return false;
        distance+=(float)Math.hypot(dx,dy);
        if(distance<32 || time-last<90)return false;
        begin(time);
        return true;
    }
}
