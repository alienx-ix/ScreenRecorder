package com.hakunaalabs.screenrecorder.prototype;
public class ClipPage960Test {
    public static void main(String[] a){
        int cases=0;
        for(int total:new int[]{0,1,2,3,4,11,12,13,23,24,25,121,10000})
        for(boolean all:new boolean[]{false,true})
        for(int page:new int[]{-1,0,1,2,9,10,830,833,10000,Integer.MAX_VALUE}){
            ClipPage960 x=new ClipPage960(all,page);
            for(int i=0;i<total;i++)x.match(i*3+2);
            int offset=all?12*Math.min(Math.max(0,page),Math.max(0,total-1)/12):0;
            int count=Math.min(total-offset,all?12:3);
            if(x.start!=offset||x.total!=total||x.count!=count)throw new AssertionError();
            for(int j=0;j<count;j++)if(x.positions[j]!=(offset+j)*3+2)throw new AssertionError();
            cases++;
        }
        System.out.println("PASS "+cases+" gallery pages, missing rows, large libraries and deletion fallback");
    }
}
