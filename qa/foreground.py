"""A foreground start that is cancelled at once must still reach startForeground()."""
from pathlib import Path

src = Path("src/io/github/fhldall/blueslate/ConnectionService.java").read_text("utf8")


def cut(start, end):
    a = src.index(start)
    return src[a:src.index(end, a)]


body = (cut("    private int pendingStarts;", "    final class LocalBinder")
        + cut("    void beginForeground(){", "    @Override public int onStartCommand(")
        + cut("    @Override public int onStartCommand(", "        String id=").replace("@Override ", "")
        + cut("        startForeground(16,n);", "    @Override public void onTaskRemoved("))

Path("build/generated/Foreground.java").write_text("""
class Foreground {
 static final String STOP="stop";
 static final int START_NOT_STICKY=2,STOP_FOREGROUND_REMOVE=1;
 static class ConnectionService {}
 static class Intent {
    String action;
    Intent(Object owner,Class<?> type){}
    String getAction(){return action;}
 }
 static class Link {
    boolean serviceStarted;
    boolean allowed(){return true;}
    void userDisconnect(){serviceStarted=false;}
 }
 Link link=new Link();
 Object n;
 int requested;
 boolean shown,running,reached;
 void startForegroundService(Intent i){requested++;running=true;}
 void startForeground(int id,Object n){shown=reached=true;if(requested>0)requested--;}
 void stopForeground(int mode){shown=false;}
 void stopSelf(){check(requested==0);running=false;}
 void deliver(){
    reached=false;
    onStartCommand(new Intent(this,ConnectionService.class),0,1);
    check(reached);
 }
"""
+ body + """
 void begin(){beginForeground();link.serviceStarted=true;}
 void end(){link.serviceStarted=false;endForeground();}
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
    Foreground f=new Foreground();
    f.begin();f.deliver();check(f.shown && f.running);
    f.end();check(!f.shown && !f.running);

    f=new Foreground();f.begin();f.end();check(f.running);
    f.deliver();check(!f.shown && !f.running);

    f=new Foreground();f.begin();f.end();f.begin();
    f.deliver();check(f.shown && f.running);
    f.end();check(f.running);
    f.deliver();check(!f.shown && !f.running);

    f=new Foreground();f.begin();f.link=null;f.deliver();check(!f.shown && !f.running);

    f=new Foreground();f.begin();
    Intent stop=new Intent(f,ConnectionService.class);stop.action=STOP;
    f.onStartCommand(stop,0,1);check(f.running);
    f.deliver();check(!f.running);
    System.out.println("Foreground start/stop ordering passed");
 }
}
""", "utf8")
