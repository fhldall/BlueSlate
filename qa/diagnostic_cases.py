from pathlib import Path
# Simulations use the production queue source, not a separate reimplementation.
p=Path('build/generated/RadioTest.java')
s=p.read_text('utf8')
def rep(old,new):
    global s
    assert s.count(old)==1,old
    s=s.replace(old,new)
rep('''    boolean send(int id,byte[] data,java.util.function.Consumer<Boolean> done){throw new AssertionError();}''',
'''    java.util.function.Consumer<Boolean> next;
    int sent;
    boolean send(int id,byte[] data,java.util.function.Consumer<Boolean> done){
        check(next==null); next=done;sent++;return true;
    }
    void reply(boolean ok){check(next!=null);now+=7;java.util.function.Consumer<Boolean> f=next;next=null;f.accept(ok);}''')
rep(' void status(String msg){failed=true;}',''' int toasts;
 Boolean safe;
 void toast(String msg){check(msg.contains("请核对电脑"));toasts++;}
 void status(String msg){failed=true;}''')
rep('boolean optionValue(String name,boolean fallback){return fallback;}','boolean optionValue(String name,boolean fallback){return safe==null?fallback:safe;}')
rep('run.cancel();run=null;typing=false;','run.cancel();run=null;typing=false;pendingText=0;')
rep(' static void check(boolean b){if(!b)throw new AssertionError();}', ''' static int checks;
 static void check(boolean b){if(!b)throw new AssertionError("check "+(checks+1));checks++;}
 void test(int n) {
    check(run==null);
    run=new TextRun();run.markTest(n);
    int[] codes=new int[n];Arrays.fill(codes,4);queue(codes);
 }
 void assertTest(String text){if(!latency.fixedTest().contains(text))throw new AssertionError("Expected "+text+" in "+latency.fixedTest());checks++;}
 void ble(){bleMode=true;ble=new BleLink();}
 void pumpBle(boolean ok){writer.drain();ble.reply(ok);}
''')
rep('    System.out.println("Radio simulation passed: refused once, cancel, switch, refused twice, 1024 letters in order");','''    System.out.println("Existing queue cases passed including 1024 ordered letters");
    t=new RadioTest();t.test(38);t.writer.drain();t.assertTest("稳妥");t.assertTest("完成 38/38 · 3750 ms");
    t=new RadioTest();t.safe=false;int[] ordinary=new int[38];Arrays.fill(ordinary,4);t.queue(ordinary);t.writer.drain();
    t.assertTest("尚未开始");check(t.toasts==0);
    t.test(38);t.assertTest("发送中 0/38");t.writer.drain();t.assertTest("完成 38/38 · 1650 ms");
    t.assertTest("第 1 次");check(t.toasts==1 && t.latency.lastBatch.contains("1650 ms"));
    t.test(38);t.assertTest("第 2 次");t.hid.refused=2;t.writer.drain();t.assertTest("失败 0/38");check(t.toasts==1 && t.failed);
    t.test(38);t.writer.one();t.writer.one();t.stopTyping();t.writer.drain();t.assertTest("第 3 次");t.assertTest("中止 1/38");
    t.test(38);t.stopTyping();t.writer.drain();t.assertTest("中止 0/38");
    t.test(38);t.writer.one();t.hid.refused=2;t.writer.drain();t.assertTest("失败 0/38");
    t=new RadioTest();t.safe=true;t.test(38);t.writer.drain();
    t.assertTest("稳妥");t.assertTest("完成 38/38 · 3750 ms");check(t.latency.lastBatch.contains("3750 ms"));
    t=new RadioTest();t.safe=true;t.test(38);
    for(int i=0;i<75;i++)t.writer.one();
    t.assertTest("发送中 37/38");t.stopTyping();t.writer.drain();t.assertTest("中止 37/38");
    t=new RadioTest();t.safe=true;t.test(38);
    for(int i=0;i<76;i++)t.writer.one();
    t.assertTest("完成 38/38");t.stopTyping();t.writer.drain();t.assertTest("完成 38/38 · 3750 ms");
    check(!t.latency.summary().contains("电脑收齐。\\n\\n手机"));check(t.latency.summary().contains("不代表电脑收齐"));
    t=new RadioTest();t.ble();t.test(38);
    for(int i=0;i<76;i++)t.pumpBle(true);
    t.writer.drain();t.assertTest("BLE");t.assertTest("完成 38/38 · 532 ms");check(t.ble.sent==76 && t.toasts==1);
    t.test(38);t.pumpBle(true);t.pumpBle(true);t.pumpBle(true);t.pumpBle(false);t.writer.drain();t.assertTest("失败 1/38");check(t.toasts==1);
    t.test(38);t.writer.drain();t.stopTyping();t.ble.reply(true);t.writer.drain();t.assertTest("中止 0/38");
    t.test(38);t.writer.drain();BleLink previous=t.ble;Latency oldStats=t.latency;
    t.stopTyping();t.pointer=new PointerQueue();t.latency=new Latency();t.ble();
    t.test(38);t.pumpBle(true);t.pumpBle(true);previous.reply(false);
    t.assertTest("第 1 次");t.assertTest("发送中 1/38");check(oldStats.fixedTest().contains("中止 0/38"));
    for(int i=2;i<76;i++)t.pumpBle(true);
    t.writer.drain();t.assertTest("完成 38/38");check(t.toasts==2);
    long start=now;t.test(2);t.pumpBle(true);t.pumpBle(true);t.queue(5);t.pumpBle(true);t.pumpBle(true);
    t.assertTest("完成 2/2 · 28 ms");t.pumpBle(true);t.pumpBle(true);t.writer.drain();
    t.assertTest("完成 2/2 · 28 ms");check(now-start==42);
    System.out.println("PASS "+checks+" queue assertions (includes loops); classic + fake BLE callback: success/failure/stop/late/next host, no stale result or extra cooldown counted.");''')
p.write_text(s,'utf8')
