package io.github.fhldall.blueslate;

import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.EditText;

final class PhoneInput extends EditText {
    final Main ui;
    final boolean direct;
    String sent="",recent="";
    // The host text is unknown here, so bound what one IME request may erase.
    static final int MAX_DELETE=20;
    void resetInput(){sent="";recent="";getText().clear();ui.syncPickMode();}
    void clearComposing(){
        boolean had=!sent.isEmpty() || !recent.isEmpty() || length()>0;
        resetInput();
        if(had){
            InputMethodManager im=ui.getSystemService(InputMethodManager.class);
            if(im!=null)im.restartInput(this);
        }
    }
    boolean backspaceOne(){
        if(ui.phone!=this)return false;
        if(!sent.isEmpty() || !recent.isEmpty()){
            if(ui.type("\b")){
                if(!sent.isEmpty()){
                    sent=sent.substring(0,sent.length()-1);
                    Editable ed=getText();
                    if(ed.length()>0)ed.delete(ed.length()-1,ed.length());
                }
                recent=Typing.trackPinyin(recent,"\b");
                if(sent.isEmpty() && recent.isEmpty())clearComposing();
                else ui.syncPickMode();
                return true;
            }
            return false;
        }
        return ui.type("\b");
    }
    void commitEnter(){
        if(ui.phone!=this)return;
        String current=getText().toString();
        if(!current.isEmpty() && Typing.directable(current))update(current,true);
        resetInput();
        ui.type("\n");
    }
    void update(String value,boolean commit){
        String delta=Typing.change(sent,value);
        if(!delta.isEmpty() && !ui.type(delta)){if(commit){sent="";recent="";ui.syncPickMode();}return;}
        sent=commit?"":value;
        recent=Typing.trackPinyin(recent,delta);
        ui.syncPickMode();
    }
    PhoneInput(Main ui){
        super(ui);this.ui=ui;direct=ui.getPreferences(0).getBoolean("direct",true);
        setBackground(ui.shape(0xffd7dfd4,12));setTextColor(Main.INK);
        setHintTextColor(Main.MUTED);setHint(Lang.t("打字 · 手机切英文，电脑切输入法","Type · Host IME for non-Latin"));
        setPadding(ui.dp(10),0,ui.dp(10),0);
        setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        setImeOptions(EditorInfo.IME_ACTION_NONE|(direct?EditorInfo.IME_FLAG_FORCE_ASCII:0)|EditorInfo.IME_FLAG_NO_EXTRACT_UI|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        setIncludeFontPadding(false);
        setTextSize(13.5f);setMaxLines(1);setHorizontallyScrolling(true);
        setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO);
        setSaveEnabled(false);
    }
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){
        super.onSizeChanged(w,h,ow,oh);
        if(w>0 && h>0 && (w!=ow || h!=oh))post(()->fitHint(getWidth(),getHeight()));
    }
    void fitHint(int width,int height){
        int avail=width-getPaddingLeft()-getPaddingRight()-ui.dp(6);
        CharSequence hint=getHint();
        if(avail<=0 || height<=0 || hint==null || hint.length()==0)return;
        android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
        float size=android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,13.5f,dm);
        float min=android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_DIP,9.5f,dm);
        float maxByHeight=Math.max(min,(height-ui.dp(10))*0.68f);
        if(size>maxByHeight)size=maxByHeight;
        android.graphics.Paint p=new android.graphics.Paint(getPaint());
        p.setTextSize(size);
        float measured=p.measureText(hint,0,hint.length());
        if(measured>avail)size=Math.max(min,size*(avail/measured));
        if(Math.abs(getTextSize()-size)>0.5f)setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,size);
    }
    @Override public InputConnection onCreateInputConnection(EditorInfo info){
        InputConnection base=super.onCreateInputConnection(info);
        if(base==null)return null;
        return new InputConnectionWrapper(base,false){
            @Override public boolean performEditorAction(int editorAction){
                commitEnter();
                return true;
            }
            @Override public boolean setComposingText(CharSequence text,int cursor,TextAttribute attr){
                return setComposingText(text,cursor);
            }
            @Override public boolean setComposingText(CharSequence text,int cursor){
                boolean ok=super.setComposingText(text,cursor);
                if(ok && direct && ui.phone==PhoneInput.this && ui.chord.mods()==0){
                    String value=text.toString();
                    if(Typing.directable(value))update(value,false);
                }
                return ok;
            }
            @Override public boolean commitText(CharSequence text,int cursor,TextAttribute attr){
                return commitText(text,cursor);
            }
            @Override public boolean commitText(CharSequence text,int cursor){
                String value=text.toString();
                super.commitText("",1);getText().clear();
                if(ui.phone!=PhoneInput.this)return true;
                if("\n".equals(value) || "\r\n".equals(value)){
                    sent="";recent="";
                    ui.syncPickMode();
                    ui.type("\n");
                    return true;
                }
                update(value,true);return true;
            }
            @Override public boolean finishComposingText(){
                String value=getText().toString();
                boolean ok=super.finishComposingText();
                if(!value.isEmpty()){getText().clear();if(ui.phone==PhoneInput.this)update(value,true);}
                return ok;
            }
            @Override public boolean deleteSurroundingText(int left,int right){
                if(length()>0){
                    boolean ok=super.deleteSurroundingText(left,right);
                    if(ok && !sent.isEmpty() && ui.phone==PhoneInput.this)update(getText().toString(),false);
                    return ok;
                }
                if(left>0){
                    String erase=Typing.backspaces(Math.min(left,MAX_DELETE));
                    if(ui.type(erase)){recent=Typing.trackPinyin(recent,erase);ui.syncPickMode();}
                }
                for(int i=Math.min(right,MAX_DELETE);i>0 && ui.enqueue(76);i--){}
                return true;
            }
            @Override public boolean deleteSurroundingTextInCodePoints(int left,int right){
                return deleteSurroundingText(left,right);
            }
            @Override public boolean sendKeyEvent(KeyEvent e){
                int key=e.getKeyCode();
                if(key==KeyEvent.KEYCODE_ENTER){
                    if(e.getAction()==KeyEvent.ACTION_DOWN)commitEnter();
                    return true;
                }
                if(length()>0)return super.sendKeyEvent(e);
                if(e.getAction()!=KeyEvent.ACTION_DOWN)return true;
                if(key==KeyEvent.KEYCODE_DEL){if(ui.type("\b")){recent=Typing.trackPinyin(recent,"\b");ui.syncPickMode();}}
                else if(key==KeyEvent.KEYCODE_FORWARD_DEL)ui.enqueue(76);
                else if(e.getUnicodeChar()!=0){
                    String ch=String.valueOf((char)e.getUnicodeChar());
                    if(ui.type(ch)){recent=Typing.trackPinyin(recent,ch);ui.syncPickMode();}
                }
                return true;
            }
        };
    }
}
