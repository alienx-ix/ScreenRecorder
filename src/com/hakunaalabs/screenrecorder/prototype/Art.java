package com.hakunaalabs.screenrecorder.prototype;

import android.content.Context;
import android.view.View;
import android.graphics.*;

final class Art extends View {
    static final int LOGO=1, TUNE=2, VIDEO=3, SOUND=4, ARROW=5, FILES=6, PLAY=7, MORE=8,
            CHECK=10, RECORD=12, MUTE=13, CLOSE=14, TIMER=15, INFO=16, THERMOMETER=17, HOME=18, FOLDER=19, PROFILE=20, HEART=21, SHIELD=22, SEARCH=23, STAR=24, GEAR=25, MIC=26, BOLT=27;
    int kind;
    final int color;
    long progress;
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path=new Path();
    String number="";
    int state;
    Shader glow,button;
    private float[] majorTicks,minorTicks;
    Art(Context c,int kind,int color) {
        super(c);this.kind=kind;this.color=color;
        p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        if(kind==RECORD){
            majorTicks=new float[12*4];minorTicks=new float[60*4];
            int a=0,b=0;
            for(int i=0;i<72;i++){
                boolean major=i%6==0;
                float[] points=major?majorTicks:minorTicks;
                int j=major?a:b;
                double angle=Math.toRadians(5*i);
                float x=(float)Math.sin(angle),y=-(float)Math.cos(angle);
                points[j]=100+x*89;points[j+1]=100+y*89;
                points[j+2]=100+x*(major?81:85);points[j+3]=100+y*(major?81:85);
                if(major)a+=4;else b+=4;
            }
            glow=new RadialGradient(100,100,99,new int[]{0x70ff463a,0x30fa5349,0x00ff5745},new float[]{0,.58f,1},Shader.TileMode.CLAMP);
            button=new LinearGradient(80,38,115,161,0xffff7967,0xffee3f3d,Shader.TileMode.CLAMP);
        }
    }
    void line(Canvas c,float x,float y,float a,float b){c.drawLine(x,y,a,b,p);}
    void fill(int col){p.setStyle(Paint.Style.FILL);p.setColor(col);}
    void stroke(int col,float w){p.setStyle(Paint.Style.STROKE);p.setColor(col);p.setStrokeWidth(w);}
    void triangle(Canvas c){
        path.reset();path.moveTo(7,4);path.lineTo(19,12);path.lineTo(7,20);path.close();c.drawPath(path,p);
    }
    @Override public void draw(Canvas canvas){
        super.draw(canvas);
        int n=canvas.save();
        float size=Math.min(getWidth()-getPaddingLeft()-getPaddingRight(),getHeight()-getPaddingTop()-getPaddingBottom());
        if(size<=0){canvas.restoreToCount(n);return;}
        canvas.translate((getWidth()-size)/2f,(getHeight()-size)/2f);
        float scale=size/(kind==RECORD?200f:24f);canvas.scale(scale,scale);
        stroke(color,1.75f);
        switch(kind){
            case THERMOMETER:
                path.reset();path.moveTo(7,13);path.lineTo(7,5);
                path.arcTo(7,2,13,8,180,180,false);path.lineTo(13,13);
                path.arcTo(5,12,15,22,-53.13f,286.26f,false);path.close();
                canvas.drawPath(path,p);line(canvas,10,9,10,17);
                line(canvas,17,5,20,5);line(canvas,17,9,19,9);
                fill(color);canvas.drawCircle(10,17,2,p);break;
            case INFO:
                canvas.drawCircle(12,12,9,p);line(canvas,12,11,12,16);
                fill(color);canvas.drawCircle(12,7.6f,1.1f,p);break;
            case LOGO:
                stroke(color,2.1f);
                for(int i=0;i<4;i++) {
                    path.reset();path.moveTo(2,9);path.lineTo(2,6);path.quadTo(2,3,5,3);path.lineTo(8,3);
                    canvas.drawPath(path,p);canvas.rotate(90,12,12);
                }
                fill(0xffff6659);canvas.drawCircle(12,12,5.6f,p);break;
            case TUNE:
                line(canvas,3,7,7,7);line(canvas,13,7,21,7);canvas.drawCircle(10,7,3,p);
                line(canvas,3,17,12,17);line(canvas,18,17,21,17);canvas.drawCircle(15,17,3,p);break;
            case TIMER:
                canvas.drawCircle(12,13.5f,8,p);line(canvas,10,2,14,2);line(canvas,12,2,12,5);
                line(canvas,18,7.5f,20,5.5f);line(canvas,12,13.5f,12,9);break;
            case VIDEO:
                canvas.drawRoundRect(2,5,22,18,3,3,p);line(canvas,9,21,15,21);
                fill(color);canvas.drawCircle(12,11.5f,3,p);break;
            case SOUND:
                for(int i=0;i<5;i++) {
                    int h=i==1?8:i==3?6:i==2?4:2;
                    line(canvas,4+4*i,12-h,4+4*i,12+h);
                } break;
            case MUTE:
                path.reset();path.moveTo(3,9);path.lineTo(7,9);path.lineTo(12,5);path.lineTo(12,19);
                path.lineTo(7,15);path.lineTo(3,15);path.close();canvas.drawPath(path,p);
                line(canvas,16,10,21,15);line(canvas,16,15,21,10);break;
            case ARROW: line(canvas,10,7,15,12);line(canvas,15,12,10,17);break;
            case FILES:
                canvas.drawRoundRect(2,6,22,21,3,3,p);line(canvas,6,3,18,3);
                fill(color);canvas.save();canvas.translate(6,7.5f);canvas.scale(.5f,.5f);triangle(canvas);canvas.restore();break;
            case PLAY: fill(color);triangle(canvas);break;
            case MORE: fill(color);for(int i=0;i<3;i++)canvas.drawCircle(12,5+7*i,1.7f,p);break;
            case CLOSE: line(canvas,6,6,18,18);line(canvas,6,18,18,6);break;
            case CHECK: stroke(color,2.3f);line(canvas,4,12,10,18);line(canvas,10,18,20,6);break;
            case HOME:
                path.reset();path.moveTo(4,11);path.lineTo(12,4);path.lineTo(20,11);path.lineTo(20,20);path.lineTo(15,20);path.lineTo(15,14);path.lineTo(9,14);path.lineTo(9,20);path.lineTo(4,20);path.close();fill(color);canvas.drawPath(path,p);break;
            case FOLDER:
                path.reset();path.moveTo(3,7);path.lineTo(10,7);path.lineTo(12,10);path.lineTo(21,10);path.lineTo(21,19);path.lineTo(3,19);path.close();canvas.drawPath(path,p);break;
            case PROFILE:
                canvas.drawCircle(12,8,4,p);path.reset();path.moveTo(4,21);path.quadTo(12,13,20,21);canvas.drawPath(path,p);break;
            case HEART:
                path.reset();path.moveTo(12,20);path.cubicTo(4,14,3,9,6,6);path.cubicTo(9,3,12,6,12,8);path.cubicTo(12,6,15,3,18,6);path.cubicTo(21,9,20,14,12,20);path.close();fill(color);canvas.drawPath(path,p);break;
            case SHIELD:
                path.reset();path.moveTo(12,3);path.lineTo(19,6);path.lineTo(19,12);path.quadTo(19,18,12,21);path.quadTo(5,18,5,12);path.lineTo(5,6);path.close();canvas.drawPath(path,p);line(canvas,8.5f,12,11,14.5f);line(canvas,11,14.5f,16,9);break;
            case SEARCH:
                canvas.drawCircle(10,10,6,p);line(canvas,15,15,21,21);break;
            case STAR:
                path.reset();for(int i=0;i<10;i++){double a=-Math.PI/2+i*Math.PI/5;float r=i%2==0?9:4;float x=12+(float)Math.cos(a)*r,y=12+(float)Math.sin(a)*r;if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}path.close();fill(color);canvas.drawPath(path,p);break;
            case GEAR:
                canvas.drawCircle(12,12,3.5f,p);for(int i=0;i<8;i++){double a=i*Math.PI/4;line(canvas,12+(float)Math.cos(a)*6,12+(float)Math.sin(a)*6,12+(float)Math.cos(a)*9,12+(float)Math.sin(a)*9);}break;
            case MIC:
                canvas.drawRoundRect(9,3,15,14,3,3,p);path.reset();path.moveTo(5,11);path.quadTo(5,19,12,19);path.quadTo(19,19,19,11);canvas.drawPath(path,p);line(canvas,12,19,12,22);break;
            case BOLT:
                path.reset();path.moveTo(13,2);path.lineTo(5,13);path.lineTo(11,13);path.lineTo(9,22);path.lineTo(19,10);path.lineTo(13,10);path.close();fill(color);canvas.drawPath(path,p);break;
            case RECORD:
                fill(Color.WHITE);p.setShader(glow);canvas.drawCircle(100,100,99,p);p.setShader(null);
                stroke(0xff553639,1.35f);canvas.drawLines(minorTicks,p);
                stroke(0xff945452,1.9f);canvas.drawLines(majorTicks,p);
                stroke(0xffb04842,1.3f);canvas.drawCircle(100,100,70,p);
                if(state==2 && progress>0) {
                    stroke(0xffffad9d,4);
                    canvas.drawArc(30,30,170,170,-90,6*progress,false,p);
                }
                fill(Color.WHITE);p.setShader(button);canvas.drawCircle(100,100,isPressed()?55:61,p);p.setShader(null);
                if(state==0) {
                    stroke(Color.WHITE,5);
                    for(int i=0;i<4;i++){
                        path.rewind();path.moveTo(76,93);path.lineTo(76,85);
                        path.quadTo(76,79,82,79);path.lineTo(91,79);canvas.drawPath(path,p);
                        canvas.rotate(90,100,100);
                    }
                    fill(Color.WHITE);canvas.drawCircle(100,100,11,p);
                }else if(state==1) {
                    fill(Color.WHITE);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(46);p.setFakeBoldText(true);
                    canvas.drawText(number,100,116,p);
                }else {
                    fill(Color.WHITE);canvas.drawRoundRect(82,82,118,118,6,6,p);
                }
                break;
        }
        canvas.restoreToCount(n);
    }
    @Override protected void drawableStateChanged(){super.drawableStateChanged();invalidate();}
}
