package io.github.fhldall.blueslate;

import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class Main extends Activity {
    static int BG=0xfff4eee6,BOX=0xffe3dbd1,SAGE=0xff496856,INK=0xff253328,MUTED=0xff485449,CLAY=0xffdfc9be;
    static final String[] permissions={"android.permission.BLUETOOTH_CONNECT","android.permission.BLUETOOTH_ADVERTISE"};
    Link link;
    Pad pad;
    TextView state,connect,hideIme;
    LinearLayout keyboard;
    int buttons,active;
    float speed=2.5f;
    Map<Integer,TextView> modifiers=new HashMap<>();
    int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int color,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;
    }
    LinearLayout layout(boolean horizontal){
        LinearLayout l=new LinearLayout(this);l.setOrientation(horizontal?0:1);l.setGravity(Gravity.CENTER);
        l.setMotionEventSplittingEnabled(true);return l;
    }
    void add(LinearLayout l,View v,int width,int height,float weight,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(width>0?dp(width):width,height>0?dp(height):height,weight);
        int m=dp(margin);p.setMargins(m,m,m,m);l.addView(v,p);
    }
    TextView label(String s,int size,int color){
        TextView v=new TextView(this);v.setText(s);v.setGravity(Gravity.CENTER);v.setTextSize(size);
        v.setTextColor(color);v.setSingleLine();v.setAutoSizeTextTypeUniformWithConfiguration(9,size,1,2);
        return v;
    }
    void style(TextView v,boolean on){
        style(v,on,BOX);
    }
    void style(TextView v,boolean on,int base){
        v.setTextColor(on?0xfffffaf3:INK);
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x1816271b),shape(on?SAGE:base,12),null));
    }
    TextView button(String s,View.OnClickListener click){
        TextView v=label(s,15,INK);v.setTypeface(Typeface.DEFAULT_BOLD);
        style(v,false);v.setOnClickListener(click);v.setFocusable(true);return v;
    }
    void status(String msg){
        state.setText(msg);state.setTextColor(link.host==null?MUTED:SAGE);
        connect.setText(link.host==null?Lang.t("连接","Connect"):Lang.t("设备","Device"));
    }
    void toast(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    boolean allowed(){return hasBluetooth(this);}
    static boolean hasBluetooth(Context context){
        if(Build.VERSION.SDK_INT<31)return true;
        for(String p:permissions)if(context.checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED)return false;
        return true;
    }
    @Override public void onRequestPermissionsResult(int request,String[] names,int[] results){
        super.onRequestPermissionsResult(request,names,results);
        if(request==2 || link==null)return;
        if(allowed()){link.init();link.choose();}
        else status(Lang.t("请在应用权限中允许「附近的设备」","Allow Nearby Devices in App Settings"));
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        bindTransport();
    }
    boolean bound,resumed;
    final ServiceConnection transport=new ServiceConnection(){
        @Override public void onServiceConnected(ComponentName name,IBinder binder){
            if(!bound || isFinishing() || isDestroyed())return;
            link=((ConnectionService.LocalBinder)binder).attach(Main.this);
            render(false);
            notifyBleFallback();
            if(resumed)resumeTransport();
        }
        @Override public void onServiceDisconnected(ComponentName name){
            if(link!=null){clearInputs();link.detach(Main.this);link=null;}
            setContentView(label(Lang.t("蓝牙服务已断开，正在重新连接","Bluetooth service disconnected, reconnecting…"),16,MUTED));
        }
    };
    void bindTransport(){
        bound=bindService(new Intent(this,ConnectionService.class),transport,BIND_AUTO_CREATE|BIND_IMPORTANT);
        if(!bound)setContentView(button(Lang.t("蓝牙服务未启动，点此重试","Bluetooth service unavailable. Tap to retry"),v->bindTransport()));
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration cfg){
        super.onConfigurationChanged(cfg);
        if(link==null)return;
        boolean keep=keysShown;
        keysShown=false;ime(false);clearInputs();
        if(link.host!=null)link.release();
        render(keep);
    }
    final KeyState chord=new KeyState();
    final List<TextView> mouseKeys=new ArrayList<>();
    final List<TextView> regularKeys=new ArrayList<>();
    int page;
    boolean fullscreen,imeVisible,reverseScroll,inertia,combo,pickBar,pickActive,pickDismissed,threeFinger,zoom;
    float scrollSpeed;
    boolean tapFeedback,moveFeedback,keyFeedback;
    View hapticAnchor;
    void padClick(View view){
        if(tapFeedback && link.host!=null)
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }
    boolean keyReady(){
        return link!=null && link.host!=null && !link.mouseOnly && !link.closed && link.switching==null
            && (!link.bleMode || (link.ble!=null && link.ble.keyboardReady()));
    }
    void keyTap(View view){
        if(!keyFeedback || !keyReady())return;
        View target=hapticAnchor!=null && hapticAnchor.isAttachedToWindow()?hapticAnchor
            :view!=null && view.isAttachedToWindow()?view:getWindow().getDecorView();
        if(target!=null)target.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }
    TextView lights;
    TextView[] nav=new TextView[4];
    LinearLayout top,bar,content;
    Actions actions;
    SharedPreferences prefs;
    String profile="";
    String deviceKey(String key){
        if("safeKeys".equals(key))return profile+(link.bleMode?"ble.":"classic.")+key;
        return ("speed".equals(key)||"wheel".equals(key)||"inertia".equals(key))?profile+key:key;
    }
    boolean optionValue(String key,boolean initial){
        boolean fallback=prefs.getBoolean(key,initial);
        if("safeKeys".equals(key) && !profile.isEmpty())
            fallback=prefs.getBoolean((link.bleMode?"ble.":"classic.")+key,fallback);
        return prefs.getBoolean(deviceKey(key),fallback);
    }
    int sliderValue(String key,int initial){
        return prefs.getInt(deviceKey(key),prefs.getInt(key,initial));
    }
    void applySpeed(String key,int value){
        float density=getResources().getDisplayMetrics().density;
        if(key.equals("speed"))speed=density*Gestures.factor(value,20,45,3);
        else scrollSpeed=density*Gestures.factor(value,8,28,5)/24f;
    }
    void loadDeviceSettings(){
        profile=link.host==null || !allowed()?"":"host."+link.host.getAddress()+".";
        applySpeed("speed",sliderValue("speed",20));
        applySpeed("wheel",sliderValue("wheel",8));
        inertia=prefs.getBoolean(deviceKey("inertia"),prefs.getBoolean("inertia",true));
    }
    void deviceChanged(){
        loadDeviceSettings();
        if(page==3 && content!=null)showPage();
    }
    void render(boolean unused){
        prefs=getPreferences(0);
        Lang.apply(prefs.getString("lang","auto"));
        tapFeedback=prefs.getBoolean("tapFeedback",true);
        moveFeedback=prefs.getBoolean("moveFeedback",false);
        keyFeedback=prefs.getBoolean("keyFeedback",true);
        wide=getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        if(prefs.getBoolean("sage",false)){BG=0xffedf3ee;BOX=0xffd7e4dc;SAGE=0xff335d4b;CLAY=0xffc3d7c6;}
        else {BG=0xfff4eee6;BOX=0xffe3dbd1;SAGE=0xff496856;CLAY=0xffdfc9be;}
        loadDeviceSettings();
        reverseScroll=prefs.getBoolean("reverse",false);
        combo=prefs.getBoolean("combo",true);
        pickBar=prefs.getBoolean("pickBar",!Lang.en);
        threeFinger=prefs.getBoolean("swipe",true);
        zoom=prefs.getBoolean("zoom",true);
        actions=new Actions(this);
        LinearLayout root=layout(false);
        hapticAnchor=root;
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,i)->{
            int left,topInset,right,bottom;
            boolean open;
            if(Build.VERSION.SDK_INT>=30){
                Insets bars=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                int imeBottom=i.getInsets(WindowInsets.Type.ime()).bottom;
                left=bars.left;topInset=bars.top;right=bars.right;
                bottom=Math.max(bars.bottom,imeBottom);
                open=i.isVisible(WindowInsets.Type.ime()) && imeBottom>0;
            }else{
                left=i.getSystemWindowInsetLeft();topInset=i.getSystemWindowInsetTop();
                right=i.getSystemWindowInsetRight();bottom=i.getSystemWindowInsetBottom();
                open=bottom>dp(120);
            }
            v.setPadding(dp(wide?4:9)+left,dp(wide?0:3)+topInset,
                dp(wide?4:9)+right,dp(3)+bottom);
            if(open!=imeVisible){imeVisible=open;updateBarVisibility();}
            return i;
        });
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        top=layout(true);
        state=label("",14,MUTED);state.setGravity(Gravity.CENTER_VERTICAL);
        state.setOnClickListener(v->{if(run!=null){clearInputs();link.release();toast(Lang.t("已停止排队发送","Stopped queued typing"));}});
        add(top,state,0,-1,1,3);
        lights=label("",11,SAGE);add(top,lights,55,-1,0,0);
        hideIme=button(Lang.t("收键盘","Hide"),v->ime(false));
        hideIme.setVisibility(View.GONE);
        add(top,hideIme,58,36,0,2);
        add(top,button(wide?Lang.t("竖屏","Port"):Lang.t("横屏","Land"),v->setRequestedOrientation(wide?ActivityInfo.SCREEN_ORIENTATION_PORTRAIT:ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)),49,36,0,2);
        connect=button(Lang.t("连接","Connect"),v->chooseDevice());
        style(connect,true);add(top,connect,62,36,0,2);
        add(root,top,-1,42,0,0);
        content=layout(false);add(root,content,-1,0,1,0);
        bar=layout(true);
        String[] labels=Lang.en?new String[]{"Pad","Keys","Quick","More"}:new String[]{"触摸板","键盘","快捷","设置"};
        for(int i=0;i<4;i++){
            final int index=i;
            nav[i]=button(labels[i],v->navigate(index));add(bar,nav[i],0,-1,1,2);
        }
        if(wide)add(top,bar,265,-1,0,0);else add(root,bar,-1,46,0,0);
        setContentView(root);showPage();showLeds(link.leds);
        if(link.host!=null && allowed())status(link.ble!=null?"BLE · "+link.ble.currentDetail():Lang.t("已连接 · ","Connected · ")+link.name(link.host));
        else status(Lang.t("蓝触板 · 未连接","BlueSlate · Disconnected"));
    }
    void askNotifications(){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},2);
    }
    void chooseDevice(){
        if(!allowed())requestPermissions(permissions,1);
        else link.choose();
    }
    void showLeds(byte value){
        if(lights==null)return;
        lights.setText(((value&2)!=0?"CAP ":"")+((value&1)!=0?"NUM":""));
    }
    void navigate(int next){
        if((next==1||next==2) && link.mouseOnly){toast(Lang.t("请在设置里退出仅鼠标模式","Exit Mouse-Only mode in Settings first"));return;}
        keysShown=false;ime(false);clearInputs();
        if(link.host!=null)link.release();
        page=next;showPage();
    }
    void updateBarVisibility(){
        boolean hideBottom=!wide && keysShown && imeVisible;
        if(bar!=null)bar.setVisibility(fullscreen || hideBottom?View.GONE:View.VISIBLE);
        if(hideIme!=null)hideIme.setVisibility(!fullscreen && hideBottom?View.VISIBLE:View.GONE);
        if(lights!=null)lights.setVisibility(hideBottom?View.GONE:View.VISIBLE);
    }
    void showPage(){
        for(int i=0;i<nav.length;i++)style(nav[i],i==page);
        if(Build.VERSION.SDK_INT>=30){
            WindowInsetsController controller=getWindow().getInsetsController();
            if(controller!=null){
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if(fullscreen)controller.hide(WindowInsets.Type.systemBars());
                else controller.show(WindowInsets.Type.systemBars());
            }
        }else{
            View decor=getWindow().getDecorView();
            int mask=View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            int flags=decor.getSystemUiVisibility();
            decor.setSystemUiVisibility(fullscreen?flags|mask:flags&~mask);
        }
        top.setVisibility(fullscreen?View.GONE:View.VISIBLE);
        content.removeAllViews();modifiers.clear();shiftLabels.clear();regularKeys.clear();mouseKeys.clear();
        pad=null;phone=null;
        keysShown=page==1;
        updateBarVisibility();
        if(page==0){
            addSurface(content,false);
            if(!fullscreen && !wide)add(content,label(Lang.t("双指滚动或缩放 · 三指左右滑切换窗口","2-finger scroll/zoom · 3-finger switch windows"),13,MUTED),-1,27,0,0);
            LinearLayout r=layout(true);
            add(r,button(fullscreen?Lang.t("退出全屏","Exit Full"):Lang.t("全屏","Full"),v->{fullscreen=!fullscreen;navigate(0);}),0,-1,1,2);
            if(!fullscreen){
                add(r,button(Lang.t("测试移动","Test Move"),v->link.testPointer()),0,-1,1,2);
                add(r,button(Lang.t("延迟诊断","Diagnostics"),v->diagnose()),0,-1,1,2);
            }
            add(content,r,-1,fullscreen?34:42,0,0);
        }else if(page==1){
            keyboard=content;buildKeyboard();ime(true);
        }else if(page==2)actions.build(content);
        else settings();
    }
    void addSurface(LinearLayout parent,boolean mini){
        LinearLayout surface=layout(true);
        pad=new Pad(this);add(surface,pad,0,-1,1,2);
        if(prefs.getBoolean("rail",true))add(surface,pad.rail(),35,-1,0,2);
        add(parent,surface,-1,0,mini?1.3f:1f,0);
        LinearLayout clicks=layout(true);
        mouseButton(clicks,Lang.t("左键","Left"),1);mouseButton(clicks,Lang.t("中键","Middle"),4);mouseButton(clicks,Lang.t("右键","Right"),2);
        add(parent,clicks,-1,mini?37:wide?46:60,0,0);
    }
    @Override public void onBackPressed(){
        if(link!=null && (fullscreen || page!=0)){fullscreen=false;navigate(0);}
        else super.onBackPressed();
    }
    void option(LinearLayout box,String name,String key,boolean initial,java.util.function.Consumer<Boolean> change){
        CheckBox b=new CheckBox(this);b.setText(name);b.setTextColor(INK);b.setChecked(optionValue(key,initial));
        b.setMinHeight(dp(46));
        b.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean(deviceKey(key),on).apply();change.accept(on);});
        add(box,b,-1,-2,0,0);
    }
    void slider(LinearLayout box,String name,String key,int initial,int max){
        LinearLayout r=layout(true);
        TextView title=label(name,14,INK);add(r,title,90,-1,0,0);
        SeekBar seek=new SeekBar(this);seek.setMax(max);seek.setProgress(sliderValue(key,initial));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean user){
                applySpeed(key,p);if(user)prefs.edit().putInt(deviceKey(key),p).apply();
            }
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        add(r,seek,0,-1,1,0);add(box,r,-1,48,0,0);
    }
    void chooseLanguage(){
        String cur=prefs.getString("lang","auto");
        String[] labels={"跟随系统 / Follow System","简体中文","English"};
        String[] codes={"auto","zh","en"};
        int checked="zh".equals(cur)?1:"en".equals(cur)?2:0;
        new AlertDialog.Builder(this).setTitle(Lang.t("选择语言 / Language","Language / 选择语言"))
            .setSingleChoiceItems(labels,checked,(d,which)->{
                prefs.edit().putString("lang",codes[which]).apply();
                d.dismiss();
                render(false);
            }).setNegativeButton(Lang.t("取消","Cancel"),null).show();
    }
    void settings(){
        ScrollView sc=new ScrollView(this);LinearLayout box=layout(false);sc.addView(box);add(content,sc,-1,-1,0,0);
        add(box,label(Lang.t("连接与设备","Connection & Device"),18,SAGE),-1,42,0,0);
        add(box,button(Lang.t("配对、切换或断开设备","Pair, Switch, or Disconnect"),v->chooseDevice()),-1,48,0,3);
        if(Link.BLE_ENABLED){
            add(box,button(link.bleMode?Lang.t("当前 BLE 兼容模式 · 切换经典蓝牙","Current: BLE Mode · Switch to Classic BT")
                :Lang.t("当前经典蓝牙 · 切换 BLE 兼容模式","Current: Classic BT · Switch to BLE Mode"),
                v->{if(link.bleMode)offerClassic(Lang.t("切换到经典蓝牙","Switch to Classic BT"));else switchMode("ble",true);}),-1,48,0,3);
        }else{
            add(box,label(Lang.t("当前仅启用经典蓝牙（BLE 暂未启用）","Classic Bluetooth only (BLE temporarily disabled)"),13,MUTED),-1,28,0,0);
        }

        if(!link.bleMode && !link.mouseOnly){
            add(box,button(link.compact?Lang.t("键盘 8 字节 · 切换到 9 字节","Keyboard 8-byte · Switch to 9-byte")
                :Lang.t("键盘 9 字节 · 切换到 8 字节","Keyboard 9-byte · Switch to 8-byte"),
                v->switchMode("compact",!link.compact)),-1,48,0,3);
        }
        if(Link.BLE_ENABLED && link.bleMode && !link.mouseOnly){
            boolean shared=link.singleReport();
            add(box,button(shared?Lang.t("BLE 单通道 · 切回分通道","BLE Single-channel · Switch to Multi")
                :Lang.t("BLE 分通道 · 试用单通道","BLE Multi-channel · Try Single-channel"),
                v->switchMode("singleReport",!shared)),-1,48,0,3);
        }
        add(box,button(link.mouseOnly?Lang.t("恢复键鼠组合","Restore Keyboard + Mouse")
            :Lang.t("切换仅鼠标模式","Switch to Mouse-Only Mode"),v->switchMode("mouseOnly",!link.mouseOnly)),-1,48,0,3);
        option(box,Lang.t("自动重连上次设备","Auto-reconnect last device"),"auto",true,on->link.updateAuto());
        option(box,Lang.t("后台保持连接 · 显示常驻通知","Keep alive in background · Notification"),"background",true,on->{link.background();if(on)askNotifications();});
        add(box,button(Lang.t("连打测试 · 发送指定英文","Burst Typing Test (38 ASCII chars)"),v->testText()),-1,46,0,3);
        add(box,button(Lang.t("延迟诊断与发送间隔","Latency Diagnostics & Interval"),v->diagnose()),-1,48,0,3);
        add(box,label(Lang.t("触摸板与输入","Touchpad & Input"),18,SAGE),-1,44,0,0);
        option(box,Lang.t("点击与拖拽震动","Haptics for clicks & drags"),"tapFeedback",true,on->tapFeedback=on);
        option(box,Lang.t("移动与滚动轻震","Light haptics while moving/scrolling"),"moveFeedback",false,on->moveFeedback=on);
        option(box,Lang.t("按键震动 · 键盘与快捷键","Key haptics · Keyboard & shortcuts"),"keyFeedback",true,on->keyFeedback=on);
        slider(box,Lang.t("指针速度","Pointer speed"),"speed",20,45);slider(box,Lang.t("滚动速度","Scroll speed"),"wheel",8,28);
        option(box,Lang.t("反转双指滚动方向","Reverse 2-finger scroll"),"reverse",false,on->reverseScroll=on);
        option(box,Lang.t("惯性滚动","Scroll inertia"),"inertia",true,on->inertia=on);
        option(box,Lang.t("显示右侧滚动条","Show right scroll bar"),"rail",true,on->{});
        option(box,Lang.t("双指缩放 · Ctrl 加减号","Pinch to zoom · Ctrl +/-"),"zoom",true,on->zoom=on);
        option(box,Lang.t("三指切换窗口 · Alt + Tab","3-finger switch windows · Alt+Tab"),"swipe",true,on->threeFinger=on);
        option(box,profile.isEmpty()?Lang.t("稳妥连打 · 此模式默认值","Safe typing pace · Default for mode")
            :Lang.t("稳妥连打 · 仅此设备和模式","Safe typing pace · This host & mode"),"safeKeys",!link.bleMode,
            on->toast(on?Lang.t("下批文本使用稳妥模式","Next batch will use Safe pace"):Lang.t("下批文本使用快打，漏字时请恢复稳妥模式","Next batch uses Fast pace; re-enable Safe if chars drop")));
        option(box,Lang.t("按键实时发送 · 非英文请在电脑切输入法","Real-time keystrokes · Switch host IME for non-Latin"),"direct",true,on->{});
        option(box,Lang.t("竖屏键盘上方显示触摸板","Show mini touchpad above portrait keys"),"combo",true,on->combo=on);
        option(box,Lang.t("输入字母时自动切出电脑选词区","Auto host IME picker (1–9) while typing"),"pickBar",!Lang.en,on->{pickBar=on;syncPickMode();});
        option(box,Lang.t("灰绿主题（关闭恢复奶油色）","Sage theme (off = warm cream)"),"sage",false,on->render(false));
        String langMode=prefs.getString("lang","auto");
        String langName="zh".equals(langMode)?"简体中文":"en".equals(langMode)?"English":Lang.t("跟随系统","System");
        add(box,button("Language / 语言 · "+langName,v->chooseLanguage()),-1,48,0,3);
        add(box,button(Lang.t("连接和手势帮助","Connection & Gesture Help"),v->help()),-1,48,0,3);
        add(box,label(Lang.t("蓝触板 2.7.4   ·   纯经典蓝牙","BlueSlate 2.7.4   ·   Classic Bluetooth HID"),13,MUTED),-1,42,0,0);
    }
    void openBluetoothSettings(){
        try{startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));}
        catch(RuntimeException e){toast(Lang.t("无法打开系统蓝牙设置","Cannot open Bluetooth settings"));}
    }
    void startClassicPair(){
        if(isFinishing() || isDestroyed())return;
        if(link!=null)link.beginPairing();
        new AlertDialog.Builder(this).setTitle(Lang.t("配对新设备","Pair New Device"))
            .setMessage(Lang.t("1. 请保持蓝触板停留在前台不要退出，再去电脑/平板蓝牙里添加此手机。\n\n2. 如果以前配对过但连不上（或曾用 BLE 配对），请先在手机和电脑的系统蓝牙设置中删除旧配对，再回来配对。",
                "1. Keep BlueSlate open in the foreground while adding this phone in your host's Bluetooth settings.\n\n2. If already paired previously without HID working (or paired via BLE before), remove the old pairing on both devices first."))
            .setPositiveButton(Lang.t("开启可被发现","Make Discoverable"),(d,i)->{
                if(link==null)return;
                link.beginPairing();
                link.status(Lang.t("保持本页在前台，在电脑蓝牙搜索此手机","Keep app open · Search for this phone on host"));
                startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                    .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120));
            })
            .setNeutralButton(Lang.t("手机蓝牙设置","Phone Bluetooth"),(d,i)->openBluetoothSettings())
            .setNegativeButton(Lang.t("取消","Cancel"),(d,i)->{if(link!=null)link.stopPairing();}).show();
    }
    void showPairingHelp(BluetoothDevice target){
        if(isFinishing() || isDestroyed() || link==null)return;
        String hostName=link.name(target);
        new AlertDialog.Builder(this).setTitle(Lang.t("未能连上 "+hostName,"Could Not Connect to "+hostName))
            .setMessage(Lang.t("常见原因：电脑此前是在未打开蓝触板时配对的（或曾用 BLE 配对），导致系统没有识别经典键鼠服务。\n\n解决办法：\n1. 在电脑和手机的系统蓝牙设置里手动删除旧配对\n2. 保持蓝触板在前台亮屏，点「连接 → ＋ 配对新设备」\n3. 再从电脑蓝牙重新添加此手机",
                "Common cause: the host was paired while BlueSlate was closed (or paired via BLE before), so the host never bound the Classic Bluetooth HID service.\n\nHow to fix:\n1. Remove the old pairing on both host and phone Bluetooth settings.\n2. Keep BlueSlate open in the foreground and tap Connect → Pair New Device.\n3. Add this phone again from your host's Bluetooth settings."))
            .setPositiveButton(Lang.t("重试连接","Retry"),(d,i)->{if(link!=null)link.connect(target);})
            .setNeutralButton(Lang.t("手机蓝牙设置","Phone Bluetooth"),(d,i)->openBluetoothSettings())
            .setNegativeButton(Lang.t("关闭","Close"),null).show();
    }
    void notifyBleFallback(){
        if(link==null || !link.bleFallback || isFinishing() || isDestroyed())return;
        link.bleFallback=false;
        new AlertDialog.Builder(this).setTitle(Lang.t("已切回经典蓝牙","Switched to Classic Bluetooth"))
            .setMessage(Lang.t("本版本仅启用经典蓝牙，BLE 键鼠模式暂未启用，已为你自动切回经典蓝牙。\n\n应用不会自动删除系统蓝牙配对。如果之前仅用 BLE 配对导致旧配对无法复用，请在手机与电脑/平板的系统蓝牙设置中手动取消旧配对后重新配对。",
                "This build supports Classic Bluetooth only (BLE HID is temporarily disabled), so BlueSlate switched back to Classic Bluetooth.\n\nSystem Bluetooth pairings are never deleted automatically. If a previous BLE-only pairing cannot reconnect, remove the old pairing on both devices and pair again."))
            .setNeutralButton(Lang.t("手机蓝牙设置","Phone Bluetooth"),(d,i)->openBluetoothSettings())
            .setPositiveButton(Lang.t("知道了","Got it"),null).show();
    }
    void offerClassic(String reason){
        if(!link.foreground || isFinishing() || isDestroyed() || !link.bleMode)return;
        new AlertDialog.Builder(this).setTitle(reason)
            .setMessage(Lang.t("蓝牙配对后电脑还需要启用键鼠服务。可切回经典蓝牙，选择之前使用的电脑。","The host must enable BLE HID after pairing. You can switch back to Classic Bluetooth."))
            .setPositiveButton(Lang.t("切回经典蓝牙","Use Classic BT"),(d,i)->{prefs.edit().putBoolean("ble",false).apply();recreate();})
            .setNegativeButton(Lang.t("留在 BLE","Stay in BLE"),null).show();
    }
    void switchMode(String key,boolean on){
        if("ble".equals(key) && on && !Link.BLE_ENABLED){
            toast(Lang.t("本版本暂未启用 BLE 键鼠模式","BLE HID mode is temporarily disabled in this build"));
            return;
        }
        new AlertDialog.Builder(this).setTitle(Lang.t("切换蓝牙模式","Switch Bluetooth Mode"))
            .setMessage(Link.BLE_ENABLED
                ?Lang.t("将断开当前设备。请在电脑和手机上移除旧配对，再从应用重新配对。BLE 需要手机支持低功耗外设广播，部分系统可能限制 HID 服务。","This disconnects the current host. Remove the old pairing on both devices if needed, then pair again. BLE requires peripheral advertising support.")
                :Lang.t("将断开当前设备。切换键盘格式或仅鼠标模式后，如果旧配对无法复用，请在电脑和手机的系统蓝牙设置中手动取消旧配对再重新配对。","This disconnects the current host. If an existing pairing cannot be reused after changing the report format, remove the old pairing on both devices and pair again."))
            .setPositiveButton(Lang.t("切换","Switch"),(d,i)->{prefs.edit().putBoolean(key,on).apply();recreate();})
            .setNegativeButton(Lang.t("取消","Cancel"),null).show();
    }
    void testText(){
        if(link==null || !canType())return;
        Link owner=link;
        PointerQueue session=owner.pointer;
        BluetoothDevice target=owner.host;
        String sample="abc123abc hello nihaozhongguo aaaaaaaa";
        new AlertDialog.Builder(this).setTitle(Lang.t("向 "+link.name(target)+" 发送测试文字？","Send test text to "+link.name(target)+"?"))
            .setMessage(Lang.t("电脑切到英文并关闭大写锁定，点中连打测试页的输入框。只发送下方 38 个字符，不按回车。发送中请勿切后台、转屏或换设备。\n\n","Switch host to English with Caps Lock off and focus an input box. Sends these 38 ASCII chars without Enter:\n\n")+sample)
            .setNegativeButton(Lang.t("取消","Cancel"),null).setPositiveButton(Lang.t("发送","Send"),(d,i)->{
                if(resumed && owner==link && owner.pointer==session && target.equals(owner.host) && run==null && chord.mods()==0)typeText(sample,true);
                else toast(Lang.t("设备已变动或正在输入","Host changed or typing in progress"));
            }).show();
    }
    void diagnose(){
        LinearLayout box=layout(false);
        box.setPadding(dp(20),dp(8),dp(20),dp(4));
        TextView stats=new TextView(this);
        // The screen may be opened while the test is still running.
        stats.setTextColor(INK);stats.setTextSize(14);
        Runnable refresh=new Runnable(){
            @Override public void run(){
                if(!stats.isAttachedToWindow() || link==null)return;
                Latency current=link.latency;
                boolean running=current.testRunning();
                String result=current.summary()+(link.ble==null?"":link.ble.diagnostic());
                if(!result.contentEquals(stats.getText()))stats.setText(result);
                if(running)stats.postDelayed(this,200);
            }
        };
        stats.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){stats.post(refresh);}
            public void onViewDetachedFromWindow(View v){stats.removeCallbacks(refresh);}
        });
        add(box,stats,-1,-2,0,4);
        TextView rate=new TextView(this);rate.setText(Lang.t("移动发送间隔 · 毫秒（默认 8）","Pointer report interval · ms (default 8)"));
        rate.setTextColor(INK);add(box,rate,-1,-2,0,4);
        RadioGroup pace=new RadioGroup(this);pace.setOrientation(LinearLayout.HORIZONTAL);
        for(int value:Link.RATES){
            RadioButton option=new RadioButton(this);
            option.setId(value);option.setText(String.valueOf(value));
            pace.addView(option,new RadioGroup.LayoutParams(0,dp(46),1));
        }
        pace.check(link.interval);add(box,pace,-1,-2,0,2);
        CheckBox accel=new CheckBox(this);accel.setChecked(link.accelerate);
        accel.setText(Lang.t("动态加速 · 慢移精细，快滑加速","Dynamic acceleration · precise slow, fast swipe"));
        add(box,accel,-1,-2,0,3);
        CheckBox pulse=new CheckBox(this);pulse.setChecked(link.keepAwake);
        pulse.setText(Lang.t("空闲保活 · 适合停顿后首下慢，可能增加耗电","Idle keepalive · reduces wake lag, uses more battery"));
        add(box,pulse,-1,-2,0,3);
        ScrollView scroll=new ScrollView(this);scroll.addView(box);
        new AlertDialog.Builder(this).setTitle(Lang.t("手机端延迟","Phone-side Diagnostics")).setView(scroll)
            .setPositiveButton(Lang.t("应用","Apply"),(d,i)->{
                link.interval=pace.getCheckedRadioButtonId();link.accelerate=accel.isChecked();link.keepAwake=pulse.isChecked();
                getPreferences(0).edit().putInt("interval",link.interval).putBoolean("accelerate",link.accelerate).putBoolean("keepAwake",link.keepAwake).apply();
                link.schedulePulse();
            }).setNegativeButton(Lang.t("关闭","Close"),null).show();
    }
    void help(){
        new AlertDialog.Builder(this).setTitle(Lang.t("连接与操作","Connection & Usage")).setMessage(Lang.en?
            "1. Tap Connect and allow Nearby Devices. Choose 'Pair New Device' on first setup so the host can discover this phone.\n\n"+
            "2. Add this phone in your computer or tablet Bluetooth settings and confirm the passkey. Next time, tap Connect to reconnect.\n\n"+
            "3. Tap to click, 2-finger tap to right-click, 2-finger slide or right bar to scroll, double-tap & hold to drag.\n\n"+
            "4. Tap the input field in portrait for your phone keyboard, or rotate to landscape for a full PC keyboard. The bottom nav hides while the keyboard is open (tap Hide or Back to restore). For non-Latin scripts (Chinese/Japanese/etc.), keep phone IME in English and switch the host's IME; enable Auto Host IME Picker in Settings for 1–9 selection.\n\n"+
            "This build supports Classic Bluetooth HID only (BLE mode is temporarily disabled). If unresponsive or an old BLE pairing cannot reconnect, close other HID apps or manually remove the old pairing on both devices and pair again."
            :
            "1. 点连接，允许附近设备权限。首次使用选「配对新设备」，允许手机被发现。\n\n"+
            "2. 在电脑或平板的蓝牙设置里添加此手机，核对配对码。已配对但未连接时，再点连接选它。\n\n"+
            "3. 可在设置开启后台连接。轻点左击、双指轻点右击。左右键均可按住。单指连点两次，第二次按住滑动可拖拽。\n\n"+
            "4. 竖屏点输入框调手机键盘，横屏用电脑键盘。弹出手机键盘时底部导航会自动隐藏，避免选词误触；点顶部「收键盘」或返回键可恢复底部导航。先点 Ctrl 等再按字母。退格删左边，Del 删右边。输入中文或其他语言时，请将手机输入法切到英文、在电脑切换目标输入法（如拼音、五笔、双拼等）；敲字母时底部会自动切出 1~9 选词与上/下页翻页（纯英文场景可在设置关闭），特殊符号点「符号」在二级菜单里找。\n\n"+
            "本版本仅支持经典蓝牙（BLE 暂未启用）。若无响应或旧 BLE 配对无法复用，先关闭其他键鼠应用，再在两端系统蓝牙设置中手动取消旧配对后重配。")
            .setPositiveButton(Lang.t("知道了","Got it"),null).show();
    }
    void mouseButton(LinearLayout row,String name,int bit){
        TextView v=button(name,null);mouseKeys.add(v);style(v,false,CLAY);
        v.setOnTouchListener((view,e)->{
            int a=e.getActionMasked();
            if(a==0){buttons|=bit;style(v,true);}
            else if(a==1||a==3){buttons&=~bit;style(v,false,CLAY);}
            else return true;
            link.mouse(buttons | (pad.motion.dragging?1:0));
                if(a==MotionEvent.ACTION_DOWN)padClick(view);
                return true;
        });
        add(row,v,0,-1,1,4);
    }
    void clearInputs(){
        if(pad!=null)pad.reset();
        if(phone!=null)phone.resetInput();
        buttons=active=0;stopTyping();chord.clear();refreshMods();
        link.handler.removeCallbacks(mediaUp);
        for(TextView v:regularKeys)style(v,false);
        for(TextView v:mouseKeys)style(v,false,CLAY);
    }
    PhoneInput phone;
    boolean wide,keysShown,fn,typing;
    LinearLayout controls;
    Link.TextRun run;
    int pendingText;
    void warnDisconnected(){if(link.host==null)status(Lang.t("未连接 · 点右侧连接","Disconnected · Tap Connect"));}
    boolean canType(){
        if(link.host==null){warnDisconnected();return false;}
        if(link.switching!=null){toast(Lang.t("正在切换设备","Switching host…"));return false;}
        if(pendingText>1024){toast(Lang.t("正在发送剪贴板，点顶部状态可停止","Sending clipboard; tap the top status to stop"));return false;}
        if(link.mouseOnly){toast(Lang.t("仅鼠标模式不支持键盘","Keyboard disabled in Mouse-Only mode"));return false;}
        if(link.bleMode && (link.ble==null || !link.ble.keyboardReady())){toast(Lang.t("电脑尚未启用 BLE 键盘","Host has not enabled BLE keyboard"));return false;}
        return true;
    }
    boolean type(String text){
        return keysShown && phone!=null && phone.hasFocus() && typeText(text);
    }
    boolean typeText(String text){return typeText(text,false);}
    boolean typeText(String text,boolean test){
        if(text.isEmpty() || !canType())return false;
        if(chord.busy()){toast(Lang.t("请先松开普通键","Release held keys first"));return false;}
        text=text.replace("\r\n","\n");
        if(text.length()+pendingText>1024){toast(Lang.t("一次最多排队 1024 个字符","Queue limit is 1024 characters"));return false;}
        int[] batch=new int[text.length()];
        for(int i=0;i<text.length();i++)if((batch[i]=Typing.stroke(text.charAt(i)))<0){
            if(!test && Typing.hasCjk(text))warnChineseInput();
            else toast(Lang.t("仅支持美式键位，请将手机切英文并在电脑切换输入法","US HID keycodes only · Use English IME on phone and switch host IME"));
            return false;
        }
        submit(batch,test);
        return true;
    }
    void warnChineseInput(){
        if(!prefs.getBoolean("cnHintShown",false) && !isFinishing() && !isDestroyed()){
            prefs.edit().putBoolean("cnHintShown",true).apply();
            new AlertDialog.Builder(this).setTitle(Lang.t("用电脑输入法打字","Type with Host IME"))
                .setMessage(Lang.t("纯蓝牙键盘只发送按键，无法直接传汉字或其他语言文字。\n\n1. 把手机输入法切到「英文」\n2. 在电脑切到中文/目标输入法（拼音、五笔、双拼等均适用）\n\n敲按键时底部会自动出现 1~9 选词与翻页键，纯英文场景可在设置关闭。",
                    "A Bluetooth HID keyboard sends keycodes rather than Unicode text.\n\n1. Switch your phone keyboard to English.\n2. Switch your computer/tablet to your target IME.\n\nYou can also enable the 1–9 Host IME Picker in Settings."))
                .setPositiveButton(Lang.t("知道了","Got it"),null).show();
            return;
        }
        toast(Lang.t("请将手机输入法切到英文，在电脑切换输入法","Use English keyboard on phone and switch host IME"));
    }
    void clipboard(){
        ClipboardManager cm=getSystemService(ClipboardManager.class);
        ClipData c=cm.getPrimaryClip();
        if(c==null||c.getItemCount()==0||c.getItemAt(0).getText()==null){toast(Lang.t("剪贴板里没有文字","Clipboard is empty"));return;}
        CharSequence raw=c.getItemAt(0).getText();
        BluetoothDevice target=link.host;
        if(!canType())return;
        if(raw.length()>Paste.MAX){toast(Lang.t("剪贴板超过 "+Paste.MAX+" 个字符，请分段复制","Clipboard exceeds "+Paste.MAX+" characters; copy it in parts"));return;}
        Paste paste=new Paste(raw.toString());
        String s=paste.text;
        if(s.trim().isEmpty() && paste.skipped>0){
            if(Typing.hasCjk(raw.toString()))warnChineseInput();
            else toast(Lang.t("剪贴板里没有键盘能打出的字符","Clipboard has no characters a US keyboard can type"));
            return;
        }
        if(s.isEmpty()){toast(Lang.t("剪贴板里没有文字","Clipboard is empty"));return;}
        String preview=s.length()>140
            ? s.substring(0,140)+Lang.t("\n…（仅预览前 140 字，点发送将逐键输入全部 "+s.length()+" 个字符）","\n… (showing first 140 chars; Send types all "+s.length()+" chars)")
            : s;
        String notes="";
        if(paste.skipped>0)notes+=Lang.t("将跳过 "+paste.skipped+" 个键盘打不出的字符："+paste.sample+"\n\n","Skips "+paste.skipped+" characters a US keyboard cannot type: "+paste.sample+"\n\n");
        if(paste.replaced>0)notes+=Lang.t("已把 "+paste.replaced+" 个弯引号、长破折号等换成英文符号。\n\n",paste.replaced+" typographic characters (curly quotes, dashes…) become ASCII.\n\n");
        int seconds=Paste.seconds(s.length(),StrokeQueue.interval(link.bleMode,optionValue("safeKeys",!link.bleMode)));
        if(seconds>=10)notes+=Lang.t("预计约 "+Paste.duration(seconds,false)+"，期间请停留在此页面，不要转屏或切后台。\n\n","Takes about "+Paste.duration(seconds,true)+". Stay on this page; do not rotate or leave the app.\n\n");
        new AlertDialog.Builder(this).setTitle(Lang.t("向 "+link.name(target)+" 逐键发送？","Type clipboard to "+link.name(target)+"?"))
            .setMessage(Lang.t(s.length()+" 个字符，换行会触发回车。请先确认电脑光标位置，切到英文输入并关闭大写锁定。\n\n",s.length()+" chars. Newlines send Enter. Check the host cursor, switch the host IME to English and turn Caps Lock off.\n\n")+notes+preview)
            .setPositiveButton(Lang.t("发送","Send"),(d,i)->{if(!target.equals(link.host)){toast(Lang.t("设备已切换","Host changed"));return;}
                if(chord.mods()!=0 || typing){toast(Lang.t("请先取消修饰键并等待输入结束","Release modifiers and wait for typing to finish"));return;}
                sendPaste(s);
                if(typing && s.length()>20)toast(Lang.t("点击顶部状态可停止发送","Tap top status bar to stop"));})
            .setNegativeButton(Lang.t("取消","Cancel"),null).show();
    }
    void sendPaste(String text){
        if(!canType())return;
        if(chord.busy()){toast(Lang.t("请先松开普通键","Release held keys first"));return;}
        int[] batch=new int[text.length()];
        for(int i=0;i<batch.length;i++)batch[i]=Typing.stroke(text.charAt(i));
        submit(batch);
    }
    final Runnable mediaUp=()->link.media(0);
    boolean mediaTap(int usage){
        if(!canType())return false;
        link.handler.removeCallbacks(mediaUp);
        link.media(usage);link.handler.postDelayed(mediaUp,65);
        return true;
    }
    boolean shortcut(int mask,int code){
        if(mask==0 && code==0)return false;
        if(!canType() || chord.busy())return false;
        if(code!=0 && !(mask==8 && code==44))return enqueue((mask<<8)|code);
        if(pendingText>=1024){toast(Lang.t("输入队列已满","Input queue full"));return false;}
        submit(new int[]{(mask<<8)|code},false,true);
        return true;
    }
    boolean enqueue(int stroke){
        if(!canType() || chord.busy())return false;
        if(pendingText>=1024){toast(Lang.t("输入队列已满","Input queue full"));return false;}
        submit(new int[]{stroke});
        return true;
    }
    void submit(int[] batch){submit(batch,false);}
    void submit(int[] batch,boolean test){submit(batch,test,false);}
    void submit(int[] batch,boolean test,boolean exactModifiers){
        if(batch.length==0)return;
        batch[0]|=(exactModifiers?chord.held:chord.mods())<<8;
        for(int i=1;i<batch.length;i++)batch[i]|=chord.held<<8;
        chord.used|=chord.held;
        if(chord.latched!=0){chord.latched=0;refreshMods();}
        if(run==null)run=link.new TextRun();
        if(test)run.markTest(batch.length);
        typing=true;pendingText+=batch.length;
        run.append(batch);
    }
    void stopTyping(){
        if(run!=null){run.cancel();run=null;}
        pendingText=0;typing=false;
    }
    final Map<TextView,String> shiftLabels=new HashMap<>();
    void refreshMods(){
        paintedMods=chord.mods();
        for(Map.Entry<Integer,TextView> e:modifiers.entrySet())style(e.getValue(),(chord.mods()&e.getKey())!=0);
        for(Map.Entry<TextView,String> e:shiftLabels.entrySet()){
            String s=e.getValue();int i=Typing.PLAIN.indexOf(s);
            e.getKey().setText((chord.mods()&34)!=0 && i>=0?String.valueOf(Typing.SHIFT.charAt(i)):s);
        }
    }
    int paintedMods=-1;
    void emitKeys(){
        active=chord.busy()||chord.held!=0?1:0;
        if(link.host!=null && !link.mouseOnly && !link.closed && link.switching==null){
            if(run!=null && run.outstanding>=1024){
                clearInputs();link.release();toast(Lang.t("键盘排队过长，已停止输入","Key queue overflow; stopped"));return;
            }
            if(run==null)run=link.new TextRun();
            int mods=chord.busy()?chord.mods():chord.held&chord.used;
            run.state(Reports.chord(mods,chord.codes()));
        }
        if(paintedMods!=chord.mods())refreshMods();
    }
    void modifier(LinearLayout r,String name,int flag,float w){
        TextView v=button(name,null);
        v.setOnTouchListener((b,e)->{
            int a=e.getActionMasked();
            if(a==0 && pendingText>1024 && !canType())return true;
            if(a==0){chord.hold(flag);keyTap(b);}
            else if(a==1 || a==3)chord.lift(flag,a==3);
            else return true;
            emitKeys();return true;
        });
        modifiers.put(flag,v);add(r,v,0,-1,w,2);
    }
    void keyButton(LinearLayout r,String name,int code,float weight){
        TextView v=button(name,null);regularKeys.add(v);
        if(name.length()==1 && Typing.PLAIN.contains(name))shiftLabels.put(v,name);
        v.setOnTouchListener((view,e)->{
            int a=e.getActionMasked();
            if(a==0){
                if(!canType())return true;
                if(phone!=null && (code==40 || code==41 || code==44))phone.clearComposing();
                link.latency.keyTouch(SystemClock.uptimeMillis()-e.getEventTime());
                if(!chord.press(code,link.compact?5:6)){toast(link.compact?Lang.t("最多同时按住五个普通键","Max 5 simultaneous keys"):Lang.t("最多同时按住六个普通键","Max 6 simultaneous keys"));return true;}
                keyTap(view);
                style(v,true);emitKeys();
            }else if(a==1 || a==3){
                style(v,false);if(chord.release(code))emitKeys();
            }
            return true;
        });
        add(r,v,0,-1,weight,2);
    }
    LinearLayout line(LinearLayout parent){
        LinearLayout r=layout(true);add(parent,r,-1,0,1,0);return r;
    }
    void group(LinearLayout r,String names,int... codes){
        String[] labels=names.split(" ");
        for(int i=0;i<codes.length;i++)keyButton(r,labels[i],codes[i],1);
    }
    void chars(LinearLayout r,String text){
        for(char c:text.toCharArray())keyButton(r,String.valueOf(c),Typing.stroke(Character.toLowerCase(c))&255,1);
    }
    void gap(LinearLayout r,float units){add(r,new Space(this),0,-1,units,2);}
    void functions(LinearLayout r,int first,int last){
        for(int i=first;i<=last;i++)keyButton(r,"F"+i,57+i,1);
    }
    void buildKeyboard(){
        modifiers.clear();shiftLabels.clear();phone=null;
        if(wide){
            LinearLayout r=line(keyboard);
            keyButton(r,"Esc",41,1);gap(r,0.5f);functions(r,1,4);gap(r,0.5f);
            functions(r,5,8);gap(r,0.5f);functions(r,9,12);gap(r,0.5f);
            group(r,"PrtSc ScrLk Pause",70,71,72);
            r=line(keyboard);chars(r,"`1234567890-=");keyButton(r,Lang.t("退格","Bksp"),42,2);
            group(r,"Ins Home PgUp",73,74,75);
            r=line(keyboard);keyButton(r,"Tab",43,1.5f);chars(r,"QWERTYUIOP[]");
            keyButton(r,"\\",49,1.5f);group(r,"Del End PgDn",76,77,78);
            r=line(keyboard);keyButton(r,"Caps",57,1.75f);chars(r,"ASDFGHJKL;'");
            keyButton(r,"Enter",40,2.25f);gap(r,3);
            r=line(keyboard);modifier(r,"Shift",2,2.25f);chars(r,"ZXCVBNM,./");
            modifier(r,"Shift",32,2.75f);gap(r,1);keyButton(r,"↑",82,1);gap(r,1);
            r=line(keyboard);modifier(r,"Ctrl",1,1.5f);modifier(r,"Win",8,1.5f);modifier(r,"Alt",4,1.5f);
            keyButton(r,Lang.t("空格","Space"),44,7.5f);keyButton(r,Lang.t("菜单","Menu"),101,1.5f);modifier(r,"Ctrl",16,1.5f);
            group(r,"← ↓ →",80,81,79);
            return;
        }
        LinearLayout edit=layout(true);
        pickActive=false;pickDismissed=false;
        phone=new PhoneInput(this);add(edit,phone,0,-1,1,2);
        add(edit,button(Lang.t("符号","Sym"),v->actions.moreSymbols()),44,-1,0,2);
        add(edit,button(Lang.t("粘贴","Paste"),v->clipboard()),46,-1,0,2);
        add(keyboard,edit,-1,42,0,0);
        if(combo)addSurface(keyboard,true);
        controls=layout(false);add(keyboard,controls,-1,0,1,0);controls();
    }
    void syncPickMode(){
        if(wide || controls==null)return;
        boolean hasPinyin=phone!=null && Typing.isPinyin(phone.recent);
        if(!hasPinyin)pickDismissed=false;
        boolean next=pickBar && hasPinyin && !pickDismissed && !fn;
        if(next!=pickActive){pickActive=next;controls();}
    }
    void pickAction(LinearLayout r,String labelText,int base,boolean accent,java.util.function.BooleanSupplier action){
        TextView v=button(labelText,view->{if(action.getAsBoolean())keyTap(view);});
        style(v,accent,base);
        add(r,v,0,-1,1,2);
    }
    void buildPickPanel(){
        LinearLayout head=line(controls);
        TextView tip=label(Lang.t("电脑选词 · 点数字上屏","Host Picker · Tap 1–9"),13,SAGE);
        tip.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        tip.setPadding(dp(4),0,0,0);
        add(head,tip,0,-1,1,2);
        TextView back=button(Lang.t("返回键盘","Keys"),v->{pickDismissed=true;syncPickMode();});
        add(head,back,76,-1,0,2);

        LinearLayout mid=line(controls);
        pickAction(mid,Lang.t("空格·第1","Space·1"),BOX,true,()->{if(!canType())return false;if(phone!=null)phone.clearComposing();return enqueue(44);});
        pickAction(mid,Lang.t("上页 -","Prev -"),CLAY,false,()->{if(!canType())return false;return enqueue(45);});
        pickAction(mid,Lang.t("下页 =","Next ="),CLAY,false,()->{if(!canType())return false;return enqueue(46);});
        pickAction(mid,Lang.t("退格","Bksp"),BOX,false,()->{if(!canType())return false;return phone!=null?phone.backspaceOne():enqueue(42);});
        pickAction(mid,Lang.t("回车","Enter"),BOX,false,()->{if(!canType())return false;if(phone!=null)phone.clearComposing();return enqueue(40);});

        LinearLayout nums=line(controls);
        int numBg=prefs.getBoolean("sage",false)?0xffc9dcd1:0xffd7dfd4;
        for(int i=1;i<=9;i++){
            final int code=29+i;
            TextView v=button(String.valueOf(i),view->{if(!canType())return;if(phone!=null)phone.clearComposing();if(enqueue(code))keyTap(view);});
            style(v,false,numBg);
            add(nums,v,0,-1,1,1);
        }
    }
    void controls(){
        if(chord.busy()||chord.held!=0){chord.clear();emitKeys();}
        registrationReset();
        if(pickActive && !fn){
            buildPickPanel();
            refreshMods();
            return;
        }
        LinearLayout r=line(controls);
        TextView toggle=button(fn?Lang.t("常用","Main"):"Fn",v->{fn=!fn;controls();});
        style(toggle,fn);add(r,toggle,0,-1,1,2);
        modifier(r,"Ctrl",1,1);modifier(r,"Alt",4,1);modifier(r,"Shift",2,1);modifier(r,"Win",8,1);
        if(fn){
            functions(line(controls),1,6);functions(line(controls),7,12);
            group(line(controls),"Ins Caps Home End PgUp PgDn",73,57,74,77,75,78);
        }else{
            group(line(controls),Lang.t("Esc Tab 退格 Del 回车","Esc Tab Bksp Del Enter"),41,43,42,76,40);
            group(line(controls),Lang.t("空格 ← ↑ ↓ →","Space ← ↑ ↓ →"),44,80,82,81,79);
        }
        refreshMods();
    }
    void registrationReset(){
        controls.removeAllViews();modifiers.clear();regularKeys.clear();shiftLabels.clear();
    }
    void ime(boolean open){
        if(phone==null)return;
        android.view.inputmethod.InputMethodManager im=getSystemService(android.view.inputmethod.InputMethodManager.class);
        if(open){
            phone.requestFocus();
            PhoneInput field=phone;
            field.post(()->{if(field==phone && keysShown)im.showSoftInput(field,0);});
        }else{
            im.hideSoftInputFromWindow(phone.getWindowToken(),0);phone.clearFocus();
            if(imeVisible){imeVisible=false;updateBarVisibility();}
        }
    }

    void resumeTransport(){
        link.foreground=true;link.schedulePulse();keysShown=page==1;
        link.init();link.restartRetry();link.background();
        if(link.ble!=null && link.host!=null)link.ble.requestPriority();
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;
        if(link!=null)resumeTransport();
    }
    @Override protected void onPause(){
        resumed=false;keysShown=false;
        if(link!=null && link.ui==this){
            link.foreground=false;link.schedulePulse();clearInputs();
            if(link.host!=null)link.release();
        }
        super.onPause();
    }
    @Override protected void onDestroy(){
        if(link!=null)link.detach(this);
        if(bound){bound=false;unbindService(transport);}
        super.onDestroy();
    }
}
