package com.hakunaalabs.screenrecorder.prototype;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import static com.hakunaalabs.screenrecorder.prototype.Art.*;
import static com.hakunaalabs.screenrecorder.prototype.Profiles.*;

public final class MainActivity extends Activity {
    static final int BG=0xff0b0e14, PANEL=0xff181d27, LIGHT=0xff2a3240, WHITE=0xfff7f8fa,
            SUB=0xffb2bccd, DIM=0xff929eb2, RED=0xffff8070, GREEN=0xff79e6c7;
    Settings settings;
    EncoderTune tuning;
    Screen screen;
    ScrollView scroll;
    LinearLayout root,historyBox,setup,actions,clipList;
    TextView routeButton;
    TextView heading,hint,banner,status,pause,videoValue,audioValue,historyTitle,modeNote;
    final TextView[] tabs=new TextView[4];
    Art record,audioIcon,settingsButton;
    Dialog panel;
    int lastFinished=-1,loadVersion;
    String lastScreen="";
    boolean active,requesting,minimize,showAll,shownNotif;
    long waiting;
    Intent granted;
    List<ClipStore.Clip> clips=new ArrayList<>();
    final Handler ui=new Handler(Looper.getMainLooper());
    final ExecutorService io=Executors.newSingleThreadExecutor();
    final Runnable tick=new Runnable(){
        public void run(){
            if(!active)return;
            refresh();
            ui.postDelayed(this,RecorderService.current==null && waiting==0?1000:350);
        }
    };

    int d(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int col,float radius){
        GradientDrawable g=new GradientDrawable();g.setColor(col);g.setCornerRadius(d(radius));return g;
    }
    LinearLayout box(boolean vertical){
        LinearLayout v=new LinearLayout(this);
        v.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        v.setGravity(vertical?Gravity.CENTER_HORIZONTAL:Gravity.CENTER_VERTICAL);
        return v;
    }
    <T extends View>T put(LinearLayout parent,T v,int w,int h,int top,float weight){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(w<0?w:d(w),h<0?h:d(h),weight);
        lp.topMargin=d(top);parent.addView(v,lp);return v;
    }
    <T extends View>T add(LinearLayout parent,T v,int w,int h){return put(parent,v,w,h,0,0);}
    void space(LinearLayout p,int dp){add(p,new View(this),dp,1);}
    TextView text(String s,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);
        v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        v.setGravity(Gravity.CENTER_VERTICAL);v.setIncludeFontPadding(false);return v;
    }
    TextView center(String label,int size,int color,boolean bold){
        TextView v=text(label,size,color,bold);v.setGravity(Gravity.CENTER);return v;
    }
    Art icon(LinearLayout parent,int kind,int color,int size){
        return add(parent,new Art(this,kind,color),size,size);
    }
    void click(View v,View.OnClickListener action){
        v.setFocusable(true);v.setOnClickListener(action);
        v.setForeground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x22ffffff),null,shape(WHITE,14)));
    }
    LinearLayout row(LinearLayout parent,int min){
        LinearLayout r=add(parent,box(false),-1,-2);
        r.setMinimumHeight(d(min));r.setPadding(0,d(6),0,d(6));
        return r;
    }
    TextView value(LinearLayout parent){
        TextView v=add(parent,text("",14,SUB,false),-2,-2);
        v.setMaxWidth(d(Math.min(245,(int)(getResources().getConfiguration().screenWidthDp*.46f))));
        v.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        return v;
    }
    void line(LinearLayout p){
        View l=add(p,new View(this),-1,1);l.setBackgroundColor(0xff292e38);
        l.getLayoutParams().height=1;
    }
    void notice(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        settings=new Settings(this);
        screen=new Screen(this);
        if(b!=null){requesting=b.getBoolean("request");shownNotif=b.getBoolean("notif");}
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        FrameLayout wrapper=new FrameLayout(this);wrapper.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=30)wrapper.setOnApplyWindowInsetsListener((v,insets)->{
            Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom);return insets;
        });
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(
                getResources().getConfiguration().screenWidthDp>620?d(600):-1,-1,Gravity.CENTER_HORIZONTAL);
        wrapper.addView(scroll,lp);
        root=box(true);root.setPadding(d(20),d(8),d(20),d(30));scroll.addView(root);
        LinearLayout header=row(root,56);
        icon(header,LOGO,WHITE,26);space(header,10);
        
        LinearLayout brand=put(header,box(true),0,-2,0,1);
        TextView title=add(brand,text("1MB Recorder",21,WHITE,true),-1,-2);
        put(brand,text("STUDIO   /   0.2.25",10,DIM,true),-1,-2,3,0);
        title.setLetterSpacing(-.025f);
        settingsButton=icon(header,TUNE,WHITE,48);
        settingsButton.setBackground(shape(PANEL,23));settingsButton.setPadding(d(12),0,d(12),0);
        settingsButton.setContentDescription("Recording settings");click(settingsButton,v->settingsSheet());
        status=put(root,center("Ready",12,GREEN,true),-2,-2,6,0);
        status.setMinHeight(d(26));
        status.setPadding(d(13),0,d(13),0);status.setBackground(shape(0xff142e2b,20));
        int diameter=getResources().getConfiguration().screenHeightDp<690?146:176;
        record=put(root,new Art(this,RECORD,RED),diameter,diameter,3,0);
        record.setContentDescription("Start recording");record.setFocusable(true);record.setOnClickListener(v->tap());
        heading=put(root,center("Tap to record",24,WHITE,true),-1,-2,0,0);
        heading.setLetterSpacing(-.025f);
        hint=put(root,center("",13,SUB,false),-1,-2,7,0);
        banner=put(root,center("",13,GREEN,false),-1,-2,12,0);
        banner.setPadding(d(10),d(10),d(10),d(10));banner.setBackground(shape(PANEL,12));
        banner.setVisibility(View.GONE);
        click(banner,v->{
            if(RecorderService.message.startsWith("Saved"))savedReport();else if( !prefs(this).getString("report","").isEmpty())report();
            else {RecorderService.message="";banner.setVisibility(View.GONE);}
        });
        actions=put(root,box(false),-1,50,20,0);
        pause=put(actions,center("Pause",16,WHITE,true),0,-1,0,1);pause.setBackground(shape(LIGHT,15));
        click(pause,v->{RecorderService s=RecorderService.current;if(s!=null)s.pause(!s.paused);});
        space(actions,12);
        TextView stop=put(actions,center("Stop",16,RED,true),0,-1,0,1);stop.setBackground(shape(0xff381f24,15));
        click(stop,v->tap());actions.setVisibility(View.GONE);
        setup=put(root,box(true),-1,-2,20,0);
        boolean twoRows=getResources().getConfiguration().fontScale>1.16f ||
                getResources().getConfiguration().screenWidthDp<345;
        LinearLayout modes=add(setup,box(false),-1,56);
        modes.setBackground(shape(PANEL,16));modes.setPadding(d(4),d(4),d(4),d(4));
        for(int i=0;i<4;i++){
            final int index=i;
            if(twoRows && i==2) {
                modes=put(setup,box(false),-1,56,4,0);
                modes.setBackground(shape(PANEL,16));modes.setPadding(d(4),d(4),d(4),d(4));
            }
            TextView tab=put(modes,center(MODES[i],13,SUB,true),0,-1,0,1);
            tab.setContentDescription(MODES[i]+" mode");
            tabs[i]=tab;click(tab,v->{if(index==CUSTOM)settings.restoreCustom(this);else settings.preset(index);changed();if(index==CUSTOM)settingsSheet();});
        }
        modeNote=put(setup,center("",13,SUB,false),-1,-2,10,0);
        modeNote.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        routeButton=put(setup,center("",14,GREEN,true),-1,48,10,0);
        routeButton.setBackground(shape(0xff142e2b,14));
        click(routeButton,v->routeSheet());
        LinearLayout card=put(setup,box(true),-1,-2,12,0);card.setBackground(shape(PANEL,20));
        LinearLayout vr=row(card,58);
        space(vr,16);icon(vr,VIDEO,RED,22);space(vr,12);
        put(vr,text("Video",15,WHITE,true),0,-2,0,1);
        videoValue=value(vr);space(vr,5);icon(vr,ARROW,DIM,20);space(vr,12);
        click(vr,v->settingsSheet());line(card);
        LinearLayout ar=row(card,58);
        space(ar,16);audioIcon=icon(ar,SOUND,RED,22);space(ar,12);
        put(ar,text("Audio",15,WHITE,true),0,-2,0,1);
        audioValue=value(ar);space(ar,5);icon(ar,ARROW,DIM,20);space(ar,12);
        click(ar,v->soundSheet());
        historyBox=put(root,box(true),-1,-2,16,0);
        LinearLayout recent=row(historyBox,48);
        historyTitle=put(recent,text("Recordings",18,WHITE,true),0,-2,0,1);
        TextView more=add(recent,center("View all",13,RED,true),78,44);
        click(more,v->{showAll=!showAll;more.setText(showAll?"Show less":"View all");if(showAll)loadClips();else renderClips();});
        more.setTag("more");
        clipList=add(historyBox,box(true),-1,-2);
        TextView footer=put(root,center("Saved on this device  ·  Movies / 1MB Recorder",12,DIM,false),-1,-2,19,0);
        setContentView(wrapper);
        changed();refresh();renderClips();
    }
    int target(){
        int wanted=Profiles.requested(this,settings,screen);
        return settings.mode==CUSTOM&&settings.fps>0?settings.fps:Math.min(Profiles.rateCeiling(settings,screen),wanted==0?screen.maxHz:wanted);
    }
    int targetSide(){
        return Profiles.requestedSide(this,settings,screen);
    }
    String targetDescription() {
        int edge=Math.min(screen.width,screen.height);
        if(settings.mode!=CUSTOM){
            String chosen=prefs(this).getString(Profiles.smartKey(screen,settings)+".desc","");
            if(!chosen.isEmpty())return "Last pick · "+chosen;
        }
        return (targetSide()==edge?"Native":targetSide()+"p")+"  ·  "+target()+" fps";
    }
    void changed(){
        lastScreen="";
        settings.save(this);
        for(int i=0;i<4;i++) {
            boolean picked=i==settings.mode;
            tabs[i].setTextColor(picked?0xff201414:SUB);
            tabs[i].setBackground(shape(picked?RED:Color.TRANSPARENT,13));
            tabs[i].setSelected(picked);
        }
        videoValue.setText(targetDescription());
        String[] notes={"Balanced quality, motion and gaming load.","Maximum sustainable FPS first, then the best available detail.",
                "Maximum supported detail first, then FPS.","Exact settings; device verification required before recording."};
        routeButton.setVisibility(settings.mode==SMOOTH?View.VISIBLE:View.GONE);
        routeButton.setText("Smooth capture  ·  "+ROUTES[settings.route]+"   ›");
        modeNote.setText(settings.direct()?"Direct surface · "+CODECS[settings.effectiveCodec()]+" · best compatible resolution.":notes[settings.mode]);
        audioValue.setText(SOUNDS[settings.audio]);
        audioIcon.kind=settings.audio==0?MUTE:SOUND;
        audioIcon.invalidate();
        refresh();
    }
    void refresh(){
        RecorderService s=RecorderService.current;
        if(lastFinished!=RecorderService.finished){lastFinished=RecorderService.finished;if(active)loadClips();}
        if(waiting>0 && SystemClock.elapsedRealtime()-waiting>5000)waiting=0;
        if(s!=null)waiting=0;
        String key=s==null?("idle"+waiting+RecorderService.message+screen.hz+screen.maxHz+screen.width+screen.height):
                ("record"+s.countdown+s.running+s.paused+s.stopping+s.liveFps+s.activeUs()/1000000+s.details+s.warning);
        if(key.equals(lastScreen) && !minimize)return;
        lastScreen=key;
        boolean idle=s==null;
        setup.setVisibility(idle?View.VISIBLE:View.GONE);
        settingsButton.setVisibility(idle?View.VISIBLE:View.INVISIBLE);
        actions.setVisibility(!idle && s.running && !s.stopping?View.VISIBLE:View.GONE);
        historyBox.setVisibility(idle?View.VISIBLE:View.GONE);
        String msg=RecorderService.message;
        banner.setVisibility(idle && !msg.isEmpty()?View.VISIBLE:View.GONE);
        boolean saved=msg.startsWith("Saved");
        banner.setText(saved?msg+"\nView recording details  ›":msg);
        banner.setBackground(shape(msg.startsWith("Saved  ")?0xff142e2b:0xff382027,14));banner.setTextColor(msg.startsWith("Saved  ")?GREEN:msg.isEmpty()?SUB:RED);
        if(idle){
            if(waiting==0)minimize=false;
            record.state=0; record.setContentDescription("Start recording");
            status.setText(R.string.ready);status.setTextColor(GREEN);status.setBackground(shape(0xff142e2b,20));
            heading.setText(waiting>0?"Starting…":"Tap to record");
            String hintText=settings.delay==0?"No countdown":settings.delay+"s countdown";
            hint.setText(hintText+" · "+screen.hz+" / "+screen.maxHz+" Hz display");
            videoValue.setText(targetDescription());
        } else {
            boolean preparing=!s.running && !s.stopping;
            record.state=preparing && s.countdown>0?1:2;record.number=""+s.countdown;
            record.setContentDescription(preparing?"Cancel countdown":"Stop recording");
            status.setText(s.stopping?"Finishing":s.paused?"Paused":preparing?"Preparing":"●   Recording");
            status.setBackground(shape(0xff382027,20));status.setTextColor(RED);
            heading.setText(s.stopping?(s.began>0?"Saving video…":"Cancelling…"):preparing?"Tap to cancel":
                    RecorderService.time(s.activeUs()/1000000));
            pause.setText(s.paused?"Resume":"Pause");
            hint.setText(preparing?"Switch to the app you want to record":s.details+
                    (s.running && !s.paused?"\n"+s.liveFps+" encoded fps":"")+
                    (s.warning.isEmpty()?"":"\n"+s.warning));
            if(minimize && !s.stopping){
                minimize=false;
                if(getSystemService(NotificationManager.class).areNotificationsEnabled())moveTaskToBack(true);
            }
        }
        record.progress=idle || !s.running ? 0 : (s.activeUs()/1000000)%60;
        record.invalidate();
    }
    @Override protected void onResume(){
        super.onResume();active=true;

        screen=new Screen(this);
        if(granted!=null)launch();
        ui.removeCallbacks(tick);ui.post(tick);
        if(lastFinished==RecorderService.finished)loadClips();
    }
    @Override protected void onPause(){active=false;ui.removeCallbacks(tick);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle out){
        out.putBoolean("request",requesting);out.putBoolean("notif",shownNotif);super.onSaveInstanceState(out);
    }
    @Override protected void onDestroy(){if(tuning!=null)tuning.cancelled=true;ui.removeCallbacksAndMessages(null);io.shutdownNow();if(panel!=null)panel.dismiss();super.onDestroy();}
    boolean allowed(String permission){return checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
    void tap(){
        if(tuning!=null){notice("Encoder test still running. Close the test to cancel.");return;}
        RecorderService s=RecorderService.current;
        if(s!=null){s.requestStop();return;}
        if(requesting || waiting!=0)return;
        if(!ClipStore.mounted()){notice("Movies storage is not ready. Try again after it mounts.");return;}
        // Initial bounded calibration happens before asking for projection
        // permission, while the user is in the recorder, never during gaming.
        if(settings.mode==CUSTOM){verifyCustom(new Settings(settings),true);return;}
        if(Profiles.needsOptimize(this,screen,settings)){beginTune(true);return;}
        requesting=true;ask();
    }
    void ask(){
        List<String> need=new ArrayList<>();
        if(settings.audio!=0 && !allowed(Manifest.permission.RECORD_AUDIO))need.add(Manifest.permission.RECORD_AUDIO);
        if(Build.VERSION.SDK_INT<=28 && !allowed(Manifest.permission.READ_EXTERNAL_STORAGE))need.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        if(Build.VERSION.SDK_INT<=28 && !allowed(Manifest.permission.WRITE_EXTERNAL_STORAGE))need.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        if(Build.VERSION.SDK_INT>=33 && !shownNotif && !allowed(Manifest.permission.POST_NOTIFICATIONS)){
            shownNotif=true;need.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        try{
            if(!need.isEmpty()){requestPermissions(need.toArray(new String[0]),21);return;}
            startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),22);
        }catch(RuntimeException e){requesting=false;notice("Screen sharing is unavailable.");}
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code!=21)return;
        if(Build.VERSION.SDK_INT<=28 && (!allowed(Manifest.permission.WRITE_EXTERNAL_STORAGE)||!allowed(Manifest.permission.READ_EXTERNAL_STORAGE))){
            requesting=false;notice("Allow storage access to save to Movies.");return;
        }
        if(settings.audio!=0 && !allowed(Manifest.permission.RECORD_AUDIO)){
            requesting=false;notice("Allow audio access or choose Off to record without sound.");soundSheet();return;
        }
        if(Build.VERSION.SDK_INT>=33 && !allowed(Manifest.permission.POST_NOTIFICATIONS))
            notice("Notifications are off. Return to 1MB Recorder to stop.");
        ask();
    }
    @Override public void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=22)return;
        requesting=false;
        if(result!=RESULT_OK||data==null)return;
        granted=data;
        if(active)launch();
    }
    void launch(){
        Intent i=new Intent(this,RecorderService.class).setAction(RecorderService.START).putExtra("consent",granted);
        granted=null;waiting=SystemClock.elapsedRealtime();minimize=true;
        try{
            if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
            ui.removeCallbacks(tick);ui.post(tick);
        }
        catch(RuntimeException e){waiting=0;minimize=false;notice("Unable to start. Keep the recorder open and try again.");}
    }

    LinearLayout sheet(String title,String detail) {
        if(panel!=null)panel.dismiss();
        panel=new Dialog(this,android.R.style.Theme_Material_Dialog_NoActionBar);
        Dialog dlg=panel;
        final int maxSheetHeight=(int)(getResources().getDisplayMetrics().heightPixels*.87);
        ScrollView list=new ScrollView(this){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                int limit=MeasureSpec.getMode(heightSpec)==MeasureSpec.UNSPECIFIED?maxSheetHeight:
                    Math.min(maxSheetHeight,MeasureSpec.getSize(heightSpec));
                super.onMeasure(widthSpec,MeasureSpec.makeMeasureSpec(Math.max(1,limit),MeasureSpec.AT_MOST));
            }
        };
        LinearLayout content=box(true);
        content.setPadding(d(20),d(13),d(20),d(24));list.addView(content);
        View handle=add(content,new View(this),34,4);handle.setBackground(shape(0xff505866,3));
        LinearLayout bar=row(content,58);
        put(bar,text(title,21,WHITE,true),0,-2,0,1);
        Art close=icon(bar,CLOSE,SUB,48);close.setPadding(d(11),0,d(11),0);
        close.setContentDescription("Close");click(close,v->dlg.dismiss());
        if(!detail.isEmpty()){
            TextView description=add(content,text(detail,14,SUB,false),-1,-2);
            description.setLineSpacing(d(3),1);description.setPadding(0,0,0,d(12));
        }
        dlg.setContentView(list);dlg.setCanceledOnTouchOutside(true);
        Window w=dlg.getWindow();w.setGravity(Gravity.BOTTOM);
        GradientDrawable g=shape(PANEL,0);float r=d(27);
        g.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});w.setBackgroundDrawable(g);
        w.setDimAmount(.64f);
        w.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels,d(580)),-2);
        dlg.show();
        return content;
    }
    void option(LinearLayout panel,String label,String value,Runnable choose){
        LinearLayout row=row(panel,56);
        put(row,text(label,15,WHITE,true),0,-2,0,1);
        value(row).setText(value);space(row,6);icon(row,ARROW,SUB,20);
        click(row,v->choose.run());line(panel);
    }
    interface Select {void select(int i);}
    void picker(String title,String detail,String[] options,int selected,Select chosen){
        LinearLayout content=sheet(title,detail);
        for(int i=0;i<options.length;i++){
            final int n=i;
            LinearLayout row=row(content,54);
            row.setSelected(selected==i);
            put(row,text(options[i],16,selected==i?RED:WHITE,true),0,-2,0,1);
            if(selected==i)icon(row,CHECK,RED,22);
            click(row,v->{panel.dismiss();chosen.select(n);changed();});
            if(i+1<options.length)line(content);
        }
    }
    static final int FIELD_SIZE=0,FIELD_FPS=1,FIELD_CODEC=2,FIELD_BITS=3;
    int fieldValue(Settings s,int field){
        return field==FIELD_SIZE?s.side:field==FIELD_FPS?s.fps:field==FIELD_CODEC?s.codec:s.mbps;
    }
    Settings proposal(Settings base,int field,int value){
        Settings next=new Settings(base);next.mode=CUSTOM;
        if(field==FIELD_SIZE)next.side=value;
        else if(field==FIELD_FPS)next.fps=value;
        else if(field==FIELD_CODEC)next.codec=value;
        else next.mbps=value;
        return next;
    }
    String fieldLabel(Screen d,int field,int value){
        if(field==FIELD_SIZE){
            int edge=Math.min(d.width,d.height);double scale=value==0?1:Math.min(1.,value/(double)edge);
            int w=Policy.aligned((int)Math.round(d.width*scale),2),h=Policy.aligned((int)Math.round(d.height*scale),2);
            return value==0?"Native ("+edge+"p) · "+w+" × "+h:value+"p · "+w+" × "+h;
        }
        if(field==FIELD_FPS)return value==0?"Display maximum · "+d.maxHz+" fps target":value+" fps target";
        if(field==FIELD_CODEC)return CODECS[value];
        return value==0?"Adaptive · Recommended":value+" Mbps · ~"+Math.round(7.5*value)+" MB/min";
    }
    void capabilityPicker(String title,int field,int[] inputValues){
        if(tuning!=null||RecorderService.current!=null)return;
        Settings original=new Settings(settings);
        Screen display=new Screen(this);
        // Show every in-range resolution/FPS candidate, even if the exact
        // current tuple is not claimed by capability metadata. Selection
        // remains transactional: verify before saving.
        TreeSet<Integer> options=new TreeSet<>();
        for(int value:inputValues){
            if(field==FIELD_SIZE&&value>Math.min(display.width,display.height))continue;
            if(field==FIELD_FPS&&value>display.maxHz)continue;
            options.add(value);
        }
        if(field==FIELD_SIZE&&Math.min(display.width,display.height)<=2160)options.add(Math.min(display.width,display.height));
        if(field==FIELD_FPS)options.add(display.maxHz);
        final int[] values=new int[options.size()];int valueIndex=0;
        for(int value:options)values[valueIndex++]=value;
        String context=field==FIELD_FPS?"Display: "+display.hz+" Hz active / "+display.maxHz+" Hz maximum. Recording FPS is a target, not a display setting."
                :field==FIELD_SIZE?"Native display: "+display.width+" × "+display.height+". 1080p on a tall screen is not the same shape as 1920 × 1080."
                :"Checking current resolution, recording FPS, codec and bitrate.";
        LinearLayout content=sheet(title,context+"\n\nUnlisted options can be tested; only an exact passed combination is applied. Other settings remain unchanged.");
        TextView loading=put(content,text("Checking supported combinations…",14,RED,true),-1,-2,10,0);
        Dialog dlg=panel;
        java.util.concurrent.atomic.AtomicBoolean stopped=new java.util.concurrent.atomic.AtomicBoolean();
        dlg.setOnDismissListener(d->stopped.set(true));
        io.execute(()->{
            int[] statuses=new int[values.length];
            try{
                for(int i=0;i<values.length;i++){
                    if(stopped.get()||Thread.currentThread().isInterrupted())return;
                    Settings candidate=proposal(original,field,values[i]);
                    statuses[i]=Profiles.customStatus(getApplicationContext(),display,candidate);
                }
            }catch(RuntimeException ex){}
            ui.post(()->{
                if(isDestroyed()||panel!=dlg||!dlg.isShowing())return;
                content.removeView(loading);
                int count=0;
                for(int i=0;i<values.length;i++){
                    if(statuses[i]==0&&field!=FIELD_SIZE&&field!=FIELD_FPS)continue;
                    final int n=i;count++;
                    boolean selected=fieldValue(original,field)==values[i];
                    LinearLayout row=row(content,60);
                    LinearLayout texts=put(row,box(true),0,-2,0,1);texts.setGravity(Gravity.START);
                    add(texts,text(fieldLabel(display,field,values[i]),16,selected?RED:WHITE,true),-1,-2);
                    String label=statuses[i]==2?"Verified encoder":statuses[i]==1?"Device-listed · verify":statuses[i]==3?"Not advertised · test exact setting":statuses[i]==4?"Previous test failed · retry":"No exact advertised fit · test / see reason";
                    put(texts,text(label,11,SUB,false),-1,-2,4,0);
                    if(selected)icon(row,CHECK,RED,22);else icon(row,ARROW,DIM,20);
                    click(row,v->{dlg.dismiss();verifyCustom(proposal(original,field,values[n]),false);});
                    line(content);
                }
                if(count==0)add(content,text("No compatible values with the other selected settings. Choose a device profile or adjust another setting.",14,SUB,false),-1,-2);
                if(field==FIELD_FPS){
                    option(content,"Find maximum FPS profile","Up to "+display.maxHz+" fps",()->beginTune(false,true));
                    option(content,"Display refresh settings","Android",()->{try{startActivity(new Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS));}catch(RuntimeException e){notice("Display settings unavailable.");}});
                }
                else option(content,"Find a working device profile","Test & tune",this::tune);
                option(content,"Back to settings","",this::settingsSheet);
            });
        });
    }
    void verifyCustom(Settings candidate,boolean start){
        if(tuning!=null||RecorderService.current!=null||requesting||waiting!=0)return;
        candidate.mode=CUSTOM;
        Screen display=new Screen(this);
        EncoderTune test=new EncoderTune();tuning=test;
        LinearLayout content=sheet("Verify Custom settings",fieldLabel(display,FIELD_SIZE,candidate.side)+" · "+
                fieldLabel(display,FIELD_FPS,candidate.fps)+" · "+CODECS[candidate.codec]+" · "+fieldLabel(display,FIELD_BITS,candidate.mbps)+
                "\nSettings are applied only after an exact encoder check. No screen or audio is captured.");
        TextView progress=put(content,text("Checking encoder…",14,RED,true),-1,-2,10,0);
        Dialog dlg=panel;dlg.setOnDismissListener(d->test.cancelled=true);
        Runnable ticker=new Runnable(){public void run(){
            if(tuning==test&&dlg.isShowing()){progress.setText(test.progress);ui.postDelayed(this,250);}
        }};
        ui.post(ticker);
        io.execute(()->{
            boolean valid=false;
            try{valid=test.validateCustom(getApplicationContext(),display,candidate);}
            catch(RuntimeException e){test.lastFailure=e.getClass().getSimpleName()+": "+e.getMessage();}
            final boolean passed=valid;
            if(!test.cancelled)Profiles.markInvalid(getApplicationContext(),display,candidate,!passed);
            ui.post(()->{
                if(tuning==test)tuning=null;
                if(isDestroyed()||isFinishing()||test.cancelled||!dlg.isShowing())return;
                dlg.dismiss();
                if(passed){
                    settings=candidate;changed();
                    if(start&&active&&!requesting){requesting=true;ask();}
                    else settingsSheet();
                }else{
                    LinearLayout failed=sheet("Combination not verified","Settings unchanged. "+test.lastFailure+test.trialLog);
                    option(failed,"Choose compatible settings","",this::settingsSheet);
                    option(failed,"Find a working device profile","Test & tune",this::tune);
                }
            });
        });
    }
    static int indexOf(int[] list,int value){
        for(int i=0;i<list.length;i++)if(list[i]==value)return i;
        return -1;
    }
    void tune(){beginTune(false);}
    void beginTune(boolean automatic){beginTune(automatic,false);}
    void beginTune(boolean automatic,boolean maxFps){
        if(RecorderService.current!=null || requesting || waiting!=0)return;
        if(tuning!=null){notice("Previous test still finishing.");return;}
        EncoderTune test=new EncoderTune();tuning=test;
        Settings snapshot=new Settings(this);
        if(maxFps)snapshot.preset(SMOOTH);
        Screen display=new Screen(this);
        if(automatic)Profiles.prefs(this).edit().putLong(Profiles.smartKey(display,snapshot)+".time",System.currentTimeMillis()).apply();
        LinearLayout content=sheet(automatic?"Smart device optimize":maxFps?"Find maximum FPS profile":"Test & tune",automatic?
                "One-time quick hardware calibration before recording. No screen or audio captured. Close to cancel; the next tap can record normally.":
                "Tests the real hardware encoder using moving synthetic bars. No screen, audio, or file is recorded. Close to cancel.");
        TextView progress=put(content,text("Starting hardware test…",14,RED,true),-1,-2,8,0);
        Dialog dlg=panel;
        dlg.setOnDismissListener(d->test.cancelled=true);
        Runnable ticker=new Runnable(){public void run(){
            if(tuning==test && dlg.isShowing()){progress.setText(test.progress);ui.postDelayed(this,300);}
        }};
        ui.post(ticker);
        io.execute(()->{
            try{test.run(getApplicationContext(),display,snapshot,automatic);}catch(RuntimeException ex){test.lastFailure="Hardware test failed: "+ex.getClass().getSimpleName();}
            ui.post(()->{
                if(tuning==test)tuning=null;
                if(isDestroyed() || isFinishing() || test.cancelled || !dlg.isShowing())return;
                if(automatic){
                    if(test.result!=null){
                        Choice p=test.result;
                        Profiles.prefs(this).edit().putString(Profiles.smartKey(display,settings)+".id",p.id(display))
                            .putString(Profiles.smartKey(display,settings)+".desc",p.edge()+"p · "+p.rate+" fps").apply();
                    }
                    dlg.dismiss();changed();
                    if(active&&!requesting){requesting=true;ask();}
                    return;
                }
                dlg.dismiss();
                if(test.result==null){
                    sheet("No verified profile","No hardware configuration passed the short test. Settings unchanged.\nAttempts: "+test.trials+"\n"+test.lastFailure+test.trialLog);
                    return;
                }
                Choice p=test.result;
                LinearLayout result=sheet(test.resultFullyPassed?"Tested target passed":"Working profile; below target",p.description()+"\n"+p.name+
                    String.format(Locale.US,"\nMeasured synthetic encoder throughput: %.1f fps (%d samples). Live game frames may be slower.",test.measured,test.received));
                if(snapshot.mode==SMOOTH){
                    put(result,text("Exact Smooth encoder results cached. Run Device performance check to measure foreground impact; synthetic throughput is not game FPS.",14,SUB,false),-1,-2,8,0);
                    if(test.trialLog.length()>0)put(result,text(test.trialLog.toString(),13,SUB,false),-1,-2,8,0);
                }
                if(!snapshot.direct()&&test.resultFullyPassed)option(result,"Use verified profile",p.nominalEdge+"p · "+p.rate+" fps",()->{
                    Settings next=new Settings(settings);next.mode=CUSTOM;
                    next.side=p.nominalEdge==Math.min(display.width,display.height)?0:p.nominalEdge;
                    next.fps=p.rate;next.codec=p.hevc()?2:1;next.mbps=0;
                    panel.dismiss();verifyCustom(next,false);
                });
                option(result,"Keep settings","",()->panel.dismiss());
            });
        });
    }
    void routeSheet(){
        picker("Smooth capture","Smart direct-first prioritizes genuine FPS with minimal capture overhead. Direct only never adds GPU rotation or software encoding. Use up to 60 fps when foreground gaming load matters most. Resolution may adjust; actual FPS depends on the device and content.",
            ROUTES,settings.route,index->settings.route=index);
    }
    void settingsSheet(){
        LinearLayout content=sheet("Recording settings","Targets adapt to the screen and encoder. Keep the same orientation during a clip to avoid black bars.");
        if(settings.mode==SMOOTH){
            option(content,"Smooth capture",ROUTES[settings.route],this::routeSheet);
            option(content,"Smooth codec",CODECS[settings.effectiveCodec()],()->picker("Smooth codec",
                "Auto uses supported hardware profile evidence. Compare AVC and HEVC with Device performance check at matching actual dimensions and FPS. Explicit codec stays locked; unsupported choices show an error.",
                CODECS,settings.smoothCodec,i->{settings.smoothCodec=i;}));
        }
        option(content,"Smart optimize",settings.autoOptimize?"Automatic":"Off",()->picker("Smart optimize",
                "All presets learn from actual recordings. Auto and Quality can run a quick synthetic calibration. Smooth starts live without synthetic calibration; Test & tune is manual. Custom stays exact.",
                new String[]{"Automatic","Off"},settings.autoOptimize?0:1,i->{settings.autoOptimize=i==0;settingsSheet();}));
        option(content,"Test & tune","Run",this::tune);
        option(content,"Device performance check","Real capture",()->{if(panel!=null)panel.dismiss();startActivity(new Intent(this,DeviceBenchmark.class));});
        if(!prefs(this).getString("performanceReport","").isEmpty())option(content,"Last device performance check","Details",()->showReport("Device performance check",prefs(this).getString("performanceReport","")));
        option(content,"Resolution",settings.side==0?"Full resolution":targetSide()+"p",
                ()->capabilityPicker("Resolution",FIELD_SIZE,SIZES));
        option(content,"Recording FPS",settings.fps==0?"Display max":target()+" fps",
                ()->capabilityPicker("Recording FPS",FIELD_FPS,RATES));
        Screen currentDisplay=new Screen(this);
        option(content,"Display refresh",currentDisplay.hz+" / "+currentDisplay.maxHz+" Hz",()->{
            LinearLayout details=sheet("Display refresh rate","Active: "+currentDisplay.hz+" Hz · Maximum: "+currentDisplay.maxHz+" Hz. Display refresh rate and encoded FPS are separate. Change system display settings on the device; the recorder does not force global refresh.");
            option(details,"Open display settings","Android",()->{try{startActivity(new Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS));}catch(RuntimeException e){notice("Display settings unavailable.");}});
        });
        option(content,settings.mode==SMOOTH?"Custom video codec":"Video codec",CODECS[settings.codec],
                ()->capabilityPicker("Video codec",FIELD_CODEC,new int[]{0,1,2}));
        option(content,"Video bitrate",settings.mbps==0?"Adaptive":settings.mbps+" Mbps",
                ()->capabilityPicker("Video bitrate",FIELD_BITS,MBPS));
        option(content,"Color",settings.color==0?"Natural SDR":"Encoder default",()->picker("Color handling",
                "Natural SDR requests standard BT.709 limited-range metadata. Encoder default leaves color handling to the driver. If colors look wrong, try the other setting.",
                new String[]{"Natural SDR","Encoder default"},settings.color,i->{settings.color=i;settingsSheet();}));
        option(content,"Countdown",settings.delay==0?"Off":settings.delay+" seconds",()->{
            int[] delays={0,3,5,10};
            picker("Countdown","Time to switch apps after granting permission.",new String[]{"Off","3 seconds","5 seconds","10 seconds"},
                    indexOf(delays,settings.delay),i->{settings.delay=delays[i];settingsSheet();});
        });
        option(content,"Sound",SOUNDS[settings.audio],this::soundSheet);
        if(!prefs(this).getString("report","").isEmpty())option(content,"Last session","Details",this::report);
        if(!prefs(this).getString("crashReport","").isEmpty())option(content,"Last crash / interruption","Details",
                ()->showReport("Crash / interruption",prefs(this).getString("crashReport","")));
        option(content,"Reset tuning","Auto / Smooth",()->{
            SharedPreferences p=prefs(this);
            SharedPreferences.Editor edit=p.edit();
            for(String key:p.getAll().keySet())if(key.startsWith("adaptive5.") || key.startsWith("adaptive52.") || key.startsWith("adaptive8.") || key.startsWith("adaptive81.") || key.startsWith("tested8.") || key.startsWith("smart9.") || key.startsWith("learn9.") || key.startsWith("adaptive9.") || key.startsWith("real96.")||key.startsWith("impact94.")||key.startsWith("custom93.")||key.startsWith("capture92.")||key.startsWith("adaptive10.") || key.startsWith("smart10.") || key.startsWith("learn10.") || key.startsWith("tested10.")||key.startsWith("pressure910.")||key.startsWith("real910.")||key.startsWith("impact910."))edit.remove(key);
            edit.apply();changed();settingsSheet();notice("Performance tuning reset");
        });
        option(content,"About","v0.2.25",()->sheet("1MB Recorder",
                "Version 0.2.25   ·   Hakunaa Labs\n\nRecordings are stored on your device in Movies / 1MB Recorder. The app has no network permission.\n\nUse the notification or reopen the recorder to pause or stop. Keep the same orientation for best framing. Protected content may appear blank.\n\nAuto balances motion and detail on this device. Smooth prioritizes maximum sustainable real FPS, then quality. Quality prioritizes maximum supported detail, then FPS. Custom shows device-compatible choices and checks the exact combination before applying. Smooth starts with the low-overhead direct hardware path when suitable. Automatic calibration is optional in Auto and Quality; actual game frames can arrive slower than the target. Video is high-fidelity lossy compression, not lossless. Encoded FPS does not measure unique game frames."));
    }
    void soundSheet(){
        String[] options=Build.VERSION.SDK_INT>=29?SOUNDS:new String[]{"Off","Microphone"};
        picker("Audio source",Build.VERSION.SDK_INT>=29?
                "Only apps that allow audio capture can be recorded. Use headphones when combining device audio and microphone.":
                "Device audio capture needs Android 10 or newer.",options,settings.audio,i->settings.audio=i);
    }
    void report(){showReport("Last session",prefs(this).getString("report","No recorded session yet."));}
    void savedReport(){
        showReport("Recording details",prefs(this).getString("savedReport",prefs(this).getString("report","No recorded session yet.")));
    }
    void showReport(String title,String details){
        LinearLayout content=sheet(title,details);
        option(content,"Copy report","",()->{
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Recording report",details));
            if(Build.VERSION.SDK_INT<33)notice("Report copied");
        });
    }
    void loadClips(){
        if(io.isShutdown() || RecorderService.current!=null)return;
        boolean all=showAll;
        int id=++loadVersion;
        io.execute(()->{
            try{
                List<ClipStore.Clip> found=ClipStore.recent(getApplicationContext(),all);
                ui.post(()->{if(!isDestroyed() && id==loadVersion){clips=found;renderClips();}});
            }catch(RuntimeException ignored){}
        });
    }
    void renderClips(){
        clipList.removeAllViews();
        historyTitle.setText(clips.isEmpty()?"Recordings":"Recordings  ·  "+clips.size());
        historyBox.findViewWithTag("more").setVisibility(clips.size()>3?View.VISIBLE:View.GONE);
        if(clips.isEmpty()){
            LinearLayout empty=add(clipList,box(false),-1,72);empty.setBackground(shape(PANEL,18));
            space(empty,17);icon(empty,FILES,DIM,26);space(empty,14);
            put(empty,text("Your recordings will appear here",14,SUB,false),0,-2,0,1);return;
        }
        int lim=showAll?clips.size():Math.min(3,clips.size());
        SimpleDateFormat fmt=new SimpleDateFormat("d MMM, h:mm a",Locale.getDefault());
        for(int i=0;i<lim;i++){
            ClipStore.Clip clip=clips.get(i);
            LinearLayout row=put(clipList,box(false),-1,76,i==0?0:9,0);row.setBackground(shape(PANEL,18));
            space(row,13);Art play=icon(row,PLAY,RED,45);play.setBackground(shape(0xff3a242b,14));
            play.setPadding(d(11),0,d(11),0);
            space(row,13);
            LinearLayout meta=put(row,box(true),0,-2,0,1);
            add(meta,text(fmt.format(new Date(clip.date)),15,WHITE,true),-1,-2);
            put(meta,text(RecorderService.time(clip.seconds)+"  ·  "+String.format(Locale.US,"%.1f MB",clip.bytes/1e6),
                    13,SUB,false),-1,-2,5,0);
            click(row,v->open(clip,false));
            Art options=icon(row,MORE,SUB,48);options.setPadding(d(12),0,d(12),0);
            options.setContentDescription("Options for "+fmt.format(new Date(clip.date)));click(options,v->clipSheet(clip));
        }
    }
    void open(ClipStore.Clip clip,boolean share){
        try{
            Intent i=new Intent(share?Intent.ACTION_SEND:Intent.ACTION_VIEW);
            if(share){
                i.setType("video/mp4");i.putExtra(Intent.EXTRA_STREAM,clip.uri);
                i.setClipData(ClipData.newRawUri("Recording",clip.uri));
            }else i.setDataAndType(clip.uri,"video/mp4");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(share?Intent.createChooser(i,"Share recording"):i);
        }catch(RuntimeException e){notice(share?"Unable to share this file.":"No video player available.");}
    }
    void clipSheet(ClipStore.Clip clip){
        LinearLayout content=sheet("Recording",clip.name);
        option(content,"Play","",()->{panel.dismiss();open(clip,false);});
        option(content,"Share","",()->{panel.dismiss();open(clip,true);});
        if(clip.name.equals(prefs(this).getString("savedName",prefs(this).getString("lastName",""))))option(content,"Session details","",this::savedReport);
        TextView delete=add(content,text("Delete",16,RED,true),-1,56);
        click(delete,v->{panel.dismiss();
            new AlertDialog.Builder(this).setTitle("Delete this recording?")
                .setMessage("This removes the video from your device.")
                .setNegativeButton("Cancel",null).setPositiveButton("Delete",(dlg,which)->io.execute(()->{
                    boolean ok;
                    try{ok=getContentResolver().delete(clip.uri,null,null)>0;}
                    catch(RuntimeException e){ok=false;}
                    String msg=ok?"Recording deleted":"Could not delete the recording";
                    ui.post(()->{if(!isDestroyed()){notice(msg);loadClips();}});
                })).show();
        });
    }
}
