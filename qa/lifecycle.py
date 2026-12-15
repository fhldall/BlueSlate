from pathlib import Path
root=Path('src/io/github/fhldall/blueslate')
def code(name,start,end):
 s=(root/(name+'.java')).read_text('utf8')
 return s[s.index(start):s.index(end,s.index(start))]

s="""import java.util.*;
class ConnectionService {
 static final int MODE_PRIVATE=0;
 static class Binder {}
 static class SharedPreferences extends HashMap<String,Boolean>{boolean getBoolean(String k,boolean d){return getOrDefault(k,d);}}
 static class Main {
    SharedPreferences prefs=new SharedPreferences();
    SharedPreferences getPreferences(int m){return prefs;}
 }
 static class Ble {boolean shared;}
 static class Link {
    static final boolean BLE_ENABLED=false;
    boolean mouseOnly,bleMode,closed,compact=true;
    SharedPreferences prefs;
    Main ui;
    Ble ble;
    Link(ConnectionService s,SharedPreferences p){prefs=p;mouseOnly=p.getBoolean("mouseOnly",false);bleMode=BLE_ENABLED && p.getBoolean("ble",false);if(bleMode){ble=new Ble();ble.shared=singleReport();}}
"""+code("Link","    boolean singleReport(){","    String savedKey()")+"""
    void close(){closed=true;ui=null;}
    boolean allowed(){return true;}
    ConnectionService service=new ConnectionService();
 }
 ConnectionService getApplicationContext(){return this;}
"""+code("ConnectionService","    private Link link;","    private final LocalBinder")+"""
 static class BluetoothDevice {
    static int TRANSPORT_LE=2;
    BluetoothGatt connectGatt(ConnectionService c,boolean auto,BluetoothGattCallback cb,int transport){check(!auto && transport==2);return new BluetoothGatt();}
 }
 static class BluetoothGatt {
    static int CONNECTION_PRIORITY_HIGH=1;
    int requests;
    boolean closed;
    boolean requestConnectionPriority(int kind){check(kind==1 && !closed); requests++;return true;}
    void close(){closed=true;}
 }
 static class BluetoothGattCallback {public void onConnectionStateChange(BluetoothGatt g,int r,int s){}}
 static class BluetoothProfile {static int STATE_CONNECTED=2,STATE_DISCONNECTED=0;}
 static int GATT_SUCCESS=0;
 BluetoothDevice peer=new BluetoothDevice();
 boolean closed,announced;
 ConnectionService main=this;
 void post(Runnable r){r.run();}
"""+code("BleLink","    BluetoothGatt priorityClient;","    volatile String detail=")+"""
"""+code("BleLink","    static int cccdMask(","    String cccdKey(")+"""
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
    ConnectionService owner=new ConnectionService();
    LocalBinder binder=owner.new LocalBinder();
    Main first=new Main(), second=new Main();second.prefs=first.prefs;
    Link a=binder.attach(first);
    check(binder.attach(second)==a && a.ui==second && !a.closed && !a.bleMode && a.ble==null);
    second.prefs.put("ble",true);
    Link b=binder.attach(second);check(!a.closed && b==a && !b.bleMode && b.ble==null);
    second.prefs.put("compact",false);
    Link c=binder.attach(second);check(a.closed && c!=a && !c.bleMode && c.ble==null);
    second.prefs.put("mouseOnly",true);
    Link d=binder.attach(second);check(c.closed && d.mouseOnly && !d.bleMode && d.ble==null);
    owner.openPriority(owner.peer);check(owner.priorityClient==null);
    owner.announced=true;
    owner.openPriority(new BluetoothDevice());check(owner.priorityClient==null);
    owner.openPriority(owner.peer);BluetoothGatt original=owner.priorityClient;
    owner.openPriority(owner.peer);check(owner.priorityClient==original);
    owner.priorityCallback.onConnectionStateChange(original,0,2);check(original.requests==1);
    owner.closePriority();check(original.closed);
    owner.openPriority(owner.peer);BluetoothGatt other=owner.priorityClient;
    owner.priorityCallback.onConnectionStateChange(original,0,2);check(original.requests==1 && other.requests==0);
    owner.priorityCallback.onConnectionStateChange(other,133,0);check(other.closed && owner.priorityClient==null && owner.announced);
    check(cccdMask(true,true,false)==3 && cccdMask(false,false,false)==0 && cccdMask(true,true,true)==7);
    check(allowsConnection(true,null,null,"AA:BB",false,null,null));
    check(!allowsConnection(false,null,null,"AA:BB",false,null,null));
    check(allowsConnection(false,null,"AA:BB","AA:BB",false,"PC","PC"));
    check(allowsConnection(false,null,"AA:BB","CC:DD",true,"PC","PC"));
    check(!allowsConnection(false,null,"AA:BB","CC:DD",false,"PC","PC"));
    check(!allowsConnection(false,"AA:BB","AA:BB","CC:DD",true,"PC","PC"));
    System.out.println("Binding and BLE callback simulations passed");
 }
}
"""
Path('build/generated/ConnectionService.java').write_text(s,'utf8')
