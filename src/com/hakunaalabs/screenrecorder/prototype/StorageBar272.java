package com.hakunaalabs.screenrecorder.prototype;
import android.content.Context;
import android.graphics.*;
import android.view.View;

final class StorageBar272 extends View {
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rect=new RectF();
    final Path clipPath=new Path();
    float used=-1;
    StorageBar272(Context c){super(c);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void volume(long total,long free){
        used=total>0&&free>=0&&free<=total?(float)((double)(total-free)/total):-1f;invalidate();
    }
    @Override protected void onDraw(Canvas canvas){
        float w=getWidth(),h=getHeight(),r=h/2f;
        if(w<=0||h<=0)return;
        rect.set(0,0,w,h);paint.setColor(used<0?0xff343d49:0xff416a62);canvas.drawRoundRect(rect,r,r,paint);
        if(used>0){
            int save=canvas.save();clipPath.reset();clipPath.addRoundRect(rect,r,r,Path.Direction.CW);
            canvas.clipPath(clipPath);paint.setColor(0xffff8070);canvas.drawRect(0,0,w*used,h,paint);canvas.restoreToCount(save);
        }
    }
}
