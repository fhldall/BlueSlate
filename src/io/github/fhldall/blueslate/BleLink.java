package io.github.fhldall.blueslate;

import android.bluetooth.*;
import android.bluetooth.le.*;
import android.os.*;
import java.util.*;
import java.util.function.Consumer;
import static android.bluetooth.BluetoothGattCharacteristic.*;
import static android.bluetooth.BluetoothGatt.*;

final class BleLink extends BluetoothGattServerCallback {
    final Link link;
    final boolean shared;
    final BluetoothManager manager;
    final Handler main;
    BluetoothGattServer server;
    BluetoothLeAdvertiser radio;
    volatile BluetoothDevice peer,target;
    volatile boolean open,closed;
    boolean ready,advertising,announced,busy;
    int phase;
    volatile int completed;
    Packet flight;
    BluetoothGatt priorityClient;
    volatile String priorityState="等待订阅";
    boolean mousePrimed;
    final BluetoothGattCallback priorityCallback=new BluetoothGattCallback(){
        @Override public void onConnectionStateChange(BluetoothGatt gatt,int result,int state){
            main.post(()->{
                if(closed || gatt!=priorityClient)return;
                if(result!=GATT_SUCCESS || state==BluetoothProfile.STATE_DISCONNECTED){
                    closePriority();priorityState="使用系统默认参数";return;
                }
                if(state==BluetoothProfile.STATE_CONNECTED)requestPriority();
            });
        }
    };
    void requestPriority(){
        if(priorityClient==null || !link.allowed() || !announced || closed)return;
        try{
            boolean ok=priorityClient.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH);
            priorityState=ok?"高优先级请求已提交":"系统拒绝请求，沿用默认参数";
        }catch(RuntimeException e){priorityState="系统不允许更改参数";}
    }
    void openPriority(BluetoothDevice d){
        if(priorityClient!=null || closed || !announced || !d.equals(peer))return;
        priorityState="正在建立参数连接";
        try{
            priorityClient=d.connectGatt(link.service.getApplicationContext(),false,priorityCallback,BluetoothDevice.TRANSPORT_LE);
        }catch(RuntimeException e){priorityClient=null;}
        if(priorityClient==null)priorityState="使用系统默认参数";
    }
    void closePriority(){
        BluetoothGatt old=priorityClient;priorityClient=null;
        if(old!=null)try{old.close();}catch(SecurityException ignored){}
    }
    volatile String detail="";
    synchronized boolean keyboardReady(){return announced && subscribed.contains(inputs.get(Reports.KEY));}
    String priorityLabel(){
        if(!Lang.en)return priorityState;
        if("等待订阅".equals(priorityState))return "Waiting for subscription";
        if("正在建立参数连接".equals(priorityState))return "Requesting high priority";
        if("高优先级请求已提交".equals(priorityState))return "High priority requested";
        if("系统拒绝请求，沿用默认参数".equals(priorityState))return "System kept default interval";
        if("系统不允许更改参数".equals(priorityState))return "System blocked parameter change";
        return "Using system defaults";
    }
    String currentDetail(){return detail.isEmpty()?Lang.t("等待电脑连接","Waiting for host"):detail;}
    String diagnostic(){
        if(Lang.en)return "\n\nBLE "+(shared?"Single-channel":"Multi-channel")+" · "+currentDetail()+"\nConnection · "+priorityLabel()+"\nSystem notifications completed: "+completed+" (does not confirm host execution)";
        return "\n\nBLE "+(shared?"单通道":"分通道")+" · "+currentDetail()+"\n连接参数 · "+priorityLabel()+"\n系统已完成通知 "+completed+" 次（不代表电脑已执行）";
    }
    void showState(String msg){detail=msg;status("BLE · "+msg);}

    static UUID id(int n){return UUID.fromString(String.format(Locale.US,"0000%04x-0000-1000-8000-00805f9b34fb",n));}
    final Map<Integer,BluetoothGattCharacteristic> inputs=new HashMap<>();
    final Set<BluetoothGattCharacteristic> subscribed=new HashSet<>();
    final ArrayDeque<Packet> packets=new ArrayDeque<>();
    static class Packet {
        final int id;
        final byte[] data;
        final Consumer<Boolean> done;
        Packet(int id,byte[] data,Consumer<Boolean> done){this.id=id;this.data=data;this.done=done;}
    }
    BluetoothGattCharacteristic output,control;
    BluetoothGattCharacteristic protocol;
    static int cccdMask(boolean keyboard,boolean mouse,boolean media){
        return (keyboard?1:0)|(mouse?2:0)|(media?4:0);
    }
    static boolean allowsConnection(boolean open,String peerAddr,String targetAddr,String addr,
                                    boolean bonded,String targetName,String deviceName){
        if(peerAddr!=null)return peerAddr.equals(addr);
        if(open)return true;
        if(targetAddr==null)return false;
        if(targetAddr.equals(addr))return true;
        return bonded && targetName!=null && !targetName.isEmpty() && targetName.equals(deviceName);
    }
    String cccdKey(BluetoothDevice d){
        return "bleCccd."+(link.mouseOnly?"m.":shared?"s.":"d.")+d.getAddress();
    }
    void saveSubscriptions(BluetoothDevice d){
        if(d==null || !link.allowed() || d.getBondState()!=BluetoothDevice.BOND_BONDED)return;
        int mask=link.mouseOnly?(subscribed.contains(inputs.get(Reports.MOUSE))?2:0)
            :shared?(subscribed.contains(inputs.get(Reports.KEY))?7:0)
            :cccdMask(subscribed.contains(inputs.get(Reports.KEY)),
                subscribed.contains(inputs.get(Reports.MOUSE)),
                subscribed.contains(inputs.get(Reports.MEDIA)));
        android.content.SharedPreferences.Editor ed=link.prefs.edit();
        if(mask==0)ed.remove(cccdKey(d));else ed.putInt(cccdKey(d),mask);
        ed.apply();
    }
    boolean restoreSubscriptions(BluetoothDevice d){
        if(d==null || !link.allowed() || d.getBondState()!=BluetoothDevice.BOND_BONDED)return false;
        int mask=link.prefs.getInt(cccdKey(d),0);
        if(mask==0)return false;
        if(link.mouseOnly){
            if((mask&2)!=0 && inputs.get(Reports.MOUSE)!=null)subscribed.add(inputs.get(Reports.MOUSE));
        }else if(shared){
            if((mask&7)!=0 && inputs.get(Reports.KEY)!=null)subscribed.add(inputs.get(Reports.KEY));
        }else{
            if((mask&1)!=0 && inputs.get(Reports.KEY)!=null)subscribed.add(inputs.get(Reports.KEY));
            if((mask&2)!=0 && inputs.get(Reports.MOUSE)!=null)subscribed.add(inputs.get(Reports.MOUSE));
            if((mask&4)!=0 && inputs.get(Reports.MEDIA)!=null)subscribed.add(inputs.get(Reports.MEDIA));
        }
        return !subscribed.isEmpty();
    }
    BleLink(Link link){
        this.link=link;shared=!link.mouseOnly && link.singleReport();main=link.handler;manager=link.service.getSystemService(BluetoothManager.class);
    }
    void status(String s){main.post(()->{if(!closed)link.status(s);});}
    static BluetoothGattCharacteristic attr(BluetoothGattService svc,int uuid,int props,int perms,byte[] val){
        BluetoothGattCharacteristic c=new BluetoothGattCharacteristic(id(uuid),props,perms);
        c.setValue(val);svc.addCharacteristic(c);return c;
    }
    static void desc(BluetoothGattCharacteristic c,int type,int perms,byte... data){
        BluetoothGattDescriptor d=new BluetoothGattDescriptor(id(type),perms);
        d.setValue(data);c.addDescriptor(d);
    }
    static BluetoothGattService service(int id){return new BluetoothGattService(id(id),BluetoothGattService.SERVICE_TYPE_PRIMARY);}
    // Each input maps to a characteristic. In compatibility mode the value
    // starts with the report ID and all three inputs share one subscription.
    private BluetoothGattCharacteristic inputReport(BluetoothGattService service,
                                                      int reportId, byte[] initial, boolean writable){
        int access=PERMISSION_READ_ENCRYPTED;
        int flags=PROPERTY_NOTIFY | PROPERTY_READ;
        if(writable){
            access|=PERMISSION_WRITE_ENCRYPTED;
            flags|=PROPERTY_WRITE;
        }
        BluetoothGattCharacteristic input=attr(service,0x2a4d,flags,access,initial);
        if(!writable)desc(input,0x2908,PERMISSION_READ,(byte)reportId,(byte)1);
        desc(input,0x2902,PERMISSION_READ_ENCRYPTED | PERMISSION_WRITE_ENCRYPTED,(byte)0,(byte)0);
        if(writable)desc(input,0x2908,PERMISSION_READ_ENCRYPTED,(byte)reportId,(byte)1);
        return input;
    }

    BluetoothGattService hid(){
        BluetoothGattService device=service(0x1812);
        boolean pointerOnly=link.mouseOnly;
        byte[] layout=pointerOnly?Reports.POINTER:Reports.MAP;
        attr(device,0x2a4a,PROPERTY_READ,PERMISSION_READ,new byte[]{0x11,1,0,2});
        attr(device,0x2a4b,PROPERTY_READ,PERMISSION_READ,layout);
        control=attr(device,0x2a4c,PROPERTY_WRITE_NO_RESPONSE,PERMISSION_WRITE_ENCRYPTED,new byte[]{1});
        protocol=attr(device,0x2a4e,PROPERTY_READ | PROPERTY_WRITE_NO_RESPONSE,
                PERMISSION_READ | PERMISSION_WRITE_ENCRYPTED,new byte[]{1});
        if(pointerOnly){
            inputs.put(Reports.MOUSE,inputReport(device,0,new byte[4],false));
        }else if(shared){
            byte[] initial=Reports.prefix(Reports.KEY,Reports.key(0,0));
            output=inputReport(device,0,initial,true);
            for(int id:new int[]{Reports.KEY,Reports.MEDIA,Reports.MOUSE})inputs.put(id,output);
        }else{
            inputs.put(Reports.KEY,inputReport(device,Reports.KEY,Reports.key(0,0),false));
            inputs.put(Reports.MOUSE,inputReport(device,Reports.MOUSE,Reports.mouse(0,0,0,0),false));
            inputs.put(Reports.MEDIA,inputReport(device,Reports.MEDIA,Reports.media(0),false));
            output=attr(device,0x2a4d,PROPERTY_WRITE_NO_RESPONSE | PROPERTY_WRITE | PROPERTY_READ,
                    PERMISSION_WRITE_ENCRYPTED | PERMISSION_READ_ENCRYPTED,new byte[1]);
            desc(output,0x2908,PERMISSION_READ,(byte)Reports.KEY,(byte)2);
        }
        return device;
    }
    void start(){
        if(!Link.BLE_ENABLED){status(Lang.t("本版暂未启用 BLE，请使用经典蓝牙","BLE is disabled in this build; use Classic BT"));return;}
        try{
            radio=link.adapter.getBluetoothLeAdvertiser();
            if(radio==null){status(Lang.t("手机不支持 BLE 广播，请切换经典蓝牙","BLE advertising unsupported; switch to Classic BT"));return;}
            server=manager.openGattServer(link.service,this);
            if(server==null || !server.addService(hid()))status(Lang.t("BLE 键鼠服务不可用，请切换经典蓝牙","BLE HID service unavailable; switch to Classic BT"));
        }catch(RuntimeException e){status(Lang.t("系统拒绝 BLE HID，请切换经典蓝牙","System blocked BLE HID; switch to Classic BT"));}
    }
    @Override public void onServiceAdded(int status,BluetoothGattService service){
        if(!Link.BLE_ENABLED)return;
        main.post(()->{
            if(closed || !Link.BLE_ENABLED)return;
            if(status!=GATT_SUCCESS){status(Lang.t("BLE 服务注册失败 ","BLE service failed ")+status);return;}
            try{
                if(phase++==0){
                    BluetoothGattService info=service(0x180a);
                    attr(info,0x2a29,PROPERTY_READ,PERMISSION_READ,"BlueSlate".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    // PnP ID (0x2A50) is intentionally omitted while Link.BLE_ENABLED is false.
                    // Before re-enabling BLE HID, populate it only with a verified, legitimately
                    // assigned Bluetooth SIG Company ID or USB-IF Vendor ID (never 0x0000 or an
                    // unassigned/third-party identifier).
                    if(!server.addService(info))status(Lang.t("BLE 设备信息服务注册失败","BLE Device Info service failed"));
                    return;
                }
                if(phase==2){
                    BluetoothGattService battery=service(0x180f);
                    int percent=link.service.getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                    attr(battery,0x2a19,PROPERTY_READ,PERMISSION_READ,new byte[]{(byte)Math.max(0,Math.min(100,percent))});
                    if(!server.addService(battery))status(Lang.t("BLE 电量服务注册失败","BLE Battery service failed"));
                    return;
                }
                ready=true;link.ready=true;link.status(Lang.t("BLE 已就绪 · 点连接开始广播","BLE ready · Tap Connect to advertise"));
                if(open)advertise();else link.retry();
            }catch(RuntimeException e){status(Lang.t("BLE 初始化失败，请切换经典蓝牙","BLE init failed; switch to Classic BT"));}
        });
    }
    final AdvertiseCallback callback=new AdvertiseCallback(){
        public void onStartFailure(int code){main.post(()->{advertising=false;status(Lang.t("BLE 广播失败 "+code+"，请重试或切换经典蓝牙","BLE advertise failed ("+code+"); retry or use Classic BT"));});}
        public void onStartSuccess(AdvertiseSettings s){status(Lang.t("BLE 广播中 · 在电脑添加此手机","BLE advertising · Add this phone on host"));}
    };
    void advertise(){
        if(!Link.BLE_ENABLED)return;
        open=true;target=null;
        if(!ready){status(Lang.t("正在准备 BLE 服务","Preparing BLE service…"));return;}
        broadcast();
    }
    void broadcast(){
        if(!Link.BLE_ENABLED || closed || advertising || radio==null)return;
        try{
            AdvertiseSettings settings=new AdvertiseSettings.Builder().setConnectable(true)
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH).build();
            AdvertiseData data=new AdvertiseData.Builder().addServiceUuid(new ParcelUuid(id(0x1812))).build();
            String name=link.adapter.getName();
            AdvertiseData scan=new AdvertiseData.Builder().setIncludeDeviceName(name!=null &&
                name.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=26).build();
            advertising=true;radio.startAdvertising(settings,data,scan,callback);
            main.removeCallbacks(expire);main.postDelayed(expire,120000);
        }catch(RuntimeException e){advertising=false;status(Lang.t("无法开启 BLE 广播","Failed to start BLE advertising"));}
    }
    final Runnable expire=()->{
        stopAdvertising();
        if(!closed && peer==null)showState(Lang.t("广播已结束，请重新连接","Advertising stopped; tap Connect again"));
    };
    void stopAdvertising(){
        main.removeCallbacks(expire);
        if(advertising && radio!=null)try{radio.stopAdvertising(callback);}catch(SecurityException ignored){}
        advertising=false;open=false;
    }
    boolean connect(BluetoothDevice d){
        if(!Link.BLE_ENABLED || !ready || closed)return false;
        target=d;open=false;broadcast();
        if(server!=null && link.allowed()){
            try{
                if(d.getBondState()==BluetoothDevice.BOND_BONDED)server.connect(d,false);
            }catch(RuntimeException ignored){}
        }
        return advertising;
    }
    void disconnect(BluetoothDevice d){
        target=null;stopAdvertising();closePriority();
        if(server!=null && d!=null)server.cancelConnection(d);
    }
    synchronized void finishDisconnect(BluetoothDevice d){
        if(closed || (peer!=null && !peer.equals(d)))return;
        attempt=null;peer=target=null;busy=announced=mousePrimed=false;
        flight=null;packets.clear();subscribed.clear();main.removeCallbacks(stall);
        link.reset(Lang.t("BLE 已断开","BLE disconnected"));
    }
    @Override public void onConnectionStateChange(BluetoothDevice d,int code,int state){
        main.post(()->change(d,state));
    }
    Object attempt;
    synchronized void change(BluetoothDevice d,int state){
        if(closed || !link.allowed())return;
        if(state==BluetoothProfile.STATE_CONNECTED){
            boolean bonded=d.getBondState()==BluetoothDevice.BOND_BONDED;
            String targetName=target==null?null:target.getName();
            if(!allowsConnection(open,peer==null?null:peer.getAddress(),target==null?null:target.getAddress(),
                    d.getAddress(),bonded,targetName,d.getName())){
                server.cancelConnection(d);return;
            }
            if(d.equals(peer))return;
            peer=d;target=d;stopAdvertising();completed=0;mousePrimed=false;priorityState="等待订阅";
            if(link.pending!=null)main.removeCallbacks(link.timeout);
            showState(Lang.t("链路已建立，等待电脑启用键鼠","Link up, waiting for host HID"));
            boolean restored=false;
            try{
                if(d.getBondState()==BluetoothDevice.BOND_NONE)
                    showState(Lang.t("请在电脑上完成配对","Complete pairing on host"));
                else if(bonded)restored=restoreSubscriptions(d);
            }catch(SecurityException e){showState(Lang.t("缺少蓝牙权限","Bluetooth permission missing"));return;}
            final Object current=attempt=new Object();
            if(restored){
                main.postDelayed(()->{
                    if(!closed && attempt==current && d.equals(peer) && !announced && link.allowed())
                        subscriptions(d);
                },1200);
            }
            main.postDelayed(()->{
                if(!closed && attempt==current && d.equals(peer) && !announced){
                    if(link.allowed())subscriptions(d);
                    if(announced || !link.allowed())return;
                    detail=Lang.t("电脑未启用 BLE 键鼠","Host did not enable BLE HID");
                    server.cancelConnection(d);
                    link.offerClassic(detail);
                }
            },30000);
        }else if(state==BluetoothProfile.STATE_DISCONNECTED && d.equals(peer)){
            closePriority();mousePrimed=false;
            boolean waiting=!announced;
            peer=null;target=null;announced=false;busy=false;flight=null;packets.clear();subscribed.clear();
            main.removeCallbacks(stall);link.reset(waiting?Lang.t("BLE 连接未完成 · 可在设置切回经典蓝牙","BLE incomplete · Try Classic BT in Settings"):Lang.t("BLE 已断开","BLE disconnected"));
        }
    }
    synchronized void read(BluetoothDevice d,int request,int offset,byte[] bytes){
        if(closed || server==null)return;
        if(!d.equals(peer) && !open && !d.equals(target)){server.sendResponse(d,request,GATT_FAILURE,offset,null);return;}
        if(bytes==null || offset<0 || offset>bytes.length)server.sendResponse(d,request,GATT_INVALID_OFFSET,offset,null);
        else server.sendResponse(d,request,GATT_SUCCESS,offset,Arrays.copyOfRange(bytes,offset,bytes.length));
    }
    @Override public void onCharacteristicReadRequest(BluetoothDevice d,int req,int off,BluetoothGattCharacteristic c){
        if(closed)return;
        main.post(()->read(d,req,off,c.getValue()));
    }
    @Override public void onDescriptorReadRequest(BluetoothDevice d,int req,int off,BluetoothGattDescriptor desc){
        if(closed)return;
        main.post(()->readDescriptor(d,req,off,desc));
    }
    synchronized void readDescriptor(BluetoothDevice d,int req,int off,BluetoothGattDescriptor desc){
        if(closed)return;
        read(d,req,off,desc.getUuid().equals(id(0x2902))?new byte[]{(byte)(subscribed.contains(desc.getCharacteristic())?1:0),0}:desc.getValue());
    }
    @Override public void onDescriptorWriteRequest(BluetoothDevice d,int req,BluetoothGattDescriptor desc,
        boolean prepared,boolean reply,int offset,byte[] val){
        if(closed)return;
        byte[] copy=val==null?null:val.clone();
        // The connection callback and the first subscription may arrive back to back.
        main.post(()->setSubscription(d,req,desc,prepared,reply,offset,copy));
    }
    synchronized void setSubscription(BluetoothDevice d,int req,BluetoothGattDescriptor desc,
        boolean prepared,boolean reply,int offset,byte[] val){
        if(closed)return;
        boolean valid=d.equals(peer)&&!prepared&&offset==0&&desc.getUuid().equals(id(0x2902))&&val!=null&&val.length==2 &&
                val[1]==0 && (val[0]==0||val[0]==1);
        if(valid){
            if(val[0]==1)subscribed.add(desc.getCharacteristic());else subscribed.remove(desc.getCharacteristic());
            saveSubscriptions(d);
        }
        if(reply)server.sendResponse(d,req,valid?GATT_SUCCESS:GATT_REQUEST_NOT_SUPPORTED,0,null);
        if(valid)subscriptions(d);
    }
    synchronized void subscriptions(BluetoothDevice d){
        if(closed || !d.equals(peer) || d.getBondState()!=BluetoothDevice.BOND_BONDED)return;
        boolean keyboard=!link.mouseOnly && subscribed.contains(inputs.get(1));
        boolean mouse=subscribed.contains(inputs.get(2));
        if(!keyboard && !mouse){
            if(announced){
                announced=false;link.reset(Lang.t("电脑已停止接收 BLE 输入","Host stopped BLE input"));
                disconnect(d);
            }
            return;
        }
        if(!announced){
            announced=true;link.connected(d);
            if(!d.equals(link.host))return;
            openPriority(d);
        }
        if(!mouse)mousePrimed=false;
        if(mouse && !mousePrimed && d.equals(link.host)){
            mousePrimed=send(Reports.MOUSE,Reports.mouse(0,0,0,0));
            if(!mousePrimed){showState(Lang.t("初始鼠标报告发送失败","Initial mouse report failed"));return;}
        }
        showState(shared?Lang.t("单通道已订阅，请测试键鼠","Single-channel subscribed"):link.mouseOnly?Lang.t("仅鼠标已就绪","Mouse ready"):keyboard && mouse?Lang.t("键盘和鼠标已就绪","Keyboard & mouse ready"):keyboard?Lang.t("键盘就绪，鼠标未启用","Keyboard ready; mouse off"):Lang.t("鼠标就绪，键盘未启用","Mouse ready; keyboard off"));
    }
    @Override public void onCharacteristicWriteRequest(BluetoothDevice d,int req,BluetoothGattCharacteristic c,
        boolean prepared,boolean reply,int off,byte[] val){
        if(closed)return;
        byte[] copy=val==null?null:val.clone();
        main.post(()->writeCharacteristic(d,req,c,prepared,reply,off,copy));
    }
    synchronized void writeCharacteristic(BluetoothDevice d,int req,BluetoothGattCharacteristic c,
        boolean prepared,boolean reply,int off,byte[] val){
        if(closed)return;
        boolean modeWrite=c==protocol && val!=null && val.length==1 && (val[0]==0 || val[0]==1);
        boolean prefixed=shared && c==output && val!=null && val.length==2 && val[0]==Reports.KEY;
        boolean ok=d.equals(peer)&&!prepared&&off==0&&val!=null&&(modeWrite || ((val.length==1 || prefixed)&&(c==output || c==control)));
        if(ok && modeWrite)c.setValue(val);
        if(ok && c==output){
            if(!shared)c.setValue(val);
            byte value=val[prefixed?1:0];
            main.post(()->{if(!closed && d.equals(peer))link.updateLeds(value);});
        }
        if(reply)server.sendResponse(d,req,ok?GATT_SUCCESS:GATT_REQUEST_NOT_SUPPORTED,0,null);
    }
    boolean send(int n,byte[] data){return send(n,data,null);}
    synchronized boolean send(int n,byte[] data,Consumer<Boolean> done){
        if(closed || !announced || peer==null)return false;
        if(n==0)n=2;
        if(!subscribed.contains(inputs.get(n)))return false;
        if(link.mouseOnly)data=Arrays.copyOf(data,4);
        Packet tail=packets.peekLast();
        if(n==Reports.MOUSE && tail!=null && tail.id==n && Reports.combineMotion(tail.data,data))return true;
        // Keep capacity for button and key releases when the radio stalls.
        if(n==Reports.MOUSE && moving(data) && packets.size()>=24)return false;
        if(packets.size()>=32){fail();return false;}
        packets.add(new Packet(n,data.clone(),done));
        return busy || pump(true);
    }
    static boolean moving(byte[] b){return b[1]!=0 || b[2]!=0 || b[3]!=0 || (b.length>4 && b[4]!=0);}
    boolean pump(boolean direct){
        if(packets.isEmpty())return true;
        Packet packet=packets.removeFirst();
        BluetoothGattCharacteristic c=inputs.get(packet.id);
        flight=packet;busy=true;
        try{
            boolean ok;
            byte[] value=shared?Reports.prefix(packet.id,packet.data):packet.data;
            if(Build.VERSION.SDK_INT>=33)ok=server.notifyCharacteristicChanged(peer,c,false,value)==0;
            else{c.setValue(value);ok=server.notifyCharacteristicChanged(peer,c,false);}
            if(ok){main.postDelayed(stall,2500);return true;}
        }catch(RuntimeException ignored){}
        // A direct rejection is returned to dispatch(), which completes it once.
        if(direct)flight=null;
        fail();return false;
    }
    final Runnable stall=this::stalled;
    synchronized void stalled(){if(!closed && busy)fail();}
    void fail(){
        Packet current=flight;
        busy=false;flight=null;announced=false;main.removeCallbacks(stall);
        BluetoothDevice d=peer;
        Object generation=attempt;
        if(current!=null && current.done!=null)current.done.accept(false);
        while(!packets.isEmpty()){
            Packet dropped=packets.removeFirst();
            if(dropped.done!=null)dropped.done.accept(false);
        }
        main.post(()->recover(d,generation));
    }
    synchronized void recover(BluetoothDevice d,Object generation){
        if(closed || d==null || !d.equals(peer) || generation!=attempt)return;
        attempt=null;peer=null;target=null;announced=false;mousePrimed=false;subscribed.clear();
        try{disconnect(d);}catch(SecurityException ignored){}
        link.reset(Lang.t("BLE 发送中断，已停止本批输入","BLE send stalled; typing stopped"));
    }
    @Override public synchronized void onNotificationSent(BluetoothDevice d,int status){
        if(closed || !d.equals(peer) || flight==null)return;
        main.removeCallbacks(stall);busy=false;
        Packet sent=flight;flight=null;
        if(status==GATT_SUCCESS)completed++;
        if(sent.done!=null)sent.done.accept(status==GATT_SUCCESS);
        if(status==GATT_SUCCESS)pump(false);else fail();
    }
    synchronized void close(){
        closed=true;closePriority();stopAdvertising();main.removeCallbacks(stall);packets.clear();
        if(server!=null)try{if(peer!=null)server.cancelConnection(peer);server.close();}catch(SecurityException ignored){}
    }
}
