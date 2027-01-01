package com.hakunaalabs.screenrecorder.prototype;

/** Distribute measured spare home height into useful controls, not a dead gap.
 *  Pure layout arithmetic: no Android service, I/O or recorder dependencies. */
final class HomeLayout272 {
    private HomeLayout272(){}
    static final int MAX_RECORD_DP=176;
    static int remainingPart(int rest,int index,int slots){return rest/slots+(index<rest%slots?1:0);}
    static int[] distribute(int room,int[] caps,int[] weights){
        int[] used=new int[caps.length];
        int remaining=Math.max(0,room);
        while(remaining>0){
            long total=0;
            for(int i=0;i<caps.length;i++)if(used[i]<caps[i]&&weights[i]>0)total+=weights[i];
            if(total==0)break;
            int budget=remaining;
            for(int i=0;i<caps.length&&remaining>0;i++){
                int cap=caps[i]-used[i];if(cap<=0||weights[i]<=0)continue;
                int share=(int)Math.min(Integer.MAX_VALUE,(long)budget*weights[i]/total);
                int n=Math.min(remaining,Math.min(cap,Math.max(1,share)));
                used[i]+=n;remaining-=n;
            }
        }
        return used;
    }
    static int footerHeight(int heightDp){return 56+footerBottom(heightDp);}
    static int footerBottom(int heightDp){return heightDp>=780?34:heightDp>=700?24:12;}
    static int footerWidth(int widthDp,float fontScale){return Math.max(48,Math.min(widthDp-40,fontScale>1.2f?widthDp-40:252));}
}
