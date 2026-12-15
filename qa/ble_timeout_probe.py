"""Offline watchdog regression test invoked by build.py."""
from pathlib import Path
from tempfile import TemporaryDirectory
import subprocess
base=Path(__file__).resolve().parent.parent
root=base/'src/io/github/fhldall/blueslate'
def read(name):
    return (root/(name+'.java')).read_text('utf8')
def section(s,start,end):
    a=s.index(start)
    return s[a:s.index(end,a)]
ble=read('BleLink')
link=read('Link')
main=read('Main')
radio=(base/'build/generated/RadioTest.java').read_text('utf8')
# Keep a live dependency on both the production queue and watchdog.
actual=section(link,'    void dispatch(', '    int mediaUsage;')
assert actual in radio
sim=section(radio,'package io.', ' static class BleLink{').replace('import java.util.*;','import java.util.*; import java.util.function.Consumer;')
sim+=''' static class BluetoothGattCharacteristic {
    void setValue(byte[] data){}
 }
 static class Build { static class VERSION { static int SDK_INT=35; } }
 static class FakeGatt {
    int sent;
    int notifyCharacteristicChanged(BluetoothDevice d,BluetoothGattCharacteristic c,boolean confirm,byte[] data){sent++;return 0;}
    boolean notifyCharacteristicChanged(BluetoothDevice d,BluetoothGattCharacteristic c,boolean confirm){throw new AssertionError();}
 }
 static class Callback { public void onNotificationSent(BluetoothDevice d,int status){} }
 static class BleLink extends Callback {
    boolean closed,shared,busy,mousePrimed,announced=true;Object attempt=new Object();BluetoothDevice target;
    int completed,GATT_SUCCESS=0;
    BluetoothDevice peer=new BluetoothDevice();
    FakeGatt server=new FakeGatt();
    HashMap<Integer,BluetoothGattCharacteristic> inputs=new HashMap<>();
    HashSet<BluetoothGattCharacteristic> subscribed=new HashSet<>();
    ArrayDeque<Packet> packets=new ArrayDeque<>();
    Packet flight;
    BleLink link=this,main=this;
    boolean mouseOnly;
    int disconnects;String lastStatus;
    Runnable timer;
    long due;
    BleLink(){BluetoothGattCharacteristic key=new BluetoothGattCharacteristic();inputs.put(Reports.KEY,key);subscribed.add(key);}
    void postDelayed(Runnable r,int dt){timer=r;due=now+dt;}
    void removeCallbacks(Runnable r){if(timer==r)timer=null;}
    void post(Runnable r){r.run();}
    void status(String s){lastStatus=s;}
    void disconnect(BluetoothDevice d){disconnects++;}
    void reset(String s){lastStatus=s;}
    void expire(){check(timer!=null);now=due;timer.run();}
    void reply(boolean ok){now+=7;onNotificationSent(peer==null?new BluetoothDevice():peer,ok?0:133);}
'''
sim+=section(ble,'    static class Packet {','    BluetoothGattCharacteristic output,control;')
sim+=section(ble,'    synchronized boolean send(int n,byte[] data,Consumer','    synchronized void close(){')
sim+=' }\n'+section(radio,' static class Loop{',' void stopTyping(){')+section(main,'    void stopTyping(){','    final Map<TextView,String> shiftLabels=')
sim+=section(radio,'    boolean classicSend(', ' public static void main(String[] args){')
sim+=''' public static void main(String[] args) {
    RadioTest a=new RadioTest();a.ble();a.test(38);a.writer.drain();
    for(int i=0;i<76;i++){a.ble.reply(true);a.writer.drain();}
    check(a.ble.server.sent==76 && a.ble.timer==null && !a.typing);
    a.assertTest("完成 38/38");System.out.println("CONTROL: 76/76 notification callbacks => "+a.latency.fixedTest());
    RadioTest b=new RadioTest();b.ble();b.test(38);b.writer.drain();
    b.ble.reply(false);b.writer.drain();b.assertTest("失败 0/38");check(!b.typing);
    System.out.println("CONTROL: failure callback => "+b.latency.fixedTest());
    RadioTest c=new RadioTest();c.ble();c.test(38);c.writer.drain();
    c.ble.reply(true);c.writer.drain();c.ble.reply(true);c.writer.drain();
    check(c.ble.flight!=null && c.ble.timer!=null && c.ble.due-now==2500);
    c.ble.expire();c.writer.drain();
    check(c.ble.disconnects==1 && c.ble.flight==null && !c.ble.busy && c.ble.timer==null && c.ble.lastStatus.contains("中断"));
    c.assertTest("失败 1/38");check(!c.typing && c.latency.failed==1 && c.ble.peer==null);
    now+=30000;c.ble.reply(true);c.writer.drain();
    c.assertTest("失败 1/38");check(!c.typing && c.latency.failed==1);
    System.out.println("PASS: timeout completes the failed report once without a disconnect callback.");
    RadioTest d=new RadioTest();d.ble();BleLink channel=d.ble;
    Object old=channel.attempt;channel.attempt=new Object();channel.recover(channel.peer,old);
    check(channel.peer!=null && channel.disconnects==0);
    int[] failures={0};
    for(int i=0;i<3;i++)check(channel.send(1,new byte[8],ok->{if(!ok)failures[0]++;}));
    channel.expire();check(failures[0]==3 && channel.disconnects==1 && channel.packets.isEmpty());
    System.out.println("PASS: pending callbacks resolved once, stale recovery ignored.");
 }
}
'''
with TemporaryDirectory(dir=base/'build') as tmp:
    folder=Path(tmp)
    case=folder/'RadioTest.java'
    case.write_text(sim,encoding='utf8')
    sources=[str(root/(name+'.java')) for name in ('KeyState','Lang','Latency','PointerQueue','Reports','StrokeQueue')]
    subprocess.run(['javac','-encoding','UTF-8','-d',str(folder),*sources,str(case)],check=True)
    subprocess.run(['java','-Dfile.encoding=UTF-8','-cp',str(folder),'io.github.fhldall.blueslate.RadioTest'],check=True)
