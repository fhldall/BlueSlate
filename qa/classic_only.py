"""Verify Classic-only candidate paths: fresh install, BLE-pref upgrade, background service restart, and Classic mouse/reconnect."""
from pathlib import Path

root = Path("src/io/github/fhldall/blueslate")
link_src = (root / "Link.java").read_text("utf8")
ble_src = (root / "BleLink.java").read_text("utf8")
svc_src = (root / "ConnectionService.java").read_text("utf8")
main_src = (root / "Main.java").read_text("utf8")

# Static invariants across all production Java files
assert "static final boolean BLE_ENABLED=false;" in link_src, "Link.BLE_ENABLED must be false"
for p in sorted(root.glob("*.java")):
    txt = p.read_text("utf8")
    assert "removeBond" not in txt, f"Auto bond deletion found in {p.name}"
ble_code = "\n".join(line.split("//", 1)[0] for line in ble_src.splitlines())
assert "if(!Link.BLE_ENABLED)" in ble_code, "BleLink must guard against disabled BLE"
assert "0x2a50" not in ble_code.lower() and "1,0,0,0,0,6,1" not in ble_src, "BleLink must not embed unverified/third-party PnP ID (0x0000)"
assert "if(Link.BLE_ENABLED){" in main_src, "Main.settings must hide BLE toggle when disabled"
assert "notifyBleFallback();" in main_src, "Main must notify upgraded BLE users"


def slice_code(src, start, end):
    a = src.index(start)
    return src[a:src.index(end, a)]


svc_attach = slice_code(svc_src, "    private Link link;", "    private final LocalBinder")
svc_start = slice_code(svc_src, "    @Override public int onStartCommand(", "    @Override public void onTaskRemoved(")
svc_destroy = svc_src[svc_src.index("    @Override public void onDestroy("):svc_src.rindex("}")]

link_ctor_and_init = slice_code(link_src, "    static final boolean BLE_ENABLED=false;", "    public void onServiceConnected(")
link_connect_block = slice_code(link_src, "    void connect(BluetoothDevice d){", "    boolean matchesPending(")
link_retry_block = slice_code(link_src, "    String savedKey(){", "    void disconnectCurrent()")
link_mouse_block = slice_code(link_src, "    boolean classicSend(", "    // Cancellation and teardown")

ble_start = slice_code(ble_src, "    void start(){", "    @Override public void onServiceAdded(")
ble_adv = slice_code(ble_src, "    void advertise(){", "    final Runnable expire=")
ble_conn = slice_code(ble_src, "    boolean connect(BluetoothDevice d){", "    void disconnect(BluetoothDevice d){")

java_test = f"""package io.github.fhldall.blueslate;
import java.util.*;

class ClassicOnlyTest {{
 static long now = 1000;
 static class SystemClock {{ static long uptimeMillis() {{ return now; }} }}
 static class Process {{ static final int THREAD_PRIORITY_DISPLAY = 0; }}
 static class android {{
  static class os {{
   static class Process {{ static final int THREAD_PRIORITY_DISPLAY = 0; }}
  }}
  static class R {{ static class drawable {{ static final int stat_sys_data_bluetooth = 1; }} }}
 }}
 static class HandlerThread {{
  HandlerThread(String n, int p) {{}}
  void start() {{}}
  Object getLooper() {{ return new Object(); }}
 }}
 static class Handler {{
  Runnable queued;
  Handler(Object l) {{}}
  void post(Runnable r) {{ r.run(); }}
  void postDelayed(Runnable r, long d) {{ queued = r; }}
  void removeCallbacks(Runnable r) {{ if (queued == r) queued = null; }}
  void flush() {{ if (queued != null) {{ Runnable r = queued; queued = null; r.run(); }} }}
 }}
 static class BluetoothProfile {{
  static final int HID_DEVICE = 19;
  static final int STATE_CONNECTED = 2;
  static final int STATE_DISCONNECTED = 0;
  interface ServiceListener {{}}
 }}
 static class BluetoothDevice {{
  static final int BOND_BONDED = 12;
  final String addr, name;
  BluetoothDevice(String addr, String name) {{ this.addr = addr; this.name = name; }}
  String getAddress() {{ return addr; }}
  String getName() {{ return name; }}
  int getBondState() {{ return BOND_BONDED; }}
 }}
 static class BluetoothHidDeviceAppSdpSettings {{
  BluetoothHidDeviceAppSdpSettings(String a, String b, String c, byte d, byte[] e) {{}}
 }}
 static class BluetoothHidDevice {{
  static final byte SUBCLASS1_MOUSE = (byte)0x80;
  static final byte SUBCLASS1_COMBO = (byte)0xc0;
  boolean connectOk = true;
  int connectCalls, registerCalls;
  List<Integer> sentIds = new ArrayList<>();
  List<byte[]> sentData = new ArrayList<>();
  boolean registerApp(BluetoothHidDeviceAppSdpSettings s, Object q1, Object q2, Object exec, Object cb) {{ registerCalls++; return true; }}
  boolean connect(BluetoothDevice d) {{ connectCalls++; return connectOk; }}
  boolean sendReport(BluetoothDevice d, int id, byte[] data) {{ sentIds.add(id); sentData.add(data); return true; }}
 }}
 static class AdvertiseCallback {{}}
 static class AdvertiseSettings {{
  static final int ADVERTISE_MODE_LOW_LATENCY = 2;
  static final int ADVERTISE_TX_POWER_HIGH = 3;
  static class Builder {{
   Builder setConnectable(boolean b) {{ return this; }}
   Builder setAdvertiseMode(int m) {{ return this; }}
   Builder setTxPowerLevel(int p) {{ return this; }}
   AdvertiseSettings build() {{ return new AdvertiseSettings(); }}
  }}
 }}
 static class ParcelUuid {{ ParcelUuid(UUID u) {{}} }}
 static class AdvertiseData {{
  static class Builder {{
   Builder addServiceUuid(ParcelUuid u) {{ return this; }}
   Builder setIncludeDeviceName(boolean b) {{ return this; }}
   AdvertiseData build() {{ return new AdvertiseData(); }}
  }}
 }}
 static class BluetoothLeAdvertiser {{
  int startAdvCalls;
  void startAdvertising(AdvertiseSettings s, AdvertiseData d, AdvertiseData r, AdvertiseCallback c) {{ startAdvCalls++; }}
 }}
 static class BluetoothGattServer {{
  boolean addService(Object s) {{ return true; }}
  boolean connect(BluetoothDevice d, boolean a) {{ return true; }}
 }}
 static class BluetoothAdapter {{
  boolean enabled = true, proxyOk = true;
  int proxyCalls, advertiserLookups;
  List<BluetoothDevice> bonded = new ArrayList<>();
  BluetoothLeAdvertiser advertiser = new BluetoothLeAdvertiser();
  boolean isEnabled() {{ return enabled; }}
  String getName() {{ return "TestPhone"; }}
  boolean getProfileProxy(Object ctx, Object listener, int profile) {{ proxyCalls++; return proxyOk; }}
  BluetoothLeAdvertiser getBluetoothLeAdvertiser() {{ advertiserLookups++; return advertiser; }}
  Set<BluetoothDevice> getBondedDevices() {{ return new LinkedHashSet<>(bonded); }}
 }}
 static class BluetoothManager {{
  final BluetoothAdapter adapter;
  int gattServerOpens;
  BluetoothManager(BluetoothAdapter a) {{ adapter = a; }}
  BluetoothAdapter getAdapter() {{ return adapter; }}
  BluetoothGattServer openGattServer(Object ctx, Object cb) {{ gattServerOpens++; return new BluetoothGattServer(); }}
 }}
 static class SharedPreferences {{
  final Map<String, Object> map = new HashMap<>();
  boolean getBoolean(String k, boolean d) {{ return map.containsKey(k) ? (Boolean)map.get(k) : d; }}
  int getInt(String k, int d) {{ return map.containsKey(k) ? (Integer)map.get(k) : d; }}
  String getString(String k, String d) {{ return map.containsKey(k) ? (String)map.get(k) : d; }}
  boolean contains(String k) {{ return map.containsKey(k); }}
  Editor edit() {{ return new Editor(); }}
  class Editor {{
   Editor putBoolean(String k, boolean v) {{ map.put(k, v); return this; }}
   Editor putString(String k, String v) {{ map.put(k, v); return this; }}
   void apply() {{}}
  }}
 }}
 static class Intent {{
  final String action;
  Intent(String a) {{ action = a; }}
  Intent(Object ctx, Class<?> cls) {{ action = null; }}
  Intent setAction(String a) {{ return new Intent(a); }}
  String getAction() {{ return action; }}
 }}
 static class PendingIntent {{
  static final int FLAG_IMMUTABLE = 0;
  static PendingIntent getActivity(Object a, int b, Intent c, int d) {{ return new PendingIntent(); }}
  static PendingIntent getService(Object a, int b, Intent c, int d) {{ return new PendingIntent(); }}
 }}
 static class NotificationChannel {{ NotificationChannel(String a, String b, int c) {{}} }}
 static class NotificationManager {{
  static final int IMPORTANCE_LOW = 2;
  void createNotificationChannel(NotificationChannel c) {{}}
 }}
 static class Notification {{
  static class Action {{
   static class Builder {{
    Builder(Object a, String b, PendingIntent c) {{}}
    Action build() {{ return new Action(); }}
   }}
  }}
  static class Builder {{
   Builder(Object a, String b) {{}}
   Builder setSmallIcon(int i) {{ return this; }}
   Builder setContentTitle(String s) {{ return this; }}
   Builder setContentText(String s) {{ return this; }}
   Builder setOngoing(boolean b) {{ return this; }}
   Builder setOnlyAlertOnce(boolean b) {{ return this; }}
   Builder setContentIntent(PendingIntent p) {{ return this; }}
   Builder addAction(Action a) {{ return this; }}
   Notification build() {{ return new Notification(); }}
  }}
 }}
 static class R {{ static class drawable {{ static final int stat_sys_data_bluetooth = 1; }} }}
 static class Binder {{}}
 static class Main {{
  final SharedPreferences prefs;
  int recreateCalls;
  String lastToast;
  Main(SharedPreferences p) {{ prefs = p; }}
  SharedPreferences getPreferences(int m) {{ return prefs; }}
  void toast(String s) {{ lastToast = s; }}
  void recreate() {{ recreateCalls++; }}
 }}

 static class BleLink {{
  final Link link;
  final BluetoothManager manager;
  final Handler main;
  BluetoothLeAdvertiser radio;
  BluetoothGattServer server;
  AdvertiseCallback callback = new AdvertiseCallback();
  Runnable expire = () -> {{}};
  boolean closed, shared, ready, advertising, open;
  BluetoothDevice target;
  int startCalls;
  String lastStatus;
  BleLink(Link link) {{ this.link = link; this.manager = link.service.btMgr; this.main = link.handler; }}
  void status(String s) {{ lastStatus = s; }}
  Object hid() {{ return new Object(); }}
  UUID id(int u) {{ return UUID.randomUUID(); }}
  boolean send(int id, byte[] data) {{ throw new AssertionError("BLE send must not be called"); }}
{ble_start}
{ble_adv}
{ble_conn}
 }}

 static class Link {{
  final ConnectionService service;
  final SharedPreferences prefs;
  final BluetoothAdapter adapter;
  final HandlerThread output = new HandlerThread("t", 0);
  final Handler writer;
  final Handler handler = new Handler(null);
  final boolean mouseOnly, bleMode, compact;
  final Runnable timeout = () -> {{}};
  final Runnable reconnect = this::attempt;
  Main ui;
  BluetoothHidDevice hid;
  BluetoothDevice host, pending;
  BleLink ble;
  PointerQueue pointer = new PointerQueue();
  Latency latency = new Latency();
  boolean ready, opening, registering, closed, foreground = true, manual, serviceStarted, accelerate, keepAwake;
  int interval, tries;
  int bleCreated, userDisconnects;
  String lastStatus, lastToast;

  String tr(String z, String e) {{ return Lang.t(z, e); }}
  boolean allowed() {{ return true; }}
  void status(String s) {{ lastStatus = s; }}
  void registerEvents() {{}}
  void background() {{}}
  void stopRetry() {{ handler.removeCallbacks(reconnect); tries = 0; }}
  boolean singleReport() {{ return prefs.getBoolean("singleReport", false); }}
  String name(BluetoothDevice d) {{ return d.getName(); }}
  void close() {{ closed = true; ui = null; }}
  void userDisconnect() {{ userDisconnects++; }}

{link_ctor_and_init}
{link_retry_block}
{link_connect_block}
{link_mouse_block}
 }}

 static class Service {{
  static final int MODE_PRIVATE = 0;
  static final int START_NOT_STICKY = 2;
  int stopSelfCalls, endFgCalls, startFgCalls;
  void stopSelf() {{ stopSelfCalls++; }}
  void startForeground(int id, Notification n) {{ startFgCalls++; }}
  public int onStartCommand(Intent request, int flags, int start) {{ return START_NOT_STICKY; }}
  public void onDestroy() {{}}
 }}

 static class ConnectionService extends Service {{
  static final String STOP = "io.github.fhldall.blueslate.STOP";
  final BluetoothAdapter btAdapter = new BluetoothAdapter();
  final BluetoothManager btMgr = new BluetoothManager(btAdapter);
  final NotificationManager nm = new NotificationManager();
  @SuppressWarnings("unchecked")
  <T> T getSystemService(Class<T> cls) {{
   if (cls == BluetoothManager.class) return (T)btMgr;
   if (cls == NotificationManager.class) return (T)nm;
   return null;
  }}
  Object getMainExecutor() {{ return new Object(); }}
  void endForeground() {{ endFgCalls++; stopSelfCalls++; }}
{svc_attach}
  private final LocalBinder binder = new LocalBinder();
{svc_start}
{svc_destroy}
 }}

 static void check(boolean ok, String msg) {{ if (!ok) throw new AssertionError(msg); }}

 public static void main(String[] args) {{
  check(!Link.BLE_ENABLED, "BLE_ENABLED must be false");

  // Path 1: Fresh install (empty prefs)
  {{
   ConnectionService svc = new ConnectionService();
   SharedPreferences prefs = new SharedPreferences();
   Main ui = new Main(prefs);
   Link link = svc.binder.attach(ui);
   check(!link.bleMode && link.ble == null && !link.bleFallback, "fresh install must be classic without fallback notice");
   check(!prefs.contains("ble"), "fresh install must not write ble pref");
   link.init();
   check(svc.btAdapter.proxyCalls == 1, "fresh install must open Classic HID proxy");
   check(svc.btAdapter.advertiserLookups == 0 && svc.btMgr.gattServerOpens == 0 && svc.btAdapter.advertiser.startAdvCalls == 0,
       "fresh install must never touch BLE advertiser or GATT server");
   // Simulate Classic HID unavailable on fresh install -> must NOT auto-switch to BLE
   link.unavailable("经典蓝牙键鼠服务未响应");
   check(!prefs.contains("ble") && ui.recreateCalls == 0, "unavailable must not switch prefs to ble");
   check(svc.btAdapter.advertiserLookups == 0 && svc.btMgr.gattServerOpens == 0 && svc.btAdapter.advertiser.startAdvCalls == 0,
       "unavailable must never start BLE");
  }}

  // Path 2: Upgrade from old BLE pref (ble=true, lastBle set)
  {{
   ConnectionService svc = new ConnectionService();
   BluetoothDevice oldBleDev = new BluetoothDevice("BB:BB:BB:BB:BB:BB", "OldBlePC");
   BluetoothDevice classicDev = new BluetoothDevice("CC:CC:CC:CC:CC:CC", "ClassicPC");
   svc.btAdapter.bonded.add(oldBleDev);
   svc.btAdapter.bonded.add(classicDev);
   SharedPreferences prefs = new SharedPreferences();
   prefs.edit().putBoolean("ble", true).putString("lastBle", oldBleDev.getAddress()).putBoolean("singleReport", true).apply();
   Main ui = new Main(prefs);
   Link link = svc.binder.attach(ui);
   check(!link.bleMode && link.ble == null, "upgrade from ble=true must force classic mode");
   check(link.bleFallback, "upgrade from ble=true must set bleFallback notice flag");
   check(!prefs.getBoolean("ble", true), "upgrade must persist ble=false");
   check("lastClassic".equals(link.savedKey()), "savedKey must be lastClassic, not lastBle");
   link.init();
   check(svc.btAdapter.proxyCalls == 1, "upgrade must open Classic HID proxy");
   check(svc.btAdapter.advertiserLookups == 0 && svc.btMgr.gattServerOpens == 0 && svc.btAdapter.advertiser.startAdvCalls == 0,
       "upgrade must never start BLE advertiser or GATT");
   // Attempting auto-reconnect with only lastBle saved must NOT connect oldBleDev
   link.hid = new BluetoothHidDevice();
   link.ready = true;
   link.retry();
   link.handler.flush();
   check(link.pending == null && link.hid.connectCalls == 0, "auto-reconnect must not reuse lastBle");
   // Re-attaching even if stale ble=true is re-injected must stay classic
   prefs.edit().putBoolean("ble", true).apply();
   Link same = svc.binder.attach(ui);
   check(same == link && !same.bleMode && same.ble == null, "re-attach with stale ble=true must not switch to BLE");
   // Incompatible old BLE pairing fails hid.connect -> clear manual re-pair prompt
   link.hid.connectOk = false;
   link.connect(oldBleDev);
   check(link.pending == null && link.lastStatus != null && link.lastStatus.contains("重配"),
       "failed connect on old BLE pairing must prompt user to re-pair");
   // Direct calls to BleLink entrypoints must remain blocked
   BleLink direct = new BleLink(link);
   direct.ready = true;
   direct.start();
   direct.advertise();
   direct.broadcast();
   check(!direct.connect(oldBleDev), "BleLink.connect must return false when BLE disabled");
   check(svc.btAdapter.advertiserLookups == 0 && svc.btMgr.gattServerOpens == 0 && svc.btAdapter.advertiser.startAdvCalls == 0,
       "direct BleLink calls must never touch advertiser or GATT server");
  }}

  // Path 3: Background service restart
  {{
   ConnectionService svc = new ConnectionService();
   // System restarts service with null intent
   check(svc.onStartCommand(null, 0, 1) == Service.START_NOT_STICKY && svc.stopSelfCalls == 1,
       "null intent restart must stopSelf");
   // System restarts service with non-null intent while link is null
   check(svc.onStartCommand(new Intent("restart"), 0, 2) == Service.START_NOT_STICKY && svc.endFgCalls == 1,
       "restart with null link must endForeground");
   check(svc.btAdapter.advertiserLookups == 0 && svc.btMgr.gattServerOpens == 0 && svc.btAdapter.advertiser.startAdvCalls == 0,
       "service restart must never start BLE");
   // Service destroyed and later re-bound with stale ble=true pref
   SharedPreferences prefs = new SharedPreferences();
   prefs.edit().putBoolean("ble", true).apply();
   Link first = svc.binder.attach(new Main(prefs));
   svc.onDestroy();
   check(first.closed && svc.link == null, "onDestroy must close link");
   prefs.edit().putBoolean("ble", true).apply();
   Link restarted = svc.binder.attach(new Main(prefs));
   check(!restarted.bleMode && restarted.ble == null && !prefs.getBoolean("ble", true),
       "post-restart attach must stay classic");
   restarted.init();
   check(svc.btAdapter.advertiserLookups == 0 && svc.btMgr.gattServerOpens == 0 && svc.btAdapter.advertiser.startAdvCalls == 0,
       "post-restart init must never touch BLE advertiser or GATT");
  }}

  // Classic regression: reconnect to lastClassic + mouse report (combo & mouseOnly)
  {{
   ConnectionService svc = new ConnectionService();
   BluetoothDevice classicDev = new BluetoothDevice("11:22:33:44:55:66", "WinPC");
   svc.btAdapter.bonded.add(classicDev);
   SharedPreferences prefs = new SharedPreferences();
   prefs.edit().putString("lastClassic", classicDev.getAddress()).apply();
   Link link = svc.binder.attach(new Main(prefs));
   link.hid = new BluetoothHidDevice();
   link.ready = true;
   link.retry();
   link.handler.flush();
   check(link.pending == classicDev && link.hid.connectCalls == 1, "classic auto-reconnect must connect lastClassic");
   link.host = classicDev;
   link.pending = null;
   check(link.writeReport(link.pointer, link.hid, classicDev, Reports.mouse(1, 12, -8, -1), Latency.Kind.MOVE),
       "classic mouse report must succeed");
   check(link.hid.sentIds.size() == 1 && link.hid.sentIds.get(0) == Reports.MOUSE, "classic mouse uses Report ID 2");
   check(svc.btAdapter.advertiserLookups == 0 && svc.btMgr.gattServerOpens == 0, "classic mouse must never touch BLE");

   prefs.edit().putBoolean("mouseOnly", true).apply();
   Link mo = svc.binder.attach(new Main(prefs));
   mo.hid = new BluetoothHidDevice();
   mo.host = classicDev;
   check(mo.writeReport(mo.pointer, mo.hid, classicDev, Reports.mouse(2, 5, 6, 0), Latency.Kind.BUTTON),
       "classic mouseOnly report must succeed");
   check(mo.hid.sentIds.size() == 1 && mo.hid.sentIds.get(0) == 0 && mo.hid.sentData.get(0).length == 4,
       "classic mouseOnly uses Report ID 0 and 4-byte payload");
  }}

  System.out.println("Classic-only paths passed: fresh install, BLE-pref upgrade, background service restart, classic mouse & reconnect");
 }}
}}
"""

Path("build/generated/ClassicOnlyTest.java").write_text(java_test, "utf8")
