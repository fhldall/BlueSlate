package io.github.fhldall.blueslate;
import android.view.*;
import android.graphics.*;

final class Pad extends View {
    final Main ui;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Motion motion;
    float px,py;
    boolean touching;
    long sampleTime;
    Pad(Main ui){
        super(ui);this.ui=ui;
        motion=new Motion(this::emit);
        setBackground(ui.shape(0xffd7dfd4,24));
        setContentDescription(Lang.t("触摸板，轻点左击，双指轻点右击，双指滑动滚动","Touchpad: tap to click, two-finger tap to right-click, two-finger scroll"));
    }
    protected void onDraw(Canvas c){
        int w=getWidth(),h=getHeight(),step=ui.dp(22);
        paint.setColor(0xff9eac9f);
        for(int a=w/2%step;a<w;a+=step)
            for(int b=h/2%step;b<h;b+=step)
                if(a>ui.dp(14)&&a<w-ui.dp(14)&&b>ui.dp(14)&&b<h-ui.dp(14))
                    c.drawCircle(a,b,ui.dp(1),paint);
        paint.setColor(Main.INK);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(ui.dp(14));
        if(h>=ui.dp(82) && w>=ui.dp(200)){
        c.drawText(Lang.t("单指移动  ·  轻点左击","1-finger move  ·  Tap to click"),w/2f,h/2f-ui.dp(6),paint);
        c.drawText(Lang.t("双指滚动  ·  双指轻点右击","2-finger scroll  ·  2-finger right-click"),w/2f,h/2f+ui.dp(19),paint);
        }
        if(touching){
            paint.setColor(0x77496856);
            c.drawCircle(px,py,ui.dp(18),paint);
        }
    }
    final Gestures gesture=new Gestures(),pan=new Gestures();
    final Gestures.Axes axes=new Gestures.Axes();
    final Runnable momentum=this::coast;
    float railY;
    final TouchPulse pulse=new TouchPulse();
    void feedback(float dx,float dy){
        if(ui.moveFeedback && ui.link.host!=null &&
                pulse.moved(dx,dy,android.os.SystemClock.uptimeMillis()))
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }
    boolean pending(){return gesture.pending() || pan.pending();}
    void scrollReport(int vertical,int horizontal){
        if(vertical!=0 || horizontal!=0)
            ui.link.move(ui.buttons,0,0,vertical,horizontal,sampleTime);
    }
    void wheel(float dx,float dy,long time,boolean rail){
        sampleTime=time;
        float rate=Gestures.scrollRate(ui.scrollSpeed,rail,ui.reverseScroll);
        scrollReport(gesture.wheel(dy,time,rate),ui.link.mouseOnly?0:pan.wheel(dx,time,rate));
        feedback(dx,dy);
        if(pending()){
            removeCallbacks(momentum);
            postDelayed(momentum,Gestures.GAP);
        }
    }
    void finishScroll(long time){
        if(ui.inertia){gesture.fling(time);if(!ui.link.mouseOnly)pan.fling(time);}
        removeCallbacks(momentum);
        if(pending())postDelayed(momentum,Gestures.GAP);
    }
    void coast(){
        sampleTime=android.os.SystemClock.uptimeMillis();
        scrollReport(gesture.coast(sampleTime),pan.coast(sampleTime));
        if(pending() && isShown())postDelayed(momentum,Gestures.GAP);
    }
    void beginScroll(float x,float y,float span,long time){
        removeCallbacks(momentum);axes.reset();pulse.begin(android.os.SystemClock.uptimeMillis());
        gesture.begin(x,y,span,time);pan.begin(x,y,span,time);
    }
    View rail(){
        android.widget.TextView v=ui.label("↕",21,Main.SAGE);
        v.setContentDescription(Lang.t("上下滑动滚动页面","Drag up or down to scroll"));
        v.setBackground(ui.shape(Main.BOX,14));
        v.setOnTouchListener((b,e)->{
            float y=e.getY()/getResources().getDisplayMetrics().density;
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    removeCallbacks(momentum);railY=y;beginScroll(0,y,0,e.getEventTime());break;
                case MotionEvent.ACTION_MOVE:wheel(0,y-railY,e.getEventTime(),true);railY=y;break;
                case MotionEvent.ACTION_UP:finishScroll(e.getEventTime());break;
                case MotionEvent.ACTION_CANCEL:removeCallbacks(momentum);break;
            }
            return true;
        });return v;
    }
    @Override protected void onDetachedFromWindow(){removeCallbacks(momentum);super.onDetachedFromWindow();}
    private void emit(int dx,int dy,int wheel){
        ui.link.move(ui.buttons | (motion.dragging?1:0),dx,dy,wheel,sampleTime);
    }
    void reset(){
        removeCallbacks(momentum);motion.reset();touching=false;invalidate();
    }
    void sample(MotionEvent e,int history,int n,float density){
        if(n>3 || motion.peak!=n || (motion.dragging && n!=1))return;
        sampleTime=history<0?e.getEventTime():e.getHistoricalEventTime(history);
        float sx=0,sy=0;
        for(int i=0;i<n;i++){
            sx+=history<0?e.getX(i):e.getHistoricalX(i,history);
            sy+=history<0?e.getY(i):e.getHistoricalY(i,history);
        }
        sx/=density*n;sy/=density*n;
        if(n==3){
            if(ui.threeFinger && !ui.link.mouseOnly && ui.buttons==0){
                int step=gesture.window(sx);
                if(step!=0)ui.shortcut(step>0?4:6,43);
            }
            return;
        }
        if(n==2){
            float span=history<0?(float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1))/density:
                (float)Math.hypot(e.getHistoricalX(0,history)-e.getHistoricalX(1,history),
                    e.getHistoricalY(0,history)-e.getHistoricalY(1,history))/density;
            int z=gesture.zoom(ui.link.mouseOnly?gesture.startX:sx,sy,span,ui.zoom && !ui.link.mouseOnly && ui.buttons==0);
            if(gesture.pinch){
                motion.tap=false;
                if(z!=0)ui.shortcut(1,z>0?46:45);
            }else if(gesture.scroll){
                motion.tap=false;
                axes.accept(ui.link.mouseOnly?0:sx-motion.x,sy-motion.y,
                    ui.link.mouseOnly?0:sx-gesture.startX,sy-gesture.centerY);
                wheel(axes.x,axes.y,sampleTime,false);motion.x=sx;motion.y=sy;
            }
            return;
        }
        boolean wasDragging=motion.dragging;
        float oldX=motion.x,oldY=motion.y;
        motion.move(n,sx,sy,ui.speed,sampleTime,ui.link.accelerate);
        if(!wasDragging && motion.dragging){
            pulse.begin(android.os.SystemClock.uptimeMillis());
            ui.padClick(this);
        }else if(e.getActionMasked()==MotionEvent.ACTION_MOVE){
            feedback(motion.x-oldX,motion.y-oldY);
        }
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int a=e.getActionMasked(),n=e.getPointerCount();
        if(ui.link.host!=null && a==MotionEvent.ACTION_MOVE)
            ui.link.latency.input(android.os.SystemClock.uptimeMillis()-e.getEventTime());
        touching=a!=MotionEvent.ACTION_UP && a!=MotionEvent.ACTION_CANCEL;
        px=e.getX();py=e.getY();postInvalidateOnAnimation();
        float density=getResources().getDisplayMetrics().density;
        float x=px/density,y=py/density;
        if(a==MotionEvent.ACTION_DOWN){
            removeCallbacks(momentum);
            if(ui.link.interval<=8)requestUnbufferedDispatch(e);
            ui.warnDisconnected();
            pulse.begin(android.os.SystemClock.uptimeMillis());
            motion.down(x,y,e.getEventTime(),ui.buttons==0);
        }else if(a==MotionEvent.ACTION_CANCEL){
            if(motion.dragging)ui.link.mouse(ui.buttons);
            reset();
        }else if(a==MotionEvent.ACTION_UP){
            if(motion.peak==1)sample(e,-1,n,density);
            int b=motion.up(x,y,e.getEventTime());
            if(motion.dragging){motion.dragging=false;ui.link.mouse(ui.buttons);}
            else if(b!=0 && ui.buttons==0){
                ui.link.click(b);
                ui.padClick(this);
            }
        }else if(a==MotionEvent.ACTION_POINTER_DOWN){
            if(n==2){x=(x+e.getX(1)/density)/2;y=(y+e.getY(1)/density)/2;}
            float span=(float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1))/density;
            if(n==3)x=(e.getX(0)+e.getX(1)+e.getX(2))/(density*3);
            beginScroll(x,y,span,e.getEventTime());
            motion.fingers(n,x,y);
        }else if(a==MotionEvent.ACTION_POINTER_UP){
            if(n==2 && motion.peak==2 && gesture.scroll)finishScroll(e.getEventTime());
        }else if(a==MotionEvent.ACTION_MOVE){
            for(int i=0;i<e.getHistorySize();i++)sample(e,i,n,density);
            sample(e,-1,n,density);
        }
        return true;
    }
}
