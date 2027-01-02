package com.hakunaalabs.screenrecorder.prototype;

import android.content.Context;
import android.view.View;
import android.graphics.*;

final class Art extends View {
    static final int LOGO=1, TUNE=2, VIDEO=3, SOUND=4, ARROW=5, FILES=6, PLAY=7, MORE=8,
            CHECK=10, RECORD=12, MUTE=13, CLOSE=14, TIMER=15, INFO=16, THERMOMETER=17,
            PROFILE=18, HELP=19, GEAR=20, SHIELD=21, LEAFBAT=22, DIAG=23, SEARCH=24,
            HEART=25, REFRESH=26, DB=27, SPARKLE=28, DIAMOND=29, FLAME=30, PREMIUM_DIAMOND=31, HEADSET=32,
            BELL=33, STAR=34, SHARE=35, LAB=36;
    int kind;
    int color;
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
            case PROFILE:
                canvas.drawCircle(12,8,3.6f,p);
                path.reset();path.moveTo(4.5f,20);path.quadTo(5,14.5f,12,14.5f);
                path.quadTo(19,14.5f,19.5f,20);canvas.drawPath(path,p);break;
            case HELP:
                fill(color);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(17);
                p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
                canvas.drawText("?",12,17.5f,p);break;
            case HEADSET:
                // v0.2.107 (Alien): headset support icon, bottom-left Help
                // only. One unbroken piece: thicker headband legs run deep
                // INTO both ear cups, mic boom starts inside the right cup
                // and ends inside the mic dot, so no join can read broken.
                stroke(color,2.3f);
                path.reset();path.moveTo(4.6f,16.5f);path.lineTo(4.6f,11);
                path.arcTo(4.6f,3.6f,19.4f,18.4f,180,180,false);
                path.lineTo(19.4f,16.5f);canvas.drawPath(path,p);
                fill(color);
                canvas.drawRoundRect(2.6f,11.9f,6.6f,19.3f,2f,2f,p);
                canvas.drawRoundRect(17.4f,11.9f,21.4f,19.3f,2f,2f,p);
                stroke(color,2.3f);
                path.reset();path.moveTo(19.4f,17.6f);
                path.quadTo(19.4f,21.2f,15.4f,21.2f);canvas.drawPath(path,p);
                fill(color);canvas.drawCircle(14.1f,21.2f,1.7f,p);break;
            case GEAR:
                // Proper settings gear: eight trapezoidal teeth, solid rim,
                // punched hub. The old spoke drawing read as a sun icon.
                fill(color);path.reset();
                for(int i=0;i<8;i++){
                    double a=Math.toRadians(45*i-90);
                    double[][] pts={{7.1,-19},{9.6,-10.5},{9.6,10.5},{7.1,19},{7.1,26}};
                    for(double[] pt:pts){
                        double t=a+Math.toRadians(pt[1]);
                        float x=12+(float)(Math.cos(t)*pt[0]),y=12+(float)(Math.sin(t)*pt[0]);
                        if(i==0&&pt==pts[0])path.moveTo(x,y);else path.lineTo(x,y);
                    }
                }
                path.close();canvas.drawPath(path,p);
                p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
                canvas.drawCircle(12,12,3.4f,p);p.setXfermode(null);
                stroke(color,1.6f);canvas.drawCircle(12,12,3.4f,p);
                break;
            case SHIELD:
                path.reset();path.moveTo(12,3);path.lineTo(19,5.5f);path.lineTo(19,11);
                path.quadTo(19,17.5f,12,21);path.quadTo(5,17.5f,5,11);
                path.lineTo(5,5.5f);path.close();canvas.drawPath(path,p);
                line(canvas,9,11.5f,11.2f,13.7f);line(canvas,11.2f,13.7f,15.2f,9.3f);break;
            case LEAFBAT:
                path.reset();path.moveTo(5,19);path.quadTo(4,9,14,4.5f);
                path.quadTo(15,14,6,18);path.close();canvas.drawPath(path,p);
                line(canvas,5.5f,18.5f,12,11);
                canvas.drawRoundRect(14.5f,14,21,20,1.6f,1.6f,p);
                line(canvas,17.7f,12.8f,17.7f,14);break;
            case DIAG:
                canvas.drawCircle(12,12,9,p);
                path.reset();path.moveTo(5,12);path.lineTo(9,12);path.lineTo(11,8);
                path.lineTo(13.5f,16);path.lineTo(15.5f,12);path.lineTo(19,12);
                canvas.drawPath(path,p);break;
            case SEARCH:
                canvas.drawCircle(10.5f,10.5f,6.5f,p);line(canvas,15.5f,15.5f,20.5f,20.5f);break;
            case HEART:
                fill(color);path.reset();path.moveTo(12,20);
                path.cubicTo(4,14.5f,3,10,5.5f,6.8f);path.cubicTo(7.8f,4,11,5,12,7.6f);
                path.cubicTo(13,5,16.2f,4,18.5f,6.8f);path.cubicTo(21,10,20,14.5f,12,20);
                path.close();canvas.drawPath(path,p);break;
            case REFRESH:
                // Proper refresh: open circular arrow. Gap at top-right with a
                // filled arrowhead pointing clockwise; the old arc+lines read
                // as a power symbol.
                stroke(color,2.1f);
                path.reset();path.arcTo(4.2f,4.2f,19.8f,19.8f,-55,300,false);
                canvas.drawPath(path,p);
                fill(color);path.reset();
                path.moveTo(20.6f,2.6f);path.lineTo(20.9f,8.8f);path.lineTo(15.0f,6.4f);
                path.close();canvas.drawPath(path,p);
                break;
            case DB:
                canvas.drawOval(4,3.5f,20,9.5f,p);
                path.reset();path.moveTo(4,6.5f);path.lineTo(4,17.5f);
                path.arcTo(4,14.5f,20,20.5f,180,-180,false);path.lineTo(20,6.5f);
                canvas.drawPath(path,p);
                path.reset();path.arcTo(4,9,20,15,0,180,false);canvas.drawPath(path,p);break;
            case SPARKLE:
                // v0.2.95 (Alien): Auto sparkle fixed exactly like approved
                // image: one large filled four-point star + one small star
                // top-right. No wand (old wand read damaged at 20dp).
                fill(color);
                path.reset();path.moveTo(10.5f,5);
                path.quadTo(12.2f,11.3f,17,13);path.quadTo(12.2f,14.7f,10.5f,21);
                path.quadTo(8.8f,14.7f,4,13);path.quadTo(8.8f,11.3f,10.5f,5);
                path.close();canvas.drawPath(path,p);
                path.reset();path.moveTo(18.5f,2);
                path.quadTo(19.2f,4.3f,21,5);path.quadTo(19.2f,5.7f,18.5f,8);
                path.quadTo(17.8f,5.7f,16,5);path.quadTo(17.8f,4.3f,18.5f,2);
                path.close();canvas.drawPath(path,p);break;
            case DIAMOND:
                // v0.2.92 (Alien): Quality mode diamond.
                path.reset();path.moveTo(7,4);path.lineTo(17,4);path.lineTo(21,9);
                path.lineTo(12,20);path.lineTo(3,9);path.close();canvas.drawPath(path,p);
                line(canvas,3,9,21,9);line(canvas,7,4,9.5f,9);line(canvas,17,4,14.5f,9);
                line(canvas,9.5f,9,12,20);line(canvas,14.5f,9,12,20);break;
            case FLAME:
                // v0.2.95 (Alien): Max flame fixed exactly like approved
                // image: bold filled flame, inner teardrop cut out with
                // EVEN_ODD so it reads on coral and dark alike. No gauge
                // (old gauge read damaged at 20dp).
                // v0.2.96 (Alien): same flame, romba minimal big only:
                // 1.08x about its centre (12,11.85); bounds stay inside
                // the 24 grid (x 4.4..19.6, y 1.4..22.3), no clip.
                canvas.save();canvas.scale(1.08f,1.08f,12f,11.85f);
                fill(color);path.reset();path.setFillType(Path.FillType.EVEN_ODD);
                path.moveTo(12.8f,2.2f);
                path.cubicTo(14.5f,6,19,8.5f,19,13.5f);
                path.cubicTo(19,18,16,21.5f,12,21.5f);
                path.cubicTo(8,21.5f,5,18.2f,5,14);
                path.cubicTo(5,11,6.5f,9,8,7.2f);
                path.cubicTo(8.2f,9.5f,9.2f,10.8f,10.6f,11.2f);
                path.cubicTo(10,8,11,4.8f,12.8f,2.2f);path.close();
                path.moveTo(12,20.3f);
                path.cubicTo(10,20.3f,8.4f,18.7f,8.4f,16.6f);
                path.cubicTo(8.4f,14.9f,9.5f,13.7f,10.6f,12.5f);
                path.cubicTo(10.8f,14,11.6f,15,12.8f,15.4f);
                path.cubicTo(12.4f,13.5f,13,11.8f,14.1f,10.4f);
                path.cubicTo(15.2f,12.1f,15.6f,14.2f,15.6f,16.4f);
                path.cubicTo(15.6f,18.7f,14,20.3f,12,20.3f);path.close();
                canvas.drawPath(path,p);path.setFillType(Path.FillType.WINDING);
                canvas.restore();break;
            case PREMIUM_DIAMOND:
                // v0.2.103 (Alien): exact premium diamond from approved
                // image, only in Recorded Videos bottom Compress button.
                // Wide cyan/blue faceted gem, white table highlight and
                // deep blue-violet pavilion; crown removed.
                fill(0x33000000);canvas.drawOval(3.4f,18.7f,20.6f,21.2f,p);
                // Pavilion facets first (left cyan, centre blue, right violet).
                fill(0xff1599d6);path.reset();
                path.moveTo(2.7f,10.3f);path.lineTo(8.3f,10.3f);
                path.lineTo(12,19.4f);path.close();canvas.drawPath(path,p);
                fill(0xff0877e8);path.reset();
                path.moveTo(8.3f,10.3f);path.lineTo(15.7f,10.3f);
                path.lineTo(12,19.4f);path.close();canvas.drawPath(path,p);
                fill(0xff4b35d6);path.reset();
                path.moveTo(15.7f,10.3f);path.lineTo(21.3f,10.3f);
                path.lineTo(12,19.4f);path.close();canvas.drawPath(path,p);
                // Crown/table facets.
                fill(0xff37c8f2);path.reset();
                path.moveTo(2.7f,10.3f);path.lineTo(6.2f,6.2f);
                path.lineTo(8.3f,10.3f);path.close();canvas.drawPath(path,p);
                fill(0xff8feaff);path.reset();
                path.moveTo(6.2f,6.2f);path.lineTo(9.4f,6.2f);
                path.lineTo(8.3f,10.3f);path.close();canvas.drawPath(path,p);
                fill(0xffe8fbff);path.reset();
                path.moveTo(9.4f,6.2f);path.lineTo(14.6f,6.2f);
                path.lineTo(15.7f,10.3f);path.lineTo(8.3f,10.3f);
                path.close();canvas.drawPath(path,p);
                fill(0xff62d9f7);path.reset();
                path.moveTo(14.6f,6.2f);path.lineTo(17.8f,6.2f);
                path.lineTo(15.7f,10.3f);path.close();canvas.drawPath(path,p);
                fill(0xff1677dc);path.reset();
                path.moveTo(17.8f,6.2f);path.lineTo(21.3f,10.3f);
                path.lineTo(15.7f,10.3f);path.close();canvas.drawPath(path,p);
                // Bright facet edges + outer definition.
                stroke(0xccffffff,.55f);
                line(canvas,2.7f,10.3f,21.3f,10.3f);
                line(canvas,6.2f,6.2f,8.3f,10.3f);
                line(canvas,9.4f,6.2f,8.3f,10.3f);
                line(canvas,14.6f,6.2f,15.7f,10.3f);
                line(canvas,17.8f,6.2f,15.7f,10.3f);
                line(canvas,8.3f,10.3f,12,19.4f);
                line(canvas,15.7f,10.3f,12,19.4f);
                stroke(0xff075aa8,.65f);path.reset();
                path.moveTo(6.2f,6.2f);path.lineTo(17.8f,6.2f);
                path.lineTo(21.3f,10.3f);path.lineTo(12,19.4f);
                path.lineTo(2.7f,10.3f);path.close();canvas.drawPath(path,p);
                // Table shine and small sparkle.
                fill(0xddffffff);path.reset();
                path.moveTo(9.8f,6.7f);path.lineTo(13.8f,6.7f);
                path.lineTo(14.5f,8.4f);path.lineTo(9.2f,8.4f);
                path.close();canvas.drawPath(path,p);
                stroke(0xffffffff,.7f);
                line(canvas,18.7f,4.2f,18.7f,6.4f);
                line(canvas,17.6f,5.3f,19.8f,5.3f);
                break;
            case BELL:
                // v0.2.109 (Alien): Profile Notifications bell.
                path.reset();path.moveTo(6,18);path.lineTo(6,11);
                path.arcTo(6,4,18,16,180,180,false);path.lineTo(18,18);
                path.close();canvas.drawPath(path,p);
                line(canvas,4,18,20,18);
                path.reset();path.arcTo(9.5f,17.5f,14.5f,22.5f,0,180,false);
                canvas.drawPath(path,p);
                fill(color);canvas.drawCircle(12,3.4f,1.2f,p);break;
            case STAR:
                // v0.2.109 (Alien): Rate neutral star, no red heart/badge.
                fill(color);path.reset();
                for(int i=0;i<10;i++){
                    double a=Math.toRadians(-90+36*i);
                    float r=i%2==0?8.6f:3.6f;
                    float x=12+(float)(Math.cos(a)*r),y=12+(float)(Math.sin(a)*r);
                    if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
                }
                path.close();canvas.drawPath(path,p);break;
            case SHARE:
                // v0.2.109 (Alien): Profile Share App nodes.
                stroke(color,1.9f);
                line(canvas,8.2f,10.8f,15.6f,6.4f);
                line(canvas,8.2f,13.2f,15.6f,17.6f);
                fill(color);
                canvas.drawCircle(6.5f,12,2.6f,p);
                canvas.drawCircle(17.5f,5.5f,2.6f,p);
                canvas.drawCircle(17.5f,18.5f,2.6f,p);break;
            case LAB:
                // v0.2.109 (Alien): About Hakunaa Labs sparkle lab icon,
                // no app icon. Flask outline + small sparkle top-right.
                path.reset();path.moveTo(9,3.5f);path.lineTo(15,3.5f);
                path.moveTo(10,3.5f);path.lineTo(10,9);path.lineTo(5.4f,18.2f);
                path.quadTo(5,20.5f,7.4f,20.5f);path.lineTo(16.6f,20.5f);
                path.quadTo(19,20.5f,18.6f,18.2f);path.lineTo(14,9);
                path.lineTo(14,3.5f);canvas.drawPath(path,p);
                line(canvas,7.6f,15,16.4f,15);
                fill(color);canvas.drawCircle(10.6f,17.6f,1.1f,p);
                canvas.drawCircle(13.8f,18.4f,.8f,p);
                path.reset();path.moveTo(19,2.6f);
                path.quadTo(19.6f,4.6f,21.4f,5.2f);
                path.quadTo(19.6f,5.8f,19,7.8f);
                path.quadTo(18.4f,5.8f,16.6f,5.2f);
                path.quadTo(18.4f,4.6f,19,2.6f);path.close();
                canvas.drawPath(path,p);break;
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
                        // v0.2.82 (Alien): exact square brackets measured
                    // around centre (100,100): bounds 79..121 on BOTH
                    // axes (was 76..124 x 79..121, a 48x42 rectangle,
                    // so the box read misaligned around the centre dot).
                    path.rewind();path.moveTo(79,93);path.lineTo(79,85);
                        path.quadTo(79,79,85,79);path.lineTo(93,79);canvas.drawPath(path,p);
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
