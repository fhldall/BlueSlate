from pathlib import Path
src=Path('src/io/github/fhldall/blueslate/Link.java').read_text('utf8')
def block(a,b):return src[src.index(a):src.index(b,src.index(a))]
text="""package io.github.fhldall.blueslate;
import java.util.*;
class RadioTest {
 static long now;
 static class SystemClock{static long uptimeMillis(){return now;}}
 static class BluetoothDevice{}
 static class BluetoothHidDevice {
    int refused,attempts;
    List<Integer> out=new ArrayList<>();
    boolean sendReport(BluetoothDevice device,int id,byte[] data){
       attempts++; if(refused-->0)return false;
       out.add((data[0]&255)*256+(data[2]&255));return true;
    }
 }
 static class BleLink{
    boolean send(int id,byte[] data,java.util.function.Consumer<Boolean> done){throw new AssertionError();}
 }
 static class Loop{
    TreeMap<Long,ArrayDeque<Runnable>> events=new TreeMap<>();
    void post(Runnable r){postAtTime(r,null,now);}
    void postAtTime(Runnable r,Object token,long at){events.computeIfAbsent(at,t->new ArrayDeque<>()).add(r);}
    void removeCallbacksAndMessages(Object o){} // intentionally run stale tasks to check their guards
    void one(){now=events.firstKey();ArrayDeque<Runnable> tasks=events.get(now); Runnable task=tasks.remove();if(tasks.isEmpty())events.remove(now);task.run();}
    void drain(){int limit=10000;while(!events.isEmpty()){if(--limit==0)throw new AssertionError();one();}}
 }
 boolean compact=true,bleMode,typing,failed;
 byte[] keys;
 long lastInput;
 int pendingText;
 BluetoothDevice host=new BluetoothDevice();
 BluetoothHidDevice hid=new BluetoothHidDevice();
 BleLink ble;
 PointerQueue pointer=new PointerQueue();
 Latency latency=new Latency();
 Loop writer=new Loop(),handler=writer;
 RadioTest ui=this,prefs=this;
 KeyState chord=new KeyState();
 TextRun run;
 void failedKeys(BluetoothDevice device){stopTyping();failed=true;if(!bleMode)key(0,0);}
 void key(int mods,int code){classicSend(hid,host,1,Reports.key(mods,code));}
 boolean optionValue(String name,boolean fallback){return fallback;}
 void status(String msg){failed=true;}
 void stopTyping(){run.cancel();run=null;typing=false;}
"""+block('    boolean classicSend(', '    boolean writeReport(')+block('    void dispatch(', '    int mediaUsage;')+"""
 void queue(int... values){if(run==null)run=new TextRun();pendingText+=values.length;typing=true;run.append(values);}
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
    RadioTest t=new RadioTest();
    t.run=t.new TextRun(); t.run.state(Reports.key(2,4));t.run.state(Reports.key(0,0));t.queue(5,5);t.writer.drain();
    check(t.hid.out.equals(Arrays.asList(516,0,5,0,5,0)) && t.run==null && t.pendingText==0);
    t=new RadioTest();t.run=t.new TextRun();t.run.state(Reports.key(0,76));t.writer.one();t.run.state(Reports.key(0,0));
    t.writer.drain();check(t.hid.out.equals(Arrays.asList(76,0)) && !t.typing && t.run==null);
    t=new RadioTest();t.run=t.new TextRun();t.run.state(Reports.key(1,0));t.run.state(Reports.key(1,6));t.writer.one();t.stopTyping();t.key(0,0);t.writer.drain();
    check(t.hid.out.equals(Arrays.asList(256,0)));
    t=new RadioTest();long base=now;t.queue(4);t.writer.one();
    t.run.state(Reports.key(1,0));t.run.state(Reports.key(1,76));t.run.state(Reports.key(0,0));t.writer.drain();
    check(t.hid.out.equals(Arrays.asList(4,0,256,332,0)) && now-base==250);
    t=new RadioTest();t.chord.held=2;t.queue(516);t.writer.one();t.writer.one();
    t.chord.held=0;t.run.state(Reports.key(0,0));t.writer.drain();
    check(t.hid.out.equals(Arrays.asList(516,512,0)));
    t=new RadioTest();t.run=t.new TextRun();t.run.state(Reports.key(0,4));t.run.state(Reports.key(0,5));
    t.writer.one();t.pointer=new PointerQueue();t.writer.drain();check(t.hid.out.equals(Arrays.asList(4)));
    t=new RadioTest();t.hid.refused=1;t.queue(4,4);t.writer.one();t.queue(5);t.writer.drain();
    check(t.hid.out.equals(Arrays.asList(4,0,4,0,5,0)));check(t.hid.attempts==7 && !t.typing && t.pendingText==0);
    t=new RadioTest();t.queue(4,5);t.writer.one();t.stopTyping();t.key(0,0);t.writer.drain();check(t.hid.out.equals(Arrays.asList(4,0)));
    t=new RadioTest();t.queue(4,5);t.writer.one();BluetoothHidDevice old=t.hid;t.pointer=new PointerQueue();t.hid=new BluetoothHidDevice();t.writer.drain();check(old.out.equals(Arrays.asList(4)) && t.hid.out.isEmpty());
    t=new RadioTest();t.hid.refused=2;t.queue(4,5);t.writer.drain();check(t.failed && t.hid.attempts==3 && t.hid.out.equals(Arrays.asList(0)));
    t=new RadioTest();for(int i=0;i<1024;i++)t.queue(4+i%26);t.writer.drain();check(!t.typing && t.hid.out.size()==2048);
    for(int i=0;i<1024;i++){check(t.hid.out.get(2*i)==4+i%26);check(t.hid.out.get(2*i+1)==0);}
    System.out.println("Radio simulation passed: refused once, cancel, switch, refused twice, 1024 letters in order");
 }
}
"""
Path('build/generated/RadioTest.java').write_text(text,'utf8')
