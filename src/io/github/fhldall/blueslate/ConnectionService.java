package io.github.fhldall.blueslate;

import android.app.*;
import android.content.*;
import android.os.*;

public final class ConnectionService extends Service {
    static final String STOP="io.github.fhldall.blueslate.STOP";
    private Link link;
    private int pendingStarts;
    final class LocalBinder extends Binder {
        Link attach(Main screen){
            SharedPreferences prefs=screen.getPreferences(MODE_PRIVATE);
            boolean wantBle=Link.BLE_ENABLED && prefs.getBoolean("ble",false);
            if(link!=null && (link.mouseOnly!=prefs.getBoolean("mouseOnly",false)
                    || (!link.bleMode && link.compact!=prefs.getBoolean("compact",true))
                    || link.bleMode!=wantBle
                    || (link.ble!=null && !link.mouseOnly && link.ble.shared!=link.singleReport()))){
                link.close();link=null;
            }
            if(link==null)link=new Link(ConnectionService.this,prefs);
            link.ui=screen;
            return link;
        }
    }
    private final LocalBinder binder=new LocalBinder();
    @Override public IBinder onBind(Intent i){return binder;}
    void beginForeground(){
        startForegroundService(new Intent(this,ConnectionService.class));
        pendingStarts++;
    }
    // Android kills the app if a requested start is stopped before startForeground().
    // onStartCommand ends the service itself when it is no longer wanted.
    void endForeground(){
        if(pendingStarts>0)return;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }
    @Override public int onStartCommand(Intent request,int flags,int start){
        if(request==null){stopSelf();return START_NOT_STICKY;}
        if(STOP.equals(request.getAction())){
            if(link!=null)link.userDisconnect();
            endForeground();return START_NOT_STICKY;
        }
        if(pendingStarts>0)pendingStarts--;
        String id="hid_connection";
        NotificationManager manager=getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(id,Lang.t("蓝牙连接","Bluetooth Connection"),NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent close=PendingIntent.getService(this,1,new Intent(this,ConnectionService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(this,id).setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(Lang.t("蓝触板 · 蓝牙连接","BlueSlate · Connected"))
            .setContentText(link==null || link.host==null
                ?Lang.t("正在保持经典蓝牙配对与连接，点击返回","Keeping Classic Bluetooth HID active for pairing")
                :Lang.t("正在保持键鼠连接，点击返回控制","Keeping HID connection active. Tap to return."))
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
            .addAction(new Notification.Action.Builder(null,Lang.t("断开","Disconnect"),close).build()).build();
        startForeground(16,n);
        if(link==null || !link.serviceStarted || !link.allowed())endForeground();
        return START_NOT_STICKY;
    }
    @Override public void onTaskRemoved(Intent root){
        if(link!=null)link.userDisconnect();
        endForeground();super.onTaskRemoved(root);
    }
    @Override public void onDestroy(){
        if(link!=null){link.serviceStarted=false;link.close();link=null;}
        super.onDestroy();
    }
}
