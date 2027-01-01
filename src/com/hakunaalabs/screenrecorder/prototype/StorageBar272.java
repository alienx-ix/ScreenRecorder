package com.hakunaalabs.screenrecorder.prototype;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Storage bar presentation only (v0.2.78): small horizontal 3-colour bar.
 *  Used (other) red, recording videos blue, free green. The videos segment
 *  gets a minimum visible width so a few MB is still visible against the
 *  whole volume; proportions otherwise follow real bytes. */
final class StorageBar272 extends View {
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rect=new RectF();
    final Path clip=new Path();
    float usedFrac=-1,videosFrac=0;
    StorageBar272(Context c){super(c);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void volume(long total,long free,long videos){
        if(total>0&&free>=0&&free<=total){
            long used=Math.max(0,total-free);
            long vids=Math.max(0,Math.min(videos,used));
            usedFrac=(float)((double)(used-vids)/total);
            videosFrac=(float)((double)vids/total);
        }else{usedFrac=-1;videosFrac=0;}
        invalidate();
    }
    @Override protected void onDraw(Canvas canvas){
        float w=getWidth(),h=getHeight();
        if(w<=0||h<=0)return;
        float r=h/2f;
        rect.set(0,0,w,h);
        clip.reset();clip.addRoundRect(rect,r,r,Path.Direction.CW);
        canvas.save();canvas.clipPath(clip);
        paint.setStyle(Paint.Style.FILL);
        if(usedFrac<0){
            paint.setColor(0xff343d49);canvas.drawRect(rect,paint);
        }else{
            float density=getResources().getDisplayMetrics().density;
            float videosW=videosFrac>0?Math.max(6*density,w*videosFrac):0;
            float usedW=Math.max(0,Math.min(w-videosW,w*usedFrac));
            float x=0;
            paint.setColor(0xffff5f4d);canvas.drawRect(x,0,x+usedW,h,paint);x+=usedW;
            if(videosW>0){paint.setColor(0xff4da3ff);canvas.drawRect(x,0,x+videosW,h,paint);x+=videosW;}
            paint.setColor(0xff2e8f76);canvas.drawRect(x,0,w,h,paint);
        }
        canvas.restore();
    }
}
