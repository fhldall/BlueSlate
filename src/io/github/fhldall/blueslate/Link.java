package io.github.fhldall.blueslate;

import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.os.*;
import java.util.*;

final class Link extends BluetoothHidDevice.Callback implements BluetoothProfile.ServiceListener {
    final ConnectionService service;
    Main ui;
    String tr(String z,String e){return Lang.t(z,e);}
    boolean allowed(){return Main.hasBluetooth(service);}
    void status(String msg){if(ui!=null && !closed)ui.status(msg);}
    void clearInputs(){if(ui!=null)ui.clearInputs();}
    void offerClassic(String msg){if(ui!=null && foreground)ui.offerClassic(msg);}
    void detach(Main activity){
        if(activity!=ui)return;
        foreground=false;choosing=false;
        handler.removeCallbacks(pulse);
        clearInputs();
        ui=null;
    }
    final boolean mouseOnly;
    final Handler handler=new Handler(Looper.getMainLooper());
    final BluetoothAdapter adapter;
    final HandlerThread output=new HandlerThread("BlueSlate-HID",android.os.Process.THREAD_PRIORITY_DISPLAY);
    final Handler writer;
    volatile PointerQueue pointer=new PointerQueue();
    long lastMove;
    volatile Latency latency=new Latency();
    boolean keepAwake,foreground,accelerate;
    int interval;
    static final int[] RATES={6,8,12,16};
    long lastInput;
    final Runnable pulse=this::idlePulse;
    void schedulePulse(){
        handler.removeCallbacks(pulse);
        if(foreground && keepAwake && host!=null)handler.postDelayed(pulse,400);
    }
    void idlePulse(){
        if(ui==null || !foreground || !keepAwake || host==null)return;
        if(held==0 && ui.buttons==0 && !ui.typing && ui.active==0 &&
                SystemClock.uptimeMillis()-lastInput>=400 && allowed()){
            // Zero motion only while idle, serialized with button changes.
            if(pointer.empty())edge(0,Latency.Kind.PULSE);
        }
        schedulePulse();
    }
    BluetoothHidDevice hid;
    BluetoothDevice host, pending;
    boolean ready, opening, registering, closed;
    final boolean compact;
    volatile byte[] keys=new byte[8];
    int held;
    boolean timeoutHelped;
    final Runnable timeout=this::onTimeout; void onTimeout(){
        if(pending!=null){
            BluetoothDevice timedOut=pending;
            if(ble!=null)ble.disconnect(timedOut);
            else if(hid!=null)hid.disconnect(timedOut);
            reset(tr("连接超时，点连接或检查配对","Connection timed out; check pairing"));
            if(bleMode && BLE_ENABLED && tries==0)offerClassic(tr("电脑没有接入 BLE 键鼠服务","Host did not attach to BLE HID"));
            else if(!bleMode && ui!=null && foreground && !timeoutHelped){timeoutHelped=true;ui.showPairingHelp(timedOut);}
        }
    };
    static final boolean BLE_ENABLED=false;
    boolean bleFallback;
    Link(ConnectionService service,SharedPreferences prefs){
        output.start();
        writer=new Handler(output.getLooper());
        this.service=service;this.prefs=prefs;mouseOnly=prefs.getBoolean("mouseOnly",false);
        boolean savedBle=prefs.getBoolean("ble",false);
        bleMode=BLE_ENABLED && savedBle;
        if(savedBle && !BLE_ENABLED){
            bleFallback=true;
            prefs.edit().putBoolean("ble",false).apply();
        }
        compact=!bleMode && prefs.getBoolean("compact",true);registerEvents();
        interval=prefs.getInt("interval",prefs.getBoolean("smooth",false)?16:8);
        accelerate=prefs.getBoolean("accelerate",false);
        keepAwake=prefs.getBoolean("keepAwake",false);
        adapter=service.getSystemService(BluetoothManager.class).getAdapter();
    }
    boolean choosing;

    // Ask the OS for the real profile. A vendor name or a hidden system property
    // cannot tell us whether this process can actually register a HID device.
    final Runnable profileTimeout=this::profileExpired;
    void profileExpired(){
        if(closed || !opening || hid!=null)return;
        opening=false;
        unavailable(tr("经典蓝牙键鼠服务未响应","Classic HID service timed out"));
    }
    void unavailable(String reason){
        choosing=false;
        if(!BLE_ENABLED){
            status(reason+tr("（本版暂仅支持经典蓝牙）"," (Classic BT only in this build)"));
            return;
        }
        status(reason+tr("，可在设置尝试 BLE","; try BLE in Settings"));
        if(!foreground || ui==null || closed || !allowed() || host!=null || prefs.contains("ble")
                || prefs.contains("lastClassic") || !adapter.isEnabled())return;
        if(adapter.getBluetoothLeAdvertiser()==null)return;
        prefs.edit().putBoolean("ble",true).apply();
        ui.toast(reason+tr("，改用 BLE，可在设置切回","; switched to BLE"));
        ui.recreate();
    }
    void openProfile(){
        if(opening || hid!=null)return;
        status(tr("正在启动蓝牙键鼠…","Starting Bluetooth HID…"));
        try{
            opening=adapter.getProfileProxy(service,this,BluetoothProfile.HID_DEVICE);
        }catch(SecurityException e){
            status(tr("请允许附近设备权限","Allow Nearby Devices permission"));
            return;
        }
        if(opening)handler.postDelayed(profileTimeout,6000);
        else unavailable(tr("系统未提供 HID 外设服务","System lacks HID Device profile"));
    }
    void init(){
        if(closed || !allowed())return;
        if(adapter==null){status(tr("手机没有可用蓝牙","No Bluetooth adapter"));return;}
        if(!adapter.isEnabled()){status(tr("请点连接，开启手机蓝牙","Tap Connect to enable Bluetooth"));return;}
        if(bleMode && BLE_ENABLED){
            if(ble==null){ble=new BleLink(this);ble.start();}
            return;
        }
        if(hid==null){
            openProfile();
        }else if(!ready && !registering){
            status(tr("正在注册键盘和鼠标…","Registering HID device…"));
            BluetoothHidDeviceAppSdpSettings s=new BluetoothHidDeviceAppSdpSettings(
                mouseOnly?"BlueSlate Mouse":"BlueSlate",mouseOnly?"Mouse":"Bluetooth keyboard and touchpad","BlueSlate",
                mouseOnly?BluetoothHidDevice.SUBCLASS1_MOUSE:BluetoothHidDevice.SUBCLASS1_COMBO,mouseOnly?Reports.POINTER:compact?Reports.COMPACT:Reports.MAP);
            // Leave both directions of Bluetooth QoS negotiation to the platform.
            try{
                registering=hid.registerApp(s,null,null,service.getMainExecutor(),this);
            }catch(SecurityException denied){
                choosing=false;status(tr("请允许附近设备权限","Allow Nearby Devices permission"));return;
            }
            if(!registering){choosing=false;status(tr("注册失败，请关闭其他蓝牙键鼠应用再重试","Registration failed; close other HID apps"));}
        }
    }
    public void onServiceConnected(int profile,BluetoothProfile proxy){
        handler.removeCallbacks(profileTimeout);opening=false;
        if(closed || !allowed() || !adapter.isEnabled() || (hid!=null && hid!=proxy)){adapter.closeProfileProxy(profile,proxy);return;}
        hid=(BluetoothHidDevice)proxy;
        init();
    }
    public void onServiceDisconnected(int profile){
        if(closed)return;
        hid=null;ready=opening=registering=false;
        reset(tr("蓝牙服务已断开，点连接重试","Bluetooth service disconnected; tap Connect"));if(!closed && (foreground || serviceStarted))handler.postDelayed(this::init,1200);
    }
    int registrationRetries;
    final Runnable registerAgain=this::resumeRegistration;
    void resumeRegistration(){
        if(!closed && foreground && !manual && !ready && !registering && allowed()
            && prefs.getBoolean("auto",true))init();
    }
    @Override public void onAppStatusChanged(BluetoothDevice device,boolean registered){
        if(closed)return;
        registering=false;
        ready=registered;
        if(!registered){
            reset(tr("键鼠已注销，点连接重试","HID unregistered; tap Connect"));
            if(!manual && foreground && prefs.getBoolean("auto",true) && registrationRetries<2){
                registrationRetries++;
                handler.removeCallbacks(registerAgain);
                handler.postDelayed(registerAgain,1200L*registrationRetries);
            }
            return;
        }
        handler.removeCallbacks(registerAgain);registrationRetries=0;
        if(hid==null || !allowed())return;
        List<BluetoothDevice> connected=hid.getConnectedDevices();
        if(!connected.isEmpty())connected(connected.get(0));
        else if(host==null){status(tr("已就绪，请点连接选择设备","Ready · Tap Connect to choose host"));if(!openChooserIfWaiting())retry();}
    }
    String name(BluetoothDevice d){
        String n=d.getName();return n==null?d.getAddress():n;
    }
    final boolean bleMode;
    volatile BleLink ble;
    android.content.SharedPreferences prefs;
    BluetoothDevice switching;
    boolean manual,serviceStarted;
    int tries;
    final Runnable reconnect=this::attempt;
    void userDisconnect(){
        if(closed)return;
        pairing=false;handler.removeCallbacks(endPairing);
        manual=true;switching=null;stopRetry();disconnectCurrent();background();
    }
    final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent i){
            if(closed)return;
            String a=i.getAction();
            if(!allowed())return;
            if(Intent.ACTION_SCREEN_ON.equals(a)){restartRetry();background();return;}
            if(BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(a)){
                BluetoothDevice d=i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if(d!=null && ble!=null)ble.subscriptions(d);
                return;
            }
            if(!BluetoothAdapter.ACTION_STATE_CHANGED.equals(a))return;
            int s=i.getIntExtra(BluetoothAdapter.EXTRA_STATE,-1);
            if(s==BluetoothAdapter.STATE_OFF){
                handler.removeCallbacks(profileTimeout);
                if(ble!=null){ble.close();ble=null;}
                if(hid!=null)adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE,hid);
                hid=null;ready=opening=registering=false;
                reset(tr("蓝牙已关闭","Bluetooth is off"));stopRetry();
            }else if(s==BluetoothAdapter.STATE_ON){tries=0;init();}
        }
    };
    void registerEvents(){
        IntentFilter f=new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        f.addAction(Intent.ACTION_SCREEN_ON);
        if(Build.VERSION.SDK_INT>=33)service.registerReceiver(receiver,f,Context.RECEIVER_EXPORTED);
        else service.registerReceiver(receiver,f);
    }
    boolean pairing;
    final Runnable endPairing=()->{pairing=false;background();};
    void beginPairing(){
        if(closed || !allowed())return;
        pairing=true;
        handler.removeCallbacks(endPairing);
        handler.postDelayed(endPairing,130000);
        background();
    }
    void stopPairing(){
        if(!pairing)return;
        pairing=false;
        handler.removeCallbacks(endPairing);
        background();
    }
    void background(){
        boolean keepPairing=!closed && pairing && allowed();
        boolean use=keepPairing || (!closed && !manual && allowed() && prefs.getBoolean("background",true)
            && (host!=null || pending!=null || (serviceStarted && tries>0)));
        if(!use){
            if(serviceStarted)service.endForeground();
            serviceStarted=false;return;
        }
        if(ui!=null && foreground && host!=null && Build.VERSION.SDK_INT>=33 && !prefs.getBoolean("notificationAsked",false)){
            prefs.edit().putBoolean("notificationAsked",true).apply();
            ui.askNotifications();
        }
        if(!foreground || serviceStarted)return;
        try{service.beginForeground();serviceStarted=true;}
        catch(RuntimeException e){status(tr("后台保活不可用，请保持应用在前台","Background service unavailable; keep app open"));}
    }
    void stopRetry(){handler.removeCallbacks(reconnect);tries=0;}
    void updateAuto(){stopRetry();retry();background();}
    boolean singleReport(){
        // Use separate Report References unless a layout was already selected.
        return prefs.getBoolean("singleReport",false);
    }
    String savedKey(){return bleMode?"lastBle":"lastClassic";}
    // Quick attempts first, then slow ones for a host that is asleep.
    // Handler time stops while the phone sleeps, so screen-on and resume start over.
    static final int[] RETRY_DELAYS={900,2500,5000,10000,30000,60000,120000};
    static final int SLOW_RETRY=300000,MAX_TRIES=30;
    static int retryDelay(int attempt){return attempt<RETRY_DELAYS.length?RETRY_DELAYS[attempt]:SLOW_RETRY;}
    void restartRetry(){
        if(closed || manual || host!=null)return;
        tries=0;retry();
    }
    void retry(){
        handler.removeCallbacks(reconnect);
        if(closed || manual || host!=null || pending!=null || !ready || !allowed()
            || !prefs.getBoolean("auto",true) || !prefs.contains(savedKey()) || !adapter.isEnabled())return;
        if(tries>=MAX_TRIES){tries=0;background();status(tr("自动重连未成功，请点连接","Auto-reconnect failed; tap Connect"));return;}
        handler.postDelayed(reconnect,retryDelay(tries++));
    }
    void attempt(){
        if(closed || host!=null || pending!=null || manual || !allowed() || !adapter.isEnabled())return;
        String addr=prefs.getString(savedKey(),"");
        for(BluetoothDevice d:adapter.getBondedDevices())if(d.getAddress().equals(addr)){connect(d);return;}
        stopRetry();background();
    }
    void disconnectCurrent(){
        BluetoothDevice d=host!=null?host:pending;
        if(d==null){if(ble!=null)ble.stopAdvertising();background();return;}
        clearInputs();invalidatePointer();release();
        PointerQueue leaving=pointer;
        writer.post(()->handler.post(()->{
            if(closed || leaving!=pointer || !allowed() || (!d.equals(host)&&!d.equals(pending)))return;
            try{
                if(ble!=null)ble.disconnect(d);
                else if(hid==null || !hid.disconnect(d)){
                    if(hid==null || hid.getConnectionState(d)==BluetoothProfile.STATE_DISCONNECTED)
                        reset(tr("已断开","Disconnected"));
                    else{switching=null;status(tr("断开请求失败","Disconnect failed"));}
                    return;
                }
            }catch(SecurityException e){switching=null;reset(tr("请允许附近设备权限","Allow Nearby Devices permission"));return;}
            handler.postDelayed(()->{
                if(closed || leaving!=pointer || (!d.equals(host) && !d.equals(pending)))return;
                if(ble!=null){ble.finishDisconnect(d);return;}
                try{
                    if(hid==null || !allowed() || hid.getConnectionState(d)==BluetoothProfile.STATE_DISCONNECTED)
                        reset(tr("已断开","Disconnected"));
                    else{switching=null;status(tr("设备仍在连接，请重试断开","Still connected; retry disconnect"));}
                }catch(SecurityException e){switching=null;reset(tr("请允许附近设备权限","Allow Nearby Devices permission"));}
            },1500);
        }));
    }
    void devices(){
        if(ui==null || closed)return;
        stopRetry();
        List<BluetoothDevice> list=new ArrayList<>(adapter.getBondedDevices());
        list.remove(host);
        if(bleMode)list.sort((a,b)->Integer.compare(
            a.getType()==BluetoothDevice.DEVICE_TYPE_CLASSIC?1:0,
            b.getType()==BluetoothDevice.DEVICE_TYPE_CLASSIC?1:0));
        String[] items=new String[list.size()+1];
        items[0]=bleMode?tr("＋  开启 BLE 配对广播","＋  Start BLE Pairing Broadcast"):tr("＋  配对新设备","＋  Pair New Device");
        for(int i=0;i<list.size();i++)items[i+1]=name(list.get(i))+"  ·  "+list.get(i).getAddress().substring(12);
        new AlertDialog.Builder(ui).setTitle(tr("选择电脑或平板","Select Host Device")).setItems(items,(dlg,i)->{
            manual=false;timeoutHelped=false;
            if(i==0){
                manual=true;
                if(host!=null || pending!=null){ui.toast(tr("请先断开，再添加新设备","Disconnect first to pair a new device"));return;}
                if(bleMode){if(ble!=null)ble.advertise();return;}
                ui.startClassicPair();
            }else if(host!=null || pending!=null){
                switching=list.get(i-1);disconnectCurrent();
            }else connect(list.get(i-1));
        }).setNegativeButton(tr("关闭","Close"),null).show();
    }
    boolean openChooserIfWaiting(){
        if(!choosing)return false;
        choosing=false;
        if(!foreground || ui==null || ui.isFinishing() || ui.isDestroyed())return false;
        devices();return true;
    }
    void choose(){
        if(ui==null || closed || ui.isFinishing())return;
        if(adapter==null)return;
        if(!adapter.isEnabled()){ui.startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));return;}
        init();
        if(!ready && !bleMode && (opening || registering)){choosing=true;return;}
        BluetoothDevice selected=host!=null?host:pending;
        if(selected==null){devices();return;}
        new AlertDialog.Builder(ui).setTitle(name(selected)).setMessage(tr("可切换已配对的设备，或断开本次连接。","Switch paired host or disconnect."))
            .setPositiveButton(tr("切换设备","Switch"),(d,i)->devices())
            .setNeutralButton(tr("断开","Disconnect"),(d,i)->{manual=true;switching=null;stopRetry();disconnectCurrent();})
            .setNegativeButton(tr("取消","Cancel"),null).show();
    }
    void connect(BluetoothDevice d){
        if(!ready || (bleMode?ble==null:hid==null)){init();if(ui!=null)ui.toast(tr("请等键鼠就绪后再选设备","Wait until HID is ready"));return;}
        if(host!=null || pending!=null)return;
        pending=d;manual=false;background();
        if(!(bleMode?ble.connect(d):hid.connect(d))){
            pending=null;status(tr("无法发起经典蓝牙连接；若为旧 BLE 配对请手动移除后重配","Cannot connect over Classic BT; remove old BLE pairing and re-pair"));retry();background();return;
        }
        status(tr("连接中 · ","Connecting · ")+name(d));
        handler.postDelayed(timeout,bleMode?35000:15000);
    }
    boolean matchesPending(BluetoothDevice d){
        if(pending==null || d.equals(pending))return true;
        return bleMode && BleLink.allowsConnection(false,null,pending.getAddress(),d.getAddress(),
            d.getBondState()==BluetoothDevice.BOND_BONDED,pending.getName(),d.getName());
    }
    void connected(BluetoothDevice d){
        if(closed || d==null || d.equals(host))return;
        choosing=false;
        if(host!=null || !matchesPending(d)){
            if(ble!=null)ble.disconnect(d);else if(hid!=null)hid.disconnect(d);
            return;
        }
        handler.removeCallbacks(timeout);handler.removeCallbacks(endPairing);pairing=false;stopRetry();manual=false;timeoutHelped=false;
        if(bleMode && !mouseOnly)prefs.edit().putBoolean("singleReport",ble.shared).apply();
        prefs.edit().putString(savedKey(),d.getAddress()).apply();
        invalidatePointer();pending=null;host=d;clearInputs();
        if(ui!=null)ui.deviceChanged();
        latency=new Latency();schedulePulse();background();
        if(!bleMode)release();
        status(tr("已连接 · ","Connected · ")+name(d));
    }

    @Override public void onVirtualCableUnplug(BluetoothDevice device){
        if(closed || device==null || (!device.equals(host) && !device.equals(pending)))return;
        manual=true;switching=null;stopRetry();
        if(device.getAddress().equals(prefs.getString(savedKey(),"")))prefs.edit().remove(savedKey()).apply();
        reset(tr("电脑已移除键鼠，请重新配对","Host removed device; pair again"));
    }
    @Override public void onConnectionStateChanged(BluetoothDevice d,int state){
        if(closed || hid==null || !allowed())return;
        if(state==BluetoothProfile.STATE_CONNECTED)connected(d);
        if(state==BluetoothProfile.STATE_DISCONNECTED && (d.equals(host)||d.equals(pending)))
            reset(tr("连接已断开，点连接重试","Disconnected; tap Connect"));
    }
    void reset(String msg){
        handler.removeCallbacks(timeout);
        invalidatePointer();
        handler.removeCallbacks(pulse);handler.removeCallbacks(lift);pending=host=null;keys=new byte[8];held=0;clickDown=false;
        clearInputs();if(ui!=null)ui.deviceChanged();status(msg);updateLeds((byte)0);
        if(switching!=null && ready && !manual && allowed()){
            BluetoothDevice next=switching;switching=null;connect(next);
        }else{switching=null;retry();}
        background();
    }
    boolean clickDown;
    final Runnable lift=()->mouse(0);
    void click(int bit){
        if(host==null)return;
        if(held!=0)mouse(0);
        mouse(bit);
        clickDown=true;handler.postDelayed(lift,18);
    }
    void testPointer(){
        if(ui==null)return;
        if(host==null){ui.warnDisconnected();return;}
        int dx=reverse?-96:96;
        reverse=!reverse;
        if(send(Reports.MOUSE,Reports.mouse(0,dx,0,0)))
            ui.toast(Lang.en?("Sent to phone Bluetooth; check cursor moves "+(dx>0?"right":"left")):("已交给手机蓝牙，检查电脑指针是否"+(dx>0?"右移":"左移")));
    }
    boolean reverse;
    boolean send(int id,byte[] data){
        if(host==null || (hid==null && ble==null) || !allowed())return false;
        if(mouseOnly){
            if(id!=Reports.MOUSE)return false;
            id=0;data=Arrays.copyOf(data,4);
        }
        long start=SystemClock.uptimeMillis();
        lastInput=start;
        boolean ok;
        try{ok=bleMode?ble.send(id,data):classicSend(hid,host,id,data);}catch(SecurityException e){ok=false;}
        latency.result(id==Reports.KEY?Latency.Kind.KEY:Latency.Kind.TEST,SystemClock.uptimeMillis()-start,ok);
        if(ok)return true;
        status((id!=Reports.KEY?tr("鼠标","Mouse"):tr("键盘","Keyboard"))+tr("发送失败，请断开后重连"," send failed; reconnect"));
        return false;
    }
    void move(int buttons,int x,int y,int wheel,long event){move(buttons,x,y,wheel,0,event);}
    void move(int buttons,int x,int y,int wheel,int pan,long event){
        if(host==null || (hid==null && ble==null) || closed)return;
        if(clickDown)mouse(0);
        if(held!=buttons)mouse(buttons);
        PointerQueue q=pointer;
        long now=SystemClock.uptimeMillis();
        lastInput=now;
        PointerQueue.Frame f=q.add(buttons,x,y,wheel,pan,event,now);
        if(f==null)return;
        BluetoothDevice d=host;
        BluetoothHidDevice proxy=hid;
        long when=Math.max(now,lastMove+interval);
        lastMove=when;
        writer.postAtTime(()->{
            if(q.claim(f))writePointer(q,proxy,d,f);
        },q,when);
    }
    void mouse(int buttons){
        handler.removeCallbacks(lift);
        clickDown=false;held=buttons;
        edge(buttons,Latency.Kind.BUTTON);
    }
    void edge(int buttons,Latency.Kind kind){
        if(host==null || (hid==null && ble==null) || closed)return;
        PointerQueue q=pointer;
        BluetoothDevice d=host;
        BluetoothHidDevice proxy=hid;
        long now=SystemClock.uptimeMillis();
        if(kind!=Latency.Kind.PULSE)lastInput=now;
        PointerQueue.Frame before=q.take();
        if(before!=null)lastMove=now;
        writer.postAtTime(()->{
            if(before!=null)writePointer(q,proxy,d,before);
            if(q!=pointer)return;
            byte[] data=Reports.mouse(buttons,0,0,0);
            boolean ok=writeReport(q,proxy,d,data,kind);
            if(!ok)failed(q);
        },q,now);
    }
    void invalidatePointer(){
        PointerQueue old=pointer;
        pointer=new PointerQueue();lastMove=0;
        writer.removeCallbacksAndMessages(old);
        old.take();
    }
    void failed(PointerQueue q){
        handler.post(()->{if(pointer==q && !closed)status(tr("鼠标发送失败，请检查权限并重连","Mouse send failed; check permission & reconnect"));});
    }
    void writePointer(PointerQueue q,BluetoothHidDevice proxy,BluetoothDevice d,PointerQueue.Frame f){
        if(pointer!=q)return;
        long now=SystemClock.uptimeMillis();
        byte[] data=f.report(now);
        latency.frame(now-f.queued,f.trimmed);
        while(data!=null && q==pointer){
            if(!writeReport(q,proxy,d,data,Latency.Kind.MOVE)){failed(q);return;}
            data=f.next();
        }
    }
    // Retry only a synchronous refusal, never a successful or uncertain delivery.
    boolean classicSend(BluetoothHidDevice proxy,BluetoothDevice device,int id,byte[] data){
        if(proxy==null || device==null)return false;
        PointerQueue session=pointer;
        try{
            data=Reports.classicPayload(id,data,compact);
            return proxy.sendReport(device,id,data) ||
                (session==pointer && proxy.sendReport(device,id,data));
        }catch(RuntimeException e){return false;}
    }
    boolean writeReport(PointerQueue q,BluetoothHidDevice proxy,BluetoothDevice d,byte[] data,Latency.Kind kind){
        Latency stats=latency;
        if(pointer!=q)return false;
        if(mouseOnly)data=Arrays.copyOf(data,4);
        long start=SystemClock.uptimeMillis();
        boolean ok;
        BleLink channel=ble;
        try{ok=bleMode?(channel!=null && channel.send(Reports.MOUSE,data)):classicSend(proxy,d,mouseOnly?0:Reports.MOUSE,data);}
        catch(SecurityException e){ok=false;}
        stats.result(kind,SystemClock.uptimeMillis()-start,ok);
        return ok;
    }
    // Cancellation and teardown must not wait behind cancelled input.
    void releaseKeyboard(){
        if(mouseOnly || host==null || closed)return;
        PointerQueue session=pointer;
        BluetoothDevice device=host;
        BluetoothHidDevice classic=hid;
        BleLink channel=ble;
        writer.postAtTime(()->{
            if(session!=pointer)return;
            dispatch(device,classic,channel,Reports.key(0,0),ok->{
                if(!ok)handler.post(()->{if(session==pointer)checkLink(device);});
            });
        },session,SystemClock.uptimeMillis());
    }
    void checkLink(BluetoothDevice d){
        if(closed || !d.equals(host) || manual || switching!=null)return;
        if(!allowed()){reset(tr("缺少蓝牙权限","Bluetooth permission missing"));return;}
        if(!bleMode){
            try{
                if(hid==null || hid.getConnectionState(d)!=BluetoothProfile.STATE_CONNECTED){
                    reset(tr("键盘连接已断开，已停止本批输入","Keyboard disconnected; typing stopped"));return;
                }
            }catch(RuntimeException denied){reset(tr("无法检查蓝牙连接，已停止本批输入","Cannot check Bluetooth; typing stopped"));return;}
        }
        status(tr("键盘发送失败，已停止本批输入","Key send failed; typing stopped"));
    }
    void failedKeys(BluetoothDevice d){
        clearInputs();
        checkLink(d);
        if(d.equals(host) && !bleMode)releaseKeyboard();
    }
    void dispatch(BluetoothDevice device,BluetoothHidDevice classic,BleLink channel,byte[] data,
                  java.util.function.Consumer<Boolean> done){
        keys=data;
        Latency stats=latency;
        long start=SystemClock.uptimeMillis();
        java.util.function.Consumer<Boolean> finish=ok->{
            stats.result(Latency.Kind.KEY,SystemClock.uptimeMillis()-start,ok);
            done.accept(ok);
        };
        boolean ok=false;
        try{
            if(bleMode){
                if(channel!=null && channel.send(Reports.KEY,data,finish))return;
            }else if(classic!=null){
                ok=classicSend(classic,device,Reports.KEY,data);
            }
        }catch(RuntimeException e){ok=false;}
        finish.accept(ok);
    }
    // Only the writer owns the queue. No UI round trip between reports.
    final class TextRun {
        final BluetoothDevice device=host;
        final BluetoothHidDevice classic=hid;
        final BleLink channel=ble;
        final PointerQueue session=pointer;
        final boolean careful=ui.optionValue("safeKeys",!bleMode);
        final KeyState modifiers=ui.chord;
        final StrokeQueue strokes=new StrokeQueue();
        // UI counts submitted jobs. Only the writer consumes their frames.
        int outstanding;
        volatile boolean cancelled;
        final Latency measurements=latency;
        volatile Latency.Trial trial;
        private boolean sending;
        private int jobs,characters;
        private long firstQueued,lastText;
        private final Runnable drain=this::sendNext;

        void markTest(int length){
            trial=measurements.beginTest(length,bleMode,careful,SystemClock.uptimeMillis());
        }
        void cancel(){
            cancelled=true;
            writer.removeCallbacksAndMessages(this);
            if(trial!=null)trial.stop(SystemClock.uptimeMillis());
        }
        boolean current(){return !cancelled && pointer==session;}

        void append(int[] codes){
            int[] snapshot=codes.clone();
            submit(snapshot.length,when->{
                for(int key:snapshot)strokes.tap(key,when);
            });
        }
        void state(byte[] snapshot){
            submit(0,when->strokes.state(snapshot,when));
        }

        private void submit(int length,java.util.function.LongConsumer add){
            long when=SystemClock.uptimeMillis();
            lastInput=when;
            outstanding++;
            writer.postAtTime(()->{
                if(!current())return;
                if(length>0 && characters==0)firstQueued=when;
                add.accept(when);
                characters+=length;
                jobs++;
                if(!sending){
                    sending=true;
                    sendNext();
                }
            },this,when);
        }
        private void sendNext(){
            if(!current())return;
            if(strokes.isEmpty()){
                sending=false;
                int finishedJobs=jobs,finishedText=characters;
                jobs=characters=0;
                if(finishedText>0)measurements.batch(finishedText,lastText-firstQueued);
                handler.post(()->retire(finishedJobs,finishedText));
                return;
            }
            StrokeQueue.Frame frame=strokes.remove();
            if(!frame.up)measurements.keyWait(SystemClock.uptimeMillis()-frame.queued);
            dispatch(device,classic,channel,frame.report(modifiers.held),ok->accepted(frame,ok));
        }
        private void accepted(StrokeQueue.Frame frame,boolean ok){
            if(!current())return;
            long now=SystemClock.uptimeMillis();
            if(frame.text && trial!=null)trial.reply(ok,frame.up,now);
            if(!ok){
                handler.post(()->{
                    if(current() && ui!=null && ui.run==this)failedKeys(device);
                });
                return;
            }
            if(frame.up)lastText=now;
            // A callback can come from the GATT thread. Only resume on the writer.
            writer.postAtTime(drain,this,now+StrokeQueue.interval(bleMode,careful));
        }
        private void retire(int finishedJobs,int finishedText){
            if(!current() || ui==null || ui.run!=this)return;
            outstanding-=finishedJobs;
            ui.pendingText-=finishedText;
            if(outstanding!=0)return;
            ui.typing=false;
            ui.run=null;
            if(trial!=null)ui.toast(trial.line()+Lang.t("，请核对电脑收字",". Check received text on host."));
        }
    }
    int mediaUsage;
    void media(int usage){
        if(mouseOnly)return;
        if(host==null || closed)return;
        mediaUsage=usage;
        BluetoothDevice device=host;
        BluetoothHidDevice classic=hid;
        BleLink channel=ble;
        PointerQueue session=pointer;
        writer.postAtTime(()->{
            if(pointer!=session)return;
            byte[] report=Reports.media(usage);
            boolean ok=bleMode?channel!=null && channel.send(Reports.MEDIA,report)
                    :classicSend(classic,device,Reports.MEDIA,report);
            if(!ok)handler.post(()->{if(session==pointer)status(tr("媒体键发送失败","Media key send failed"));});
        },session,SystemClock.uptimeMillis());
    }
    void updateLeds(byte b){leds=b;if(ui!=null)ui.showLeds(b);}
    void release(){if(mediaUsage!=0)media(0);releaseKeyboard();mouse(0);}
    @Override public void onSetReport(BluetoothDevice device,byte type,byte id,byte[] data){
        if(closed || hid==null || !allowed())return;
        if(!compact && !mouseOnly && type==BluetoothHidDevice.REPORT_TYPE_OUTPUT && id==1 && data!=null && data.length>0){
            updateLeds(data[0]);
            hid.reportError(device,BluetoothHidDevice.ERROR_RSP_SUCCESS);
        }else hid.reportError(device,BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID);
    }
    byte leds;
    @Override public void onGetReport(BluetoothDevice d,byte type,byte id,int size){
        if(closed || hid==null || !allowed())return;
        if(mouseOnly && type==BluetoothHidDevice.REPORT_TYPE_INPUT && id==0){
            hid.replyReport(d,type,id,Arrays.copyOf(Reports.mouse(held,0,0,0),size>0?Math.min(size,4):4));
        }else if(!mouseOnly && type==BluetoothHidDevice.REPORT_TYPE_INPUT && (id==1 || id==2 || id==3)){
            byte[] data=id==1?Reports.classicPayload(id,keys,compact):id==3?Reports.media(mediaUsage):Reports.mouse(held,0,0,0);
            hid.replyReport(d,type,id,size>0 && size<data.length?Arrays.copyOf(data,size):data);
        }else if(!compact && !mouseOnly && type==BluetoothHidDevice.REPORT_TYPE_OUTPUT && id==1)
            hid.replyReport(d,type,id,new byte[]{leds});
        else hid.reportError(d,BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID);
    }
    void close(){
        if(closed)return;
        clearInputs();ui=null;pairing=false;
        closed=true;service.unregisterReceiver(receiver);background();invalidatePointer();writer.getLooper().quit();
        handler.removeCallbacksAndMessages(null);
        if(ble!=null)ble.close();
        if(hid!=null){
            if(allowed()){send(Reports.KEY,Reports.key(0,0));send(Reports.MOUSE,Reports.mouse(0,0,0,0));if(ready || registering)hid.unregisterApp();}
            adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE,hid);
        }
    }
}
