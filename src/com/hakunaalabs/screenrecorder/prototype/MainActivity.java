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
    static int BG=0xff0b0e14, PANEL=0xff181d27, LIGHT=0xff2a3240, WHITE=0xfff7f8fa,
            SUB=0xffb2bccd, DIM=0xff929eb2, RED=0xffff8070, GREEN=0xff79e6c7;
    static boolean darkTheme=true;
    static int softGreen(){return darkTheme?0xff12352c:0xffdff6ea;}
    static int softRed(){return darkTheme?0xff3a1d2b:0xffffe7ee;}
    Settings settings;
    EncoderTune tuning;
    EncoderTune customProbe;

    Screen screen;
    ScrollView scroll;
    LinearLayout root,historyBox,setup,actions,clipList;
    LinearLayout customRow;

    TextView countdownValue;
    TextView protection,heading,hint,banner,status,pause,audioValue,historyTitle,modeNote;
    final TextView[] tabs=new TextView[4];
    Art record,audioIcon,settingsButton,centerRecord;
    ScrollView[] pages=new ScrollView[4]; LinearLayout[] navItems=new LinearLayout[4];
    TextView[] navLabels=new TextView[4]; Art[] navIcons=new Art[4]; TextView centerLabel,storageValue,backgroundValue,tempChip,filesStorage,profileStats;
    EditText searchBox; int page=0,fileFilter=0; String searchText="";
    Dialog panel,batteryPanel;
    TextView batteryDetails,batteryGuidance;
    int lastFinished=-1,loadVersion;
    String lastScreen="";
    boolean active,requesting,minimize,showAll,shownNotif;
    long waiting;
    Intent granted;
    ClipStore.Page gallery=new ClipStore.Page();
    int galleryPage;
    CancellationSignal clipQuery;
    final ExecutorService clipIo=Executors.newSingleThreadExecutor();
    final Handler ui=new Handler(Looper.getMainLooper());
    final ExecutorService io=Executors.newSingleThreadExecutor();
    final Runnable tick=new Runnable(){
        public void run(){
            if(!active)return;
            refresh();checkDevice();refreshDisplayStatus();
            ui.postDelayed(this,RecorderService.current==null && waiting==0?1000:350);
        }
    };

    int d(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int col,float radius){
        GradientDrawable g=new GradientDrawable();g.setColor(col);g.setCornerRadius(d(radius));return g;
    }
    GradientDrawable gradient(int a,int b,float radius){
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});
        g.setCornerRadius(d(radius));return g;
    }
    GradientDrawable cardShape(){
        GradientDrawable g=darkTheme?gradient(0xff18223c,0xff2a1830,24):gradient(0xffdceeff,0xffffe3ec,24);
        g.setStroke(Math.max(1,d(1)),darkTheme?0xff33415e:0xffd8e6f5);return g;
    }
    Art tile(LinearLayout parent,int kind,int color,int bg){
        Art a=add(parent,new Art(this,kind,color),46,46);a.setBackground(shape(bg,14));a.setPadding(d(11),d(11),d(11),d(11));return a;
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
                android.content.res.ColorStateList.valueOf(darkTheme?0x22ffffff:0x22000000),null,shape(WHITE,14)));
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
        View l=add(p,new View(this),-1,1);l.setBackgroundColor(LIGHT);
        l.getLayoutParams().height=1;
    }
    void notice(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    int themePref(){
        try{int v=prefs(this).getInt("uiTheme263",0);return v<0||v>2?0:v;}
        catch(RuntimeException corrupt){try{prefs(this).edit().remove("uiTheme263").apply();}catch(RuntimeException ignored){}return 0;}
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        boolean legacyRate=Profiles.legacyRateNotice944(this);
        settings=new Settings(this);
        screen=new Screen(this);
        int themePref=themePref();
        darkTheme=themePref==2||themePref==0&&(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        if(darkTheme){BG=0xff070b16;PANEL=0xff141c30;LIGHT=0xff2a3550;WHITE=0xfff7f8fa;SUB=0xffaeb9cc;DIM=0xff8b98b0;RED=0xffff4d5e;GREEN=0xff4ade80;}
        else{BG=0xfff7f8fc;PANEL=0xffffffff;LIGHT=0xffe8ecf3;WHITE=0xff101a2c;SUB=0xff5b6878;DIM=0xff7a8696;RED=0xffe83a52;GREEN=0xff0a9d6e;}
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        if(Build.VERSION.SDK_INT>=23){int f=getWindow().getDecorView().getSystemUiVisibility();getWindow().getDecorView().setSystemUiVisibility(darkTheme?f&~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR:f|View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);}
        if(b!=null){requesting=b.getBoolean("request");shownNotif=b.getBoolean("notif");lightOnce=requesting&&b.getBoolean("lightOnce227");criticalOnce=lightOnce&&b.getBoolean("critical232");compatibleOnce256=requesting&&b.getBoolean("compatibleOnce256");}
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
        root=box(true);root.setPadding(d(20),d(8),d(20),d(104));scroll.addView(root);
        LinearLayout header=row(root,64);
        tile(header,HEART,0xffffffff,darkTheme?0xff3a1d2b:0xffffdfe8);space(header,12);
        LinearLayout brand=put(header,box(true),0,-2,0,1);
        TextView title=add(brand,text("1MB Recorder",26,WHITE,true),-1,-2);
        put(brand,text(darkTheme?"Screen Recorder":"Record smooth. Nothing extra.",13,SUB,false),-1,-2,3,0);
        title.setLetterSpacing(-.025f);
        settingsButton=icon(header,GEAR,WHITE,48);
        settingsButton.setBackground(shape(PANEL,24));settingsButton.setPadding(d(12),d(12),d(12),d(12));
        settingsButton.setContentDescription("Recording settings");click(settingsButton,v->settingsSheet());
        status=put(root,center("Ready",12,GREEN,true),-2,-2,6,0);
        status.setMinHeight(d(26));
        status.setPadding(d(13),0,d(13),0);status.setBackground(shape(softGreen(),20));
        int diameter=1;
        record=put(root,new Art(this,RECORD,RED),diameter,diameter,0,0);record.setVisibility(View.GONE);
        record.setContentDescription("Start recording");record.setFocusable(true);record.setOnClickListener(v->tap());
        heading=put(root,center("Tap to record",42,WHITE,true),-1,-2,10,0);
        heading.setLetterSpacing(-.025f);heading.setFontFeatureSettings("tnum");
        banner=put(root,center("",13,GREEN,false),-1,-2,12,0);
        banner.setPadding(d(10),d(10),d(10),d(10));banner.setBackground(shape(PANEL,12));
        banner.setVisibility(View.GONE);
        click(banner,v->{
            if(RecorderService.message.startsWith("Emergency heat")||RecorderService.message.startsWith("Critical heat")||RecorderService.message.startsWith("Phone heated up")){
                tap();return;
            }
            if(RecorderService.message.startsWith("Custom recording couldn’t start")&&settings.mode==CUSTOM)recover(new Settings(settings),"Review your video settings or try again.",true);else if(RecorderService.message.startsWith("Saved"))savedReport();else if( !prefs(this).getString("report","").isEmpty())report();
            else {RecorderService.message="";banner.setVisibility(View.GONE);}
        });
        actions=put(root,box(false),-1,72,16,0);
        pause=put(actions,center("❚❚  Pause",17,darkTheme?0xff201414:0xffffffff,true),0,-1,0,1);pause.setBackground(gradient(0xffffc38a,0xffff9a3d,18));pause.setContentDescription("Pause recording");
        click(pause,v->{RecorderService s=RecorderService.current;if(s!=null)s.pause(!s.paused);});
        space(actions,12);
        TextView stop=put(actions,center("■  Stop",17,0xffffffff,true),0,-1,0,1);stop.setBackground(gradient(0xffff6b78,0xffe83a52,18));stop.setContentDescription("Stop recording");
        click(stop,v->tap());actions.setVisibility(View.GONE);
        hint=put(root,center("",14,SUB,false),-1,-2,12,0);hint.setBackground(shape(PANEL,18));hint.setPadding(d(14),d(12),d(14),d(12));
        setup=put(root,box(true),-1,-2,14,0);
        createDeviceCard();
        boolean twoRows=getResources().getConfiguration().fontScale>1.16f ||
                getResources().getConfiguration().screenWidthDp<345;
        put(setup,text("Recording mode",16,WHITE,true),-1,-2,16,0);
        LinearLayout modes=put(setup,box(false),-1,52,10,0);
        for(int i=0;i<4;i++){
            final int index=i;
            if(twoRows && i==2) modes=put(setup,box(false),-1,52,8,0);
            if(i%2==1||!twoRows&&i>0)space(modes,8);
            TextView tab=put(modes,center(MODES[i],13,SUB,true),0,-1,0,1);
            tab.setContentDescription(MODES[i]+" mode");
            tabs[i]=tab;click(tab,v->{
                if(index==CUSTOM){selectCustom();return;}
                if(settings.mode!=index){settings.preset(index);changed();}
            });
        }
        modeNote=put(setup,center("",12,SUB,false),-1,-2,6,0);modeNote.setVisibility(View.GONE);
        modeNote.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout card=put(setup,box(true),-1,-2,12,0);card.setBackground(shape(PANEL,22));card.setPadding(d(6),d(4),d(6),d(4));
        customRow=add(card,box(true),-1,-2);
        addField(0);addField(1);addField(2);
        LinearLayout ar=row(card,58);
        space(ar,10);audioIcon=tile(ar,MIC,0xff7c4dff,darkTheme?0xff2a2145:0xffe9e2ff);space(ar,12);
        LinearLayout ab=put(ar,box(true),0,-2,0,1);add(ab,text("Audio",13,SUB,false),-1,-2);
        audioValue=add(ab,text("",16,WHITE,true),-1,-2);TextView aac=add(ar,center("AAC · 48 kHz",12,GREEN,true),-2,34);aac.setPadding(d(10),0,d(10),0);aac.setBackground(shape(softGreen(),12));space(ar,5);icon(ar,ARROW,DIM,20);space(ar,8);
        click(ar,v->soundSheet());line(card);
        LinearLayout cr=row(card,58);
        space(cr,10);tile(cr,TIMER,RED,darkTheme?0xff3a1d2b:0xffffe1e6);space(cr,12);
        put(cr,text("Countdown",15,WHITE,true),0,-2,0,1);
        countdownValue=value(cr);space(cr,5);icon(cr,ARROW,DIM,20);space(cr,12);
        click(cr,v->countdownSheet());line(card);
        LinearLayout sr=row(card,52);space(sr,10);tile(sr,FILES,0xff2f7df6,darkTheme?0xff172c4d:0xffdcecff);space(sr,12);
        put(sr,text("Storage",15,WHITE,true),0,-2,0,1);storageValue=value(sr);space(sr,12);
        click(sr,v->showPage(1));line(card);
        LinearLayout br=row(card,52);space(br,10);tile(br,SHIELD,GREEN,softGreen());space(br,12);
        LinearLayout bb=put(br,box(true),0,-2,0,1);add(bb,text("Background reliability:",13,SUB,false),-1,-2);backgroundValue=add(bb,text("",16,WHITE,true),-1,-2);space(br,5);icon(br,ARROW,DIM,20);space(br,12);
        click(br,v->batteryReliabilitySheet());
        protection=put(setup,center(recoveryLabel(),12,SUB,false),-1,-2,8,0);protection.setVisibility(View.GONE);
        click(protection,v->recoverySheet());
        historyBox=put(root,box(true),-1,-2,16,0);
        LinearLayout recent=row(historyBox,48);
        historyTitle=put(recent,text("Recordings",18,WHITE,true),0,-2,0,1);
        TextView more=add(recent,center("View all",13,RED,true),78,48);
        click(more,v->{showAll=!showAll;galleryPage=0;more.setText(showAll?"Show less":"View all");loadClips();});
        more.setTag("more");
        clipList=add(historyBox,box(true),-1,-2);
        pages[0]=scroll;
        buildPages(wrapper);
        buildBottomNav(wrapper);
        showPage(0);
        setContentView(wrapper);
        changed();refresh();renderClips();
        if(legacyRate&&!prefs(this).getBoolean("rateNotice944",false)){
            prefs(this).edit().putBoolean("rateNotice944",true).apply();
            notice("Saved rates below 60 FPS are raised to 60. Review Custom or Advanced settings.");
        }
    }
    int target(){
        int wanted=Profiles.requested(this,settings,screen);
        return settings.mode==CUSTOM&&settings.fps>0?settings.fps:Math.min(Profiles.rateCeiling(settings,screen),wanted==0?screen.maxHz:wanted);
    }
    int targetSide(){
        return Profiles.requestedSide(this,settings,screen);
    }
    LinearLayout deviceCard;
    TextView deviceTitle,deviceLine,displayLine,deviceWarning;
    View deviceDot;
    String decision="";
    DeviceStatus device;
    long lastRead,previewPressureAt;
    boolean reading;
    void createDeviceCard(){
        deviceCard=put(setup,box(true),-1,-2,0,0);
        deviceCard.setPadding(d(18),d(16),d(18),d(16));
        TextView ready=add(deviceCard,center("✦  READY TO RECORD",11,darkTheme?0xffff8a96:0xff6a4dff,true),-2,28);
        ready.setPadding(d(12),0,d(12),0);ready.setBackground(shape(darkTheme?0x553a1d2b:0xaaffffff,14));
        LinearLayout top=put(deviceCard,box(false),-1,-2,12,0);
        tile(top,VIDEO,darkTheme?0xffff6b78:0xff6a4dff,darkTheme?0xff2a1830:0xffffffff);space(top,12);
        LinearLayout eb=put(top,box(true),0,-2,0,1);
        deviceTitle=add(eb,text("Estimated setup:",14,SUB,false),-1,-2);
        deviceLine=put(eb,text("Checking device…",20,WHITE,true),-1,-2,4,0);
        deviceDot=new View(this);
        tempChip=put(deviceCard,text("Temperature: Normal",13,GREEN,true),-2,-2,7,0);
        tempChip.setPadding(d(10),d(5),d(10),d(5));tempChip.setBackground(shape(softGreen(),14));
        line(deviceCard);displayLine=put(deviceCard,text("Final setup checked at Record",15,WHITE,true),-1,-2,10,0);
        deviceWarning=put(deviceCard,text("",13,WHITE,false),-1,-2,6,0);
        deviceWarning.setVisibility(View.GONE);
        deviceCard.setBackground(cardShape());
        click(deviceCard,v->deviceSheet());
    }
    void checkDevice(){
        long now=SystemClock.elapsedRealtime();
        if(!active||reading||requesting||waiting!=0||tuning!=null||RecorderService.current!=null||
            lastRead>0&&now-lastRead<(device!=null&&device.thermal>=3?1500:8000))return;
        reading=true;lastRead=now;
        io.execute(()->{
            DeviceStatus snapshot=DeviceStatus.read(getApplicationContext());
            ui.post(()->{
                reading=false;
                if(!active||isDestroyed()||RecorderService.current!=null||requesting||waiting!=0)return;
                Screen current=new Screen(this);
                boolean changed=device!=null&&(device.load()!=snapshot.load()||device.storage()!=snapshot.storage());
                changed|=current.maxHz!=screen.maxHz||current.width!=screen.width||current.height!=screen.height;
                // Only the warm Native-first Max planner depends on active Hz.
                // Refresh its preview at the existing 8-second idle cadence,
                // not on each variable-refresh transition.
                changed|=settings.mode==MAX&&settings.nativeFirst&&snapshot.load()==3&&current.hz!=screen.hz;
                boolean cooled=customTooHot()&&snapshot.thermal<3;
                boolean rescan=settings.mode==CUSTOM&&(current.maxHz!=screen.maxHz||current.width!=screen.width||current.height!=screen.height||cooled);
                screen=current;device=snapshot;
                if(snapshot.thermal>=5)Policy.emergencyGate.ready(snapshot.thermal,SystemClock.elapsedRealtime());
                if(rescan)scheduleSetup(cooled);
                if(settings.mode!=CUSTOM&&tuning==null&&(changed||
                    previewPressureAt!=0&&!Policy.recent942(System.currentTimeMillis(),previewPressureAt)))preparePreset();
                updateDevice();
            });
        });
    }
    void updateDevice(){
        if(device==null)return;
        DeviceStatus s=device;
        String warning=s.warning();
        if(warning.isEmpty()&&(decision.startsWith("Recent recording")||decision.startsWith("Compatibility")||
            decision.startsWith("Native first")||decision.startsWith("Best supported")||
            decision.startsWith("Auto frame")||decision.startsWith("Encoder support")))warning=decision;
        boolean constrained=!warning.isEmpty();
        int color=s.thermal>=4||s.storage()?RED:s.thermal>=3?0xffff985b:
            constrained||s.thermal>0?0xffffca74:s.thermal<0?SUB:GREEN;
        String title=s.thermal>=5?"Cooling required":s.thermal==4?"Critical heat":s.storage()?"Storage low":s.thermal>=3?"High thermal pressure":
            s.saver?"Battery saver":s.low?"Memory pressure":s.thermal==2?"Moderate heat":
            constrained?"Recording target limited":s.thermal==1?"Device warm":s.thermal<0?"Device status":settings.mode==CUSTOM?"Device status":"Device ready";
        String metrics=(s.temp==Integer.MIN_VALUE?"":"Battery "+s.battery()+"   ·   ")+
            (s.thermal<0?"Thermal N/A":s.heat()+" thermal");
        setLabel(deviceTitle,"Estimated setup:");
        if(paintedCardColor!=color){
            paintedCardColor=color;
            deviceTitle.setTextColor(color);deviceDot.setBackground(shape(color,5));
deviceCard.setBackground(cardShape());
        }
        setLabel(deviceLine,prepared!=null?prepared.replace("Estimated setup: ",""):targetDescription());
        if(tempChip!=null){String t="Temperature: "+(s.thermal>=5?"Too hot":s.thermal==4?"Critical":s.thermal==3?"Hot":s.thermal==2?"Warm":s.thermal==1?"Slightly warm":s.thermal<0?"Unavailable":"Normal");setLabel(tempChip,t);tempChip.setTextColor(s.thermal>=3?RED:s.thermal>=1?0xffff985b:GREEN);}
        setLabel(deviceWarning,warning);deviceWarning.setVisibility(constrained?View.VISIBLE:View.GONE);
        refreshDisplayStatus();
        deviceCard.setContentDescription(title+". "+deviceLine.getText()+". "+displayLine.getText()+". "+warning+" Tap for device details.");
    }
    float liveRefresh(Screen display){
        try{return display.panel.getRefreshRate();}catch(RuntimeException unavailable){return Float.NaN;}
    }
    void refreshDisplayStatus(){
        if(!active||RecorderService.current!=null||waiting!=0||requesting||displayLine==null)return;
        String label=DisplayStatus948.label(liveRefresh(screen),screen.maxHz);
        if(!label.contentEquals(displayLine.getText())){
            displayLine.setText("Final setup checked at Record");
            deviceCard.setContentDescription(deviceTitle.getText()+". "+deviceLine.getText()+". "+label+
                    ". "+deviceWarning.getText()+" Tap for device details.");
        }
    }
    void statRow(LinearLayout p,String label,String value){
        LinearLayout r=row(p,42);
        put(r,text(label,14,SUB,false),0,-2,0,1);
        TextView data=put(r,text(value,14,WHITE,true),0,-2,0,1);
        data.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
    }
    void deviceSheet(){
        if(device==null){notice("Checking device…");return;}
        DeviceStatus s=device;
        LinearLayout p=sheet("Device status","Snapshot at opening. Temperature is measured at the battery. Android reports thermal and memory pressure separately.");
        statRow(p,"Battery temperature",s.battery());
        statRow(p,"Battery level",s.charge<0?"Unavailable":s.charge+"%");
        statRow(p,"Thermal status",s.heat());
        statRow(p,"Memory pressure",s.available<0?"Unavailable":s.low?"High":"Normal");
        statRow(p,"Available RAM",DeviceStatus.size(s.available)+(s.total>0?" / "+DeviceStatus.size(s.total):""));
        statRow(p,"Storage free",DeviceStatus.size(s.free));
        statRow(p,"Battery saver",!s.powerKnown?"Unavailable":s.saver?"On":"Off");
        Screen currentDisplay=new Screen(this);
        statRow(p,"Active refresh rate",DisplayStatus948.active(liveRefresh(currentDisplay)));
        statRow(p,"Maximum refresh rate",currentDisplay.maxHz+" Hz");
        put(p,text("Android may lower the active refresh rate when idle. Display Hz and recording FPS are different.",12,SUB,false),-1,-2,5,0);
        line(p);
        put(p,text(MODES[settings.mode]+"  ·  "+targetDescription(),15,WHITE,true),-1,-2,15,0);
        String reason=settings.mode==CUSTOM?"Exact settings checked before capture":decision;
        if(!s.warning().isEmpty())reason=s.warning()+"\n"+reason;
        put(p,text(reason,14,SUB,false),-1,-2,7,0);
        if(!prefs(this).getString("savedReport","").isEmpty())option(p,"Last recording","Encoded FPS",this::savedReport);
    }
    String prepared;
    int requestId;
    Future<?> preparation;
    void preparePreset(){
        // Android resumes us for consent/permission results. The capture thread
        // still needs its single-use plan until the countdown has completed.
        if(waiting!=0||requesting||RecorderService.current!=null||RecorderService.savingLate())return;
        int id=++requestId;
        prepared=null;decision="";previewPressureAt=0;updateDevice();
        long token=ReadyPlan.reset();
        if(preparation!=null)preparation.cancel(false);
        if(!active||settings.mode==CUSTOM||tuning!=null)return;
        Settings snapshot=new Settings(settings);
        Screen display=screen;
        preparation=io.submit(()->{
            String result;
            long pressure=Profiles.pressureStamp(getApplicationContext(),snapshot,display,System.currentTimeMillis());
            try{result=ReadyPlan.prepare(getApplicationContext(),snapshot,display,token);}
            catch(RuntimeException unavailable){result="Will check at start";}
            final String text=result==null?null:PresetPreview249.summary(result,PresetPreview249.last(getApplicationContext(),display,snapshot));
            Plan selected=ReadyPlan.peek(token);
            String reason=selected==null?result:Profiles.targetReason(getApplicationContext(),snapshot,display,selected);
            ui.post(()->{
                if(active&&id==requestId&&RecorderService.current==null&&waiting==0&&!requesting&&text!=null){
                    previewPressureAt=pressure;settings.load=snapshot.load;prepared=text;decision=reason;updateDevice();lastScreen="";refresh();
                }
            });
        });
    }
    boolean customTooHot(){
        return settings.mode==CUSTOM&&device!=null&&device.thermal>=3;
    }
    void updateCustomHome(){
        customRow.setVisibility(View.GONE);
        if(settings.mode==CUSTOM){
            for(int i=0;i<fields.length;i++)fields[i].setText(label(screen,i,fieldValue(settings,i)));
            modeNote.setText(basicCustom(settings,screen)?CustomEditor955.preview(screen,settings).split("\n")[1]+
                    (customFallback259()==1?" · Automatic fallback":" · Exact only"):"Check resolution and frame rate");
        }
    }
    String targetDescription() {
        if(device!=null&&device.thermal>=5)return "Let your phone cool down before recording";
        if(device!=null&&device.thermal==4)return Policy.lightSide227(Math.min(screen.width,screen.height))+"p · 30 fps with your approval";
        if(device!=null&&device.thermal==3)return "Lighter recording available with confirmation";
        if(settings.mode!=CUSTOM&&prepared!=null)return prepared;
        if(settings.mode!=CUSTOM&&active&&waiting==0)return "Checking device…";
        int edge=Math.min(screen.width,screen.height);
        if(settings.mode==AUTO){
            if(active&&waiting==0)return "Checking device…";
            String label=settings.lock()>0?settings.lock()+"p":settings.small()||targetSide()<=480?targetSide()+"p":"Adaptive 480–"+targetSide()+"p";
            return label+"  ·  up to "+target()+" fps";
        }
        return (targetSide()==edge?"Native":targetSide()+"p")+(settings.mode==CUSTOM?"  ·  ":"  ·  up to ")+target()+" fps"+(settings.mode==CUSTOM?" target":"");
    }
    void changed(){
        lastScreen="";
        settings.save(this);
        scheduleSetup();
        preparePreset();
        for(int i=0;i<4;i++) {
            boolean picked=i==settings.mode;
            tabs[i].setTextColor(picked?0xffffffff:WHITE);
            if(picked)tabs[i].setBackground(gradient(0xffe83ae0,0xffff4d5e,26));
            else{GradientDrawable tg=shape(PANEL,26);tg.setStroke(Math.max(1,d(1)),LIGHT);tabs[i].setBackground(tg);}
            tabs[i].setSelected(picked);
        }
        updateCustomHome();
        countdownValue.setText(settings.delay==0?"Off":settings.delay+"s");
        String[] notes={"Balances detail and smooth motion","Sharper text and finer detail",
            settings.nativeFirst?"Prioritizes full resolution":"Balances detail and frame rate",
            "Choose your own video settings"};
        if(settings.mode!=CUSTOM)modeNote.setText(notes[settings.mode]);
        audioValue.setText(SOUNDS[settings.audio]);
        audioIcon.kind=settings.audio==0?MUTE:SOUND;
        audioIcon.invalidate();
        refresh();
    }
    int recoverySeen=-1;
    String paintedBanner;
    int paintedCardColor;
    boolean recordStyle;
    int drawnState=-1;
    String drawnNumber="";
    private void setLabel(TextView view,String value){
        if(!value.contentEquals(view.getText()))view.setText(value);
    }
    void refresh(){
        if(recoverySeen!=Recovery.generation){
            recoverySeen=Recovery.generation;
            if(!Recovery.busy&&!Recovery.status.isEmpty()&&active){loadClips();notice(Recovery.status);}
        }
        RecorderService s=RecorderService.current;
        if(lastFinished!=RecorderService.finished){lastFinished=RecorderService.finished;if(active){galleryPage=0;preparePreset();scheduleSetup();loadClips();}}
        if(waiting>0 && SystemClock.elapsedRealtime()-waiting>5000){waiting=0;preparePreset();}
        if(s!=null)waiting=0;
        String key=s==null?("idle"+Recovery.busy+Recovery.generation+RecorderService.savingLate()+waiting+RecorderService.message+screen.hz+screen.maxHz+screen.width+screen.height+(device==null?-1:device.thermal)):
                ("record"+s.countdown+s.running+s.paused+s.stopping+s.liveFps+s.activeUs()/1000000+s.details+s.warning+s.outputNotice);
        if(key.equals(lastScreen) && !minimize)return;
        lastScreen=key;
        boolean idle=s==null;
        setup.setVisibility(idle?View.VISIBLE:View.GONE);heading.setVisibility(idle?View.GONE:View.VISIBLE);hint.setVisibility(idle?View.GONE:View.VISIBLE);status.setVisibility(idle?View.GONE:View.VISIBLE);
        settingsButton.setVisibility(idle?View.VISIBLE:View.INVISIBLE);
        actions.setVisibility(!idle && s.running && !s.stopping?View.VISIBLE:View.GONE);
        historyBox.setVisibility(idle?View.VISIBLE:View.GONE);updateStorageLabels();syncCenterRecord(s);
        String msg=RecorderService.message;
        banner.setVisibility(idle && !msg.isEmpty()?View.VISIBLE:View.GONE);
        if(idle&&!msg.equals(paintedBanner)){
            paintedBanner=msg;
            boolean saved=msg.startsWith("Saved");
            if(saved){
                String[] parts=msg.split("\n",3);
                banner.setText(parts[0]+"  ›"+(parts.length>1?"\n"+parts[1]:"")+(parts.length>2&&!parts[2].startsWith("Auto motion")&&!parts[2].startsWith("Max motion")?"\n"+parts[2].split("\n",2)[0]:""));
            }else banner.setText(msg);
            banner.setBackground(shape(msg.startsWith("Saved  ")?softGreen():softRed(),14));banner.setTextColor(msg.startsWith("Saved  ")?GREEN:msg.isEmpty()?SUB:RED);
        }
        if(idle)recordStyle=false;
        if(idle){
            if(waiting==0)minimize=false;
            updateCustomHome();
            boolean hot=customTooHot()||device!=null&&device.thermal>=3;
            boolean critical=device!=null&&device.thermal>=5;
            record.setEnabled(waiting==0&&!Recovery.blocking()&&!RecorderService.savingLate());
            record.state=0;record.setContentDescription(hot?"Review temperature warning":"Start recording");
            status.setText(hot?(critical?"Too hot":"Phone hot"):getString(R.string.ready));
            status.setTextColor(hot?0xffff985b:GREEN);status.setBackground(shape(hot?PANEL:softGreen(),20));
            if(settings.mode==CUSTOM&&!hot){if(waiting!=0)status.setText("Starting…");else paintSetup(setupState);}
            boolean unavailable=settings.mode==CUSTOM&&customFallback259()!=1&&"Unavailable".equals(setupState);
            heading.setText(waiting>0?"Starting…":hot?(critical?"Cooling needed":"Review & record"):unavailable?"Review settings":"Tap to record");
            if(unavailable&&!hot)record.setContentDescription("Review unavailable settings");
            if(waiting==0&&RecorderService.savingLate()){
                status.setText("Saving");status.setTextColor(SUB);status.setBackground(shape(PANEL,20));
                heading.setText("Previous video still saving");
                record.setContentDescription("Wait for previous video to save");
            }else if(waiting==0&&Recovery.blocking()){
                status.setText("Recovering");status.setTextColor(SUB);status.setBackground(shape(PANEL,20));
                heading.setText("Checking recordings");
                record.setContentDescription("Checking recordings");
            }
            setLabel(hint,RecorderService.savingLate()?"Please wait for storage to finish.":Recovery.busy?Recovery.status:targetDescription());
        } else {
            record.setEnabled(!s.stopping);
            boolean preparing=!s.running && !s.stopping;
            record.state=preparing && s.countdown>0?1:2;record.number=""+s.countdown;
            record.setContentDescription(s.stopping?"Saving recording":preparing?"Cancel countdown":"Stop recording");
            setLabel(status,s.stopping?"Finishing":s.paused?"Paused":preparing?"Preparing":"●   Recording");
            if(!recordStyle){status.setBackground(shape(softRed(),20));status.setTextColor(RED);recordStyle=true;}
            setLabel(heading,s.stopping?(s.began>0?"Saving video…":"Cancelling…"):preparing?"Tap to cancel":
                    RecorderService.time(s.activeUs()/1000000));
            setLabel(pause,s.paused?"▶  Resume":"❚❚  Pause");
            setLabel(hint,preparing?(s.customCompatibility259()?s.details+"\n":"")+"Switch to the app you want to record":s.details+
                    (s.running && !s.paused?"\n"+s.liveFps+" encoded fps":"")+
                    (s.warning.isEmpty()?"":"\n"+s.warning)+
                    (s.outputNotice.isEmpty()?"":"\n"+s.outputNotice));
            if(minimize && !s.stopping && (!s.lightOnce||s.running)){
                minimize=false;
                if(getSystemService(NotificationManager.class).areNotificationsEnabled())moveTaskToBack(true);
            }
        }
        long progress=idle || !s.running ? 0 : (s.activeUs()/1000000)%60;
        if(record.progress!=progress||drawnState!=record.state||record.state==1&&!record.number.equals(drawnNumber)){
            drawnState=record.state;drawnNumber=record.number;record.progress=progress;
            record.invalidate();
        }
    }
    @Override protected void onResume(){
        super.onResume();active=true;lastRead=0;
        refreshBatteryReliability();

        screen=new Screen(this);
        if(granted==null&&!requesting&&waiting==0&&RecorderService.current==null)Recovery.scan(getApplicationContext());
        if(granted!=null)launch();
        lastScreen="";if(lastFinished==RecorderService.finished){preparePreset();scheduleSetup();}
        ui.removeCallbacks(tick);ui.post(tick);
        if(lastFinished==RecorderService.finished)loadClips();
    }
    @Override protected void onPause(){
        active=false;
        cancelClips();cancelScan();ui.removeCallbacks(tick);
        if(!requesting&&waiting==0&&preparation!=null)preparation.cancel(false);
        if(optionScan!=null&&optionScan.isShowing())optionScan.dismiss();
        if(customProbe!=null){customProbe.cancelled=true;if(panel!=null)panel.dismiss();}
        super.onPause();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putBoolean("critical232",requesting&&criticalOnce);out.putBoolean("lightOnce227",requesting&&lightOnce);out.putBoolean("request",requesting);out.putBoolean("compatibleOnce256",requesting&&compatibleOnce256);out.putBoolean("notif",shownNotif);super.onSaveInstanceState(out);
    }
    @Override protected void onDestroy(){if(tuning!=null)tuning.cancelled=true;ui.removeCallbacksAndMessages(null);clipIo.shutdownNow();io.shutdownNow();if(panel!=null)panel.dismiss();super.onDestroy();}
    boolean allowed(String permission){return checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
    boolean lightOnce,criticalOnce,compatibleOnce256;
    int startHeat(){
        int live=ReadyPlan.heat(this);
        if(live>=5||Policy.emergencyGate.pending())Policy.emergencyGate.ready(live,SystemClock.elapsedRealtime());
        return live<0&&device!=null?device.thermal:live;
    }
    void heatPrompt(boolean afterConsent){
        reviewHeat(afterConsent,false);
    }
    void heatBlocked(){
        reviewHeat(false,true);
    }
    void reviewHeat(boolean afterConsent,boolean blocked){
        final Intent[] permission={afterConsent?granted:null};
        granted=null;lightOnce=false;criticalOnce=false;requesting=false;lastRead=0;
        int side=Policy.lightSide227(Math.min(screen.width,screen.height));
        LinearLayout body=sheet("Device temperature","");
        Dialog dlg=panel;
        LinearLayout alert=add(body,box(true),-1,-2);
        alert.setPadding(d(16),d(14),d(16),d(16));
        LinearLayout titleRow=add(alert,box(false),-1,-2);
        Art thermometer=icon(titleRow,Art.THERMOMETER,WHITE,24);
        space(titleRow,9);
        TextView live=put(titleRow,text("",17,WHITE,true),0,-2,0,1);
        live.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        TextView explanation=put(alert,text("",15,WHITE,false),-1,-2,10,0);
        explanation.setLineSpacing(d(2),1);
        LinearLayout card=put(body,box(true),-1,-2,12,0);
        card.setPadding(d(16),d(14),d(16),d(14));card.setBackground(shape(BG,16));
        add(card,text("This recording only",13,SUB,true),-1,-2);
        TextView target=put(card,text("",20,WHITE,true),-1,-2,5,0);
        TextView detail=put(card,text("",14,SUB,false),-1,-2,8,0);
        detail.setLineSpacing(d(2),1);
        TextView go=put(body,center("",16,BG,true),-1,-2,18,0);
        go.setMinHeight(d(54));go.setPadding(d(12),d(12),d(12),d(12));
        TextView cancel=put(body,center("Cancel",15,WHITE,true),-1,-2,6,0);
        cancel.setMinHeight(d(50));
        click(cancel,v->dlg.dismiss());
        Policy.HeatGate231 gate=Policy.emergencyGate;
        if(blocked)gate.ready(5,SystemClock.elapsedRealtime());
        class Monitor implements Runnable {
            int previous=-100;
            boolean lastReady;
            long allowAt;
            boolean check(){
                int level=ReadyPlan.heat(MainActivity.this);
                boolean ready=gate.ready(level,SystemClock.elapsedRealtime());
                boolean changedOffer=(level==4)!=(previous==4);
                if(changedOffer&&level==4)allowAt=SystemClock.elapsedRealtime()+1000;
                if(level==4&&SystemClock.elapsedRealtime()<allowAt)ready=false;
                if(level<0||level>=5)permission[0]=null;
                if(previous!=level||lastReady!=ready){
                    previous=level;lastReady=ready;
                    boolean blockedNow=level>=5||level<0;
                    int accent=level>=4?RED:level<0||level==3?0xffffbf6a:GREEN;
                    alert.setBackground(shape((accent&0xffffff)|0x20000000,16));
                    live.setTextColor(accent);
                    live.setText(level<0?"Checking temperature":level>=5?"Too hot to record":
                        level==4?"Critical heat":level==3?"Phone running hot":"Phone cooling down");
                    live.setContentDescription(live.getText()+". Thermal status "+Policy.heatName231(level));
                    explanation.setText(level>=5?"Let your phone cool before recording. We’ll keep checking while this panel is open. Recording won’t start automatically.":
                        level<0?"Can’t read the thermal status yet. You can start once the check succeeds.":
                        gate.pending()?"Checking for 3 seconds of stable readings. Let your phone cool before recording.":
                        level==4?"Let your phone cool if you can. Recording may cause lag, shutdown or loss of footage.":
                        level==3?"Heat can reduce game performance and video quality. Let your phone cool or use a lighter setting.":
                        "You can use a lighter setting or cancel and try your usual settings again.");
                    card.setVisibility(blockedNow?View.GONE:View.VISIBLE);
                    target.setText(side+"p   ·   "+(level==4?30:60)+" fps target");
                    detail.setText(MODES[settings.mode]+" settings stay saved. Audio stays the same. "+
                        (level==4?"At emergency heat, we’ll stop and try to save your clip.":"At critical heat, we’ll stop and try to save your clip."));
                    go.setVisibility(blockedNow?View.GONE:View.VISIBLE);
                    go.setText(ready?(level==4?"Proceed at 30 fps":"Start lighter recording"):"Checking temperature…");
                    go.setEnabled(ready);go.setTextColor(ready?BG:SUB);
                    go.setBackground(shape(ready?(level==4?RED:0xffffbf6a):LIGHT,16));
                    cancel.setText(blockedNow?"Close":level>=3?"Cancel and cool down":"Cancel");
                    cancel.setBackground(shape(blockedNow?LIGHT:0,16));
                    lastRead=0;
                }
                // A tap on the former offer must not accept a changed profile.
                return ready&&!changedOffer;
            }
            public void run(){
                if(!dlg.isShowing()||panel!=dlg||isDestroyed())return;
                if(active)check();
                ui.postDelayed(this,750);
            }
        }
        Monitor monitor=new Monitor();
        click(go,v->{
            if(!dlg.isShowing()||!active||requesting||waiting!=0||RecorderService.current!=null||!monitor.check())return;
            Intent token=permission[0];criticalOnce=monitor.previous==4;dlg.dismiss();lightOnce=true;
            if(token!=null){granted=token;launch();}
            else{requesting=true;ask();}
        });
        dlg.setOnDismissListener(d->{ui.removeCallbacks(monitor);permission[0]=null;});
        monitor.run();
    }
    void tap(){
        if(tuning!=null){notice("Encoder test still running. Close the test to cancel.");return;}
        RecorderService s=RecorderService.current;
        if(s!=null){s.requestStop();return;}
        if(requesting || waiting!=0)return;
        if(RecorderService.savingLate()){notice("Previous video is still saving. Please wait.");return;}
        cancelScan();
        screen=new Screen(this);
        if(screen.maxHz<Policy.MIN_CAPTURE){notice("A 60 Hz or faster display is required.");return;}
        lightOnce=false;criticalOnce=false;compatibleOnce256=false;
        if(Recovery.blocking()){notice("Finishing recovery. Please wait.");return;}
        if(!Recovery.space(this,0)){notice("Free at least 128 MiB for video and recovery.");return;}
        if(!ClipStore.mounted()){notice("Movies storage is not ready. Try again after it mounts.");return;}
        int heat=startHeat();
        if(heat>=5){heatBlocked();return;}
        if(heat>=3||Policy.emergencyGate.pending()){heatPrompt(false);return;}
        // Initial bounded calibration happens before asking for projection
        // permission, while the user is in the recorder, never during gaming.
        if(settings.mode==CUSTOM){
            if(customFallback259()==1){beginCompatible256();return;}
            if(CustomCheck947.liveFailed255(this,screen,settings)){
                compatibleSheet256();return;
            }
            CustomMatrix950.Entry selected=CustomMatrix950.read(this,screen,settings).get(CustomMatrix950.tuple(screen,settings).id());
            if(CustomScan958.cached(selected,System.currentTimeMillis())==CustomCheck947.UNAVAILABLE){
                recover(settings,"This combination is unavailable. Choose another setting or a checked setup.",true);return;
            }
            verifyCustom(new Settings(settings));return;
        }
        if(Profiles.needsOptimize(this,screen,settings)){beginTune(true);return;}
        requesting=true;ask();
    }
    void ask(){
        cancelClips();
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
        if(startHeat()>=5){heatBlocked();return;}
        if(Build.VERSION.SDK_INT>=33 && !allowed(Manifest.permission.POST_NOTIFICATIONS))
            notice("Notifications are off. Return to 1MB Recorder to stop.");
        ask();
    }
    @Override public void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=22)return;
        requesting=false;
        if(result!=RESULT_OK||data==null){lightOnce=false;criticalOnce=false;compatibleOnce256=false;preparePreset();return;}
        granted=data;
        if(active)launch();
    }
    void launch(){
        if(RecorderService.savingLate()){granted=null;lightOnce=false;criticalOnce=false;requesting=false;notice("Previous video is still saving.");return;}
        int heat=startHeat();
        if(heat>=5||lightOnce&&heat<0){heatBlocked();return;}
        if(heat==4&&!criticalOnce||heat==3&&!lightOnce||Policy.emergencyGate.pending()){heatPrompt(true);return;}
        Intent i=new Intent(this,RecorderService.class).setAction(RecorderService.START).putExtra("consent",granted)
                .putExtra("critical232",criticalOnce&&lightOnce).putExtra("lightOnce227",lightOnce).putExtra("heatAtGrant231",heat)
                .putExtra("compatibleOnce256",compatibleOnce256&&!lightOnce&&settings.mode==CUSTOM);
        lightOnce=false;criticalOnce=false;compatibleOnce256=false;
        granted=null;waiting=SystemClock.elapsedRealtime();minimize=true;
        try{
            if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
            ui.removeCallbacks(tick);ui.post(tick);
        }
        catch(RuntimeException e){waiting=0;minimize=false;notice("Unable to start. Keep the recorder open and try again.");}
    }

    LinearLayout sheet(String title,String detail) {
        if(panel!=null)panel.dismiss();
        panel=new Dialog(this,darkTheme?android.R.style.Theme_Material_Dialog_NoActionBar:android.R.style.Theme_Material_Light_Dialog_NoActionBar);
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
        if(!value.isEmpty())value(row).setText(value);
        space(row,6);icon(row,ARROW,SUB,20);
        row.setContentDescription(value.isEmpty()?label:label+", "+value);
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
    static final int FIELD_SIZE=0,FIELD_FPS=1,FIELD_CODEC=2;
    int fieldValue(Settings s,int field){
        return field==FIELD_SIZE?s.side:field==FIELD_FPS?s.fps:s.codec;
    }
    Settings proposal(Settings base,int field,int value){
        Settings next=new Settings(base);next.mode=CUSTOM;
        if(field==FIELD_SIZE)next.side=value;
        else if(field==FIELD_FPS)next.fps=value;
        else if(field==FIELD_CODEC)next.codec=value;
        next.mbps=0;
        return next;
    }
    static final String[] FIELDS={"Resolution","Frame rate","Encoder"};
    final TextView[] fields=new TextView[FIELDS.length];
    void addField(int f){
        LinearLayout r=row(customRow,52);
        space(r,16);put(r,text(FIELDS[f],15,WHITE,true),0,-2,0,1);
        fields[f]=value(r);space(r,5);icon(r,ARROW,DIM,20);space(r,12);
        click(r,v->chooseField(f));line(customRow);
    }
    String label(Screen d,int f,int n){
        if(f==FIELD_SIZE)return n==0?"Native · "+Math.min(d.width,d.height)+"p":n+"p";
        if(f==FIELD_FPS)return n==0?"Max · "+d.maxHz+" fps":n+" fps";
        return CODECS[n];
    }
    void selectCustom(){
        if(settings.mode==CUSTOM||requesting||waiting!=0||tuning!=null)return;
        screen=new Screen(this);
        settings.restoreCustom(this);
        if(!prefs(this).contains("manual.side")){
            settings.side=Math.min(screen.width,screen.height)>720?720:0;
            settings.fps=screen.maxHz==60?0:60;
            settings.codec=settings.mbps=0;
        }
        changed();
        revealControls();
    }
    void revealControls(){
        customRow.post(()->{
            if(settings.mode!=CUSTOM||!customRow.isShown())return;
            Rect bounds=new Rect(0,0,customRow.getWidth(),customRow.getHeight()+d(12));
            customRow.requestRectangleOnScreen(bounds,false);
        });
    }
    // Serialize all setup checks on the existing worker. Never start a projection here.
    volatile int scanGeneration;
    Dialog optionScan;
    String optionScope="",optionTuple="";
    int optionField=-1;
    String setupState="Not checked";
    Runnable pendingScan;
    void cancelScan(){
        scanGeneration++;
        if(pendingScan!=null)ui.removeCallbacks(pendingScan);
        pendingScan=null;
    }
    void paintSetup(String text){
        boolean wasBlocked="Unavailable".equals(setupState);
        setupState=text;
        if(wasBlocked!="Unavailable".equals(text))lastScreen="";
        if(settings.mode!=CUSTOM||RecorderService.current!=null||status==null||waiting!=0)return;
        boolean ok=text.equals("Setup checked")||text.equals("Recorded well");
        // Configuration probes alone must not erase evidence that live
        // capture of this exact tuple recently failed.
        boolean liveFailed=screen!=null&&CustomCheck947.liveFailed255(this,screen,settings);
        boolean hot=customTooHot(),automatic=customFallback259()==1;
        boolean exactUnavailable="Unavailable".equals(text);
        status.setText(customStatus260(text,hot,hot&&device.thermal>=5,liveFailed,automatic));
        status.setTextColor(hot||!automatic&&liveFailed?0xffff985b:automatic&&(liveFailed||exactUnavailable)?SUB:ok?GREEN:SUB);
        status.setBackground(shape(ok&&!hot&&!liveFailed?softGreen():PANEL,20));
    }
    String statusFor(int result){
        if(CustomOptions949.confirmed(result))return "Setup checked";
        return result==CustomCheck947.UNAVAILABLE?"Unavailable":"Not confirmed";
    }
    void scheduleSetup(){scheduleSetup(false);}
    void scheduleSetup(boolean cooled){
        // Early onResume/finished and device callbacks must not cancel an
        // already open picker for the same exact tuple. Only an actual scope
        // change or a cooling transition warrants refreshing the picker.
        if(!cooled&&active&&settings.mode==CUSTOM&&!requesting&&waiting==0&&tuning==null&&
                RecorderService.current==null&&!RecorderService.savingLate()&&
                optionScan!=null&&optionScan.isShowing()&&panel==optionScan&&optionField>=0&&
                CustomScan958.samePicker(optionScope,optionTuple,CustomMatrix950.key(screen,settings),
                    CustomMatrix950.tuple(screen,settings).id()))return;
        cancelScan();
        if(!active||settings.mode!=CUSTOM||customTooHot()||requesting||waiting!=0||tuning!=null||RecorderService.current!=null||RecorderService.savingLate())return;
        if(optionScan!=null&&optionScan.isShowing()&&optionField>=0){
            int f=optionField;optionScan.dismiss();chooseField(f);return;
        }
        Screen d=new Screen(this);
        Settings current=new Settings(settings);
        String id=CustomMatrix950.tuple(d,current).id();
        int cached=CustomScan958.cached(CustomMatrix950.read(this,d,current).get(id),System.currentTimeMillis());
        paintSetup(cached==CustomCheck947.UNCHECKED?"Checking setup…":statusFor(cached));
        List<Settings> list=CustomScan958.homeQueue(d,current);
        int ticket=scanGeneration;
        pendingScan=()->{if(ticket==scanGeneration)scan(d,list,null,null,null,null);};
        ui.postDelayed(pendingScan,450);
    }
    void renderOption(TextView label,String state){
        LinearLayout r=(LinearLayout)label.getParent();
        boolean available=!"Unavailable".equals(state);
        r.setEnabled(available);r.setClickable(available);r.setFocusable(available);
        r.setAlpha(available?1f:.56f);
        boolean confirmed="Setup checked".equals(state)||"Recorded well".equals(state);
        label.setText("Setup checked".equals(state)?"Checked":state);
        label.setTextColor(confirmed?GREEN:SUB);
        ((TextView)r.getChildAt(0)).setTextColor(available&&r.isSelected()?RED:WHITE);
    }
    void scan(Screen d,List<Settings> list,Dialog owner,Map<String,TextView> labels,TextView progress,TextView retry){
        cancelScan();
        if(!active||settings.mode!=CUSTOM||customTooHot()||requesting||waiting!=0||tuning!=null||RecorderService.current!=null||RecorderService.savingLate())return;
        int ticket=scanGeneration;
        if(retry!=null)retry.setVisibility(View.GONE);
        Settings base=new Settings(settings);
        Context app=getApplicationContext();
        String selected=CustomMatrix950.tuple(d,base).id();
        String good=CustomEditor955.lastGood(this,d,base);
        class CheckQueue implements Runnable{
            long deadline=SystemClock.elapsedRealtime()+(owner==null?15000:24000);
            int remaining=owner==null?24:48,index,retries,blocked,incomplete,batch=1,newlySettled;
            boolean heatBlocked;
            Map<String,CustomMatrix950.Entry> results=CustomMatrix950.read(app,d,base);
            long firstExpiry=Long.MAX_VALUE;
            boolean cancelled(){return ticket!=scanGeneration||RecorderService.current!=null||RecorderService.savingLate();}
            boolean stale(){return cancelled()||!active||requesting||waiting!=0||tuning!=null||
                    (owner!=null&&(!owner.isShowing()||panel!=owner));}
            void later(long delay){
                pendingScan=this;ui.postDelayed(this,delay);
            }
            public void run(){
                if(stale())return;
                if(index>=list.size()){
                    // A fresh resolution list can outlive one bounded probe budget.
                    // Continue only when that batch actually settled options; never
                    // repeat indefinitely, probe during capture or hide thermal limits.
                    if(owner!=null&&CustomScan958.continuePicker(batch,incomplete,newlySettled,
                            remaining<=0||SystemClock.elapsedRealtime()>=deadline,heatBlocked||customTooHot())){
                        batch++;index=0;retries=blocked=incomplete=newlySettled=0;remaining=48;
                        results=CustomMatrix950.read(app,d,base);deadline=SystemClock.elapsedRealtime()+24000;
                        progress.setText("Continuing remaining setup checks…");later(850);return;
                    }
                    if(owner!=null){
                        progress.setText(incomplete>0?(heatBlocked||customTooHot()?"Checks paused while your phone is hot. Continue once it cools.":"Some options still need checking. Continue without closing the app."):
                                blocked>0?"Grey options failed with these settings. Change another setting to recheck.":"Setup checked. Actual fps can vary.");
                        if(retry!=null)retry.setVisibility(incomplete>0?View.VISIBLE:View.GONE);
                    }
                    if(firstExpiry<Long.MAX_VALUE){
                        pendingScan=()->{
                            if(stale())return;
                            results=CustomMatrix950.read(app,d,base);
                            index=0;retries=0;blocked=0;incomplete=0;newlySettled=0;heatBlocked=false;batch=1;remaining=owner==null?24:48;firstExpiry=Long.MAX_VALUE;
                            if(retry!=null)retry.setVisibility(View.GONE);
                            deadline=SystemClock.elapsedRealtime()+(owner==null?15000:18000);allowExpiry=false;run();
                        };
                        ui.postDelayed(pendingScan,Math.max(1000,firstExpiry-System.currentTimeMillis()+100));
                    }
                    return;
                }
                Settings next=list.get(index);
                String id=CustomMatrix950.tuple(d,next).id();
                CustomMatrix950.Entry entry=results.get(id);
                int cached=CustomScan958.cached(entry,System.currentTimeMillis());
                if(cached!=CustomCheck947.UNCHECKED){finish(id,cached,entry.at,true);return;}
                if(remaining<=0||SystemClock.elapsedRealtime()>=deadline||heatBlocked||customTooHot()){
                    finish(id,CustomCheck947.UNCHECKED,0,false);return;
                }
                String checking=retries>0?"Retrying…":"Checking…";
                if(id.equals(selected))paintSetup(retries>0?"Retrying…":"Checking setup…");
                if(owner!=null){
                    progress.setText("Checking "+(index+1)+" of "+list.size()+"…");
                    renderOption(labels.get(id),checking);
                }
                int limit=Math.min(remaining,id.equals(selected)?18:12);
                io.execute(()->{
                    if(cancelled())return;
                    CustomCheck947.Budget b=new CustomCheck947.Budget(Math.min(5500,Math.max(0,deadline-SystemClock.elapsedRealtime())),limit);
                    int result=CustomCheck947.UNCHECKED;
                    try{
                        if(ReadyPlan.load(app)!=2)
                            result=CustomCheck947.complete(app,d,next,b,()->cancelled()||ReadyPlan.load(app)==2,new CustomCheck947.Trace());
                        if(cancelled())return;
                        if(result!=CustomCheck947.UNCHECKED)CustomMatrix950.remember(app,d,next,result);
                    }catch(RuntimeException busy){result=CustomCheck947.UNCHECKED;}
                    final int value=result;
                    final boolean hot=ReadyPlan.load(app)==2;
                    ui.post(()->{
                        if(stale())return;
                        if(!CustomMatrix950.key(d,base).equals(CustomMatrix950.key(new Screen(MainActivity.this),base))){
                            if(owner!=null)owner.dismiss();
                            scheduleSetup();return;
                        }
                        remaining-=limit-b.remaining;
                        if(hot){remaining=0;heatBlocked=true;}
                        long wait=CustomScan958.delay(value,retries);
                        if(wait>=0&&remaining>0&&SystemClock.elapsedRealtime()+wait<deadline){
                            retries++;later(wait);return;
                        }
                        if(value!=CustomCheck947.UNCHECKED)newlySettled++;
                        // Reconcile the cache in this same open screen. No app restart
                        // is needed to display a successfully committed result.
                        results=CustomMatrix950.read(app,d,base);
                        int committed=CustomScan958.cached(results.get(id),System.currentTimeMillis());
                        finish(id,committed!=CustomCheck947.UNCHECKED?committed:value,System.currentTimeMillis(),limit>b.remaining);
                    });
                });
            }

            boolean allowExpiry=true;
            void finish(String id,int result,long at,boolean attempted){
                if(result==CustomCheck947.UNAVAILABLE){
                    blocked++;
                    if(allowExpiry&&(owner!=null||id.equals(selected)))firstExpiry=Math.min(firstExpiry,at+CustomCheck947.NEGATIVE_MS);
                }else if(result==CustomCheck947.UNCHECKED)incomplete++;
                String state=id.equals(good)&&CustomOptions949.confirmed(result)?"Recorded well":
                    result==CustomCheck947.UNCHECKED&&!attempted?"Not checked":statusFor(result);
                if(id.equals(selected))paintSetup(state);
                if(owner!=null)renderOption(labels.get(id),state);
                // Once the home selection is known-good, never probe alternatives.
                // Failed/unconfirmed selection may earn just one checked suggestion.
                if(owner==null&&id.equals(selected)&&CustomOptions949.confirmed(result))index=list.size();
                else index++;
                retries=0;later(15);
            }
        }
        new CheckQueue().run();
    }
    void chooseField(int f){
        if(requesting||waiting!=0||tuning!=null||RecorderService.current!=null)return;
        Screen d=new Screen(this);
        int current=fieldValue(settings,f),edge=Math.min(d.width,d.height);
        List<Integer> values=CustomEditor955.choices(f,edge,d.maxHz,current,true);
        if(f!=FIELD_CODEC)Collections.reverse(values);
        LinearLayout body=sheet(FIELDS[f],"");
        Dialog owner=panel;
        TextView progress=add(body,text("Checking options…",13,SUB,false),-1,-2);
        Map<String,TextView> labels=new HashMap<>();
        List<Settings> queue=new ArrayList<>();
        Map<String,CustomMatrix950.Entry> history=CustomMatrix950.read(this,d,settings);
        String good=CustomEditor955.lastGood(this,d,settings);
        for(int n:values){
            Settings next=proposal(settings,f,n);
            if(!basicCustom(next,d)&&((f==0&&n>edge)||(f==1&&n>d.maxHz)))continue;
            CustomMatrix950.Entry key=CustomMatrix950.tuple(d,next);
            String note=CustomEditor955.status(history.get(key.id()),good);
            if(note.isEmpty())note=f==2?new String[]{"Let the phone choose","Wider playback support","Smaller files on many devices"}[n]:"Untested";
            LinearLayout r=row(body,56);
            put(r,text(label(d,f,n),16,n==current?RED:WHITE,true),0,-2,0,1);
            TextView state=value(r);
            state.setText(note.equals("Untested")?"Not checked":note);
            labels.put(key.id(),state);
            if(n==current)queue.add(0,next);else queue.add(next);
            if(n==current){space(r,8);icon(r,CHECK,RED,20);r.setSelected(true);}
            click(r,v->applyCustom(next,d));line(body);
            if(CustomScan958.cached(history.get(key.id()),System.currentTimeMillis())==CustomCheck947.UNAVAILABLE)
                renderOption(state,"Unavailable");
        }
        TextView retry=put(body,center("Continue checking",14,WHITE,true),-1,46,8,0);
        retry.setBackground(shape(LIGHT,12));retry.setVisibility(View.GONE);
        Runnable run=()->{
            if(!owner.isShowing()||panel!=owner||settings.mode!=CUSTOM)return;
            optionScan=owner;optionField=f;
            optionScope=CustomMatrix950.key(d,settings);optionTuple=CustomMatrix950.tuple(d,settings).id();
            if(customTooHot()){
                progress.setText("Checks paused while your phone is hot. Continue once it cools.");
                retry.setVisibility(View.VISIBLE);
            }else scan(d,queue,owner,labels,progress,retry);
            int token=scanGeneration;
            owner.setOnDismissListener(x->{if(optionScan==owner)optionScan=null;if(token==scanGeneration)scheduleSetup();});
        };
        click(retry,v->run.run());
        if(!queue.isEmpty())run.run();
    }
    void applyCustom(Settings next,Screen d){
        if(tuning!=null||requesting||waiting!=0||RecorderService.current!=null)return;
        screen=new Screen(this);
        if(panel!=null)panel.dismiss();
        if(!CustomMatrix950.key(screen,next).equals(CustomMatrix950.key(d,next))){
            notice("Display changed. Choose again.");return;
        }
        if(RecorderService.message.startsWith("Custom recording couldn’t start"))RecorderService.message="";
        settings=next;changed();
    }
    int customFallback259(){return prefs(this).getInt("customFallback259",1)==0?0:1;}
    static String customStatus260(String text,boolean hot,boolean emergency,boolean liveFailed,boolean automatic){
        if(hot)return emergency?"Too hot":"Phone hot";
        if(liveFailed)return automatic?"Automatic fallback":"Review settings";
        if("Unavailable".equals(text))return automatic?"Automatic fallback":"Review settings";
        return text;
    }
    void customFallbackSheet259(){
        LinearLayout body=sheet("Encoder fallback","Automatic by default. The recorder tries your exact settings first. If the encoder cannot start before the first real frame, compatibility mode may try lower FPS at the same resolution, then a smaller resolution. The app shows the failed attempt and actual output. Your saved settings, codec and audio stay unchanged.");
        option(body,"Automatic fallback (recommended)",customFallback259()==1?"Selected":"",()->{
            prefs(this).edit().putInt("customFallback259",1).apply();panel.dismiss();lastScreen="";refresh();
        });
        option(body,"Exact settings only",customFallback259()==0?"Selected":"",()->{
            prefs(this).edit().putInt("customFallback259",0).apply();panel.dismiss();lastScreen="";refresh();
        });
        option(body,"Cancel","",()->panel.dismiss());
    }
    void compatibleSheet256(){
        LinearLayout body=sheet("Recording setup","The last exact Custom setup did not produce a live video frame. Choose whether to retry it exactly, or allow a lower frame rate first and smaller resolution only if needed. Applies to one recording only; saved Custom settings and selected codec remain unchanged.");
        option(body,"Retry exact settings","",()->{panel.dismiss();verifyCustom(new Settings(settings));});
        if(!Policy.compatibleTargets256(Profiles.requestedSide(this,settings,screen),Profiles.requested(this,settings,screen),screen.maxHz).isEmpty())
            option(body,"Try exact then compatible settings once","",()->{panel.dismiss();beginCompatible256();});
        option(body,"Edit settings","",()->{panel.dismiss();revealControls();scheduleSetup();});
    }
    void beginCompatible256(){
        if(settings.mode!=CUSTOM||requesting||waiting!=0||RecorderService.current!=null||RecorderService.savingLate()||tuning!=null)return;
        screen=new Screen(this);
        if(!basicCustom(settings,screen)){recover(settings,"Choose a valid resolution and frame rate first.",false);return;}
        if(startHeat()>=3||Policy.emergencyGate.pending()){notice("Let your phone cool before trying a compatible recording.");return;}
        if(Recovery.blocking()||!Recovery.space(this,0)){notice("Finish recovery or free storage before recording.");return;}
        cancelScan();compatibleOnce256=true;requesting=true;
        // Same single setup worker as verifyCustom: wait for any cancelled
        // background codec probe to release before requesting projection.
        io.execute(()->ui.post(()->{
            if(!active||isDestroyed()||!requesting||!compatibleOnce256||settings.mode!=CUSTOM||
                    RecorderService.current!=null||RecorderService.savingLate()){
                requesting=false;compatibleOnce256=false;return;
            }
            ask();
        }));
    }
    void recover(Settings candidate,String reason,boolean alternatives){
        Screen d=new Screen(this);
        long at=prefs(this).getLong(CustomCheck947.resultKey(d,candidate)+".rejectedAt",0);
        boolean cooling=CustomCheck947.fresh(System.currentTimeMillis(),at,CustomCheck947.NEGATIVE_MS);
        if(cooling)reason="This combination didn’t work. Change a setting or wait two minutes before retrying.";
        LinearLayout body=sheet("Review video settings",reason);
        if(alternatives){
            Collection<CustomMatrix950.Entry> list=CustomMatrix950.read(this,d,candidate).values();
            CustomMatrix950.Entry best=CustomEditor955.alternative(CustomMatrix950.tuple(d,candidate),list,CustomEditor955.lastGood(this,d,candidate));
            if(best!=null){
                Settings next=new Settings(candidate);
                CustomMatrix950.Entry a=CustomMatrix950.tuple(d,candidate);
                for(int i=0;i<FIELDS.length;i++)if(a.field(i)!=best.field(i))next=proposal(next,i,best.field(i));
                final Settings offer=next;
                put(body,text("Previously checked",14,GREEN,true),-1,-2,10,0);
                put(body,text(best.side+"p  ·  "+best.rate+" fps  ·  "+CODECS[best.codec],15,WHITE,true),-1,-2,8,0);
                option(body,"Use these settings","",()->applyCustom(offer,d));
            }
        }
        if(alternatives&&!Policy.compatibleTargets256(Profiles.requestedSide(this,candidate,d),Profiles.requested(this,candidate,d),d.maxHz).isEmpty())
            option(body,"Try exact then compatible settings once","",()->{panel.dismiss();beginCompatible256();});
        option(body,"Edit settings","",()->{panel.dismiss();revealControls();scheduleSetup();});
        if(!cooling&&CustomScan958.cached(CustomMatrix950.read(this,d,candidate).get(CustomMatrix950.tuple(d,candidate).id()),System.currentTimeMillis())!=CustomCheck947.UNAVAILABLE)option(body,"Try again","",()->{panel.dismiss();tap();});
    }
    void verifyCustom(Settings candidate){
        if(tuning!=null){notice("Finishing the previous check. Try again in a moment.");return;}
        if(RecorderService.current!=null||requesting||waiting!=0||RecorderService.savingLate())return;
        candidate.mode=CUSTOM;
        Screen display=new Screen(this);
        if(!basicCustom(candidate,display)){
            recover(candidate,"Choose up to "+Math.min(display.width,display.height)+"p and "+display.maxHz+" fps for this display.",true);return;
        }
        cancelScan();
        EncoderTune test=new EncoderTune();tuning=test;customProbe=test;
        LinearLayout content=sheet("Checking setup",CustomEditor955.preview(display,candidate));
        Dialog dlg=panel;dlg.setOnDismissListener(d->{
            test.cancelled=true;
            if(customProbe==test&&active)paintSetup("Not confirmed");
        });
        option(content,"Cancel","",()->{test.cancelled=true;dlg.dismiss();});
        CustomCheck947.Trace trace=new CustomCheck947.Trace();
        io.execute(()->{
            int result;
            try{
                int load=ReadyPlan.load(getApplicationContext());
                // Setup validation remains automatic and provides no false
                // throughput guarantee. Severe thermal guard stays in service.
                Context app=getApplicationContext();
                CustomCheck947.Budget budget=new CustomCheck947.Budget(8000,load==2?0:30);
                int retries=0;
                do{
                    int count=budget.remaining;
                    result=CustomCheck947.complete(app,display,candidate,budget,
                            ()->test.cancelled||RecorderService.current!=null||ReadyPlan.load(app)==2,trace);
                    long delay=CustomScan958.delay(result,retries++);
                    if(delay<0||budget.done()||test.cancelled||count==budget.remaining||ReadyPlan.load(app)==2)break;
                    long end=SystemClock.elapsedRealtime()+delay;
                    while(!test.cancelled&&!budget.done()&&SystemClock.elapsedRealtime()<end)SystemClock.sleep(40);
                }while(!test.cancelled&&!budget.done());
            }catch(RuntimeException ex){result=CustomCheck947.UNCHECKED;}

            final boolean passed=CustomOptions949.confirmed(result), rejected=result==CustomCheck947.UNAVAILABLE;
            if(!test.cancelled)prefs(getApplicationContext()).edit().putString("check957",CustomEditor955.preview(display,candidate)+"\n"+statusFor(result)+"\n"+trace.summary()).apply();
            if(!test.cancelled&&(passed||result==CustomCheck947.UNAVAILABLE))
                try{CustomMatrix950.remember(getApplicationContext(),display,candidate,result);}catch(RuntimeException ignored){}
            ui.post(()->{
                if(tuning==test)tuning=null;
                if(customProbe==test)customProbe=null;
                if(isDestroyed()||isFinishing()||!active||test.cancelled||!dlg.isShowing()||panel!=dlg)return;
                dlg.dismiss();
                if(RecorderService.current!=null||requesting||waiting!=0)return;
                Screen latest=new Screen(this);
                screen=latest;
                if(!CustomMatrix950.key(latest,candidate).equals(CustomMatrix950.key(display,candidate))){
                    recover(candidate,"The display changed. Review your settings and try again.",false);return;
                }
                int nowHeat=startHeat();
                if(nowHeat>=5){heatBlocked();return;}
                if(nowHeat>=3||Policy.emergencyGate.pending()){heatPrompt(false);return;}
                paintSetup(passed?"Setup checked":rejected?"Unavailable":"Not confirmed");
                if(passed&&CustomGate951.mayRecord(CustomMatrix950.read(this,latest,candidate).values(),CustomMatrix950.tuple(latest,candidate))){
                    requesting=true;ask();
                }else recover(candidate,rejected?"This combination didn’t work. Your settings are unchanged.":
                    trace.runtimeDeferred254?"Recent live encoder failure. Wait briefly or choose another checked setup. Your settings are unchanged.":
                    trace.temporary>0?"The encoder was temporarily unavailable. Try again or change a setting.":"Setup is still unconfirmed. Try again to continue checking.",true);
            });
        });
    }
    static int indexOf(int[] list,int value){
        for(int i=0;i<list.length;i++)if(list[i]==value)return i;
        return -1;
    }
    void tune(){beginTune(false);}
    void beginTune(boolean automatic){
        if(startHeat()>=3){notice("Let your phone cool before testing.");return;}
        if(RecorderService.current!=null || requesting || waiting!=0||RecorderService.savingLate())return;
        if(tuning!=null){notice("Previous test still finishing.");return;}
        cancelScan();
        EncoderTune test=new EncoderTune();tuning=test;
        Settings snapshot=new Settings(this);

        Screen display=new Screen(this);
        if(automatic)Profiles.prefs(this).edit().putLong(Profiles.smartKey(display,snapshot)+".time",System.currentTimeMillis()).apply();
        LinearLayout content=sheet(automatic?"Checking video settings":"Test encoder",automatic?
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
                if(!automatic&&active&&!isDestroyed()&&!isFinishing())preparePreset();
                if(isDestroyed() || isFinishing() || test.cancelled || !dlg.isShowing())return;
                if(test.hot||startHeat()>=3){
                    dlg.dismiss();
                    if(startHeat()>=5)heatBlocked();
                    else if(automatic&&active&&startHeat()>=3)heatPrompt(false);
                    else notice("Test stopped due to heat.");
                    return;
                }
                if(automatic){
                    if(test.result!=null&&test.resultFullyPassed){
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
                if(snapshot.mode==AUTO){
                    put(result,text("Exact Auto encoder results cached. Run Device performance check to measure foreground impact; synthetic throughput is not game FPS.",14,SUB,false),-1,-2,8,0);
                    if(test.trialLog.length()>0)put(result,text(test.trialLog.toString(),13,SUB,false),-1,-2,8,0);
                }
                if(!snapshot.direct()&&test.resultFullyPassed)option(result,"Use verified profile",p.nominalEdge+"p · "+p.rate+" fps",()->{
                    Settings next=new Settings(settings);next.mode=CUSTOM;
                    next.side=p.nominalEdge==Math.min(display.width,display.height)?0:p.nominalEdge;
                    next.fps=p.rate;next.codec=p.hevc()?2:1;next.mbps=0;
                    applyCustom(next,display);
                });
                option(result,"Keep settings","",()->panel.dismiss());
            });
        });
    }
    void countdownSheet(){
        int[] delays={0,3,5,10};
        picker("Countdown","Time to switch apps before recording starts.",
            new String[]{"Off","3 seconds","5 seconds","10 seconds"},
            indexOf(delays,settings.delay),i->settings.delay=delays[i]);
    }
    void settingsSheet(){
        LinearLayout content=sheet("Settings","");
        if(settings.mode==MAX)option(content,"Max priority",settings.nativeFirst?"Native first":"Balanced",
            ()->picker("Max priority","Native first prefers full resolution when cadence is competitive. Balanced gives motion more weight.",
                new String[]{"Native first","Balanced"},settings.nativeFirst?0:1,i->settings.nativeFirst=i==0));
        if(settings.mode==CUSTOM)option(content,"Encoder fallback",customFallback259()==1?"On":"Exact only",this::customFallbackSheet259);
        option(content,"Advanced","",this::advancedSheet);
        option(content,"Diagnostics","",this::diagnosticsSheet);
        option(content,"About","v0.2.64",()->sheet("1MB Recorder",
            "Version 0.2.64  ·  Hakunaa Labs\n\nRecordings stay on your device in Movies / 1MB Recorder. The app has no network permission.\n\nPause or stop from the notification. Protected content may appear blank."));
    }
    String recoveryLabel(){
        return MovieSink.enabled(this)?"Crash recovery on  ·  Fragmented MP4":"Crash recovery off  ·  Standard MP4";
    }
    boolean canChangeRecovery(){
        return RecorderService.current==null&&!requesting&&waiting==0&&granted==null;
    }
    void recoveryControl(LinearLayout content){
        Switch toggle=add(content,new Switch(this),-1,-2);
        toggle.setText("Crash Recovery");toggle.setTextSize(15);toggle.setTextColor(WHITE);
        toggle.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        toggle.setMinHeight(d(50));toggle.setSwitchPadding(d(12));toggle.setShowText(false);
        int[][] states={{android.R.attr.state_checked},{}};
        toggle.setThumbTintList(new android.content.res.ColorStateList(states,new int[]{RED,0xffccd2df}));
        toggle.setTrackTintList(new android.content.res.ColorStateList(states,new int[]{0x88ff7469,0xff454d5d}));
        toggle.setEnabled(canChangeRecovery());toggle.setChecked(MovieSink.enabled(this));
        TextView note=add(content,text("",13,SUB,false),-1,-2);
        note.setPadding(0,0,0,d(14));note.setLineSpacing(d(2),1);
        note.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        recoveryNote(note,toggle.isChecked());
        toggle.setOnCheckedChangeListener((button,on)->{
            if(!canChangeRecovery()){
                button.setChecked(MovieSink.enabled(this));button.setEnabled(false);return;
            }
            prefs(this).edit().putBoolean(MovieSink.PREF,on).apply();
            recoveryNote(note,on);protection.setText(recoveryLabel());
        });
        line(content);
    }
    void recoveryNote(TextView note,boolean enabled){
        note.setText(enabled?"On · Fragmented MP4. Reopen the app after a crash to recover completed parts.":
            "Off · Standard MP4. A crash before saving can make the entire recording unusable.");
    }
    void advancedSheet(){
        LinearLayout content=sheet("Advanced","");
        recoveryControl(content);
        option(content,"Background reliability",BatteryReliability.read(this).summary(),this::batteryReliabilitySheet);
        if(settings.mode!=CUSTOM)option(content,"Smart optimize",settings.autoOptimize?"On":"Off",
            ()->picker("Smart optimize","On uses measured performance to choose settings. Off keeps hardware compatibility checks, but ignores past performance. Live safety limits always apply.",
                new String[]{"On","Off"},settings.autoOptimize?0:1,i->settings.autoOptimize=i==0));
        option(content,"Color",settings.color==0?"Natural":"Device default",()->picker("Color",
            "Try the device default if recorded colors look different.",new String[]{"Natural","Device default"},settings.color,i->settings.color=i));
        if(settings.mode==AUTO){
            option(content,"Capture method",settings.route==0?"Automatic":ROUTES[settings.route],this::captureMethod);
            option(content,"Codec",CODECS[settings.smoothCodec],()->picker("Auto codec",
                "Automatic selects a compatible encoder.",CODECS,settings.smoothCodec,i->settings.smoothCodec=i));
            option(content,"Frame rate limit",settings.smoothLimit==0?"Off":settings.smoothLimit+" fps",this::autoLimit);
        }
    }
    void batteryReliabilitySheet(){
        LinearLayout content=sheet("Background reliability",
            "Optional. Recording works with normal battery settings. Review these options only if your phone interrupts recordings in the background.");
        batteryDetails=put(content,text("",14,WHITE,true),-1,-2,4,0);
        batteryDetails.setLineSpacing(d(5),1);
        batteryDetails.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        batteryGuidance=put(content,text("",13,SUB,false),-1,-2,10,0);
        batteryGuidance.setLineSpacing(d(3),1);
        batteryGuidance.setPadding(0,0,0,d(12));
        batteryGuidance.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        put(content,text("In app info, look for App battery usage / Battery and Allow background usage or Unrestricted, if available. This can increase battery use. No setting prevents every Android or manufacturer stop.",13,SUB,false),-1,-2,2,0);
        option(content,"Open app settings","Battery",()->openBatteryReliability(false));
        option(content,"Battery optimization","System list",()->openBatteryReliability(true));
        option(content,"Advanced","",this::advancedSheet);
        final Dialog dlg=panel;batteryPanel=dlg;
        dlg.setOnDismissListener(v->{if(batteryPanel==dlg){batteryPanel=null;batteryDetails=null;batteryGuidance=null;}});
        refreshBatteryReliability();
    }
    void refreshBatteryReliability(){
        if(batteryPanel==null||batteryPanel!=panel||!batteryPanel.isShowing()||batteryDetails==null||batteryGuidance==null)return;
        BatteryReliability.Status status=BatteryReliability.read(this);
        batteryDetails.setText(status.details());
        batteryGuidance.setText(status.guidance());
        batteryGuidance.setTextColor(status.attention()?0xffffc26c:SUB);
    }
    void openBatteryReliability(boolean list){
        // Changing OS battery settings during a capture can disrupt projection.
        if(!canChangeRecovery()||RecorderService.savingLate()){
            notice("Finish recording and saving before changing battery settings.");return;
        }
        if(!BatteryReliability.open(this,list))notice("Open your phone's Settings → Apps → 1MB Recorder → Battery.");
    }
    void captureMethod(){
        int old=settings.route;
        String[] choices=old>1?new String[]{"Automatic","Direct only",ROUTES[old]+" (saved)"}:
            new String[]{"Automatic","Direct only"};
        picker("Capture method","Automatic can switch to a compatible method. Direct only requires a hardware encoder.",
            choices,Math.min(old,2),i->settings.route=i==2?old:i);
    }
    void autoLimit(){
        int maximum=new Screen(this).maxHz;
        List<Integer> rates=new ArrayList<>();rates.add(0);
        for(int rate:new int[]{60,72,90,120,144,165,180,200,240})if(rate<maximum)rates.add(rate);
        if(!rates.contains(settings.smoothLimit))rates.add(settings.smoothLimit);
        String[] options=new String[rates.size()];
        for(int i=0;i<options.length;i++)options[i]=i==0?"Off":rates.get(i)+" fps";
        picker("Frame rate limit","Limits Auto recording when the encoder supports it.",options,
            rates.indexOf(settings.smoothLimit),i->settings.smoothLimit=rates.get(i));
    }
    void diagnosticsSheet(){
        LinearLayout content=sheet("Diagnostics","Optional tests and recording reports.");
        SharedPreferences p=prefs(this);
        if(!p.getString("report","").isEmpty())option(content,"Last recording","Report",this::report);
        if(!p.getString("crashReport","").isEmpty())option(content,"Last interruption","Report",
            ()->showReport("Last interruption",p.getString("crashReport","")));
        String lastCheck=prefs(this).getString("check957","");
        if(!lastCheck.isEmpty())option(content,"Last Custom check","",()->showReport("Custom setup",lastCheck));
        option(content,"Recovery",Recovery.status.isEmpty()?(MovieSink.enabled(this)?"On":"Off"):Recovery.status,this::recoverySheet);
        option(content,"Test encoder","",this::tune);
        option(content,"Test recording performance","",()->{panel.dismiss();startActivity(new Intent(this,DeviceBenchmark.class));});
        if(!p.getString("performanceReport","").isEmpty())option(content,"Last performance test","Report",
            ()->showReport("Performance test",p.getString("performanceReport","")));
        option(content,"Reset tuning","",this::resetSheet);
    }
    void recoverySheet(){
        LinearLayout content=sheet("Crash Recovery",recoveryLabel()+"\n\n"+
            (MovieSink.enabled(this)?"After an interruption, reopen the app to recover completed fragments. The most recent frames may be lost.":
            "New recordings use standard MP4. A crash can make the entire file unusable. Earlier protected clips can still be recovered.")+
            "\n\nThis setting applies to all four modes. Keep the app installed until recovery finishes."+
            (Recovery.status.isEmpty()?"":"\n\n"+Recovery.status));
        option(content,"Advanced","",this::advancedSheet);
    }
    void resetSheet(){
        LinearLayout content=sheet("Reset tuning?","Clears learned performance data for all modes. Your recordings and saved settings stay on this device.");
        option(content,"Cancel","",this::diagnosticsSheet);
        option(content,"Reset tuning","",()->{
            SharedPreferences p=prefs(this);
            SharedPreferences.Editor edit=p.edit();
            for(String key:p.getAll().keySet())if(key.equals("check957")||key.startsWith("good956.")||key.startsWith("adaptive5.") || key.startsWith("adaptive52.") || key.startsWith("adaptive8.") || key.startsWith("adaptive81.") || key.startsWith("tested8.") || key.startsWith("smart9.") || key.startsWith("learn9.") || key.startsWith("adaptive9.") || key.startsWith("real96.")||key.startsWith("impact94.")||key.startsWith("custom93.")||key.startsWith("capture92.")||key.startsWith("adaptive10.") || key.startsWith("smart10.") || key.startsWith("learn10.") || key.startsWith("tested10.")||key.startsWith("pressure910.")||key.startsWith("real910.")||key.startsWith("impact910.")||key.startsWith("customMatrix950.")||key.startsWith("customMatrix953."))edit.remove(key);
            edit.apply();changed();panel.dismiss();notice("Performance tuning reset");
        });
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
    void cancelClips(){
        loadVersion++;
        if(clipQuery!=null){clipQuery.cancel();clipQuery=null;}
    }
    void loadClips(){
        cancelClips();
        if(!active||requesting||waiting!=0||clipIo.isShutdown()||RecorderService.current!=null)return;
        final int id=loadVersion,page=galleryPage;
        final boolean all=showAll;
        final CancellationSignal signal=new CancellationSignal();
        clipQuery=signal;
        Context app=getApplicationContext();
        clipIo.execute(()->{
            try{
                ClipStore.Page found=ClipStore.recent(app,all,page,signal);
                ui.post(()->{
                    if(!active||isDestroyed()||id!=loadVersion||RecorderService.current!=null||waiting!=0)return;
                    clipQuery=null;
                    boolean same=gallery.total==found.total&&gallery.start==found.start&&gallery.rows.size()==found.rows.size()
                            &&!"Recordings unavailable".contentEquals(historyTitle.getText());
                    for(int i=0;same&&i<found.rows.size();i++){
                        ClipStore.Clip a=gallery.rows.get(i),b=found.rows.get(i);
                        same=a.uri.equals(b.uri)&&a.bytes==b.bytes&&a.date==b.date&&a.seconds==b.seconds&&a.name.equals(b.name);
                    }
                    if(same&&found.total>3&&all!=(gallery.rows.size()>3))same=false;
                    gallery=found;galleryPage=all?found.start/ClipPage960.SIZE:0;
                    if(found.total<=3)showAll=false;
                    if(!same)renderClips();
                });
            }catch(OperationCanceledException cancelled){
                // Replaced by a newer page or leaving the recorder.
            }catch(RuntimeException unavailable){
                ui.post(()->{if(active&&id==loadVersion){clipQuery=null;historyTitle.setText("Recordings unavailable");}});
            }
        });
    }
    void stepPage(int step){
        galleryPage=Math.max(0,gallery.start/ClipPage960.SIZE+step);
        loadClips();
    }
    void renderClips(){
        List<ClipStore.Clip> clips=new ArrayList<>();
        java.util.Set<String> favs=prefs(this).getStringSet("favorites263",new java.util.HashSet<>());
        java.util.Calendar todayStart=java.util.Calendar.getInstance();todayStart.set(java.util.Calendar.HOUR_OF_DAY,0);todayStart.set(java.util.Calendar.MINUTE,0);todayStart.set(java.util.Calendar.SECOND,0);
        for(ClipStore.Clip c:gallery.rows){
            if(fileFilter==1&&c.date<todayStart.getTimeInMillis())continue;
            if(fileFilter==2&&!favs.contains(c.uri.toString()))continue;
            if(!searchText.isEmpty()&&!c.name.toLowerCase(Locale.US).contains(searchText))continue;
            clips.add(c);
        }
        clipList.removeAllViews();
        historyTitle.setText(gallery.total==0?"Recordings":"Recordings  ·  "+gallery.total);updateProfileStats();
        TextView more=(TextView)historyBox.findViewWithTag("more");
        more.setVisibility(gallery.total>3?View.VISIBLE:View.GONE);
        more.setText(showAll?"Show less":"View all");
        if(showAll&&gallery.total>ClipPage960.SIZE){
            LinearLayout nav=row(clipList,52);
            TextView prev=put(nav,center("Previous",14,RED,true),0,48,0,1);
            put(nav,center((gallery.start+1)+"–"+(gallery.start+clips.size()),14,SUB,false),0,48,0,1);
            TextView next=put(nav,center("Next",14,RED,true),0,48,0,1);
            click(prev,v->stepPage(-1));click(next,v->stepPage(1));
            prev.setEnabled(gallery.start>0);next.setEnabled(gallery.start+clips.size()<gallery.total);
            prev.setAlpha(prev.isEnabled()?1f:.35f);next.setAlpha(next.isEnabled()?1f:.35f);
        }
        if(clips.isEmpty()){
            LinearLayout empty=add(clipList,box(false),-1,72);empty.setBackground(shape(PANEL,18));
            space(empty,17);icon(empty,FILES,DIM,26);space(empty,14);
            put(empty,text("Your recordings will appear here",14,SUB,false),0,-2,0,1);return;
        }
        int lim=clips.size();
        SimpleDateFormat fmt=new SimpleDateFormat("d MMM, h:mm a",Locale.getDefault());
        for(int i=0;i<lim;i++){
            ClipStore.Clip clip=clips.get(i);
            LinearLayout row=put(clipList,box(false),-1,-2,i==0?0:9,0);
            row.setMinimumHeight(d(92));row.setPadding(0,d(10),0,d(10));GradientDrawable rg=shape(PANEL,20);rg.setStroke(Math.max(1,d(1)),LIGHT);row.setBackground(rg);
            space(row,13);Art play=icon(row,PLAY,0xffffffff,72);play.setBackground(gradient(0xff7ec8e3,0xff2f7df6,14));
            play.setPadding(d(24),d(24),d(24),d(24));
            space(row,13);
            LinearLayout meta=put(row,box(true),0,-2,0,1);
            String date=fmt.format(new Date(clip.date));
            add(meta,text(clip.name,14,WHITE,true),-1,-2);put(meta,text(date,12,SUB,false),-1,-2,3,0);
            put(meta,text(RecorderService.time(clip.seconds)+"  ·  "+String.format(Locale.US,"%.1f MB",clip.bytes/1e6),
                    13,SUB,false),-1,-2,5,0);
            click(row,v->open(clip,false));
            Art options=icon(row,MORE,SUB,48);options.setPadding(d(12),0,d(12),0);
            options.setContentDescription("Options for "+date);click(options,v->clipSheet(clip));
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
        boolean fav=prefs(this).getStringSet("favorites263",new java.util.HashSet<>()).contains(clip.uri.toString());
        option(content,fav?"Remove favorite":"Add favorite","",()->{java.util.Set<String> set=new java.util.HashSet<>(prefs(this).getStringSet("favorites263",new java.util.HashSet<>()));if(fav)set.remove(clip.uri.toString());else set.add(clip.uri.toString());prefs(this).edit().putStringSet("favorites263",set).apply();panel.dismiss();renderClips();});
        option(content,"Compress with Femilaa","",()->{panel.dismiss();openFemilaa();});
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

    LinearLayout pageRoot(FrameLayout wrapper,String title,String sub){
        ScrollView sv=new ScrollView(this);sv.setVerticalScrollBarEnabled(false);sv.setBackgroundColor(BG);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(getResources().getConfiguration().screenWidthDp>620?d(600):-1,-1,Gravity.CENTER_HORIZONTAL);
        wrapper.addView(sv,lp);
        LinearLayout r=box(true);r.setPadding(d(20),d(14),d(20),d(110));sv.addView(r);
        put(r,text(title,32,WHITE,true),-1,-2,0,0);
        put(r,text(sub,13,SUB,false),-1,-2,5,0);
        sv.setTag(r);return r;
    }
    LinearLayout uiCard(LinearLayout parent){
        LinearLayout c=put(parent,box(true),-1,-2,14,0);GradientDrawable cg=shape(PANEL,22);cg.setStroke(Math.max(1,d(1)),LIGHT);c.setBackground(cg);c.setPadding(d(6),d(4),d(6),d(4));return c;
    }
    void uiRow(LinearLayout parent,String label,String value,Runnable action){
        LinearLayout r=row(parent,62);space(r,10);
        int kind=label.contains("Temperature")?THERMOMETER:label.contains("Background")||label.contains("Privacy")?SHIELD:label.contains("Custom")||label.contains("Appearance")?TUNE:label.contains("Help")?INFO:label.contains("Compress")?HEART:label.contains("Rate")?STAR:label.contains("Device")?VIDEO:label.contains("Crash")?CHECK:label.contains("Smart")?BOLT:FILES;
        tile(r,kind,RED,darkTheme?0xff2a1830:0xffffe7ee);space(r,12);
        put(r,text(label,15,WHITE,true),0,-2,0,1);
        if(!value.isEmpty())value(r).setText(value);
        space(r,5);icon(r,ARROW,DIM,20);space(r,10);
        r.setContentDescription(value.isEmpty()?label:label+", "+value);click(r,v->action.run());line(parent);
    }
    void buildPages(FrameLayout wrapper){
        // Files
        LinearLayout files=pageRoot(wrapper,"Files","Your recordings");pages[1]=(ScrollView)files.getParent();
        searchBox=put(files,new EditText(this),-1,52,14,0);
        searchBox.setHint("Search recordings");searchBox.setTextColor(WHITE);searchBox.setHintTextColor(DIM);
        searchBox.setSingleLine(true);searchBox.setPadding(d(16),0,d(16),0);searchBox.setBackground(shape(PANEL,26));
        searchBox.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence a,int b,int c,int d){}
            public void onTextChanged(CharSequence a,int b,int c,int d){searchText=a.toString().trim().toLowerCase(Locale.US);renderClips();}
            public void afterTextChanged(android.text.Editable e){}
        });
        LinearLayout fcard=uiCard(files);
        LinearLayout sr=row(fcard,52);space(sr,14);put(sr,text("Storage",15,WHITE,true),0,-2,0,1);
        filesStorage=value(sr);space(sr,14);
        LinearLayout chips=put(files,box(false),-1,48,12,0);
        String[] filters={"All","Today","Favorites"};
        for(int i=0;i<3;i++){final int n=i;TextView t=put(chips,center(filters[i],13,SUB,true),0,-1,0,1);
            t.setTag("filter"+i);click(t,v->{fileFilter=n;paintFilters(chips);renderClips();});}
        paintFilters(chips);
        root.removeView(historyBox);put(files,historyBox,-1,-2,8,0);
        TextView compress=put(files,center("Compress with Femilaa",15,0xffffffff,true),-1,52,14,0);
        compress.setBackground(gradient(0xfff3d9ff,0xffffd6e8,18));compress.setTextColor(0xff7b2d8b);click(compress,v->openFemilaa());
        // Advanced
        LinearLayout adv=pageRoot(wrapper,"Advanced","Control and diagnostics");pages[2]=(ScrollView)adv.getParent();
        LinearLayout acard=uiCard(adv);
        uiRow(acard,"Custom setup",MODES[settings.mode],()->{showPage(0);selectCustom();if(settings.mode==CUSTOM)chooseField(0);});
        uiRow(acard,"Background reliability",BatteryReliability.read(this).summary(),this::batteryReliabilitySheet);
        uiRow(acard,"Temperature",device==null?"Checking":device.heat(),this::deviceSheet);
        uiRow(acard,"Crash recovery",MovieSink.enabled(this)?"On":"Off",this::advancedSheet);
        uiRow(acard,"Smart optimize",settings.autoOptimize?"On":"Off",this::advancedSheet);
        uiRow(acard,"Device status","",this::deviceSheet);
        uiRow(acard,"Recording details","Last session",this::savedReport);
        uiRow(acard,"Diagnostics","",this::diagnosticsSheet);
        uiRow(acard,"Settings","",this::settingsSheet);
        // Profile
        LinearLayout prof=pageRoot(wrapper,"Profile","About and help");pages[3]=(ScrollView)prof.getParent();
        LinearLayout pcard=uiCard(prof);
        LinearLayout pr=row(pcard,64);space(pr,14);tile(pr,HEART,0xffffffff,0xffe83a52);space(pr,12);
        LinearLayout pm=put(pr,box(true),0,-2,0,1);
        add(pm,text("1MB Recorder",18,WHITE,true),-1,-2);
        put(pm,text("Version 0.2.64 · Record smooth. Nothing extra.",12,SUB,false),-1,-2,4,0);
        profileStats=put(prof,center("Recordings 0",13,SUB,true),-1,-2,12,0);
        LinearLayout mcard=uiCard(prof);
        int tp=themePref();
        uiRow(mcard,"Appearance",tp==1?"Light":tp==2?"Dark":"System",()->picker("Appearance","Choose Light, Dark, or follow System.",
            new String[]{"System","Light","Dark"},tp,i->{prefs(this).edit().putInt("uiTheme263",i).apply();recreate();}));
        uiRow(mcard,"Help and guide","",()->sheet("Help and guide","Tap the center Record button to start. Pause and Stop stay clear on the recording screen and in the notification.\n\nFiles holds your recordings. Advanced holds Custom, background reliability, temperature and diagnostics."));
        uiRow(mcard,"Privacy policy","",()->sheet("Privacy policy","Recordings stay on your device in Movies / 1MB Recorder. The app has no network permission. Protected content may appear blank."));
        uiRow(mcard,"Compress with Femilaa","",this::openFemilaa);
        uiRow(mcard,"Rate app","",this::rateApp);
        uiRow(mcard,"About Hakunaa Labs","v0.2.64",()->sheet("1MB Recorder","Version 0.2.64  ·  Hakunaa Labs\n\nRecordings stay on your device. Pause or stop from the notification."));
    }
    void paintFilters(LinearLayout chips){
        for(int i=0;i<chips.getChildCount();i++){TextView t=(TextView)chips.getChildAt(i);
            t.setTextColor(i==fileFilter?0xffffffff:WHITE);if(i==fileFilter)t.setBackground(gradient(0xffe83ae0,0xffff4d5e,24));else{GradientDrawable fg=shape(PANEL,24);fg.setStroke(Math.max(1,d(1)),LIGHT);t.setBackground(fg);}LinearLayout.LayoutParams flp=(LinearLayout.LayoutParams)t.getLayoutParams();flp.rightMargin=i<2?d(8):0;t.setLayoutParams(flp);}
    }
    void buildBottomNav(FrameLayout wrapper){
        LinearLayout bar=new LinearLayout(this);bar.setOrientation(LinearLayout.HORIZONTAL);bar.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg2=shape(PANEL,28);bg2.setStroke(Math.max(1,d(1)),LIGHT);bar.setBackground(bg2);bar.setPadding(d(6),d(6),d(6),d(8));bar.setElevation(d(8));
        FrameLayout.LayoutParams blp=new FrameLayout.LayoutParams(-1,d(76),Gravity.BOTTOM);wrapper.addView(bar,blp);
        String[] labels={"Home","Files","Record","Advanced","Profile"};
        int[] kinds={HOME,FOLDER,RECORD,TUNE,PROFILE};
        for(int i=0;i<5;i++){
            final int n=i;
            LinearLayout item=box(true);item.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);bar.addView(item,lp);
            if(i==2){space(item,1);}
            else{
                Art ic=add(item,new Art(this,kinds[i],WHITE),26,26);ic.setPadding(d(2),d(2),d(2),d(2));
                TextView lb=put(item,center(labels[i],11,SUB,true),-1,-2,3,0);
                int idx=i<2?i:i-1;navItems[idx]=item;navIcons[idx]=ic;navLabels[idx]=lb;
                item.setContentDescription(labels[i]);click(item,v->showPage(idx));
            }
        }
        LinearLayout center=box(true);center.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams clp=new FrameLayout.LayoutParams(d(92),d(104),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        clp.bottomMargin=d(18);wrapper.addView(center,clp);
        centerRecord=add(center,new Art(this,RECORD,RED),76,76);
        centerRecord.setContentDescription("Start recording");centerRecord.setFocusable(true);
        centerRecord.setOnClickListener(v->tap());
        centerLabel=put(center,center("Record",11,RED,true),-1,-2,1,0);
    }
    void showPage(int n){
        page=n;
        for(int i=0;i<4;i++)if(pages[i]!=null)pages[i].setVisibility(i==n?View.VISIBLE:View.GONE);
        for(int i=0;i<4;i++){if(navLabels[i]!=null){navLabels[i].setTextColor(i==n?RED:SUB);navIcons[i].setAlpha(i==n?1f:.55f);navItems[i].setSelected(i==n);navItems[i].setBackground(i==n?shape(softRed(),20):null);}}
        if(n==1)loadClips();
        updateStorageLabels();updateProfileStats();
    }
    @Override public void onBackPressed(){if(page!=0)showPage(0);else super.onBackPressed();}
    void syncCenterRecord(RecorderService s){
        if(centerRecord==null)return;
        centerRecord.state=record.state;centerRecord.number=record.number;centerRecord.progress=record.progress;
        centerRecord.setEnabled(record.isEnabled());
        centerRecord.setContentDescription(record.getContentDescription());
        if(centerLabel!=null)centerLabel.setText(s==null?"Record":s.stopping?"Saving":"Stop");
        centerRecord.invalidate();
    }
    void updateStorageLabels(){
        try{
            android.os.StatFs fs=new android.os.StatFs(getExternalFilesDir(null)==null?getFilesDir().getAbsolutePath():getExternalFilesDir(null).getAbsolutePath());
            long total=fs.getTotalBytes(),free=fs.getAvailableBytes(),used=Math.max(0,total-free);
            String label=String.format(Locale.US,"%.1f / %.0f GB",used/1e9,total/1e9);
            if(storageValue!=null)setLabel(storageValue,label);
            if(filesStorage!=null)setLabel(filesStorage,label);
        }catch(RuntimeException ignored){}
        if(backgroundValue!=null)try{setLabel(backgroundValue,BatteryReliability.read(this).summary());}catch(RuntimeException ignored){}
    }
    void updateProfileStats(){
        if(profileStats==null)return;
        long bytes=0;for(ClipStore.Clip c:gallery.rows)bytes+=c.bytes;
        profileStats.setText("Recordings "+gallery.total+"   ·   Shown "+String.format(Locale.US,"%.1f MB",bytes/1e6));
    }
    void openFemilaa(){
        try{
            Intent launch=getPackageManager().getLaunchIntentForPackage("com.femilaa.app");
            if(launch!=null){startActivity(launch);return;}
        }catch(RuntimeException ignored){}
        try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("market://details?id=com.femilaa.app")));}
        catch(RuntimeException e){
            try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://play.google.com/store/apps/details?id=com.femilaa.app")));}
            catch(RuntimeException e2){notice("Open Play Store and search Femilaa.");}
        }
    }
    void rateApp(){
        try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("market://details?id="+getPackageName())));}
        catch(RuntimeException e){notice("Rating opens after Play Store release.");}
    }
}
