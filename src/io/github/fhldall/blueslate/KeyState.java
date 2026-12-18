package io.github.fhldall.blueslate;
import java.util.*;

final class KeyState {
    private final LinkedHashSet<Integer> down=new LinkedHashSet<>();
    volatile int held;
    int latched,used;
    boolean press(int code){
        return press(code,6);
    }
    boolean press(int code,int limit){
        if(down.size()>=limit || !down.add(code))return false;
        used|=held;return true;
    }
    boolean release(int code){
        if(!down.remove(code))return false;
        if(down.isEmpty())latched=0;
        return true;
    }
    void hold(int flag){
        held|=flag;used&=~flag;
        if(!down.isEmpty())used|=flag;
    }
    void lift(int flag,boolean cancel){
        boolean wasHeld=(held&flag)!=0;
        held&=~flag;
        if(wasHeld && !cancel && (used&flag)==0)latched^=flag;
        used&=~flag;
    }
    int mods(){return held|latched;}
    int[] codes(){
        int[] out=new int[down.size()];int i=0;
        for(int code:down)out[i++]=code;
        return out;
    }
    boolean busy(){return !down.isEmpty();}
    void clear(){down.clear();held=latched=used=0;}
}
