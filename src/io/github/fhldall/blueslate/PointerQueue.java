package io.github.fhldall.blueslate;

import java.util.ArrayDeque;

// The UI owns one pending batch. The writer can claim it once, or a button
// transition can detach it first and send it immediately before the edge.
final class PointerQueue {
    static final int STALE_MS=48;
    private static final class Delta {
        final long time;
        int x,y;
        Delta(long time,int x,int y){this.time=time;this.x=x;this.y=y;}
    }
    static final class Frame {
        final int buttons;
        final long queued;
        private final ArrayDeque<Delta> samples=new ArrayDeque<>();
        private int dx,dy,wheel,pan;
        boolean trimmed;
        Frame(int buttons,long now){this.buttons=buttons;queued=now;}
        private void expire(long now,int age){
            while(!samples.isEmpty() && now-samples.peekFirst().time>age){
                Delta d=samples.removeFirst();dx-=d.x;dy-=d.y;trimmed=true;
            }
        }
        void add(int x,int y,int z,long event){
            wheel+=z;
            if(x==0 && y==0)return;
            if(buttons==0){
                boolean reversed=(long)x*dx+(long)y*dy<0;
                expire(event,reversed?STALE_MS/2:STALE_MS);
                Delta prev=samples.peekLast();
                if(prev!=null && prev.time==event){prev.x+=x;prev.y+=y;}
                else samples.addLast(new Delta(event,x,y));
            }
            dx+=x;dy+=y;
        }
        byte[] report(long now){
            expire(now,STALE_MS);
            return next();
        }
        // Drain both axes independently. Keep the same buttons until the last part.
        byte[] next(){
            if(dx==0 && dy==0 && wheel==0 && pan==0)return null;
            byte[] out=Reports.mouse(buttons,dx,dy,wheel);
            out[4]=(byte)Reports.clamp(pan);
            dx-=out[1];dy-=out[2];wheel-=out[3];pan-=out[4];
            return out;
        }
    }
    private Frame pending;
    synchronized Frame add(int buttons,int x,int y,int wheel,long event,long now){
        return add(buttons,x,y,wheel,0,event,now);
    }
    synchronized Frame add(int buttons,int x,int y,int wheel,int pan,long event,long now){
        boolean first=pending==null;
        if(first)pending=new Frame(buttons,now);
        pending.pan+=pan;pending.add(x,y,wheel,event);
        return first?pending:null;
    }
    synchronized Frame take(){
        Frame f=pending;pending=null;return f;
    }
    synchronized boolean claim(Frame f){
        if(f!=pending || f==null)return false;
        pending=null;return true;
    }
    synchronized boolean empty(){return pending==null;}
}
