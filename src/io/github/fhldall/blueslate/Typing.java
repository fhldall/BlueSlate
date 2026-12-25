package io.github.fhldall.blueslate;

final class Typing {
    static final String PLAIN="abcdefghijklmnopqrstuvwxyz1234567890\n\u001b\b\t -=[]\\#;'\u0060,./";
    static final String SHIFT="ABCDEFGHIJKLMNOPQRSTUVWXYZ!@#$%^&*()\n\u001b\b\t _+{}|~:\"~<>?";
    static String change(String sent,String value){
        int i=0;
        while(i<sent.length() && i<value.length() && sent.charAt(i)==value.charAt(i))i++;
        StringBuilder out=new StringBuilder();
        for(int j=i;j<sent.length();j++)out.append('\b');
        return out.append(value.substring(i)).toString();
    }
    static String backspaces(int count){
        StringBuilder out=new StringBuilder();
        for(int i=0;i<count;i++)out.append('\b');
        return out.toString();
    }
    static boolean hasCjk(String value){
        if(value==null)return false;
        for(int i=0;i<value.length();i++){
            char c=value.charAt(i);
            if((c>=0x4e00 && c<=0x9fff)||(c>=0x3400 && c<=0x4dbf)||(c>=0x3000 && c<=0x303f)||(c>=0xff00 && c<=0xffef))
                return true;
        }
        return false;
    }
    static String trackPinyin(String current,String delta){
        StringBuilder sb=new StringBuilder(current==null?"":current);
        if(delta==null)return sb.toString();
        for(int i=0;i<delta.length();i++){
            char c=delta.charAt(i);
            if(c=='\b'){if(sb.length()>0)sb.setLength(sb.length()-1);}
            else if((c>='a'&&c<='z')||(c>='A'&&c<='Z')){
                if(sb.length()>=32)sb.deleteCharAt(0);
                sb.append(c);
            }else sb.setLength(0);
        }
        return sb.toString();
    }
    static boolean isPinyin(String value){
        if(value==null || value.isEmpty() || value.length()>64)return false;
        for(int i=0;i<value.length();i++){
            char c=value.charAt(i);
            if(!((c>='a'&&c<='z')||(c>='A'&&c<='Z')))return false;
        }
        return true;
    }
    static boolean directable(String value){
        if(value==null || value.length()>128)return false;
        for(int i=0;i<value.length();i++){
            char c=value.charAt(i);
            if(c<' ' || c>'~' || stroke(c)<0)return false;
        }
        return true;
    }
    static int stroke(char c){
        if(c=='\r')c='\n';
        int i=PLAIN.indexOf(c);
        if(c=='#')return 512+32;
        if(c=='~')return 512+53;
        if(i>=0)return i+4;
        i=SHIFT.indexOf(c);
        return i<0?-1:512+i+4;
    }
}
