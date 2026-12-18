package io.github.fhldall.blueslate;

import android.app.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

final class Actions {
    final Main ui;
    final ArrayList<JSONObject> custom=new ArrayList<>();
    final LinkedHashMap<String,Integer> names=new LinkedHashMap<>();
    LinearLayout area;
    TextView[] tabs=new TextView[4];
    int section;
    Actions(Main ui){
        this.ui=ui;
        for(int i=0;i<26;i++)names.put(""+(char)('A'+i),4+i);
        for(int i=0;i<10;i++)names.put(""+((i+1)%10),30+i);
        for(int i=1;i<=12;i++)names.put("F"+i,57+i);
        String[] special=Lang.en?new String[]{"Enter","Esc","Backspace","Tab","Space","-","=","[","]","Backslash","#",";","Quote","Backtick",",",".","/","Caps"}
            :new String[]{"回车","Esc","退格","Tab","空格","-","=","[","]","反斜杠","#",";","单引号","反引号",",",".","/","Caps"};
        for(int i=0;i<special.length;i++)names.put(special[i],40+i);
        String[] nav={"PrtSc","Scroll Lock","Pause","Ins","Home","PgUp","Del","End","PgDn","→","←","↓","↑"};
        for(int i=0;i<nav.length;i++)names.put(nav[i],70+i);
        names.put(Lang.t("仅修饰键","Modifiers only"),0);
        try{
            JSONArray a=new JSONArray(ui.getPreferences(0).getString("customKeys","[]"));
            for(int i=0;i<a.length();i++)if(a.optJSONObject(i)!=null)custom.add(a.optJSONObject(i));
        }catch(JSONException e){ui.toast(Lang.t("自定义键配置无法读取","Failed to load custom shortcuts"));}
    }
    void build(LinearLayout parent){
        LinearLayout nav=ui.layout(true);
        String[] titles=Lang.en?new String[]{"Common","Numpad","Media","Custom"}:new String[]{"常用","数字","媒体","自定义"};
        for(int i=0;i<4;i++){
            final int index=i;
            tabs[i]=ui.button(titles[i],v->show(index));
            ui.add(nav,tabs[i],0,-1,1,2);
        }
        ui.add(parent,nav,-1,45,0,0);
        ScrollView sc=new ScrollView(ui);area=ui.layout(false);sc.addView(area);
        ui.add(parent,sc,-1,0,1,0);show(0);
    }
    LinearLayout row(){
        LinearLayout r=ui.layout(true);ui.add(area,r,-1,ui.wide?46:56,0,0);return r;
    }
    void key(LinearLayout r,String title,int stroke){
        TextView v=ui.button(title,b->{if(ui.shortcut(stroke>>8,stroke&255))ui.keyTap(b);});
        ui.add(r,v,0,-1,1,3);
    }
    void group(String labels,int... keys){
        String[] items=labels.split(" ");LinearLayout r=row();
        for(int i=0;i<keys.length;i++)key(r,items[i],keys[i]);
    }
    void show(int pos){
        section=pos;area.removeAllViews();
        for(int i=0;i<4;i++)ui.style(tabs[i],i==section);
        if(pos==0){
            ui.add(area,ui.label(Lang.t("常用电脑快捷键","Desktop Shortcuts"),13,Main.MUTED),-1,30,0,0);
            LinearLayout lang=row();
            key(lang,Lang.t("中/英 · 左Shift","CN/EN · L-Shift"),2<<8);
            key(lang,Lang.t("Win+空格 · 输入法","Win+Space · IME"),0x82c);
            group(Lang.t("新标签 关标签 文件管理","NewTab CloseTab Files"),0x117,0x11a,0x808);
            group(Lang.t("复制 粘贴 剪切 全选","Copy Paste Cut All"),0x106,0x119,0x11b,0x104);
            group(Lang.t("撤销 重做 保存 查找","Undo Redo Save Find"),0x11d,0x11c,0x116,0x109);
            group(Lang.t("切换窗口 桌面 截图 锁屏","Switch Desktop Snip Lock"),0x42b,0x807,0xa16,0x80f);
            group(Lang.t("运行 终端 放映 退出","Run Term Present Esc"),0x243,0x135,62,41);
            group(Lang.t("上一页 下一页 任务管理器","PgUp PgDn TaskMgr"),75,78,0x329);
            ui.add(area,ui.button(Lang.t("特殊符号（二级菜单）","Special Symbols"),v->moreSymbols()),-1,46,0,3);
            ui.add(area,ui.button(Lang.t("从手机剪贴板发送","Send Phone Clipboard"),v->ui.clipboard()),-1,46,0,3);
        }else if(pos==1){
            ui.add(area,ui.label(Lang.t("数字键盘 · 如输出方向键，请开 Num Lock","Numpad · Enable Num Lock if arrows are typed"),13,Main.MUTED),-1,30,0,0);
            group("Num ÷ × −",83,84,85,86);group("7 8 9 +",95,96,97,87);
            group(Lang.t("4 5 6 退格","4 5 6 Bksp"),92,93,94,42);group(Lang.t("1 2 3 回车","1 2 3 Enter"),89,90,91,88);
            group("0 . =",98,99,46);
        }else if(pos==2){
            String[] titles=Lang.en?new String[]{"Prev","Play / Pause","Next","Vol −","Mute","Vol +","Stop","Rewind","Forward"}
                :new String[]{"上一曲","播放 / 暂停","下一曲","音量 −","静音","音量 +","停止","快退","快进"};
            int[] ids={182,205,181,234,226,233,183,180,179};
            LinearLayout r=null;
            for(int i=0;i<ids.length;i++){
                if(i%3==0)r=row();final int id=ids[i];
                ui.add(r,ui.button(titles[i],v->{if(ui.mediaTap(id))ui.keyTap(v);}),0,-1,1,3);
            }
        }else{
            ui.add(area,ui.button(Lang.t("＋ 新建快捷键","＋ New Shortcut"),v->edit(-1)),-1,48,0,3);
            ui.add(area,ui.label(Lang.t("轻点执行 · 长按修改名称、宽度和位置","Tap to run · Long-press to edit"),13,Main.MUTED),-1,34,0,0);
            LinearLayout r=null;int used=4;
            for(int i=0;i<custom.size();i++){
                JSONObject item=custom.get(i);int w=item.optInt("width",1);final int index=i;
                if(used+w>4){
                    if(r!=null && used<4)ui.add(r,new Space(ui),0,-1,4-used,0);
                    r=row();used=0;
                }
                TextView v=ui.button(item.optString("name"),x->{if(ui.shortcut(item.optInt("mods"),item.optInt("key")))ui.keyTap(x);});
                v.setOnLongClickListener(x->{edit(index);return true;});ui.add(r,v,0,-1,w,3);used+=w;
            }
            if(r!=null && used<4)ui.add(r,new Space(ui),0,-1,4-used,0);
        }
    }
    void moreSymbols(){
        LinearLayout box=ui.layout(false);
        int pad=ui.dp(14);box.setPadding(pad,ui.dp(8),pad,ui.dp(4));
        AlertDialog[] holder=new AlertDialog[1];
        String[] basic={"{","}","[","]","<",">","\\","~","`","^","|","&","$","%","*","+","=","_","@","#"};
        String[] code={"&&","||","!=","->","::"};
        ui.add(box,ui.label(Lang.t("特殊符号","Special Symbols"),13,Main.MUTED),-1,28,0,0);
        symbolGrid(box,basic,5,holder);
        ui.add(box,ui.label(Lang.t("编程组合","Operators"),13,Main.MUTED),-1,28,0,0);
        symbolGrid(box,code,5,holder);
        ScrollView sc=new ScrollView(ui);sc.addView(box);
        holder[0]=new AlertDialog.Builder(ui).setTitle(Lang.t("特殊符号","Special Symbols")).setView(sc)
            .setNegativeButton(Lang.t("关闭","Close"),null).show();
    }
    void symbolGrid(LinearLayout parent,String[] items,int cols,AlertDialog[] holder){
        LinearLayout r=null;
        for(int i=0;i<items.length;i++){
            if(i%cols==0)r=ui.layout(true);
            final String sym=items[i];
            TextView b=ui.button(sym,v->{if(ui.typeText(sym))ui.keyTap(v);if(holder[0]!=null)holder[0].dismiss();});
            ui.add(r,b,0,-1,1,2);
            if(i%cols==cols-1 || i==items.length-1){
                int rem=cols-1-(i%cols);
                if(rem>0)ui.add(r,new Space(ui),0,-1,rem,2);
                ui.add(parent,r,-1,44,0,0);
            }
        }
    }
    Spinner spinner(LinearLayout content,String[] items,int selected){
        Spinner s=new Spinner(ui);s.setAdapter(new ArrayAdapter<String>(ui,android.R.layout.simple_spinner_dropdown_item,items));
        s.setSelection(Math.max(0,selected));ui.add(content,s,-1,48,0,0);return s;
    }
    void edit(int index){
        JSONObject item=index<0?new JSONObject():custom.get(index);
        LinearLayout form=ui.layout(false);form.setPadding(ui.dp(18),0,ui.dp(18),0);
        EditText title=new EditText(ui);title.setSingleLine();title.setHint(Lang.t("名称，可留空","Label (optional)"));title.setText(item.optString("name"));
        ui.add(form,title,-1,52,0,0);
        LinearLayout flags=ui.layout(true);CheckBox[] boxes=new CheckBox[4];String[] labels={"Ctrl","Shift","Alt","Win"};
        for(int i=0;i<4;i++){
            CheckBox b=boxes[i]=new CheckBox(ui);b.setText(labels[i]);b.setTextSize(12);
            b.setChecked((item.optInt("mods")&(1<<i))!=0);ui.add(flags,b,0,48,1,0);
        }
        ui.add(form,flags,-1,52,0,0);
        Spinner key=spinner(form,names.keySet().toArray(new String[0]),new ArrayList<>(names.values()).indexOf(item.has("key")?item.optInt("key"):4));
        Spinner width=spinner(form,Lang.en?new String[]{"Width · 1 col","Width · 2 cols","Width · 3 cols","Width · Full"}
            :new String[]{"宽度 · 一格","宽度 · 两格","宽度 · 三格","宽度 · 整行"},item.optInt("width",1)-1);
        String[] positions=new String[custom.size()+(index<0?1:0)];
        for(int i=0;i<positions.length;i++)positions[i]=Lang.t("排列位置 · ","Position · ")+(i+1);
        Spinner pos=spinner(form,positions,index<0?custom.size():index);
        ScrollView sc=new ScrollView(ui);sc.addView(form);
        AlertDialog.Builder dialog=new AlertDialog.Builder(ui).setTitle(Lang.t("自定义快捷键","Custom Shortcut")).setView(sc)
            .setNegativeButton(Lang.t("取消","Cancel"),null).setPositiveButton(Lang.t("保存","Save"),null);
        if(index>=0)dialog.setNeutralButton(Lang.t("删除","Delete"),(d,n)->{custom.remove(index);save();});
        AlertDialog shown=dialog.show();
        shown.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int mask=0;String combo="";
            for(int i=0;i<4;i++)if(boxes[i].isChecked()){mask|=1<<i;combo+=labels[i]+"+";}
            String name=title.getText().toString().trim(),k=(String)key.getSelectedItem();
            int kc=names.get(k);
            if(mask==0 && kc==0){ui.toast(Lang.t("请选择按键或至少勾选一个修饰键","Pick a key or check at least one modifier"));return;}
            String auto=kc==0?(combo.isEmpty()?Lang.t("仅修饰键","Modifiers"):combo.substring(0,combo.length()-1)):combo+k;
            try{
                item.put("name",name.isEmpty()?auto:name).put("key",kc).put("mods",mask).put("width",width.getSelectedItemPosition()+1);
                if(index>=0)custom.remove(index);
                custom.add(pos.getSelectedItemPosition(),item);save();shown.dismiss();
            }catch(JSONException e){ui.toast(Lang.t("保存失败","Save failed"));}
        });
    }
    void save(){ui.getPreferences(0).edit().putString("customKeys",new JSONArray(custom).toString()).apply();show(3);}
}
