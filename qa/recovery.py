from pathlib import Path
s=Path('src/io/github/fhldall/blueslate/Link.java').read_text('utf8')
def block(a,b):
 i=s.index('    '+a)
 return s[i:s.index('    '+b,i)]
Path('build/generated/Recovery.java').write_text("""import java.util.*;
class Recovery {
 static class BluetoothDevice { String getAddress(){return "A";} }
 static class BluetoothProfile {static final int STATE_CONNECTED=2;}
 BluetoothDevice host=new BluetoothDevice(), pending,switching;
 Recovery handler=this,ui=this,hid=this,adapter=this,prefs=this;
 boolean ready=true,manual,closed,bleMode,auto=true,permitted=true,clickDown=true;
 int held=1,tries,clears,invalidations,releases,delay,connection;
 byte[] keys={1,2};
 Runnable reconnect=this::attempt,timeout=()->{},lift=()->{},pulse=()->{};
 void removeCallbacks(Runnable r){if(r==reconnect)delay=0;}
 void postDelayed(Runnable r,int d){if(r==reconnect)delay=d;}
 boolean allowed(){return permitted;}
 boolean isEnabled(){return true;}
 boolean contains(String k){return true;}
 String getString(String k,String def){return "A";}
 boolean getBoolean(String k,boolean def){return auto;}
 List<BluetoothDevice> getBondedDevices(){return Arrays.asList(new BluetoothDevice());}
 int getConnectionState(BluetoothDevice d){return connection;}
 void connect(BluetoothDevice d){pending=d;}
 void status(String msg){} void background(){} void updateLeds(byte b){} void deviceChanged(){}
 String tr(String z,String e){return z;}
 void clearInputs(){clears++;} void invalidatePointer(){invalidations++;} void releaseKeyboard(){releases++;}
"""+block('void stopRetry()', 'void updateAuto()')+block('String savedKey()', 'void disconnectCurrent()')+block('void reset(String msg)', 'boolean clickDown;')+block('void checkLink(', 'void dispatch(')+"""
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
    Recovery r=new Recovery();r.failedKeys(r.host);
    check(r.host==null && r.delay==900 && r.invalidations==1 && r.held==0 && !r.clickDown && Arrays.equals(r.keys,new byte[8]));
    r.attempt();check(r.pending!=null);
    r=new Recovery();r.manual=true;r.reset("");check(r.delay==0 && r.pending==null);
    r=new Recovery();r.auto=false;r.reset("");check(r.delay==0);
    r=new Recovery();r.permitted=false;r.checkLink(r.host);check(r.host==null && r.delay==0);
    r=new Recovery();r.connection=2;r.failedKeys(r.host);check(r.host!=null && r.releases==1 && r.delay==0);
    r=new Recovery();BluetoothDevice next=new BluetoothDevice();r.switching=next;r.reset("");check(r.pending==next && r.delay==0);
    r=new Recovery();r.host=null;for(int d:new int[]{900,2500,5000,10000,30000,60000,120000,300000,300000}){r.retry();check(r.delay==d);}
    r.restartRetry();check(r.delay==900 && r.tries==1);
    r.tries=MAX_TRIES;r.retry();check(r.delay==0 && r.tries==0);
    r.restartRetry();check(r.delay==900);
    r=new Recovery();r.restartRetry();check(r.delay==0);
    r=new Recovery();r.host=null;r.manual=true;r.restartRetry();check(r.delay==0 && r.tries==0);
    r=new Recovery();r.host=null;r.auto=false;r.restartRetry();check(r.delay==0);
    r=new Recovery();r.host=null;r.pending=new BluetoothDevice();r.tries=7;r.restartRetry();check(r.delay==0 && r.tries==0);
    System.out.println("Recovery checks passed: stale state, retry limits, manual disconnect, permissions, host switch");
 }
}
""",'utf8')
