package com.hakunaalabs.screenrecorder.prototype;

/** Keep cursor positions only for the requested page or the last page still present. */
final class ClipPage960 {
    static final int SIZE=12;
    final int[] positions;
    final long requested;
    int start,total,count;
    ClipPage960(boolean expanded,int page){
        positions=new int[expanded?SIZE:3];
        requested=expanded?(long)Math.max(0,page)*SIZE:0;
    }
    void match(int cursorPosition){
        int i=total++;
        if(i<=requested&&i%positions.length==0){start=i;count=0;}
        if(count<positions.length)positions[count++]=cursorPosition;
    }
}
