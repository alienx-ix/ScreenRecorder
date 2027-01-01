package com.hakunaalabs.screenrecorder.prototype;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Storage ring presentation only; volume() input logic is unchanged. */
final class StorageBar272 extends View {
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rect=new RectF();
    float used=-1;
    StorageBar272(Context c){super(c);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void volume(long total,long free){
        used=total>0&&free>=0&&free<=total?(float)((double)(total-free)/total):-1f;invalidate();
    }
    @Override protected void onDraw(Canvas canvas){
        float size=Math.min(getWidth(),getHeight());
        if(size<=0)return;
        float stroke=size*.105f,inset=stroke/2+2;
        rect.set((getWidth()-size)/2+inset,(getHeight()-size)/2+inset,
                (getWidth()+size)/2-inset,(getHeight()+size)/2-inset);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(stroke);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(used<0?0xff343d49:0xff2e5f55);
        canvas.drawArc(rect,-90,360,false,paint);
        if(used>0){
            paint.setColor(0xffff5f4d);
            canvas.drawArc(rect,-90,360*Math.min(1f,used),false,paint);
        }
        paint.setStyle(Paint.Style.FILL);paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        paint.setColor(0xfff7f8fa);paint.setTextSize(size*.27f);
        canvas.drawText(used<0?"—":Math.round(used*100)+"%",getWidth()/2f,
                getHeight()/2f+size*.055f,paint);
        paint.setColor(0xffb2bccd);paint.setTextSize(size*.13f);
        canvas.drawText("Used",getWidth()/2f,getHeight()/2f+size*.24f,paint);
    }
}
