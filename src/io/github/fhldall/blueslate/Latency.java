package io.github.fhldall.blueslate;

import java.util.Arrays;

final class Latency {
    enum Kind {MOVE, BUTTON, KEY, PULSE, TEST}
    static final class Samples {
        private final long[] recent=new long[128];
        private int count,index;
        void add(long ms){
            recent[index]=Math.max(0,ms);index=(index+1)%recent.length;
            if(count<recent.length)count++;
        }
        String stats(){
            if(count==0)return Lang.t("暂无数据","No data");
            long[] copy=Arrays.copyOf(recent,count);
            Arrays.sort(copy);
            return copy[(count-1)/2]+" / "+copy[(95*count-1)/100]+" ms";
        }
    }
    final Samples touch=new Samples(),wait=new Samples(),send=new Samples(),button=new Samples(),key=new Samples();
    final Samples keyQueue=new Samples(),keyEvent=new Samples();
    synchronized void keyWait(long ms){keyQueue.add(ms);}
    synchronized void keyTouch(long ms){keyEvent.add(ms);}
    // No typed text is retained. One tracker belongs to one confirmed test,
    // never to a later run or a replacement connection.
    static final class Trial {
        final int number,total;
        final boolean ble,careful;
        final long start;
        private int releases;
        private long elapsed;
        private int phase; // 0=running, 1=done, 2=failed, 3=stopped
        Trial(int number,int total,boolean ble,boolean careful,long start){
            this.number=number;this.total=total;this.ble=ble;this.careful=careful;this.start=start;
        }
        synchronized boolean running(){return phase==0;}
        synchronized void reply(boolean ok,boolean release,long now){
            if(!running())return;
            if(!ok){finish(2,now);return;}
            if(release && ++releases==total)finish(1,now);
        }
        synchronized void stop(long now){if(running())finish(3,now);}
        private void finish(int result,long now){
            phase=result;elapsed=Math.max(0,now-start);
        }
        synchronized String line(){
            String mode=(ble?"BLE":Lang.t("经典","Classic"))+" · "+(careful?Lang.t("稳妥","Safe"):Lang.t("快打","Fast"));
            String state=phase==0?Lang.t("发送中","sending"):phase==1?Lang.t("完成","done"):phase==2?Lang.t("失败","failed"):Lang.t("中止","stopped");
            if(Lang.en)return "Run #"+number+" · "+mode+"\nPhone "+state+" "+releases+"/"+total+(running()?"":" · "+elapsed+" ms");
            return "第 "+number+" 次 · "+mode+"\n手机端"+state+" "+releases+"/"+total+
                (running()?"":" · "+elapsed+" ms");
        }
    }
    private int testNumber;
    private Trial lastTest;
    synchronized Trial beginTest(int total,boolean ble,boolean careful,long now){
        if(lastTest!=null)lastTest.stop(now);
        lastTest=new Trial(++testNumber,total,ble,careful,now);
        return lastTest;
    }
    synchronized boolean testRunning(){return lastTest!=null && lastTest.running();}
    synchronized String fixedTest(){return lastTest==null?Lang.t("尚未开始","Not started"):lastTest.line();}
    String lastBatch="暂无完成记录";
    private int batchCount;
    private long batchMs;
    synchronized void batch(int n,long ms){
        if(n>1){batchCount=n;batchMs=ms;lastBatch=n+" 个字符，手机端耗时 "+ms+" ms";}
    }
    private String batchText(){
        if(batchCount<=1)return Lang.t("暂无完成记录","None yet");
        return Lang.en?(batchCount+" chars, phone "+batchMs+" ms"):lastBatch;
    }
    int trimmed,failed,pulses,pulseFailures;
    synchronized void input(long ms){touch.add(ms);}
    synchronized void frame(long ms,boolean cut){wait.add(ms);if(cut)trimmed++;}
    synchronized void result(Kind kind,long ms,boolean ok){
        if(kind==Kind.PULSE){pulses++;if(!ok)pulseFailures++;return;}
        if(!ok)failed++;
        if(kind==Kind.KEY)key.add(ms);
        else if(kind==Kind.BUTTON)button.add(ms);
        else if(kind==Kind.MOVE)send.add(ms);
    }
    synchronized String summary(){
        if(Lang.en)return "Session · Latest burst typing test\n"+fixedTest()+
            "\nCounts phone-side press+release only; verify received text on host.\n\n"+
            "Recent 128 samples (median / p95)\n\n"+
            "Touch arrival: "+touch.stats()+"\nPointer queue: "+wait.stats()+
            "\nMove & scroll: "+send.stats()+"\nMouse buttons: "+button.stats()+
            "\nKey touch: "+keyEvent.stats()+"\nKey queue: "+keyQueue.stats()+"\nKey sent: "+key.stats()+
            "\nLast batch: "+batchText()+
            "\n\nCoalesced/skipped "+trimmed+" moves, "+failed+" send failures."+
            "\nKeepalive "+pulses+" sent, "+pulseFailures+" failed."+
            "\nPhone metrics differ from host receipt time and cannot estimate radio lag.";
        return "本次连接 · 最近的固定连打测试\n"+fixedTest()+
            "\n只统计手机端按下和松开均成功的字符，不代表电脑收齐。\n\n"+
            "各项最近 128 次的中位数 / 第 95 百分位\n\n"+
            "触摸事件到达　"+touch.stats()+"\n移动排队　　　"+wait.stats()+
            "\n移动与滚轮　　"+send.stats()+"\n鼠标按键　　　"+button.stats()+
            "\n屏幕按键到达　"+keyEvent.stats()+"\n键盘发送排队　"+keyQueue.stats()+"\n键盘发送完成　"+key.stats()+
            "\n最近完整批次　"+lastBatch+
            "\n\n本次连接压缩或跳过 "+trimmed+" 批位移，发送失败 "+failed+" 次。"+
            "\n保活 "+pulses+" 次，失败 "+pulseFailures+" 次，单独统计。"+
            "\n手机端统计不等于电脑收字时间，不能相减推算无线延迟。";
    }
}
