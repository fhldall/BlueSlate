"""2.7.3 keyboard language switching, modifier-only shortcuts, and key haptics."""
from pathlib import Path
import subprocess
import sys

root = Path("src/io/github/fhldall/blueslate")
main = (root / "Main.java").read_text("utf8")
actions = (root / "Actions.java").read_text("utf8")


def check(ok, message):
    if not ok:
        raise AssertionError(message)


def between(src, start, end):
    a = src.index(start)
    return src[a:src.index(end, a)]


def method(src, signature):
    i = src.index(signature)
    b = src.index("{", i)
    depth = 0
    for j in range(b, len(src)):
        if src[j] == "{":
            depth += 1
        elif src[j] == "}":
            depth -= 1
            if depth == 0:
                return src[i:j + 1]
    raise AssertionError("unclosed method " + signature)


# Actions → Common: dedicated CN/EN (single Left Shift) and explicitly labelled Win+Space.
common = between(actions, "if(pos==0){", "}else if(pos==1){")
check('key(lang,Lang.t("中/英 · 左Shift","CN/EN · L-Shift"),2<<8);' in common,
      "Common page must expose a dedicated CN/EN Left Shift tap")
check('key(lang,Lang.t("Win+空格 · 输入法","Win+Space · IME"),0x82c);' in common,
      "Common page must keep Win+Space explicitly labelled")
check("0x82c,0x117" not in common, "Win+Space must not be hidden behind the old generic IME group")

# Custom shortcut editor: modifier-only option with key 0, and all-empty rejected.
check('names.put(Lang.t("仅修饰键","Modifiers only"),0);' in actions,
      "custom key list must include a bilingual modifier-only choice")
check("if(mask==0 && kc==0)" in actions and "至少勾选一个修饰键" in actions
      and "check at least one modifier" in actions,
      "custom shortcut editor must reject a modifier-only shortcut with no modifier")
edit = between(actions, "void edit(int index){", "void save(){")
check("shown.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener" in edit,
      "invalid custom shortcut must keep the dialog open for correction")

# Effective-press haptics on shortcuts, custom shortcuts, media keys, and symbols.
check("if(ui.shortcut(stroke>>8,stroke&255))ui.keyTap(b);" in actions, "built-in shortcut feedback")
check("if(ui.shortcut(item.optInt(\"mods\"),item.optInt(\"key\")))ui.keyTap(x);" in actions,
      "custom shortcut feedback")
check("if(ui.mediaTap(id))ui.keyTap(v);" in actions, "media shortcut feedback")
check("if(ui.typeText(sym))ui.keyTap(v);" in actions, "symbol shortcut feedback")

# Main: independent persistent key haptics preference, default on.
check('keyFeedback=prefs.getBoolean("keyFeedback",true);' in main,
      "keyFeedback must load default-on from its own preference")
check('option(box,Lang.t("按键震动 · 键盘与快捷键","Key haptics · Keyboard & shortcuts"),"keyFeedback",true,on->keyFeedback=on);'
      in main, "settings must expose a separate bilingual key-haptics switch")
check('option(box,Lang.t("点击与拖拽震动","Haptics for clicks & drags"),"tapFeedback",true' in main
      and 'option(box,Lang.t("移动与滚动轻震","Light haptics while moving/scrolling"),"moveFeedback",false' in main,
      "touchpad haptics settings must be preserved")
device_key = method(main, 'String deviceKey(String key){')
check("keyFeedback" not in device_key and "tapFeedback" not in device_key,
      "keyFeedback must persist independently of device and touchpad settings")

# System haptics only, guarded by connection/mode state; never on disconnect.
ready = method(main, "boolean keyReady(){")
check("link.host!=null" in ready and "!link.mouseOnly" in ready and "!link.closed" in ready
      and "link.switching==null" in ready and "keyboardReady()" in ready,
      "keyReady must require an active keyboard-capable host")
tap = method(main, "void keyTap(View view){")
check("keyFeedback" in tap and "keyReady()" in tap and "performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)" in tap,
      "key haptics must follow system feedback and skip disconnected states")
check("hapticAnchor!=null && hapticAnchor.isAttachedToWindow()" in tap
      and "hapticAnchor=root;" in main,
      "key haptics must use the stable attached root view")
check("Vibrator" not in main, "key haptics must use system feedback, not a private Vibrator")

# Once per effective press: keyboard keys after accepted press, modifiers on down, picker keys on success.
key_down = between(main, "if(!chord.press(code,link.compact?5:6))", "}else if(a==1 || a==3){")
check(key_down.index("chord.press") < key_down.index("keyTap(view)"),
      "ordinary key feedback must fire only after the key was accepted")
mod = between(main, "void modifier(LinearLayout r,String name,int flag,float w){", "void keyButton(")
check("if(a==0){chord.hold(flag);keyTap(b);}" in mod, "modifier press must give one feedback")
check("keyTap(view)" in main and "pickAction(mid" in main, "picker keys must reuse key feedback")

# Exact modifier-only shortcut: drop latched modifiers but retain physically held ones.
submit3 = method(main, "void submit(int[] batch,boolean test,boolean exactModifiers){")
check("(exactModifiers?chord.held:chord.mods())<<8" in submit3,
      "modifier-only shortcut must not inherit latched modifiers")
check("if(chord.latched!=0){chord.latched=0;refreshMods();}" in submit3,
      "latched modifiers must be consumed and cleared")
shortcut = method(main, "boolean shortcut(int mask,int code){")
check("if(mask==0 && code==0)return false;" in shortcut,
      "shortcut entry must reject an empty shortcut")
check("submit(new int[]{(mask<<8)|code},false,true);" in shortcut,
      "modifier-only shortcut must take the exact-modifier path")
emit = method(main, "void emitKeys(){")
check("int mods=chord.busy()?chord.mods():chord.held&chord.used;" in emit,
      "held modifiers must stay pressed between ordinary key releases")


def extract(*signatures):
    return "\n".join(method(main, sig) for sig in signatures)


production = extract(
    "boolean shortcut(int mask,int code){",
    "boolean enqueue(int stroke){",
    "void submit(int[] batch){",
    "void submit(int[] batch,boolean test){",
    "void submit(int[] batch,boolean test,boolean exactModifiers){",
    "boolean keyReady(){",
    "void keyTap(View view){",
    "void emitKeys(){",
)

harness = """package io.github.fhldall.blueslate;
import java.util.*;

class KeyboardCases {
 static class View {
    boolean attached=true;
    int calls; int code=-1;
    boolean isAttachedToWindow(){return attached;}
    boolean performHapticFeedback(int c){calls++;code=c;return true;}
 }
 static class Window {
    View decor=new View();
    View getDecorView(){return decor;}
 }
 static class HapticFeedbackConstants { static final int VIRTUAL_KEY=1; }
 static class Ble { boolean ready=true; boolean keyboardReady(){return ready;} }
 static class Link {
    class TextRun {
       int outstanding;
       void markTest(int n){marks=n;}
       void append(int[] batch){batches.add(batch.clone());}
       void state(byte[] snapshot){states.add(snapshot.clone());}
    }
    Object host, switching;
    boolean mouseOnly, closed, bleMode;
    Ble ble;
    final List<int[]> batches=new ArrayList<>();
    final List<byte[]> states=new ArrayList<>();
    int marks;
    void release(){}
 }
 Window window=new Window();
 Window getWindow(){return window;}
 View hapticAnchor;
 Link link=new Link();
 Link.TextRun run;
 KeyState chord=new KeyState();
 int pendingText;
 boolean typing, typeable=true, keyFeedback=true;
 int refreshed, active, paintedMods=-1;
 final List<String> toasts=new ArrayList<>();
 boolean canType(){return typeable;}
 void toast(String s){toasts.add(s);}
 void refreshMods(){refreshed++;}
 void clearInputs(){}
""" + production + """
 static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
 static int decode(byte[] d){return ((d[0]&255)<<8)|(d[2]&255);}

 static void languageShortcut() {
    KeyboardCases t=new KeyboardCases();
    check(t.shortcut(2,0),"CN/EN shortcut must enqueue");
    check(t.link.batches.size()==1 && Arrays.equals(t.link.batches.get(0),new int[]{0x200}),
          "CN/EN must emit one pure Left Shift down");
    check(t.chord.latched==0 && t.chord.held==0 && t.typing && t.pendingText==1,
          "CN/EN must not latch a modifier");

    // A sticky modifier must neither contaminate the Left Shift tap nor leak into the next key.
    t=new KeyboardCases();
    t.chord.hold(1);t.chord.lift(1,false);
    check(t.chord.latched==1 && t.chord.mods()==1,"sticky Ctrl should latch");
    check(t.shortcut(2,0),"CN/EN with sticky modifier");
    check(Arrays.equals(t.link.batches.get(0),new int[]{0x200}),
          "sticky Ctrl must not become Ctrl+Shift");
    check(t.chord.latched==0 && t.refreshed==1,"sticky modifier must be consumed and cleared");
    check(t.shortcut(0,4) && Arrays.equals(t.link.batches.get(1),new int[]{4}),
          "next letter must be unmodified");

    // Physically held modifiers still combine and are retained by the release frame.
    t=new KeyboardCases();
    t.chord.hold(1);
    check(t.shortcut(2,0) && Arrays.equals(t.link.batches.get(0),new int[]{0x300}),
          "held Ctrl should combine with an exact modifier-only shortcut");
    StrokeQueue q=new StrokeQueue();
    q.tap(0x300,0);
    check(decode(q.remove().report(1))==0x300 && decode(q.remove().report(1))==0x100,
          "modifier-only press must release the shortcut modifier while keeping held keys");
    check(q.isEmpty(),"modifier-only tap must release before the next key");

    t=new KeyboardCases();
    t.chord.hold(2);t.chord.lift(2,false);
    check(t.shortcut(8,44) && Arrays.equals(t.link.batches.get(0),new int[]{0x82c}),
          "sticky Shift must not reverse Win+Space");

    // Existing shortcuts keep their sticky-modifier and auto-repeat semantics.
    t=new KeyboardCases();
    t.chord.hold(2);t.chord.lift(2,false);
    check(t.shortcut(0,4) && Arrays.equals(t.link.batches.get(0),new int[]{0x204}),
          "ordinary shortcut must still receive sticky Shift");
    check(t.chord.latched==0,"ordinary shortcut must consume sticky Shift");
    t=new KeyboardCases();
    check(t.shortcut(1,6) && Arrays.equals(t.link.batches.get(0),new int[]{0x106}),
          "Ctrl+C encoding must stay unchanged");
    check(!t.shortcut(0,0) && t.link.batches.size()==1,"empty shortcut must be rejected");

    // Invalid or unavailable states never enqueue.
    t=new KeyboardCases();t.typeable=false;
    check(!t.shortcut(2,0) && t.link.batches.isEmpty(),"disconnected shortcut must not enqueue");
    t=new KeyboardCases();t.chord.press(4);
    check(!t.shortcut(2,0) && t.link.batches.isEmpty(),"busy keyboard must not interleave");
    t=new KeyboardCases();t.pendingText=1024;
    check(!t.shortcut(2,0) && !t.shortcut(8,44) && !t.enqueue(4),
          "full queue must reject all shortcut forms");
    check(t.toasts.size()==3 && t.link.batches.isEmpty(),"full queue must report each rejection");

    // A modifier-only tap followed by a letter releases the modifier first.
    for(int stroke:new int[]{0x200,0x300,0x600,0x82c}) {
       q=new StrokeQueue();q.tap(stroke,1);q.tap(4,1);
       for(int expected:new int[]{stroke,0,4,0})
          check(decode(q.remove().report(0))==expected,"modifier-only burst order");
       check(q.isEmpty(),"burst must end clean");
    }
    check(StrokeQueue.interval(false,true)==50 && StrokeQueue.interval(false,false)==22
          && StrokeQueue.interval(true,false)==0 && StrokeQueue.interval(true,true)==50,
          "typing timing constants must stay unchanged");

    // Original sticky keyboard behavior.
    KeyState k=new KeyState();
    k.hold(2);k.lift(2,false);
    check(k.latched==2 && k.mods()==2,"modifier tap must still latch");
    k.press(4);k.release(4);
    check(k.latched==0 && k.mods()==0,"typing a key must consume the sticky modifier");
    k.hold(2);k.press(4);k.lift(2,false);
    check(k.latched==0 && k.mods()==0 && k.release(4),"held modifier must not latch");
    KeyState stale=new KeyState();
    stale.hold(4);stale.clear();stale.lift(4,false);
    check(stale.mods()==0,"late UP after clear must not latch");
    stale.hold(4);stale.lift(4,false);
    check(stale.mods()==4,"normal modifier tap must still latch");
    stale.lift(4,false);
    check(stale.mods()==4,"duplicate UP must not toggle latch");
 }

 static void heldModifierKeys() {
    KeyboardCases t=new KeyboardCases();
    t.link.host=new Object();
    t.chord.hold(1);t.emitKeys();
    t.chord.press(4);t.emitKeys();
    t.chord.release(4);t.emitKeys();
    t.chord.press(5);t.emitKeys();
    t.chord.release(5);t.emitKeys();
    t.chord.lift(1,false);t.emitKeys();
    int[] expected={0,0x104,0x100,0x105,0x100,0};
    check(t.link.states.size()==expected.length,"held Ctrl must emit every state transition");
    for(int i=0;i<expected.length;i++)
       check(decode(t.link.states.get(i))==expected[i],"held Ctrl must stay down across A and B");

    t=new KeyboardCases();t.link.host=new Object();
    t.chord.hold(2);t.chord.lift(2,false);t.emitKeys();
    check(decode(t.link.states.get(0))==0,"unused sticky modifier must not press alone");
    t.chord.press(4);t.emitKeys();
    check(decode(t.link.states.get(1))==0x204,"sticky modifier must apply to the next key");
    t.chord.release(4);t.emitKeys();
    check(decode(t.link.states.get(2))==0,"sticky modifier must clear after the key");
 }

 static void keyHaptics() {
    KeyboardCases t=new KeyboardCases();
    View v=new View();
    t.link.host=new Object();
    t.keyTap(v);
    check(v.calls==1 && v.code==HapticFeedbackConstants.VIRTUAL_KEY,
          "connected key press must use system key feedback once");
    t.link.host=null;t.keyTap(v);
    check(v.calls==1,"disconnected key must not vibrate");
    t.link.host=new Object();t.keyFeedback=false;t.keyTap(v);
    check(v.calls==1,"disabled key haptics must stay silent");
    t.keyFeedback=true;t.link.mouseOnly=true;t.keyTap(v);
    check(v.calls==1,"mouse-only mode must not vibrate keys");
    t.link.mouseOnly=false;t.link.switching=new Object();t.keyTap(v);
    check(v.calls==1,"switching hosts must not vibrate keys");
    t.link.switching=null;t.link.closed=true;t.keyTap(v);
    check(v.calls==1,"closed link must not vibrate keys");
    t.link.closed=false;t.link.bleMode=true;t.link.ble=null;t.keyTap(v);
    check(v.calls==1,"BLE without channel must not vibrate keys");
    t.link.ble=new Ble();t.link.ble.ready=false;t.keyTap(v);
    check(v.calls==1,"BLE keyboard not ready must not vibrate keys");
    t.link.ble.ready=true;t.keyTap(v);
    check(v.calls==2,"ready BLE keyboard must vibrate once per press");

    t=new KeyboardCases();t.link.host=new Object();
    View detached=new View();detached.attached=false;
    View anchor=new View();t.hapticAnchor=anchor;
    t.keyTap(detached);
    check(anchor.calls==1 && detached.calls==0,
          "detached picker button must use the stable attached view");
    anchor.attached=false;detached.attached=false;
    t.keyTap(detached);
    check(t.window.decor.calls==1,
          "detached view and anchor must fall back to the window decor view");
 }

 public static void main(String[] args) {
    languageShortcut();
    heldModifierKeys();
    keyHaptics();
    System.out.println("Keyboard cases passed: CN/EN Left Shift, Win+Space, modifier-only shortcuts, sticky isolation, held Ctrl, key haptics attachment");
 }
}
"""

out = Path("build/generated")
out.mkdir(parents=True, exist_ok=True)
test_file = out / "KeyboardCases.java"
test_file.write_text(harness, "utf8")
classes = out / "keyboard-classes"
classes.mkdir(exist_ok=True)
subprocess.run([
    "javac", "-J-Duser.language=en", "-encoding", "UTF-8", "--release", "8",
    "-d", str(classes), str(test_file),
    str(root / "KeyState.java"), str(root / "StrokeQueue.java"),
    str(root / "Reports.java"), str(root / "Lang.java"),
], check=True)
subprocess.run([
    "java", "-Dfile.encoding=UTF-8", "-cp", str(classes),
    "io.github.fhldall.blueslate.KeyboardCases",
], check=True)
print("Keyboard/IME/haptics checks passed")
