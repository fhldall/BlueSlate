package io.github.fhldall.blueslate;
import java.util.*;

public class ReportTest {
    static int tests;
    static int decode(byte[] data){return ((data[0]&255)<<8)|(data[2]&255);}
    static void check(boolean b){if(!b)throw new AssertionError(tests+1);tests++;}
    static void bytes(byte[] actual,String expected){check(Arrays.equals(actual,Reports.hex(expected)));}
    static void parse(byte[] map,int keyboard,int mouse,int outputBits){
        int[] bits=new int[4];
        int id=0,count=0,size=0,depth=0,output=0;
        for(int i=0;i<map.length;){
            int tag=map[i++]&255;
            int len=tag&3;if(len==3)len=4;
            int value=0;
            for(int k=0;k<len;k++)value|=(map[i++]&255)<<(8*k);
            switch(tag&252){
                case 0xa0:depth++;break;
                case 0xc0:depth--;break;
                case 0x84:id=value;break;
                case 0x74:size=value;break;
                case 0x94:count=value;break;
                case 0x80:bits[id]+=size*count;break;
                case 0x90:output+=size*count;break;
            }
        }
        check(bits[3]==(keyboard==0?0:16));check(depth==0);check(bits[1]==keyboard);
        check(bits[keyboard==0?0:2]==mouse);check(output==outputBits);
    }
    public static void main(String[] args){
        StrokeQueue mixed=new StrokeQueue();
        byte[] pressed=Reports.key(1,4);
        mixed.state(pressed,7);
        pressed[2]=0;
        check(mixed.remove().report(0)[2]==4);
        mixed.tap(4,8);
        check(mixed.remove().report(2)[0]==0);
        check(mixed.remove().report(2)[0]==2);
        check(mixed.isEmpty());
        // A modifier-only tap must release before the next letter, even in a burst.
        for(int stroke:new int[]{0x200,0x300,0x600,0x82c}){
            mixed.tap(stroke,9);
            mixed.tap(4,9);
            for(int expected:new int[]{stroke,0,4,0})
                check(decode(mixed.remove().report(0))==expected);
            check(mixed.isEmpty());
        }
        parse(Reports.MAP,64,40,8);
        parse(Reports.COMPACT,56,40,0);
        bytes(Reports.classicPayload(1,Reports.key(1,76),true),"01 00 4C 00 00 00 00");
        bytes(Reports.classicPayload(1,Reports.key(0,0),true),"00 00 00 00 00 00 00");
        check(Reports.classicPayload(1,Reports.key(0,4),false).length==8);
        check(Reports.classicPayload(2,Reports.mouse(0,1,1,0),true).length==5);
        KeyState five=new KeyState();
        for(int i=4;i<9;i++)check(five.press(i,5));
        check(!five.press(9,5));check(five.release(4));check(five.press(9,5));
        parse(Reports.POINTER,0,32,0);
        bytes(Reports.key(0,76),"00 00 4C 00 00 00 00 00");
        bytes(Reports.key(0,42),"00 00 2A 00 00 00 00 00");
        bytes(Reports.key(1,6),"01 00 06 00 00 00 00 00");
        bytes(Reports.key(3,29),"03 00 1D 00 00 00 00 00");
        bytes(Reports.key(0,0),"00 00 00 00 00 00 00 00");
        for(int i=1;i<=12;i++)check(Reports.key(0,57+i)[2]==0x39+i);
        bytes(Reports.mouse(1,0,0,0),"01 00 00 00 00");
        bytes(Reports.mouse(2,0,0,0),"02 00 00 00 00");
        bytes(Reports.mouse(1,15,-3,0),"01 0F FD 00 00");
        bytes(Reports.mouse(0,0,0,-1),"00 00 00 FF 00");
        bytes(Reports.mouse(0,500,-500,1),"00 7F 81 01 00");
        bytes(Reports.mouse(0,0,0,0),"00 00 00 00 00");
        int[] delta=new int[3];
        Motion m=new Motion((x,y,z)->{delta[0]+=x;delta[1]+=y;delta[2]+=z;});
        m.down(10,30,0,true);m.move(1,210,10,2.5f,80,false);
        check(delta[0]==500 && delta[1]==-50);check(m.up(210,10,80)==0);
        m.down(10,10,0,true);m.fingers(2,50,50);check(m.up(90,90,100)==2);
        m.down(10,10,0,true);m.fingers(2,50,50);m.move(2,50,80,2,60,false);
        check(delta[2]==-2 && m.up(90,90,100)==0);
        m.down(5,5,0,true);m.move(1,6,6,1,10,false);check(m.up(6,6,100)==1);
        m.down(5,5,0,false);m.move(1,6,6,1,10,false);check(m.up(6,6,100)==0);
        check(Typing.stroke('A')==516 && Typing.stroke('a')==4);
        check(Typing.stroke('中')==-1 && Typing.stroke('\b')==42 && Typing.stroke('\n')==40);
        check(Typing.stroke('~')==565 && Typing.stroke('#')==544 && Typing.stroke('?')==568);
        HashSet<Integer> chars=new HashSet<>();
        for(char c=32;c<=126;c++)check(Typing.stroke(c)>0 && chars.add(Typing.stroke(c)));
        PointerQueue q=new PointerQueue();
        int scheduled=0;
        for(int i=0;i<1000;i++)if(q.add(0,i%2==0?1:-1,0,0,0,0)!=null)scheduled++;
        check(scheduled==1);check(q.add(0,3,-5,0,1,1)==null);
        PointerQueue.Frame f=q.take();
        bytes(f.report(8),"00 03 FB 00 00");
        check(!q.claim(f) && q.empty());
        f=q.add(0,80,0,0,0,0);q.add(0,-5,0,0,47,47);
        check(q.claim(f));check(!q.claim(f));bytes(f.report(94),"00 FB 00 00 00");
        check(f.trimmed);
        q.add(0,60,0,0,0,0);q.add(0,0,0,1,44,44);
        bytes(q.take().report(89),"00 00 00 01 00");
        q.add(0,90,1,0,0,0);q.add(0,20,3,0,47,47);
        bytes(q.take().report(94),"00 14 03 00 00");
        q.add(0,10,-6,0,0,0);q.add(0,-4,5,0,6,6);
        bytes(q.take().report(8),"00 06 FF 00 00");
        q.add(0,0,0,1,0,0);q.add(0,0,0,2,44,44);
        bytes(q.take().report(100),"00 00 00 03 00");
        q.add(0,60,0,0,0,0);check(q.take().report(49)==null);
        q.add(0,-400,200,0,0,0);f=q.take();
        bytes(f.report(8),"00 81 7F 00 00");check(!f.trimmed);
        bytes(f.next(),"00 81 49 00 00");
        bytes(f.next(),"00 81 00 00 00");
        bytes(f.next(),"00 ED 00 00 00");check(f.next()==null);
        byte[] tail=Reports.mouse(1,120,2,0);
        check(!Reports.combineMotion(tail,Reports.mouse(1,8,0,0)));
        bytes(tail,"01 78 02 00 00");
        check(!Reports.combineMotion(tail,Reports.mouse(0,-30,0,0)));
        check(!Reports.combineMotion(tail,Reports.mouse(1,0,0,0)));
        check(Reports.combineMotion(tail,Reports.mouse(1,-20,3,0)));
        bytes(tail,"01 64 05 00 00");
        for(int distance:new int[]{-631,-128,-127,-1,0,1,128,512,1900}){
            PointerQueue.Frame parts=new PointerQueue.Frame(1,0);
            parts.add(distance,-distance/2,260,0);
            int a=0,b=0,c=0;
            for(byte[] part=parts.report(120);part!=null;part=parts.next()){
                check(part[0]==1);a+=part[1];b+=part[2];c+=part[3];
            }
            check(a==distance && b==-distance/2 && c==260);
        }
        f=q.add(1,60,0,0,1,1);
        PointerQueue.Frame drag=q.take();
        PointerQueue.Frame hover=q.add(0,-20,8,0,95,95);
        check(!q.claim(f));bytes(drag.report(100),"01 3C 00 00 00");
        check(q.claim(hover));bytes(hover.report(100),"00 EC 08 00 00");
        for(int pause:new int[]{8,40,100,200}){
            final int[] t={0};
            Motion swipe=new Motion((x,y,z)->q.add(0,x,y,z,t[0],t[0]));
            swipe.down(0,0,0,true);
            for(t[0]=4;t[0]<=pause;t[0]+=4)swipe.move(1,t[0],0,2.5f,t[0],false);
            f=q.take();byte[] packet=f.report(pause);
            check(q.empty() && packet[1]==Math.min(127,pause*2.5));
            check(f.trimmed==(pause>=52));
            int sum=packet[1],partsCount=1;
            for(byte[] part=f.next();part!=null;part=f.next()){sum+=part[1];partsCount++;}
            check(sum==Math.min(pause,52)*2.5);
            System.out.printf("pause=%d ms, packets=%d, dx=%d%n",pause,partsCount,sum);
        }
        m.reset();m.down(10,10,100,true);check(m.up(10,10,150)==1);
        m.down(10,10,250,true);m.move(1,25,10,1,266,true);
        check(m.dragging && m.up(25,10,320)==0);
        m.reset();check(!m.dragging && !m.second);
        m.down(10,10,400,true);check(m.up(10,10,440)==1);
        m.down(10,10,490,true);check(m.up(10,10,520)==1 && !m.dragging);
        delta[0]=0;m.down(0,0,0,false);m.move(1,12,0,1,120,true);int slow=delta[0];
        delta[0]=0;m.down(0,0,0,false);m.move(1,12,0,1,10,true);check(slow<12 && delta[0]>12);
        delta[0]=0;m.down(0,0,0,false);
        for(int i=1;i<=8;i++)m.move(1,0.25f*i,0,1,i,false);
        check(delta[0]==2);
        Latency metrics=new Latency();
        metrics.frame(72,false);metrics.result(Latency.Kind.MOVE,38,true);
        for(int i=0;i<128;i++)metrics.result(Latency.Kind.PULSE,1,true);
        check(metrics.pulses==128 && metrics.send.stats().equals("38 / 38 ms"));
        check(metrics.wait.stats().equals("72 / 72 ms"));
        metrics.result(Latency.Kind.BUTTON,2,false);metrics.result(Latency.Kind.KEY,3,true);
        check(metrics.failed==1 && metrics.button.stats().equals("2 / 2 ms"));
        check(metrics.key.stats().equals("3 / 3 ms"));
        Latency.Samples stats=new Latency.Samples();
        for(int i=1;i<=100;i++)stats.add(i);
        check(stats.stats().equals("50 / 95 ms"));
        for(int i=0;i<128;i++)stats.add(7);
        check(stats.stats().equals("7 / 7 ms"));
        KeyState board=new KeyState();
        check(board.press(26));check(board.press(7));
        bytes(Reports.chord(board.mods(),board.codes()),"00 00 1A 07 00 00 00 00");
        check(board.release(26));bytes(Reports.chord(0,board.codes()),"00 00 07 00 00 00 00 00");
        for(int k:new int[]{4,5,6,8,9})check(board.press(k));
        check(!board.press(11));check(!board.press(9));
        bytes(Reports.chord(5,board.codes()),"05 00 07 04 05 06 08 09");
        board.clear();check(!board.busy()&&board.mods()==0);
        board.hold(1);board.lift(1,false);board.hold(2);board.lift(2,false);
        check(board.press(41));bytes(Reports.chord(board.mods(),board.codes()),"03 00 29 00 00 00 00 00");
        board.release(41);check(board.mods()==0);
        board.hold(4);board.press(43);board.release(43);check(board.mods()==4);
        board.lift(4,false);check(board.mods()==0);
        board.hold(8);board.lift(8,true);check(board.mods()==0);
        KeyState late=new KeyState();
        late.hold(2);late.clear();late.lift(2,false);check(late.mods()==0);
        late.hold(2);late.lift(2,false);check(late.mods()==2);late.lift(2,false);check(late.mods()==2);
        bytes(Reports.media(205),"CD 00");bytes(Reports.media(0),"00 00");bytes(Reports.media(0x224),"24 02");
        bytes(Reports.mouse(4,0,0,0),"04 00 00 00 00");
        Gestures g=new Gestures();g.begin(0,0,100,0);
        check(g.zoom(1,116,true)==1);check(g.zoom(5,108,true)==0);check(g.zoom(6,98,true)==-1);
        g.begin(0,0,100,0);check(g.zoom(10,103,true)==0 && g.scroll);check(g.zoom(10,124,true)==0);
        check(g.wheel(30,20,1f/8)==1);check(g.fling(20));int ticks=0;
        for(int ms=36;ms<1000;ms+=16)ticks+=g.coast(ms);
        check(ticks>0 && Math.abs(g.velocity)<0.005f);
        g.begin(0,0,0,0);check(g.wheel(15,13,-1f/8)==-1);check(!g.fling(180));
        check(g.window(51)==0);check(g.window(57)==1);check(g.window(300)==0);
        g.begin(100,0,0,0);check(g.window(10)==-1);
        check(Typing.change("ping","ping").isEmpty());
        check(Typing.change("ping","pin").equals("\b"));
        check(Typing.change("ping","pink").equals("\bk"));
        check(Typing.change("ni","nihao").equals("hao"));
        check(Typing.directable("") && Typing.directable("nihao") && Typing.directable("nihao2") && Typing.directable("nihao -=."));
        check(!Typing.directable(null) && !Typing.directable("你好") && !Typing.directable("a\nb"));
        check(Typing.isPinyin("nihao") && Typing.isPinyin("AbC") && !Typing.isPinyin("") && !Typing.isPinyin("nihao1") && !Typing.isPinyin("你好"));
        String py=Typing.trackPinyin("","n");py=Typing.trackPinyin(py,"i");py=Typing.trackPinyin(py,"hao");
        check(py.equals("nihao") && Typing.trackPinyin(py,"\b").equals("niha"));
        check(Typing.trackPinyin(py," ").isEmpty() && Typing.trackPinyin(py,"2").isEmpty() && Typing.trackPinyin(py,"\n").isEmpty());
        check(Typing.hasCjk("你好") && Typing.hasCjk("a，b") && !Typing.hasCjk("hello 123!") && !Typing.hasCjk(null));
        check(!Lang.resolve("zh",java.util.Locale.US) && Lang.resolve("en",java.util.Locale.CHINA));
        check(!Lang.resolve("auto",java.util.Locale.SIMPLIFIED_CHINESE) && Lang.resolve("auto",java.util.Locale.US));
        boolean prevEn=Lang.en;
        try{
            Lang.en=true;
            Latency enLat=new Latency();
            check(enLat.fixedTest().equals("Not started") && enLat.summary().contains("Phone-side") || enLat.summary().contains("Session · Latest burst"));
            Latency.Trial tr=enLat.beginTest(2,true,false,100);
            tr.reply(true,true,110);tr.reply(true,true,120);
            check(tr.line().contains("Run #1 · BLE · Fast") && tr.line().contains("done 2/2 · 20 ms"));
        }finally{Lang.en=prevEn;}
        for(String word:new String[]{"a","ab","aaaaaaaa","nihaozhongguo","hello","AbBa","123!@abc","abc123abc"}){
            StrokeQueue strokes=new StrokeQueue();
            for(char c:word.toCharArray())strokes.tap(Typing.stroke(c),0);
            int last=0,frames=0;
            ArrayList<Integer> got=new ArrayList<>();
            while(!strokes.isEmpty()){
                int strokeFrame=decode(strokes.remove().report(0));frames++;
                if((strokeFrame&255)!=0 && (strokeFrame&255)!=(last&255))got.add(strokeFrame);
                last=strokeFrame;
            }
            check(last==0 && got.size()==word.length());
            for(int i=0;i<got.size();i++)check(got.get(i)==Typing.stroke(word.charAt(i)));
            check(frames==word.length()*2);
            if(word.equals("aaaaaaaa"))check(frames==16);
            System.out.println(word+" reports="+frames);
        }
        bytes(Reports.prefix(1,Reports.key(0,4)),"01 00 00 04 00 00 00 00 00");
        bytes(Reports.prefix(2,Reports.mouse(0,10,-1,0)),"02 00 0A FF 00 00");
        bytes(Reports.prefix(3,Reports.media(205)),"03 CD 00");
        String example="abc123abc hello nihaozhongguo aaaaaaaa";
        for(boolean careful:new boolean[]{false,true}){
            StrokeQueue stream=new StrokeQueue();
            for(char c:example.toCharArray())stream.tap(Typing.stroke(c),0);
            int pos=0,reports=0,prior=0;
            while(!stream.isEmpty()){
                int code=decode(stream.remove().report(0));reports++;
                if(code!=0){
                    check(code!=prior && code==Typing.stroke(example.charAt(pos++)));
                    check(prior==0);
                }
                prior=code;
            }
            check(pos==example.length() && prior==0);
            check(reports==2*pos);
            check(StrokeQueue.interval(false,careful)==(careful?50:22));
            check(StrokeQueue.interval(true,careful)==(careful?50:0));
            System.out.println("careful="+careful+" chars="+pos+" reports="+reports);
            stream.tap(4,0);stream.tap(5,0);decode(stream.remove().report(0));stream.clear();
            check(stream.isEmpty());
        }
        check(Gestures.factor(20,20,45,3)==1 && Gestures.factor(45,20,45,3)==3);
        check(Gestures.factor(0,8,28,5)==0.2f && Gestures.factor(28,8,28,5)==5);
        check(Gestures.compression(100)==1 && Gestures.compression(400)==0.5f);
        check(Math.abs(Gestures.travel(55,0.05)-2.475)<1e-6);
        check(Math.abs(Gestures.travel(44,0.2)-8.8*(1-Math.exp(-1)))<1e-6);
        g.begin(0,0,0,0);g.wheel(15,15,0.2f);check(!g.fling(15));
        g.begin(0,0,0,0);g.wheel(16,16,0.2f);check(g.fling(56));check(!g.fling(57));
        g.begin(0,0,0,0);g.wheel(10,20,0.2f);check(!g.fling(20));
        g.begin(0,0,0,0);check(g.wheel(100,100,1)==2);check(g.coast(107)==0);
        check(g.coast(108)==2);check(g.wheel(-2,109,1)==0);
        check(g.wheel(-2,116,1)==-1);
        g.begin(0,0,0,0);check(!g.pending());
        for(int step:new int[]{8,16,33}){
            g.begin(0,0,0,0);g.wheel(64,32,0.18f);check(g.fling(32));
            int total=0;for(int t=32+step;t<2000;t+=step)total+=g.coast(t);
            check(total>0 && !g.pending());
            g.begin(0,0,0,0);
            int up=g.wheel(-64,32,0.18f);
            check(Reports.mouse(0,0,0,up)[3]<0 && g.fling(32));
            int upTail=0;
            for(int t=32+step;t<2000;t+=step){
                int frame=g.coast(t);
                check(frame<=0);
                upTail+=frame;
            }
            check(upTail==-total && !g.pending());
        }
        delta[0]=0;m.down(0,0,0,false);m.move(1,0.9f,0,1,2,false);
        m.move(1,-0.3f,0,1,5,false);check(delta[0]==-1);
        m.down(0,0,0,true);m.move(1,3,3,1,5,false);check(m.up(3,3,8)==1);
        Gestures.Axes axes=new Gestures.Axes();
        axes.accept(2,6,2,6);check(axes.x==0 && axes.y==6);
        axes.accept(23,0,25,6);check(axes.mode==3 && axes.x==25);
        axes.reset();axes.accept(8,2,8,2);check(axes.x==8 && axes.y==0);
        axes.reset();axes.accept(12,12,12,12);check(axes.mode==3 && axes.decided);
        for(boolean rail:new boolean[]{false,true})for(boolean reverse:new boolean[]{false,true}){
            for(int dy:new int[]{-32,32}){
                g.begin(0,0,0,0);
                int firstTick=g.wheel(dy,20,Gestures.scrollRate(0.15f,rail,reverse));
                int expected=rail ? -Integer.signum(dy) : Integer.signum(dy)*(reverse?-1:1);
                check(Integer.signum(Reports.mouse(0,0,0,firstTick)[3])==expected);
                check(g.fling(20));
                int coastTicks=0;
                for(int t=36;t<1600;t+=16)coastTicks+=g.coast(t);
                check(Integer.signum(coastTicks)==expected);
            }
        }
        Gestures pan=new Gestures();pan.begin(0,0,0,0);
        check(pan.wheel(10,20,0.1f)==1);
        check(pan.wheel(-2,40,0.1f)==0);
        PointerQueue horizontal=new PointerQueue();
        horizontal.add(0,0,0,-1,150,10,10);
        PointerQueue.Frame horizontalFrame=horizontal.take();
        bytes(horizontalFrame.report(10),"00 00 00 FF 7F");
        bytes(horizontalFrame.next(),"00 00 00 00 17");
        check(horizontalFrame.next()==null);
        TouchPulse pulse=new TouchPulse();
        pulse.begin(100);
        check(!pulse.moved(32,0,160));
        check(!pulse.moved(0,0,200));
        check(pulse.moved(1,0,200));
        check(!pulse.moved(100,0,200));
        check(!pulse.moved(0,31,300));
        check(pulse.moved(0,-1,301));
        pulse.begin(400);check(!pulse.moved(31,0,600));
        pulse.begin(605);check(!pulse.moved(1,0,705));
        check(pulse.moved(24,24,706));
        pulse.begin(1000);
        int buzzes=0;
        for(int ms=1001;ms<=2000;ms++)if(pulse.moved(10,0,ms))buzzes++;
        check(buzzes==11);
        Paste paste=new Paste("\u201cHi\u201d\u00a0it\u2019s\u2026\r\nok\r\u2014\tx");
        check(paste.text.equals("\"Hi\" it's...\nok\n-\tx") && paste.replaced==6 && paste.skipped==0);
        paste=new Paste("a\u00e9b\u4f60\u00e9\ud83d\ude00\b\u001b\u007fc");
        check(paste.text.equals("abc") && paste.skipped==7 && paste.sample.equals("\u00e9\u4f60\ud83d\ude00"));
        StringBuilder printable=new StringBuilder("\n\t");
        for(char c=' ';c<='~';c++)printable.append(c);
        paste=new Paste(printable.toString());
        check(paste.text.equals(printable.toString()) && paste.replaced==0 && paste.skipped==0);
        check(new Paste("\u4f60\u597d").text.isEmpty() && new Paste("").text.isEmpty());
        check(Paste.seconds(1024,50)==102 && Paste.seconds(10000,22)==440);
        check(Paste.duration(59,true).equals("59 s") && Paste.duration(1000,true).equals("17 min"));
        check(Typing.backspaces(3).equals("\b\b\b") && Typing.backspaces(0).isEmpty());
        check(Typing.trackPinyin("nihao",Typing.backspaces(3)).equals("ni"));
        System.out.println(tests+" checks passed");
    }
}
