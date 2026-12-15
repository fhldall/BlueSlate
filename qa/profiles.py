from pathlib import Path
src=Path('src/io/github/fhldall/blueslate/Main.java').read_text('utf8')
segment=src[src.index('    String profile='):src.index('    void deviceChanged()')]
Path('build/generated/Profiles.java').write_text("""package io.github.fhldall.blueslate;
import java.util.*;
class Profiles{
 static class Device {String id;Device(String name){id=name;}String getAddress(){return id;}}
 Device host;
 Profiles prefs=this,link=this;
 HashMap<String,Object> values=new HashMap<>();
 int getInt(String k,int fallback){return (int)values.getOrDefault(k,fallback);}
 boolean getBoolean(String k,boolean fallback){return (boolean)values.getOrDefault(k,fallback);}
 float speed,scrollSpeed,density=3;
 boolean inertia,bleMode;
 boolean allowed(){return true;}
 Profiles getResources(){return this;} Profiles getDisplayMetrics(){return this;}
"""+segment+"""
 void run(){
   String k="safeKeys";
   if(!optionValue(k,!bleMode))throw new AssertionError();
   bleMode=true;if(optionValue(k,!bleMode))throw new AssertionError();
   bleMode=false;values.put(k,false);
   if(optionValue(k,true))throw new AssertionError();
   values.put(deviceKey(k),true);
   host=new Device("A");loadDeviceSettings();
   if(!optionValue(k,true))throw new AssertionError();
   values.put(deviceKey(k),false);
   host=new Device("B");loadDeviceSettings();
   if(!optionValue(k,true))throw new AssertionError();
   host=new Device("A");loadDeviceSettings();
   if(optionValue(k,true))throw new AssertionError();
   bleMode=true;values.put(deviceKey(k),true);
   if(!optionValue(k,false))throw new AssertionError();
   bleMode=false;if(optionValue(k,true))throw new AssertionError();
   values.put("speed",20);host=new Device("A");loadDeviceSettings();
   if(speed!=3 || !inertia)throw new AssertionError();
   values.put(deviceKey("speed"),45);values.put(deviceKey("inertia"),false);
   host=new Device("B");loadDeviceSettings();
   if(speed!=3 || !inertia)throw new AssertionError();
   values.put(deviceKey("wheel"),28);
   host=new Device("A");loadDeviceSettings();
   if(speed!=9 || inertia || scrollSpeed!=0.125f)throw new AssertionError();
   host=new Device("B");loadDeviceSettings();
   if(scrollSpeed!=0.625f)throw new AssertionError();
   host=null;loadDeviceSettings();
   if(speed!=3 || scrollSpeed!=0.125f || !inertia)throw new AssertionError();
 }
 public static void main(String[] args){new Profiles().run();System.out.println("A-B-A-B-default profile isolation passed");}
}
""",'utf8')
