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
    static final int BG=0xff0d1016, PANEL=0xff191d26, LIGHT=0xff272d39, WHITE=0xfff7f8fa,
            SUB=0xffa8b1c1, DIM=0xff828c9f, RED=0xffff7466, GREEN=0xff74dfbe;
    Settings settings;
    Screen screen;
    ScrollView scroll;
    LinearLayout root,historyBox,setup,actions,clipList;
    TextView heading,hint,banner,status,pause,videoValue,audioValue,historyTitle;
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
        public void run(){if(active){refresh(); ui.postDelayed(this,350);}}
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
        LinearLayout header=add(root,box(false),-1,52);
        icon(header,LOGO,WHITE,26);space(header,10);
        TextView title=put(header,text("1MB Recorder",21,WHITE,true),0,-2,0,1);
        title.setLetterSpacing(-.025f);
        settingsButton=icon(header,TUNE,WHITE,46);
        settingsButton.setBackground(shape(PANEL,23));settingsButton.setPadding(d(12),0,d(12),0);
        settingsButton.setContentDescription("Recording settings");click(settingsButton,v->settingsSheet());
        status=put(root,center("Ready",12,GREEN,true),-2,26,13,0);
        status.setPadding(d(13),0,d(13),0);status.setBackground(shape(0xff142e2b,20));
        record=put(root,new Art(this,RECORD,RED),184,184,4,0);
        record.setContentDescription("Start recording");record.setFocusable(true);record.setOnClickListener(v->tap());
        heading=put(root,center("Tap to record",24,WHITE,true),-1,-2,0,0);
        heading.setLetterSpacing(-.025f);
        hint=put(root,center("",13,SUB,false),-1,-2,7,0);
        banner=put(root,center("",13,GREEN,false),-1,-2,12,0);
        banner.setPadding(d(10),d(10),d(10),d(10));banner.setBackground(shape(PANEL,12));
        banner.setVisibility(View.GONE);
        click(banner,v->{
            if(RecorderService.message.startsWith("Saved"))report();
            else {RecorderService.message="";banner.setVisibility(View.GONE);}
        });
        actions=put(root,box(false),-1,50,20,0);
        pause=put(actions,center("Pause",16,WHITE,true),0,-1,0,1);pause.setBackground(shape(LIGHT,15));
        click(pause,v->{RecorderService s=RecorderService.current;if(s!=null)s.pause(!s.paused);});
        space(actions,12);
        TextView stop=put(actions,center("Stop",16,RED,true),0,-1,0,1);stop.setBackground(shape(0xff381f24,15));
        click(stop,v->tap());actions.setVisibility(View.GONE);
        setup=put(root,box(true),-1,-2,22,0);
        LinearLayout modes=add(setup,box(false),-1,50);
        modes.setBackground(shape(PANEL,16));modes.setPadding(d(4),d(4),d(4),d(4));
        for(int i=0;i<4;i++){
            final int index=i;
            TextView tab=put(modes,center(MODES[i],13,SUB,true),0,-1,0,1);
            tabs[i]=tab;click(tab,v->{settings.preset(index);changed();if(index==CUSTOM)settingsSheet();});
        }
        LinearLayout card=put(setup,box(true),-1,-2,12,0);card.setBackground(shape(PANEL,20));
        LinearLayout vr=add(card,box(false),-1,62);
        space(vr,16);icon(vr,VIDEO,RED,22);space(vr,12);
        put(vr,text("Video",15,WHITE,true),0,-2,0,1);
        videoValue=add(vr,text("",13,SUB,false),-2,-2);space(vr,5);icon(vr,ARROW,DIM,20);space(vr,12);
        click(vr,v->settingsSheet());line(card);
        LinearLayout ar=add(card,box(false),-1,62);
        space(ar,16);audioIcon=icon(ar,SOUND,RED,22);space(ar,12);
        put(ar,text("Audio",15,WHITE,true),0,-2,0,1);
        audioValue=add(ar,text("",13,SUB,false),-2,-2);space(ar,5);icon(ar,ARROW,DIM,20);space(ar,12);
        click(ar,v->soundSheet());
        historyBox=put(root,box(true),-1,-2,16,0);
        LinearLayout recent=add(historyBox,box(false),-1,46);
        historyTitle=put(recent,text("Recordings",18,WHITE,true),0,-2,0,1);
        TextView more=add(recent,center("View all",13,RED,true),78,44);
        click(more,v->{showAll=!showAll;more.setText(showAll?"Show less":"View all");renderClips();});
        more.setTag("more");
        clipList=add(historyBox,box(true),-1,-2);
        TextView footer=put(root,center("Saved on this device  ·  Movies / 1MB Recorder",12,DIM,false),-1,-2,19,0);
        setContentView(wrapper);
        changed();refresh();renderClips();
    }
    int target(){
        int wanted=Profiles.requested(this,settings,screen);
        return Math.min(screen.hz,wanted==0?screen.hz:wanted);
    }
    int targetSide(){
        int max=(settings.mode==AUTO && prefs(this).getBoolean(screen.key(settings),false))?640:settings.side;
        return Math.min(max,Math.min(screen.width,screen.height));
    }
    void changed(){
        lastScreen="";
        settings.save(this);
        for(int i=0;i<4;i++) {
            boolean picked=i==settings.mode;
            tabs[i].setTextColor(picked?WHITE:SUB);
            tabs[i].setBackground(shape(picked?0xff383f4c:Color.TRANSPARENT,13));
            tabs[i].setSelected(picked);
        }
        videoValue.setText(getString(R.string.summary,targetSide(),target()));
        audioValue.setText(SOUNDS[settings.audio]);
        refresh();
    }
    void refresh(){
        RecorderService s=RecorderService.current;
        if(lastFinished!=RecorderService.finished){lastFinished=RecorderService.finished;if(active)loadClips();}
        if(waiting>0 && SystemClock.elapsedRealtime()-waiting>5000)waiting=0;
        if(s!=null)waiting=0;
        String key=s==null?("idle"+waiting+RecorderService.message+screen.hz):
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
        banner.setText(msg);banner.setTextColor(msg.startsWith("Saved")?GREEN:SUB);
        if(idle){
            if(waiting==0)minimize=false;
            record.state=0; record.setContentDescription("Start recording");
            status.setText(R.string.ready);status.setTextColor(GREEN);status.setBackground(shape(0xff142e2b,20));
            heading.setText(waiting>0?"Starting…":"Tap to record");
            String hintText=settings.delay==0?"No countdown":settings.delay+"s countdown";
            hint.setText(getString(R.string.countdown_summary,hintText,screen.hz));
            videoValue.setText(getString(R.string.summary,targetSide(),target()));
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
        record.invalidate();
    }
    @Override protected void onResume(){
        super.onResume();active=true;
        screen=new Screen(this);
        if(granted!=null)launch();
        ui.removeCallbacks(tick);ui.post(tick);loadClips();
    }
    @Override protected void onPause(){active=false;ui.removeCallbacks(tick);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle out){
        out.putBoolean("request",requesting);out.putBoolean("notif",shownNotif);super.onSaveInstanceState(out);
    }
    @Override protected void onDestroy(){ui.removeCallbacksAndMessages(null);io.shutdownNow();if(panel!=null)panel.dismiss();super.onDestroy();}
    boolean allowed(String permission){return checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
    void tap(){
        RecorderService s=RecorderService.current;
        if(s!=null){s.requestStop();return;}
        if(requesting || waiting!=0)return;
        requesting=true;ask();
    }
    void ask(){
        List<String> need=new ArrayList<>();
        if(settings.audio!=0 && !allowed(Manifest.permission.RECORD_AUDIO))need.add(Manifest.permission.RECORD_AUDIO);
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
        if(Build.VERSION.SDK_INT<=28 && !allowed(Manifest.permission.WRITE_EXTERNAL_STORAGE)){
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
        try{if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}
        catch(RuntimeException e){waiting=0;minimize=false;notice("Unable to start. Keep the recorder open and try again.");}
    }

    LinearLayout sheet(String title,String detail) {
        if(panel!=null)panel.dismiss();
        panel=new Dialog(this,android.R.style.Theme_Material_Dialog_NoActionBar);
        Dialog dlg=panel;
        ScrollView list=new ScrollView(this);
        LinearLayout content=box(true);
        content.setPadding(d(20),d(13),d(20),d(24));list.addView(content);
        View handle=add(content,new View(this),34,4);handle.setBackground(shape(0xff505866,3));
        LinearLayout bar=put(content,box(false),-1,50,6,0);
        put(bar,text(title,21,WHITE,true),0,-2,0,1);
        Art close=icon(bar,CLOSE,SUB,44);close.setPadding(d(11),0,d(11),0);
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
        LinearLayout row=add(panel,box(false),-1,58);
        put(row,text(label,15,WHITE,true),0,-2,0,1);
        add(row,text(value,14,SUB,false),-2,-2);space(row,6);icon(row,ARROW,SUB,20);
        click(row,v->choose.run());line(panel);
    }
    interface Select {void select(int i);}
    void picker(String title,String detail,String[] options,int selected,Select chosen){
        LinearLayout content=sheet(title,detail);
        for(int i=0;i<options.length;i++){
            final int n=i;
            LinearLayout row=add(content,box(false),-1,55);
            put(row,text(options[i],16,selected==i?RED:WHITE,true),0,-2,0,1);
            if(selected==i)icon(row,CHECK,RED,22);
            click(row,v->{panel.dismiss();chosen.select(n);changed();});
            if(i+1<options.length)line(content);
        }
    }
    static int indexOf(int[] list,int value){
        for(int i=0;i<list.length;i++)if(list[i]==value)return i;
        return -1;
    }
    void settingsSheet(){
        LinearLayout content=sheet("Recording settings","Higher frame rates need more power. The recorder can lower resolution to keep motion smooth.");
        option(content,"Resolution",settings.side+"p",()->{
            int count=1;
            while(count<SIZES.length && SIZES[count]<=Math.min(screen.width,screen.height))count++;
            String[] labels=new String[count];
            for(int i=0;i<count;i++)labels[i]=SIZES[i]+"p";
            picker("Resolution","The short edge is scaled to fit the screen.",labels,indexOf(SIZES,settings.side),
                    i->{settings.side=SIZES[i];settings.mode=CUSTOM;settingsSheet();});
        });
        option(content,"Frame rate",settings.fps==0?"Display max":settings.fps+" fps",()->{
            String[] labels=new String[RATES.length];
            for(int i=0;i<RATES.length;i++)labels[i]=RATES[i]==0?"Display maximum":RATES[i]+" fps";
            picker("Target frame rate","This display currently runs at "+screen.hz+" Hz. The active screen and encoder limit the actual rate.",
                    labels,indexOf(RATES,settings.fps),i->{settings.fps=RATES[i];settings.mode=CUSTOM;settingsSheet();});
        });
        option(content,"Video codec",CODECS[settings.codec],()->picker("Preferred codec",
                "H.264 works with most players. HEVC can save space. A supported hardware codec takes priority.",
                CODECS,settings.codec,i->{settings.codec=i;settings.mode=CUSTOM;settingsSheet();}));
        option(content,"Countdown",settings.delay==0?"Off":settings.delay+" seconds",()->{
            int[] delays={0,3,5,10};
            picker("Countdown","Time to switch apps after granting permission.",new String[]{"Off","3 seconds","5 seconds","10 seconds"},
                    indexOf(delays,settings.delay),i->{settings.delay=delays[i];settingsSheet();});
        });
        option(content,"Sound",SOUNDS[settings.audio],this::soundSheet);
        if(!prefs(this).getString("report","").isEmpty())option(content,"Last session","Details",this::report);
        option(content,"About","v0.2.22",()->sheet("1MB Recorder",
                "Version 0.2.22   ·   Hakunaa Labs\n\nRecordings are stored on your device in Movies / 1MB Recorder. The app has no network permission.\n\nUse the notification or reopen the recorder to pause or stop. Keep the same orientation for best framing. Protected content may appear blank.\n\nAuto starts at 720p and 60 fps and can reuse a higher rate after two smooth sessions. Smooth targets the display rate. Quality prioritizes detail at up to 1080p. Custom lets you choose your own targets."));
    }
    void soundSheet(){
        String[] options=Build.VERSION.SDK_INT>=29?SOUNDS:new String[]{"Off","Microphone"};
        picker("Audio source",Build.VERSION.SDK_INT>=29?
                "Only apps that allow audio capture can be recorded. Use headphones when combining device audio and microphone.":
                "Device audio capture needs Android 10 or newer.",options,settings.audio,i->settings.audio=i);
    }
    void report(){
        sheet("Last session",prefs(this).getString("report","No recorded session yet."));
    }
    void loadClips(){
        if(io.isShutdown())return;
        int id=++loadVersion;
        io.execute(()->{
            try{
                List<ClipStore.Clip> found=ClipStore.recent(getApplicationContext());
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
            options.setContentDescription("Recording options");click(options,v->clipSheet(clip));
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
        if(clip.name.equals(prefs(this).getString("lastName","")))option(content,"Session details","",this::report);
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
