package com.hakunaalabs.screenrecorder.prototype;

/** Presentation only. No settings, codec, recovery or recording decisions. */
final class HomeScreen271 {
    private HomeScreen271(){}
    static final int MIN_RECORD=76;
    static String estimate(String raw){
        if(raw==null||raw.trim().isEmpty())return "Checking device…";
        // A prior file or previous setup must never be interpreted as the next setup.
        String first=raw.split("\n",2)[0].trim();
        if(first.startsWith("Estimated setup:")||first.startsWith("Compatibility estimate:")){
            int dot=first.lastIndexOf(" · ");
            if(dot>=0){
                String codec=first.substring(dot+3);
                if(codec.equals("HEVC")||codec.equals("H.264"))
                    return first.substring(0,dot)+" ("+codec+")";
            }
        }
        return first;
    }
    static String homeNotice(String msg){
        if(msg==null||msg.isEmpty())return "";
        if(!msg.startsWith("Saved"))return msg;
        String[] lines=msg.split("\n");
        String important="";
        for(int i=2;i<lines.length;i++){
            String line=lines[i].trim();
            if(line.isEmpty()||line.startsWith("Motion learning skipped")||line.contains("tail-aware stability")||
               line.startsWith("Short moving sample:")||line.startsWith("Observed "))continue;
            important=line;break;
        }
        if(msg.startsWith("Saved partial clip"))return important.isEmpty()?"Partial recording saved · View details ›":
                "Partial recording saved · "+important+" ›";
        return important.isEmpty()?"":"Recording saved · "+important+" ›";
    }
    static int recordSize(int heightDp,boolean custom){
        // Leave room for full controls on ordinary portrait screens.
        return Math.max(MIN_RECORD,Math.min(176,heightDp-(custom?500:445)));
    }
    static boolean showModeNote(int heightDp,boolean custom){return custom||heightDp>=560;}
    static int fitRecord(int current,int overflow){
        return Math.max(MIN_RECORD,current-Math.max(0,overflow));
    }
    static final class Storage {
        long bytes;
        int unknown;
        void add(long size){
            if(size<0){if(unknown<Integer.MAX_VALUE)unknown++;return;}
            bytes=Long.MAX_VALUE-bytes<size?Long.MAX_VALUE:bytes+size;
        }
    }
    static String bytes(long size){
        if(size<0)return "Unavailable";
        if(size<1000)return size+" B";
        if(size<1000000)return String.format(java.util.Locale.getDefault(),"%.1f KB",size/1000.);
        if(size<1000000000)return String.format(java.util.Locale.getDefault(),"%.1f MB",size/1e6);
        if(size<1000000000000L)return String.format(java.util.Locale.getDefault(),"%.2f GB",size/1e9);
        return String.format(java.util.Locale.getDefault(),"%.2f TB",size/1e12);
    }
    static String recordedSize(Storage storage){return (storage.unknown>0?"At least ":"")+bytes(storage.bytes);}
}
