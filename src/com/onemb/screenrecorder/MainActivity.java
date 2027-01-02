package com.onemb.screenrecorder;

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
import static com.onemb.screenrecorder.Art.*;
import static com.onemb.screenrecorder.Profiles.*;

public final class MainActivity extends Activity {
    static final int BG=0xff0b0e14, PANEL=0xff181d27, LIGHT=0xff2a3240, WHITE=0xfff7f8fa,
            SUB=0xffb2bccd, DIM=0xff929eb2, RED=0xffff8070, GREEN=0xff79e6c7;
    Settings settings;
    EncoderTune tuning;
    EncoderTune customProbe;

    Screen screen;
    ScrollView scroll;
    LinearLayout root,historyBox,setup,actions,clipList,homePage,recordingsFooter,headerRow;
    ScrollView galleryScroll;
    TextView galleryBytes,galleryCount,galleryFree,galleryUsed,galleryCapacity;
    EditText gallerySearch;String galleryQuery="";int galleryFilter275;
    final Runnable galleryReload284=this::loadClips;
    final TextView[] galleryChips=new TextView[3];
    StorageBar272 storageBar;
    android.net.Uri exportSource;
    static final int SAVE_AS_272=272;
    boolean galleryOpen,galleryLoading;
    Object galleryBack;
    LinearLayout customRow,modePrimary,modeSecondary,settingsCard,audioRow,countdownRow;
    FrameLayout videosButton289,compressButton101;float shine289;long shineStart289;
    final Runnable shineTick289=new Runnable(){public void run(){
        if(!active||videosButton289==null||RecorderService.current!=null||waiting!=0||requesting)return;
        long t=(SystemClock.elapsedRealtime()-shineStart289)%5200;
        shine289=t<1400?t/1400f:-1f;videosButton289.invalidate();
        if(compressButton101!=null)compressButton101.invalidate();
        ui.postDelayed(this,shine289>=0?33:250);
    }};
    void shine289(boolean on){ui.removeCallbacks(shineTick289);shine289=-1;
        if(videosButton289!=null)videosButton289.invalidate();
        if(compressButton101!=null)compressButton101.invalidate();
        if(on&&active&&RecorderService.current==null&&waiting==0&&!requesting){
            shineStart289=SystemClock.elapsedRealtime();ui.post(shineTick289);}}

    TextView countdownValue;
    TextView protection,heading,hint,status,pause,audioValue,historyTitle,modeNote;
    final TextView[] tabs=new TextView[4];
    final LinearLayout[] tabCells=new LinearLayout[4];
    final Art[] tabIcons=new Art[4];
    Art record,audioIcon,settingsButton;
    Dialog panel,batteryPanel;
    TextView batteryDetails,batteryGuidance;
    int lastFinished=-1,loadVersion;
    String lastScreen="";
    boolean active,requesting,minimize,shownNotif;
    String highlightName276="";
    long waiting;
    Intent granted;
    ClipStore.Page gallery=new ClipStore.Page();
    int galleryPage;
    CancellationSignal clipQuery;
    final ExecutorService clipIo=Executors.newSingleThreadExecutor();
    final ThreadPoolExecutor thumbnailIo=new ThreadPoolExecutor(0,1,10,TimeUnit.SECONDS,new LinkedBlockingQueue<Runnable>());
    final android.util.LruCache<String,GalleryMedia272.Info> mediaCache=new android.util.LruCache<String,GalleryMedia272.Info>(3*1024*1024){
        @Override protected int sizeOf(String key,GalleryMedia272.Info info){return info.image==null?128:128+info.image.getAllocationByteCount();}
    };
    CancellationSignal thumbSignal;
    Future<?> thumbTask;
    int thumbGeneration;

    final Handler ui=new Handler(Looper.getMainLooper());
    final ExecutorService io=Executors.newSingleThreadExecutor();
    final Runnable tick=new Runnable(){
        public void run(){
            if(!active)return;
            refresh();checkDevice();refreshDisplayStatus();
            RecorderService svc=RecorderService.current;
            ui.postDelayed(this,svc==null && waiting==0?1000:svc!=null&&!svc.running&&!svc.stopping?50:350);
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
    ImageView appIcon(LinearLayout parent,int size){
        // v0.2.99 (Alien): every in-app app-icon place uses the exact
        // final v0.2.98 centre icon resource, not the old drawn LOGO.
        ImageView v=new ImageView(this);
        v.setImageResource(R.drawable.app_icon);
        v.setScaleType(ImageView.ScaleType.FIT_XY);
        v.setContentDescription("1MB Screen Recorder icon");
        v.setClipToOutline(true);
        v.setOutlineProvider(new ViewOutlineProvider(){
            @Override public void getOutline(View view,Outline outline){
                outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),d(size*.22f));
            }
        });
        return add(parent,v,size,size);
    }
    ImageView femilaaLogo(LinearLayout parent,int size){
        // v0.2.104 (Alien): exact Femilaa final logo artwork, derived
        // only by resizing/encoding the supplied 512px source.
        ImageView v=new ImageView(this);
        v.setImageResource(R.drawable.femilaa_logo);
        v.setScaleType(ImageView.ScaleType.FIT_XY);
        v.setContentDescription("Femilaa logo");
        v.setClipToOutline(true);
        v.setOutlineProvider(new ViewOutlineProvider(){
            @Override public void getOutline(View view,Outline outline){
                outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),d(size*.22f));
            }
        });
        return add(parent,v,size,size);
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
        boolean legacyRate=Profiles.legacyRateNotice944(this);
        settings=new Settings(this);
        // v0.2.108 (Alien): a fresh app open always starts in Auto; the
        // last-used mode is not restored. Only a fresh launch (no saved
        // state) resets, so rotation/recreate keeps the selected mode,
        // and an ongoing recording or late save is never disturbed.
        // Custom values are preserved in manual.* before preset(AUTO)
        // clears side/fps/codec, so tapping Custom restores them exact.
        // changed() below saves mode935=AUTO, so RecorderService (which
        // reloads Settings from prefs) also records in Auto.
        if(b==null&&RecorderService.current==null&&!RecorderService.savingLate()
                &&settings.mode!=AUTO){
            if(settings.mode==CUSTOM)prefs(this).edit()
                    .putInt("manual.side",settings.side)
                    .putInt("manual.fps",settings.fps)
                    .putInt("manual.codec",settings.codec).apply();
            settings.preset(AUTO);
        }
        screen=new Screen(this);
        if(b!=null){String from=b.getString("exportSource272");if(from!=null)exportSource=android.net.Uri.parse(from);requesting=b.getBoolean("request");shownNotif=b.getBoolean("notif");lightOnce=requesting&&b.getBoolean("lightOnce227");criticalOnce=lightOnce&&b.getBoolean("critical232");compatibleOnce256=requesting&&b.getBoolean("compatibleOnce256");}
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        FrameLayout wrapper=new FrameLayout(this);wrapper.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=30)wrapper.setOnApplyWindowInsetsListener((v,insets)->{
            Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom);return insets;
        });
        // A fixed footer and a single compact home page. Only exceptionally
        // short viewports / large accessibility text may scroll to avoid clipping.
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(
                getResources().getConfiguration().screenWidthDp>620?d(600):-1,-1,Gravity.CENTER_HORIZONTAL);
        homePage=box(true);wrapper.addView(homePage,lp);
        scroll=new ScrollView(this){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                if(record==null||MeasureSpec.getMode(heightSpec)==MeasureSpec.UNSPECIFIED){super.onMeasure(widthSpec,heightSpec);return;}
                int available=MeasureSpec.getSize(heightSpec);
                float density=getResources().getDisplayMetrics().density;
                int densityDp=Math.round(available/density);
                boolean idle=RecorderService.current==null;
                if(modeNote!=null){
                    int visibility=HomeScreen271.showModeNote(densityDp,settings.mode==CUSTOM)?View.VISIBLE:View.GONE;
                    if(modeNote.getVisibility()!=visibility){modeNote.setVisibility(visibility);root.forceLayout();}
                }
                int width=Math.max(d(HomeScreen271.MIN_RECORD),MeasureSpec.getSize(widthSpec)-d(40));
                int preferred=Math.min(width,d(idle?HomeScreen271.recordSize(densityDp,settings.mode==CUSTOM):176));
                // First measure the real content at its compact minimum, not
                // the artificially stretched fillViewport height.
                homeBase(preferred);
                super.onMeasure(widthSpec,heightSpec);
                int budget=getMeasuredHeight()-homeUsed();
                if(!idle){
                    if(budget<0&&preferred>d(HomeScreen271.MIN_RECORD)){
                        homeSquare(Math.max(d(HomeScreen271.MIN_RECORD),preferred+budget));
                        super.onMeasure(widthSpec,heightSpec);
                    }
                    return;
                }
                if(budget<0){
                    int fit=Math.max(d(HomeScreen271.MIN_RECORD),preferred+budget);
                    if(fit<preferred){homeSquare(fit);super.onMeasure(widthSpec,heightSpec);}
                    // Text or warnings which cannot fit even at the safe minimum
                    // retain the accessibility scroll fallback.
                    return;
                }
                if(budget==0)return;
                int recordCap=Math.max(0,Math.min(width,d(HomeLayout272.MAX_RECORD_DP))-preferred);
                int[] caps={recordCap,d(20),d(20),d(12),modeSecondary==null?0:d(12),
                        d(11),d(6),d(8),d(6),d(6),0}; // v0.2.92 temp gap tiny remove
                int[] extra=HomeLayout272.distribute(budget,caps,new int[]{1,3,3,2,2,2,2,1,2,2,1});
                int allocated=0;for(int n:extra)allocated+=n;
                int rest=budget-allocated;
                // Useful area first: a larger capture control, taller tap rows,
                // and breathable card spacing. On very tall screens only the
                // residual is balanced around the content instead of below it.
                homeSquare(preferred+extra[0]);
                homeHeight(audioRow,audioRow.getMeasuredHeight()+extra[1]);
                homeHeight(countdownRow,countdownRow.getMeasuredHeight()+extra[2]);
                homeHeight(modePrimary,d(62)+extra[3]);
                if(modeSecondary!=null)homeHeight(modeSecondary,d(62)+extra[4]);
                homeTop(deviceLine,0);
                homeTop(displayLine,d(3)+extra[6]);
                homeTop(status,d(2)+extra[7]+HomeLayout272.remainingPart(rest,0,5));
                homeTop(setup,d(14)+extra[8]+HomeLayout272.remainingPart(rest,1,5));
                homeTop(modePrimary,d(12)+HomeLayout272.remainingPart(rest,2,5));
                homeTop(settingsCard,d(12)+extra[9]+HomeLayout272.remainingPart(rest,3,5));
                homeHeight(protection,protection.getMeasuredHeight()+extra[10]);
                homeBottom(protection,HomeLayout272.remainingPart(rest,4,5));
                super.onMeasure(widthSpec,heightSpec);
                // A measured adjustment never hides a control if a font/layout
                // rounding edge consumes an unexpected extra pixel.
                int overflow=homeUsed()-getMeasuredHeight();
                if(overflow>0&&record.getLayoutParams().height>d(HomeScreen271.MIN_RECORD)){
                    homeSquare(Math.max(d(HomeScreen271.MIN_RECORD),record.getLayoutParams().height-overflow));
                    super.onMeasure(widthSpec,heightSpec);
                }
            }
        };
        scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        put(homePage,scroll,-1,0,0,1);
        root=box(true);root.setPadding(d(20),d(4),d(20),d(6));scroll.addView(root);
        LinearLayout header=row(root,50);headerRow=header;
        appIcon(header,26);space(header,10);
        
        LinearLayout brand=put(header,box(true),0,-2,0,1);
        TextView title=add(brand,text("1MB Screen Recorder",21,WHITE,true),-1,-2);
        title.setSingleLine(true); // v0.2.111 longer name: shrink, never cut
        if(android.os.Build.VERSION.SDK_INT>=26)
            title.setAutoSizeTextTypeUniformWithConfiguration(15,21,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        title.setLetterSpacing(-.025f);
        settingsButton=icon(header,PROFILE,WHITE,48);
        GradientDrawable profileShape=shape(PANEL,24);profileShape.setStroke(d(1),0xff374353);
        settingsButton.setBackground(profileShape);settingsButton.setPadding(d(11),0,d(11),0);
        settingsButton.setContentDescription("Profile");click(settingsButton,v->profileSheet());
        status=put(root,center("Ready",12,GREEN,true),-2,-2,2,0);
        status.setMinHeight(d(24));
        status.setPadding(d(13),0,d(13),0);status.setBackground(shape(0xff142e2b,20));
        int diameter=HomeScreen271.recordSize(getResources().getConfiguration().screenHeightDp,settings.mode==CUSTOM);
        record=put(root,new Art(this,RECORD,RED),diameter,diameter,0,0);
        record.setContentDescription("Start recording");record.setFocusable(true);record.setOnClickListener(v->tap());
        heading=put(root,center("Tap to record",22,WHITE,true),-1,-2,2,0); // v0.2.92 tiny gap below record button (Alien)
        heading.setLetterSpacing(-.025f);heading.setFontFeatureSettings("tnum");
        hint=put(root,center("",12,SUB,false),-1,-2,4,0);
        // v0.2.82 (Alien): no warning/result banner above the temp box;
        // Home stays clean. Errors surface once as a toast (refresh()).
        actions=put(root,box(false),-1,50,20,0);
        pause=put(actions,center("Pause",16,WHITE,true),0,-1,0,1);pause.setBackground(shape(LIGHT,15));
        click(pause,v->{RecorderService s=RecorderService.current;if(s!=null)s.pause(!s.paused);});
        space(actions,12);
        TextView stop=put(actions,center("Stop",16,RED,true),0,-1,0,1);stop.setBackground(shape(0xff381f24,15));
        click(stop,v->tap());actions.setVisibility(View.GONE);
        setup=put(root,box(true),-1,-2,14,0);
        createDeviceCard();
        boolean twoRows=getResources().getConfiguration().fontScale>1.16f ||
                getResources().getConfiguration().screenWidthDp<345;
        // v0.2.92 (Alien): old mode bar + icons above text (sparkle/
        // diamond/flame/sliders), perfect padding: uniform 4dp inset on
        // every side, selected radius 14 = outer 18 - inset 4, so the
        // selected pill matches the bar exactly with no mismatch.
        LinearLayout modes=put(setup,box(false),-1,62,12,0);modePrimary=modes;
        GradientDrawable modeShape=shape(PANEL,18);modeShape.setStroke(d(1),0xff2b3444);
        modes.setBackground(modeShape);modes.setPadding(d(4),d(4),d(4),d(4));
        int[] modeIcons={SPARKLE,DIAMOND,FLAME,TUNE};
        for(int i=0;i<4;i++){
            final int index=i;
            if(twoRows && i==2) {
                modes=put(setup,box(false),-1,62,4,0);modeSecondary=modes;
                GradientDrawable modeShape2=shape(PANEL,18);modeShape2.setStroke(d(1),0xff2b3444);
                modes.setBackground(modeShape2);modes.setPadding(d(4),d(4),d(4),d(4));
            }
            LinearLayout cell=put(modes,box(true),0,-1,0,1);
            cell.setGravity(Gravity.CENTER);
            Art tabIcon=add(cell,new Art(this,modeIcons[i],0xffdbe3ef),20,20); // v0.2.94 unselected bright visible
            TextView tab=put(cell,center(MODES[i],13,0xffdbe3ef,true),-1,-2,2,0);
            cell.setContentDescription(MODES[i]+" mode");
            tabs[i]=tab;tabCells[i]=cell;tabIcons[i]=tabIcon;click(cell,v->{
                if(index==CUSTOM){selectCustom();return;}
                if(settings.mode!=index){settings.preset(index);changed();}
            });
        }
        modeNote=put(setup,center("",12,SUB,false),-1,-2,5,0);
        modeNote.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout card=put(setup,box(true),-1,-2,12,0);settingsCard=card;
        GradientDrawable cardShape=shape(PANEL,20);cardShape.setStroke(d(1),0xff2b3444);card.setBackground(cardShape);
        customRow=add(card,box(false),-1,-2);
        customRow.setPadding(d(4),0,d(4),0);
        addField(0);addField(1);addField(2);
        LinearLayout ar=row(card,48);audioRow=ar;
        space(ar,16);audioIcon=icon(ar,SOUND,RED,22);space(ar,12);
        put(ar,text("Audio",15,WHITE,true),0,-2,0,1);
        audioValue=value(ar);space(ar,5);icon(ar,ARROW,DIM,20);space(ar,12);
        click(ar,v->soundSheet());line(card);
        LinearLayout cr=row(card,48);countdownRow=cr;
        space(cr,16);icon(cr,TIMER,RED,22);space(cr,12);
        put(cr,text("Countdown",15,WHITE,true),0,-2,0,1);
        countdownValue=value(cr);space(cr,5);icon(cr,ARROW,DIM,20);space(cr,12);
        click(cr,v->countdownSheet());
        // v0.2.76: Crash Recovery text removed from Home (Alien). It stays
        // in Settings. The hidden view keeps layout/recovery code unchanged.
        protection=put(setup,center("",12,SUB,false),-2,-2,0,0);
        protection.setVisibility(View.GONE);
        recordingsFooter=add(homePage,box(false),-1,-2);
        // v0.2.100 (Alien): bottom content perfect lower in every
        // navigation mode. The wrapper already applies the measured
        // systemBars bottom inset (gesture pill / button bar), so the
        // old extra 34dp footer bottom double-counted it and left a
        // large dead gap. Fixed 12dp above the inset boundary instead:
        // buttons sit exactly 12dp above the navigation area in both
        // gesture and button modes, never overlapping or cut. On
        // API < 30 the system fits the window itself, same 12dp gap.
        recordingsFooter.setMinimumHeight(d(72));
        recordingsFooter.setGravity(Gravity.CENTER);
        recordingsFooter.setPadding(d(16),d(8),d(16),d(12));
        Art helpButton=icon(recordingsFooter,HEADSET,WHITE,52); // v0.2.107 unbroken headset Help icon
        GradientDrawable helpShape=shape(0xff202733,28);helpShape.setStroke(d(1),0xff374353);
        helpButton.setBackground(helpShape);helpButton.setPadding(d(13),0,d(13),0);
        helpButton.setContentDescription("Help and guide");click(helpButton,v->helpSheet());
        space(recordingsFooter,10);
        // v0.2.89 (Alien): Recorded Videos, text exact centre of the whole
        // button (icon/arrow overlay at edges), lite slow shine sweep with
        // a long pause; shine stops while recording/starting (shine289).
        FrameLayout videosButton=new FrameLayout(this){
            @Override protected void onDraw(Canvas canvas){
                super.onDraw(canvas);
                if(shine289<0)return;
                float w=getWidth(),h=getHeight(),x=-w*.35f+shine289*w*1.7f;
                Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                paint.setShader(new LinearGradient(x,0,x+w*.35f,h,
                    new int[]{0x00ffffff,0x14ffffff,0x00ffffff},null,Shader.TileMode.CLAMP));
                canvas.save();Path clip=new Path();
                clip.addRoundRect(new RectF(0,0,w,h),d(24),d(24),Path.Direction.CW);
                canvas.clipPath(clip);canvas.drawRect(0,0,w,h,paint);canvas.restore();
            }
        };
        videosButton289=videosButton;
        recordingsFooter.addView(videosButton,new LinearLayout.LayoutParams(0,d(52),1));
        GradientDrawable videoShape=shape(0xff202733,24);videoShape.setStroke(d(1),0xff374353);
        videosButton.setBackground(videoShape);
        Art videosIcon=new Art(this,FILES,WHITE);
        videosButton.addView(videosIcon,new FrameLayout.LayoutParams(d(20),d(20),Gravity.START|Gravity.CENTER_VERTICAL));
        ((FrameLayout.LayoutParams)videosIcon.getLayoutParams()).leftMargin=d(14);
        TextView videosLabel=center("Recorded Videos",15,WHITE,true);
        videosButton.addView(videosLabel,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        Art videosArrow=new Art(this,ARROW,SUB);
        videosButton.addView(videosArrow,new FrameLayout.LayoutParams(d(18),d(18),Gravity.END|Gravity.CENTER_VERTICAL));
        ((FrameLayout.LayoutParams)videosArrow.getLayoutParams()).rightMargin=d(10);
        videosButton.setContentDescription("Recorded Videos");click(videosButton,v->openVideos());
        space(recordingsFooter,10);
        Art gearButton=icon(recordingsFooter,GEAR,WHITE,52);
        GradientDrawable gearShape=shape(0xff202733,28);gearShape.setStroke(d(1),0xff374353);
        gearButton.setBackground(gearShape);gearButton.setPadding(d(13),0,d(13),0);
        gearButton.setContentDescription("Settings");click(gearButton,v->settingsSheet());
        createVideosPage(wrapper,lp.width);
        setContentView(wrapper);
        changed();refresh();renderClips();
        if(b!=null&&b.getBoolean("galleryOpen271")&&!requesting&&RecorderService.current==null){
            galleryFilter275=Math.max(0,Math.min(2,b.getInt("galleryFilter285")));
            gallerySearch.setText(b.getString("galleryText285",""));
            gallerySearch.setSelection(gallerySearch.length());
            paintGalleryChips();
            openVideos();galleryPage=Math.max(0,b.getInt("galleryPage271"));
        }
        if(legacyRate&&!prefs(this).getBoolean("rateNotice944",false)){
            prefs(this).edit().putBoolean("rateNotice944",true).apply();
            notice("Saved rates below 60 FPS are raised to 60. Review Custom or Advanced settings.");
        }
    }
    // Change only layout parameters during measurement. forceLayout marks
    // ancestors for the next measure without scheduling a requestLayout loop.
    void homeForce(View v){
        for(View node=v;node!=null&&node!=scroll;){
            node.forceLayout();ViewParent parent=node.getParent();
            node=parent instanceof View?(View)parent:null;
        }
    }
    void homeHeight(View v,int height){
        if(v==null)return;ViewGroup.LayoutParams p=v.getLayoutParams();
        if(p!=null&&p.height!=height){p.height=height;homeForce(v);}
    }
    void homeSquare(int size){
        if(record==null)return;ViewGroup.LayoutParams p=record.getLayoutParams();
        if(p.width!=size||p.height!=size){p.width=p.height=size;homeForce(record);}
    }
    void homeTop(View v,int top){
        if(v==null)return;LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)v.getLayoutParams();
        if(p.topMargin!=top){p.topMargin=top;homeForce(v);}
    }
    void homeBottom(View v,int bottom){
        if(v==null)return;LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)v.getLayoutParams();
        if(p.bottomMargin!=bottom){p.bottomMargin=bottom;homeForce(v);}
    }
    void homeBase(int preferred){
        homeSquare(preferred);homeHeight(audioRow,-2);homeHeight(countdownRow,-2);
        homeHeight(modePrimary,d(62));homeHeight(modeSecondary,d(62));homeTop(modePrimary,d(12));
        homeTop(deviceLine,0);homeTop(displayLine,d(3));homeTop(status,d(2));
        homeTop(setup,d(14));homeTop(settingsCard,d(12));homeHeight(protection,-2);homeTop(protection,d(8));homeBottom(protection,0);
    }
    int homeUsed(){
        if(root==null)return 0;int used=root.getPaddingTop()+root.getPaddingBottom();
        for(int i=0;i<root.getChildCount();i++){
            View child=root.getChildAt(i);if(child.getVisibility()==View.GONE)continue;
            LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)child.getLayoutParams();
            used+=child.getMeasuredHeight()+lp.topMargin+lp.bottomMargin;
        }
        return used;
    }
    int target(){
        int wanted=Profiles.requested(this,settings,screen);
        return settings.mode==CUSTOM&&settings.fps>0?settings.fps:Math.min(Profiles.rateCeiling(settings,screen),wanted==0?screen.maxHz:wanted);
    }
    int targetSide(){
        return Profiles.requestedSide(this,settings,screen);
    }
    LinearLayout deviceCard;
    TextView deviceLine,displayLine;
    String deviceWarningText="";
    Art deviceBadge;FrameLayout deviceBadgeBox;
    String decision="";
    DeviceStatus device;
    long lastRead,previewPressureAt;
    boolean reading;
    void createDeviceCard(){
        // v0.2.82 (Alien): warning/result pill above the temp box removed
        // entirely; the temp box sits directly under the estimate, clean.
        // Temp text must never cut: shorter long-case labels (below),
        // correct font sizes (v0.2.83: first line 15sp, second 14sp; was 14/16 which ellipsised
        // "Moderate thermal" and "120 Hz max" on Alien's phone), a
        // slightly smaller badge for text width, and bounded autosize
        // (API 26+) as the long-case/narrow-screen safety net.
        deviceCard=put(setup,box(false),-1,-2,0,0);
        deviceCard.setPadding(d(11),d(11),d(11),d(11));
        deviceBadgeBox=add(deviceCard,new FrameLayout(this),38,38);
        deviceBadgeBox.setBackground(shape(0x26ffca74,19));
        deviceBadge=new Art(this,THERMOMETER,0xffffca74);
        deviceBadgeBox.addView(deviceBadge,new FrameLayout.LayoutParams(d(22),d(22),Gravity.CENTER));
        space(deviceCard,12); // v0.2.88 (Alien): lite space after temp icon
        LinearLayout deviceTexts=put(deviceCard,box(true),0,-2,0,1);
        deviceTexts.setGravity(Gravity.CENTER_VERTICAL);
        deviceLine=add(deviceTexts,text("Device status",15,SUB,false),-1,-2);
        deviceLine.setSingleLine(true);
        deviceLine.setEllipsize(android.text.TextUtils.TruncateAt.END);
        displayLine=put(deviceTexts,text("Display \u00b7 Checking\u2026",14,0xffc3cfe0,true),-1,-2,3,0); // v0.2.92 lite reduce + gap lite reduce (Alien)
        displayLine.setSingleLine(true);
        displayLine.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if(android.os.Build.VERSION.SDK_INT>=26){
            deviceLine.setAutoSizeTextTypeUniformWithConfiguration(11,15,1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
            displayLine.setAutoSizeTextTypeUniformWithConfiguration(11,14,1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        }
        space(deviceCard,4);
        icon(deviceCard,INFO,SUB,19);
        GradientDrawable deviceShape=shape(PANEL,20);deviceShape.setStroke(d(1),0xff2b3444);
        deviceCard.setBackground(deviceShape);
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
        String title=s.thermal>=5?"Cooling required":s.thermal==4?"Critical heat":s.storage()?"Storage low":s.thermal>=3?"High heat":
            s.saver?"Battery saver":s.low?"Memory pressure":s.thermal==2?"Moderate heat":
            constrained?"Target limited":s.thermal==1?"Device warm":s.thermal<0?"Device status":settings.mode==CUSTOM?"Device status":"Device ready";
        String metrics=(s.temp==Integer.MIN_VALUE?"Device temperature unavailable   ·   ":"Device temperature "+s.battery()+"   ·   ")+
            (s.thermal<0?"Thermal N/A":s.heat()+" thermal");
        if(paintedCardColor!=color){
            paintedCardColor=color;
            deviceBadge.color=color;deviceBadge.invalidate();deviceLine.setText(""); // force span recolour
            deviceBadgeBox.setBackground(shape((color&0xffffff)|0x26000000,19));
            GradientDrawable g=shape(PANEL,20);g.setStroke(d(1),(color&0xffffff)|0x38000000);
            deviceCard.setBackground(g);
        }
        // First line exact approved format: status | temp · thermal.
        String tempPart=s.temp==Integer.MIN_VALUE?"Unavailable":s.battery();
        String thermalPart=s.thermal<0?"N/A":s.heat();
        String firstLine=title+" | "+tempPart+" · "+thermalPart;
        if(!firstLine.contentEquals(deviceLine.getText())){
            android.text.SpannableString span=new android.text.SpannableString(firstLine);
            int titleEnd=title.length();
            int tempStart=titleEnd+3;
            int tempEnd=tempStart+tempPart.length();
            span.setSpan(new android.text.style.ForegroundColorSpan(color),0,titleEnd,0);
            span.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),0,titleEnd,0);
            span.setSpan(new android.text.style.ForegroundColorSpan(DIM),titleEnd,tempStart,0);
            span.setSpan(new android.text.style.ForegroundColorSpan(WHITE),tempStart,tempEnd,0);
            span.setSpan(new android.text.style.ForegroundColorSpan(SUB),tempEnd,firstLine.length(),0);
            // v0.2.83 (Alien): thermal level (Light/Moderate/...) bold.
            span.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),tempEnd+3,firstLine.length(),0);
            deviceLine.setText(span);
        }
        deviceWarningText=warning; // v0.2.82: no pill; kept for a11y + device sheet
        refreshDisplayStatus();
        deviceCard.setContentDescription(title+". "+metrics+". "+displayLine.getText()+". "+warning+" Tap for device details.");
    }
    float liveRefresh(Screen display){
        try{return display.panel.getRefreshRate();}catch(RuntimeException unavailable){return Float.NaN;}
    }
    void refreshDisplayStatus(){
        if(!active||RecorderService.current!=null||waiting!=0||requesting||displayLine==null)return;
        String label=DisplayStatus948.label(liveRefresh(screen),screen.maxHz);
        if(!label.contentEquals(displayLine.getText())){
            displayLine.setText(label);
            deviceCard.setContentDescription(deviceLine.getText()+". "+label+
                    ". "+deviceWarningText+" Tap for device details.");
        }
    }
    TextView statRow(LinearLayout p,String label,String value){
        LinearLayout r=row(p,42);
        put(r,text(label,14,SUB,false),0,-2,0,1);
        TextView data=put(r,text(value,14,WHITE,true),0,-2,0,1);
        data.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        return data;
    }
    void deviceSheet(){
        if(device==null){notice("Checking device…");return;}
        DeviceStatus s=device;
        LinearLayout p=sheet("Device status","Snapshot at opening. Temperature is measured at the battery. Android reports thermal and memory pressure separately.");
        statRow(p,"Device temperature (battery sensor)",s.battery());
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
        customRow.setVisibility(settings.mode==CUSTOM?View.VISIBLE:View.GONE);
        if(settings.mode==CUSTOM){
            for(int i=0;i<fields.length;i++){
                String selected=label(screen,i,fieldValue(settings,i));fields[i].setText(selected);
                ((View)fields[i].getParent()).setContentDescription(FIELDS[i]+", "+selected);
            }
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
    String homeEstimate(){
        if(device!=null&&device.thermal>=3)return targetDescription();
        if(settings.mode==CUSTOM)return "Selected setup: "+targetSide()+"p · "+target()+" fps target ("+
                (settings.codec==0?"Auto codec":CODECS[settings.codec])+")";
        return HomeScreen271.estimate(targetDescription());
    }
    void changed(){
        lastScreen="";
        settings.save(this);
        scheduleSetup();
        preparePreset();
        for(int i=0;i<4;i++) {
            boolean picked=i==settings.mode;
            tabs[i].setTextColor(picked?0xff201414:0xffdbe3ef); // v0.2.94 bright unselected
            tabCells[i].setBackground(shape(picked?RED:Color.TRANSPARENT,14));
            tabCells[i].setSelected(picked);
            tabIcons[i].color=picked?0xff201414:0xffdbe3ef;tabIcons[i].invalidate();
        }
        updateCustomHome();
        countdownValue.setText(settings.delay==0?"Off":settings.delay+" seconds");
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
        // v0.2.79 flow (deep race fix): after a saved recording, land on
        // Recording Videos instead of Home. The pending flag now carries
        // a session token (RecorderService.finished count + process start
        // at launch). Root cause of "sometimes Videos, sometimes Home":
        // the flag used to be set after startForegroundService and the
        // branch trusted RecorderService.message alone, so a tick that
        // ran before the new service cleared the PREVIOUS recording's
        // "Saved ..." message opened Videos at launch and consumed the
        // flag; the real stop then landed on Home. Now nothing reacts
        // until finished actually changes after this launch, so a stale
        // message can never consume the flag. Cases:
        //  - saved (incl. late-save finishing later): open Videos, clear
        //    the flag only once the gallery is actually open (retry on
        //    later ticks if a sheet/tuning briefly blocks openVideos).
        //  - cancel/failure/crash message after finish: clear, stay Home.
        //  - late saving still running: wait, whatever the message says.
        //  - service never started/finished (same process, no finish for
        //    20s while idle): clear so it cannot hijack a later return.
        //  - process died since launch: the recording ended with that
        //    process; a Saved/empty message opens Videos (recovery done),
        //    an error/crash message stays on Home (toast, no banner).
        if(active&&s==null&&prefs(this).getBoolean("openVideosAfterSave276",false)){
            String done=RecorderService.message;
            boolean late=RecorderService.savingLate();
            long pendingProcess=prefs(this).getLong("videosPendingProcess279",0);
            boolean sameProcess=pendingProcess!=0&&
                pendingProcess==prefs(this).getLong("processStartedAt",-1);
            boolean finishedSince=!sameProcess||
                RecorderService.finished!=prefs(this).getInt("videosPendingBaseline279",-1);
            if(!late&&finishedSince&&tuning==null&&!requesting&&(done.startsWith("Saved")||
                    (!sameProcess&&done.isEmpty()&&!Recovery.busy))){
                waiting=0;minimize=false;
                galleryFilter275=0;galleryQuery="";
                if(gallerySearch!=null)gallerySearch.setText("");
                paintGalleryChips();
                if(panel!=null)panel.dismiss();
                if(galleryOpen)closeVideos();
                highlightName276=prefs(this).getString("savedName",prefs(this).getString("lastName",""));
                openVideos();
                if(galleryOpen)clearVideosPending279();
            }else if(!late&&finishedSince&&!done.isEmpty()&&!done.startsWith("Saved")){
                clearVideosPending279();
            }else if(sameProcess&&!late&&waiting==0&&(!finishedSince||done.isEmpty())&&
                    SystemClock.elapsedRealtime()-prefs(this).getLong("videosPendingAt279",0)>20000){
                clearVideosPending279();
            }
        }
        if(waiting>0 && SystemClock.elapsedRealtime()-waiting>5000){waiting=0;preparePreset();}
        if(s!=null)waiting=0;
        String key=s==null?("idle"+Recovery.busy+Recovery.generation+RecorderService.savingLate()+waiting+RecorderService.message+screen.hz+screen.maxHz+screen.width+screen.height+(device==null?-1:device.thermal)):
                ("record"+s.countdown+s.running+s.paused+s.stopping+s.liveFps+s.activeUs()/1000000+s.details+s.warning+s.outputNotice);
        if(key.equals(lastScreen))return; // v0.2.78: minimize no longer forces full refresh each tick
        lastScreen=key;
        boolean idle=s==null;
        setup.setVisibility(idle?View.VISIBLE:View.GONE);
        settingsButton.setVisibility(idle?View.VISIBLE:View.INVISIBLE);
        actions.setVisibility(!idle && s.running && !s.stopping?View.VISIBLE:View.GONE);
        recordingsFooter.setVisibility(idle?View.VISIBLE:View.GONE);
        shine289(idle&&waiting==0);
        // v0.2.77: countdown is the same big button, centered, number only.
        boolean counting=!idle&&!s.running&&!s.stopping; // v0.2.78: incl. setup after zero, no flip
        headerRow.setVisibility(counting?View.GONE:View.VISIBLE);
        status.setVisibility(counting?View.GONE:View.VISIBLE);
        heading.setVisibility(counting?View.GONE:View.VISIBLE);
        hint.setVisibility(counting?View.GONE:View.VISIBLE);
        root.setGravity(counting?Gravity.CENTER:Gravity.CENTER_HORIZONTAL);
        if(!idle&&galleryOpen)closeVideos();
        String msg=RecorderService.message;
        // v0.2.82 (Alien): no warning/result banner on Home. A saved
        // result opens Recording Videos; an error/cancel message is
        // shown once as a toast so it is never silently lost, and the
        // full report stays in Diagnostics.
        if(idle&&!msg.equals(paintedBanner)){
            paintedBanner=msg;
            if(!msg.isEmpty()&&!msg.startsWith("Saved")){
                String homeNotice=HomeScreen271.homeNotice(msg);
                notice(homeNotice.isEmpty()?msg:homeNotice);
            }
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
            status.setTextColor(hot?0xffff985b:GREEN);status.setBackground(shape(hot?PANEL:0xff142e2b,20));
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
            setLabel(hint,RecorderService.savingLate()?"Please wait for storage to finish.":Recovery.busy?Recovery.status:homeEstimate());
        } else {
            record.setEnabled(!s.stopping);
            boolean preparing=!s.running && !s.stopping;
            record.state=preparing?(s.countdown>0?1:0):2;record.number=""+s.countdown;
            record.setContentDescription(s.stopping?"Saving recording":preparing?"Cancel countdown":"Stop recording");
            setLabel(status,s.stopping?"Finishing":s.paused?"Paused":preparing?(s.countdown>0?"Starting in "+s.countdown+"s":"Preparing"):"●   Recording");
            if(!recordStyle){status.setBackground(shape(0xff382027,20));status.setTextColor(RED);recordStyle=true;}
            setLabel(heading,s.stopping?(s.began>0?"Saving video…":"Cancelling…"):preparing?(s.countdown>0?"Recording starts in "+s.countdown:"Starting recording…"):
                    RecorderService.time(s.activeUs()/1000000));
            setLabel(pause,s.paused?"Resume":"Pause");
            setLabel(hint,preparing?(s.customCompatibility259()?s.details+"\n":"")+(s.countdown>0?"Stay here — the app moves to the background when recording starts. Tap the button to cancel.":"Switch to the app you want to record"):s.details+
                    (s.running && !s.paused?"\n"+s.liveFps+" encoded fps":"")+
                    (s.warning.isEmpty()?"":"\n"+s.warning)+
                    (s.outputNotice.isEmpty()?"":"\n"+s.outputNotice));
            // v0.2.76: keep the countdown visible inside the app. Leave only
            // once it reaches zero, so recording starts right after leaving
            // instead of the user waiting outside with missing seconds.
            if(minimize && !s.stopping && s.countdown==0 && (!s.lightOnce||s.running)){
                minimize=false;
                if(getSystemService(NotificationManager.class).areNotificationsEnabled()){
                    // v0.2.78: let the final countdown frame draw, then leave
                    // with no window animation (the animated transition plus
                    // the layout flip at zero read as ~1s lag).
                    record.postOnAnimation(()->{
                        if(!isFinishing()){overridePendingTransition(0,0);moveTaskToBack(true);}
                    });
                }
            }
        }
        long progress=idle || !s.running ? 0 : (s.activeUs()/1000000)%60;
        if(record.progress!=progress||drawnState!=record.state||record.state==1&&!record.number.equals(drawnNumber)){
            drawnState=record.state;drawnNumber=record.number;record.progress=progress;
            record.invalidate();
        }
    }
    @Override protected void onResume(){
        super.onResume();active=true;lastRead=0;shine289(true);
        refreshBatteryReliability();

        screen=new Screen(this);
        if(granted==null&&!requesting&&waiting==0&&RecorderService.current==null)Recovery.scan(getApplicationContext());
        if(granted!=null)launch();
        lastScreen="";if(lastFinished==RecorderService.finished){preparePreset();scheduleSetup();}
        ui.removeCallbacks(tick);ui.post(tick);
        if(lastFinished==RecorderService.finished)loadClips();
    }
    @Override protected void onPause(){
        active=false;shine289(false);
        cancelClips();cancelScan();ui.removeCallbacks(tick);
        if(!requesting&&waiting==0&&preparation!=null)preparation.cancel(false);
        if(optionScan!=null&&optionScan.isShowing())optionScan.dismiss();
        if(customProbe!=null){customProbe.cancelled=true;if(panel!=null)panel.dismiss();}
        super.onPause();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        if(galleryOpen&&gallerySearch!=null){
            out.putInt("galleryFilter285",galleryFilter275);
            out.putString("galleryText285",gallerySearch.getText().toString());
        }
        if(exportSource!=null)out.putString("exportSource272",exportSource.toString());out.putBoolean("galleryOpen271",galleryOpen);out.putInt("galleryPage271",galleryPage);out.putBoolean("critical232",requesting&&criticalOnce);out.putBoolean("lightOnce227",requesting&&lightOnce);out.putBoolean("request",requesting);out.putBoolean("compatibleOnce256",requesting&&compatibleOnce256);out.putBoolean("notif",shownNotif);super.onSaveInstanceState(out);
    }
    @Override protected void onDestroy(){cancelThumbs(true);thumbnailIo.shutdownNow();unregisterGalleryBack();if(tuning!=null)tuning.cancelled=true;ui.removeCallbacksAndMessages(null);clipIo.shutdownNow();io.shutdownNow();if(panel!=null)panel.dismiss();super.onDestroy();}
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
        if(GalleryExport272.busy.get()){notice("Finish saving the video copy first.");return;}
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
            notice("Notifications are off. Return to 1MB Screen Recorder to stop.");
        ask();
    }
    @Override public void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==SAVE_AS_272){finishSaveAs(result,data);return;}
        if(request!=22)return;
        requesting=false;
        if(result!=RESULT_OK||data==null){lightOnce=false;criticalOnce=false;compatibleOnce256=false;preparePreset();return;}
        granted=data;
        if(active)launch();
    }
    void clearVideosPending279(){
        prefs(this).edit().putBoolean("openVideosAfterSave276",false)
            .remove("videosPendingBaseline279").remove("videosPendingProcess279")
            .remove("videosPendingAt279").apply();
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
        // v0.2.79: arm the Videos-after-save token BEFORE starting the
        // service, with the current finished count as its baseline, so
        // no dispatch order can let a stale message consume it.
        prefs(this).edit().putBoolean("openVideosAfterSave276",true)
            .putInt("videosPendingBaseline279",RecorderService.finished)
            .putLong("videosPendingProcess279",prefs(this).getLong("processStartedAt",0))
            .putLong("videosPendingAt279",SystemClock.elapsedRealtime()).apply();
        try{
            if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
            ui.removeCallbacks(tick);ui.post(tick);
        }
        catch(RuntimeException e){waiting=0;minimize=false;clearVideosPending279();notice("Unable to start. Keep the recorder open and try again.");}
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

    // v0.2.91 (Alien): professional icon-card picker for Audio.
    // Presentation only: same selected index and same chosen callback/logic.
    void cardPicker(String title,String detail,String[] options,String[] notes,int[] icons,int selected,Select chosen){
        LinearLayout content=sheet(title,detail);
        for(int i=0;i<options.length;i++){
            final int n=i;boolean on=selected==i;
            LinearLayout card=put(content,box(false),-1,-2,i==0?2:10,0);
            card.setMinimumHeight(d(68));card.setPadding(d(13),d(11),d(13),d(11));
            GradientDrawable bg=shape(on?0xff33262b:0xff202733,18);
            bg.setStroke(d(on?2:1),on?RED:0xff2b3444);card.setBackground(bg);
            FrameLayout badge=add(card,new FrameLayout(this),46,46);
            badge.setBackground(shape(on?0x33ff8070:0xff2a3240,23));
            Art art=new Art(this,icons[i],on?RED:SUB);
            badge.addView(art,new FrameLayout.LayoutParams(d(25),d(25),Gravity.CENTER));
            space(card,13);
            LinearLayout texts=put(card,box(true),0,-2,0,1);
            add(texts,text(options[i],16,on?RED:WHITE,true),-1,-2);
            put(texts,text(notes[i],13,SUB,false),-1,-2,4,0);
            if(on){space(card,8);icon(card,CHECK,RED,24);}
            card.setSelected(on);card.setContentDescription(options[i]+(on?", selected":""));
            click(card,v->{panel.dismiss();chosen.select(n);changed();});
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
        // Compact touch target; all three existing Custom picker actions remain.
        LinearLayout r=put(customRow,box(true),0,-2,0,1);
        r.setMinimumHeight(d(56));r.setGravity(Gravity.CENTER);r.setPadding(d(4),d(5),d(4),d(5));
        add(r,center(FIELDS[f],11,SUB,false),-1,-2);
        fields[f]=put(r,center("",13,WHITE,true),-1,-2,3,0);
        r.setContentDescription(FIELDS[f]);click(r,v->chooseField(f));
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
        status.setBackground(shape(ok&&!hot&&!liveFailed?0xff142e2b:PANEL,20));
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
        // v0.2.93 (Alien): Countdown back to the old first simple list
        // design (picker); the awkward icon cards are removed here.
        // Audio keeps its card design. Selection logic exact as before.
        int[] delays={0,3,5,10};
        picker("Countdown","Countdown shows inside the app, then recording starts as the app moves to the background.",
            new String[]{"Off","3 seconds","5 seconds","10 seconds"},
            indexOf(delays,settings.delay),i->settings.delay=delays[i]);
    }
    LinearLayout settingGroup(LinearLayout content){
        LinearLayout group=put(content,box(true),-1,-2,12,0);
        GradientDrawable g=shape(0xff202733,20);g.setStroke(d(1),0xff2b3444);
        group.setBackground(g);group.setPadding(d(14),d(4),d(14),d(4));
        return group;
    }
    void settingRow(LinearLayout group,int kind,int iconColor,int iconBg,String label,
            String value,int valueColor,Runnable choose,boolean divider){
        LinearLayout row=row(group,64);
        if(kind==LOGO){
            appIcon(row,44);
        }else{
            FrameLayout badge=add(row,new FrameLayout(this),44,44);
            badge.setBackground(shape(iconBg,22));
            Art art=new Art(this,kind,iconColor);
            badge.addView(art,new FrameLayout.LayoutParams(d(24),d(24),Gravity.CENTER));
        }
        space(row,13);
        put(row,text(label,15,WHITE,true),0,-2,0,1);
        if(!value.isEmpty()){
            TextView v=add(row,text(value,14,valueColor,false),-2,-2);
            v.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);space(row,4);
        }
        icon(row,ARROW,DIM,20);
        row.setContentDescription(value.isEmpty()?label:label+", "+value);
        click(row,v->choose.run());
        if(divider)line(group);
    }
    void settingsSheet(){
        LinearLayout content=sheet("Settings","");
        LinearLayout first=settingGroup(content);
        boolean recoveryOn=MovieSink.enabled(this);
        settingRow(first,SHIELD,RED,0xff3a2226,"Crash Recovery",
            recoveryOn?"On":"Off",recoveryOn?GREEN:SUB,this::recoverySheet,true);
        settingRow(first,LEAFBAT,GREEN,0xff17352f,"Background reliability",
            BatteryReliability.read(this).summary(),SUB,this::batteryReliabilitySheet,false);
        LinearLayout second=settingGroup(content);
        settingRow(second,TUNE,SUB,0xff2a3240,"Advanced","",SUB,this::advancedSheet,true);
        settingRow(second,DIAG,RED,0xff3a2226,"Diagnostics","",SUB,this::diagnosticsSheet,false);
    }
    // v0.2.105 (Alien): minimal professional Help. Presentation only;
    // existing accurate guide text is kept, grouped into light rows.
    void helpSection105(LinearLayout content,String label){
        TextView section=put(content,text(label,11,DIM,true),-1,-2,16,0);
        section.setLetterSpacing(.12f);
    }
    void helpRow105(LinearLayout group,int kind,String title,String subtitle,
            String detail,boolean divider){
        LinearLayout row=row(group,62);row.setPadding(0,d(7),0,d(7));
        FrameLayout badge=add(row,new FrameLayout(this),42,42);
        badge.setBackground(shape(0xff2a3240,21));
        badge.addView(new Art(this,kind,RED),
            new FrameLayout.LayoutParams(d(23),d(23),Gravity.CENTER));
        space(row,12);
        LinearLayout texts=put(row,box(true),0,-2,0,1);
        add(texts,text(title,15,WHITE,true),-1,-2);
        put(texts,text(subtitle,12,SUB,false),-1,-2,3,0);
        icon(row,ARROW,DIM,19);
        row.setContentDescription(title+", "+subtitle);
        click(row,v->helpTopic105(title,detail));
        if(divider)line(group);
    }
    void helpTopic105(String title,String detail){
        LinearLayout content=sheet(title,"");
        TextView body=put(content,text(detail,14,SUB,false),-1,-2,2,0);
        body.setLineSpacing(d(5),1);
        LinearLayout back=put(content,box(false),-1,50,20,0);
        back.setGravity(Gravity.CENTER);
        GradientDrawable bg=shape(0xff202733,16);bg.setStroke(d(1),0xff2b3444);
        back.setBackground(bg);
        add(back,text("Back to Help",14,WHITE,true),-2,-2);
        back.setContentDescription("Back to Help");
        click(back,v->helpSheet());
    }
    void contactUs105(){
        Intent mail=new Intent(Intent.ACTION_SENDTO,
            android.net.Uri.parse("mailto:black.ix.dev@gmail.com"));
        mail.putExtra(Intent.EXTRA_SUBJECT,"1MB Screen Recorder support (v0.2.117)");
        try{startActivity(mail);}
        catch(RuntimeException unavailable){
            notice("No mail app found. Please try again later."); // mail stays hidden
        }
    }
    void helpSheet(){
        LinearLayout content=sheet("Help and guide","Guides, answers and support");
        helpSection105(content,"QUICK GUIDE");
        LinearLayout quick=settingGroup(content);
        helpRow105(quick,VIDEO,"Record","Start, stop and save",
            "• Tap the red button to start.\n• Countdown 3-2-1 shows inside the app.\n• Then recording starts outside the app.\n• Stop from the notification or inside the app.\n• After stopping, Recorded Videos opens.",true);
        helpRow105(quick,SPARKLE,"Modes","Auto, Quality, Max and Custom",
            "• Auto — balanced detail and smooth motion.\n• Quality — sharper detail.\n• Max — full resolution, phone works hardest.\n• Custom — you choose resolution and frame rate.",true);
        helpRow105(quick,SOUND,"Audio","Device sound and microphone",
            "• Off — no sound.\n• Device — phone sound only (apps that allow it).\n• Microphone — your voice.\n• Both — device sound + microphone.",false);
        helpSection105(content,"COMMON QUESTIONS");
        LinearLayout common=settingGroup(content);
        helpRow105(common,FILES,"Recorded Videos","Play, favorite and manage",
            "• Tap a video to play it.\n• Green dot — not opened yet. White dot — opened.\n• 3-dot menu — Favorite, Rename, Share, Details, Delete.",true);
        helpRow105(common,THERMOMETER,"Heat and battery","Keep recording reliable",
            "• Phone hot — let it cool before recording.\n• Recording stops in background — check Background reliability in Settings.",true);
        helpRow105(common,SHIELD,"Crash recovery","Protect an interrupted recording",
            "• Keep Crash Recovery On in Settings.\n• If the app crashes, reopen it to recover your video.",false);
        helpSection105(content,"SUPPORT");
        LinearLayout contact=put(content,box(false),-1,-2,12,0);
        contact.setMinimumHeight(d(76));
        contact.setPadding(d(15),d(13),d(15),d(13));
        GradientDrawable contactBg=shape(0xff2a2027,20);
        contactBg.setStroke(d(1),0xff6b3a3d);contact.setBackground(contactBg);
        LinearLayout texts=put(contact,box(true),0,-2,0,1);
        add(texts,text("Still need help?",16,WHITE,true),-1,-2);
        put(texts,text("Our team will reply within 24 hours",12,SUB,false),-1,-2,4,0); // v0.2.107 mail hidden, 24 hours
        space(contact,12);
        TextView button=add(contact,center("Contact us",13,WHITE,true),104,42);
        button.setBackground(shape(0xfff06455,21));
        contact.setContentDescription("Contact us. Our team will reply within 24 hours");
        click(contact,v->contactUs105());
        click(button,v->contactUs105());
    }
    void profileSheet(){
        LinearLayout content=sheet("Profile","");
        LinearLayout app=put(content,box(false),-1,-2,4,0);
        app.setPadding(d(16),d(14),d(16),d(14));
        GradientDrawable appShape=shape(0xff202733,20);appShape.setStroke(d(1),0xff2b3444);
        app.setBackground(appShape);
        appIcon(app,34);space(app,13);
        LinearLayout names=put(app,box(true),0,-2,0,1);
        add(names,text("1MB Screen Recorder",17,WHITE,true),-1,-2);
        put(names,text("Version 0.2.117  ·  Hakunaa Labs",13,SUB,false),-1,-2,3,0);
        // v0.2.82 (Alien): Recordings/Storage/Best FPS stats removed.
        // v0.2.111 (Alien): Profile exact approved image, same theme/style.
        // Help repeated row removed (Home headset keeps Help). Rate neutral
        // star no red; About sparkle lab icon, no app icon.
        LinearLayout group=settingGroup(content);
        settingRow(group,FILES,WHITE,0xff2a3240,"Recorded Videos","",SUB,
            ()->{panel.dismiss();openVideos();},true);
        settingRow(group,SPARKLE,WHITE,0xff2a3240,"Compress with Femilaa","",SUB,this::openFemilaa,true);
        boolean notificationsOn=notificationsOn109();
        settingRow(group,BELL,WHITE,0xff2a3240,"Notifications",
            notificationsOn?"On":"Off",notificationsOn?GREEN:SUB,this::openNotificationSettings109,true);
        settingRow(group,SHIELD,WHITE,0xff2a3240,"Privacy Policy","",SUB,
            ()->legalSheet112("Privacy Policy",PRIVACY_112,"Open privacy website","https://alienx-ix.github.io/1MB-Screen-Recorder/privacy.html"),true);
        settingRow(group,INFO,WHITE,0xff2a3240,"Terms of Use","",SUB,
            ()->legalSheet112("Terms of Use",TERMS_112,"Open Terms website","https://alienx-ix.github.io/1MB-Screen-Recorder/terms.html"),true);
        settingRow(group,STAR,0xffffc26c,0xff2a3240,"Rate app","",SUB,
            ()->notice("Rating will be available after the Play Store release."),true);
        settingRow(group,SHARE,WHITE,0xff2a3240,"Share App","",SUB,this::shareApp109,true);
        settingRow(group,LAB,WHITE,0xff2a3240,"About Hakunaa Labs","v0.2.117",SUB,
            this::aboutSheet112,false);
    }

    // v0.2.114 (Alien): full Privacy Policy, Terms of Use, proprietary
    // licence notice and professional About. Presentation/legal text only;
    // recording engine untouched. Support mail stays hidden in the UI.
    static final String PRIVACY_112=
        "Effective 2 January 2027\n\n"+
        "1MB Screen Recorder is developed by Hakunaa Labs. This policy explains what the app does with your information.\n\n"+
        "Data we collect\n"+
        "None. The app has no account, no ads, no analytics and no network permission. We do not collect, sell or share your personal data.\n\n"+
        "Data stored on your device\n"+
        "Recordings are saved on your device in Movies / 1MB Screen Recorder. Settings, favourites, opened marks, performance tuning and crash-recovery files are stored only in the app's private storage on your device.\n\n"+
        "Permissions\n"+
        "Screen capture is used only when you start a recording and approve Android's screen-sharing prompt. Microphone is used only if you choose Microphone or Device + mic audio. Notifications show recording controls. On Android 9 and below, storage permission is used only to save recordings to Movies.\n\n"+
        "Sharing you choose\n"+
        "Nothing is uploaded by the app. If you tap Share, Compress with Femilaa, Rate or Contact us, Android opens the app you choose and only the item you selected is handed to it. Those apps follow their own privacy policies.\n\n"+
        "Protected content\n"+
        "Android and other apps may block protected content such as banking or streaming screens. Such content may appear blank or black in a recording.\n\n"+
        "Retention and deletion\n"+
        "Recordings stay until you delete them. Deleting a recording in the app or your gallery removes it from your device. Uninstalling the app removes its private settings and recovery files; recordings in Movies remain until you delete them.\n\n"+
        "Children\n"+
        "The app is a general utility and does not knowingly collect data from anyone, including children.\n\n"+
        "Changes and contact\n"+
        "If this policy changes, the updated version will be published with the app and on its public source page. For privacy questions, use Contact us in Help and guide; our team will reply within 24 hours.";
    static final String TERMS_112=
        "Effective 2 January 2027\n\n"+
        "By using 1MB Screen Recorder, developed by Hakunaa Labs, you agree to these terms.\n\n"+
        "Use of the app\n"+
        "You may use the app to record your own screen for lawful purposes. You are responsible for obtaining any consent required before recording other people, calls, meetings or content you do not own, and for following the rules of the apps and services you record.\n\n"+
        "Your recordings\n"+
        "You retain all rights you hold in your recordings. Hakunaa Labs does not claim ownership of your content. Third-party rights remain unaffected. The app does not upload them. You are responsible for storing, sharing and deleting them safely.\n\n"+
        "Limits\n"+
        "Recording quality and frame rate depend on your device, heat, battery and the content being recorded. Protected content may appear blank. The app is provided \"as is\" without warranty of uninterrupted or error-free operation, to the fullest extent allowed by law.\n\n"+
        "Liability\n"+
        "To the fullest extent allowed by law, Hakunaa Labs is not liable for indirect or consequential loss arising from use of the app, including lost recordings. Nothing in these terms limits liability that cannot legally be limited.\n\n"+
        "Intellectual property\n"+
        "The app, its name, icon and design are the property of Hakunaa Labs and are licensed, not sold, under the proprietary licence notice in About Hakunaa Labs.\n\n"+
        "Changes\n"+
        "These terms may be updated with a new app version. Continued use after an update means you accept the updated terms.";
    static final String LICENCE_112=
        "Software Licence\n"+
        "1MB Screen Recorder\n"+
        "Developed by Hakunaa Labs\n"+
        "Last updated January 2, 2027\n"+
        "\n"+
        "© 2027 Hakunaa Labs. All rights reserved.\n"+
        "1. Ownership\n"+
        "1MB Screen Recorder is proprietary software developed by Hakunaa Labs. All rights, title and interest in the application, including its original source code, recording technology, user interface, graphics, icons, branding and documentation, remain with Hakunaa Labs or their respective rights holders.\n"+
        "2. Licence to Use\n"+
        "Hakunaa Labs grants you a limited, non-exclusive, non-transferable licence to install and use 1MB Screen Recorder on compatible devices that you own or are authorized to use, for lawful personal, educational and commercial purposes, subject to this Licence and our Terms of Use.\n"+
        "3. Restrictions\n"+
        "Except where applicable law permits otherwise or prior written permission has been obtained from Hakunaa Labs, you may not:\n"+
        "- Copy, modify or redistribute the application or its source code beyond the rights granted by this Licence.\n"+
        "- Sell, sublicense, rent or commercially distribute the application.\n"+
        "- Reverse engineer, decompile or disassemble the application.\n"+
        "- Create derivative software using proprietary portions of the application.\n"+
        "- Remove or alter copyright notices or ownership information.\n"+
        "- Use our branding, application name or icons in a manner that falsely implies affiliation or endorsement.\n"+
        "4. Your Recordings\n"+
        "You retain all rights you hold in the recordings and content you create using 1MB Screen Recorder.\n"+
        "\n"+
        "Hakunaa Labs does not claim ownership of your recordings or require a licence to your recorded content.\n"+
        "\n"+
        "You are responsible for ensuring that your recordings respect applicable laws, copyright, privacy and third-party rights.\n"+
        "5. Public Source Availability\n"+
        "Portions of the application's source code may be publicly accessible for transparency and reference purposes.\n"+
        "\n"+
        "Public availability does not make the software open source or grant additional rights to modify, redistribute or commercially exploit the source code.\n"+
        "\n"+
        "Any rights granted under the applicable source hosting platform's terms of service, including permitted viewing and forking, remain unaffected.\n"+
        "6. Third-Party Components\n"+
        "The application may use Android platform APIs, system services and device-provided media codecs.\n"+
        "\n"+
        "Any third-party components included in the application remain subject to their respective licences. Nothing in this Licence restricts rights granted under those licences.\n"+
        "7. Disclaimer of Warranty\n"+
        "The application is provided on an “as is” and “as available” basis, without warranties of any kind, to the fullest extent permitted by applicable law.\n"+
        "\n"+
        "Recording performance, frame rate, video quality, audio availability and recovery capabilities may vary depending on device hardware, operating system restrictions, available storage, temperature and system resources.\n"+
        "\n"+
        "Uninterrupted operation, successful recording or complete recovery of interrupted recordings cannot be guaranteed.\n"+
        "8. Limitation of Liability\n"+
        "To the fullest extent permitted by applicable law, Hakunaa Labs shall not be liable for indirect or consequential damages arising from the use of the application, including loss of recordings, data loss or recording interruptions.\n"+
        "\n"+
        "Nothing in this Licence excludes or limits any rights or liabilities that cannot legally be excluded or limited.\n"+
        "9. Updates to This Licence\n"+
        "We may update this Licence to reflect changes to the application, applicable laws or our licensing practices. The latest version will be available on this page, together with its updated date.\n"+
        "10. Contact\n"+
        "For licensing enquiries, commercial permissions or intellectual property concerns, please contact us.\n"+
        "\n"+
        "Hakunaa Labs";
    void openLink113(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
        catch(RuntimeException unavailable){notice("No browser found to open this link.");}
    }
    void legalSheet112(String title,String body,String linkLabel,String url){
        LinearLayout content=sheet(title,"");
        TextView text=put(content,text(body,14,SUB,false),-1,-2,2,0);
        text.setLineSpacing(d(5),1);
        // v0.2.114 (Alien): public website link inside Privacy/Terms/Licence.
        LinearLayout link=put(content,box(false),-1,50,20,0);
        link.setGravity(Gravity.CENTER);
        link.setBackground(shape(0xfff06455,16));
        add(link,text(linkLabel,14,WHITE,true),-2,-2);
        link.setContentDescription(linkLabel);
        click(link,v->openLink113(url));
        LinearLayout back=put(content,box(false),-1,50,12,0);
        back.setGravity(Gravity.CENTER);
        GradientDrawable bg=shape(0xff202733,16);bg.setStroke(d(1),0xff2b3444);
        back.setBackground(bg);
        add(back,text("Back to Profile",14,WHITE,true),-2,-2);
        back.setContentDescription("Back to Profile");
        click(back,v->profileSheet());
    }
    void aboutRow112(LinearLayout group,String label,String value,boolean divider){
        LinearLayout row=row(group,52);
        put(row,text(label,14,SUB,false),0,-2,0,1);
        TextView v=add(row,text(value,14,WHITE,true),-2,-2);
        v.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        row.setContentDescription(label+", "+value);
        if(divider)line(group);
    }
    void aboutSheet112(){
        LinearLayout content=sheet("About Hakunaa Labs","");
        LinearLayout app=put(content,box(false),-1,-2,4,0);
        app.setPadding(d(16),d(14),d(16),d(14));
        GradientDrawable appShape=shape(0xff202733,20);appShape.setStroke(d(1),0xff2b3444);
        app.setBackground(appShape);
        appIcon(app,44);space(app,13);
        LinearLayout names=put(app,box(true),0,-2,0,1);
        add(names,text("1MB Screen Recorder",17,WHITE,true),-1,-2);
        put(names,text("Smooth recording under 1 MB",13,SUB,false),-1,-2,3,0);
        LinearLayout info=settingGroup(content);
        aboutRow112(info,"Developer","Hakunaa Labs",true);
        aboutRow112(info,"Version","0.2.117 (121)",true);
        aboutRow112(info,"Package","com.onemb.screenrecorder",true);
        aboutRow112(info,"Recordings","Movies / 1MB Screen Recorder",true);
        aboutRow112(info,"Privacy","Offline · No ads · No analytics",true);
        settingRow(info,INFO,WHITE,0xff2a3240,"Privacy website","",SUB,
            ()->openLink113("https://alienx-ix.github.io/1MB-Screen-Recorder/privacy.html"),false);
        LinearLayout legal=settingGroup(content);
        settingRow(legal,SHIELD,WHITE,0xff2a3240,"Privacy Policy","",SUB,
            ()->legalSheet112("Privacy Policy",PRIVACY_112,"Open privacy website","https://alienx-ix.github.io/1MB-Screen-Recorder/privacy.html"),true);
        settingRow(legal,INFO,WHITE,0xff2a3240,"Terms of Use","",SUB,
            ()->legalSheet112("Terms of Use",TERMS_112,"Open Terms website","https://alienx-ix.github.io/1MB-Screen-Recorder/terms.html"),true);
        settingRow(legal,LAB,WHITE,0xff2a3240,"Licence","Proprietary",SUB,
            ()->legalSheet112("Software Licence",LICENCE_112,"Open Licence website","https://alienx-ix.github.io/1MB-Screen-Recorder/licence.html"),false);
        TextView note=put(content,text("© 2027 Hakunaa Labs. All rights reserved.",12,DIM,false),-1,-2,16,0);
        note.setGravity(Gravity.CENTER);
    }
    boolean notificationsOn109(){
        boolean enabled=getSystemService(NotificationManager.class).areNotificationsEnabled();
        return enabled&&(Build.VERSION.SDK_INT<33||allowed(Manifest.permission.POST_NOTIFICATIONS));
    }
    void openNotificationSettings109(){
        try{
            Intent intent=new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName());
            startActivity(intent);
        }catch(RuntimeException unavailable){
            try{
                Intent fallback=new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:"+getPackageName()));
                startActivity(fallback);
            }catch(RuntimeException noSettings){notice("Open phone Settings to change notifications.");}
        }
    }
    void shareApp109(){
        Intent share=new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT,"1MB Screen Recorder");
        share.putExtra(Intent.EXTRA_TEXT,"Try 1MB Screen Recorder by Hakunaa Labs — smooth screen recording under 1 MB.\nhttps://play.google.com/store/apps/details?id=com.onemb.screenrecorder");
        try{startActivity(Intent.createChooser(share,"Share App"));}
        catch(RuntimeException unavailable){notice("No app found to share with.");}
    }
    void openFemilaa(){
        try{
            Intent launch=getPackageManager().getLaunchIntentForPackage("com.femilaa.app");
            if(launch!=null){if(panel!=null&&panel.isShowing())panel.dismiss();startActivity(launch);return;}
        }catch(RuntimeException unavailable){}
        try{startActivity(new Intent(Intent.ACTION_VIEW,
            android.net.Uri.parse("market://details?id=com.femilaa.app")));}
        catch(RuntimeException unavailable){
            try{startActivity(new Intent(Intent.ACTION_VIEW,
                android.net.Uri.parse("https://play.google.com/store/apps/details?id=com.femilaa.app")));}
            catch(RuntimeException noBrowser){notice("Femilaa is not installed on this phone.");}
        }
    }
    String recoveryLabel(){
        return MovieSink.enabled(this)?"Crash recovery on  ·  Fragmented MP4":"Crash recovery off  ·  Standard MP4";
    }
    boolean canChangeRecovery(){
        return RecorderService.current==null&&!requesting&&waiting==0&&granted==null;
    }
    // v0.2.89 (Alien): Crash Recovery best professional clear theme sheet.
    // Same toggle logic/pref as before; only presentation changed.
    void recoveryPoint289(LinearLayout content,int kind,int color,int bg,String title,String detail){
        LinearLayout row=row(content,64);row.setPadding(0,d(8),0,d(8));
        FrameLayout badge=add(row,new FrameLayout(this),46,46);
        badge.setBackground(shape(bg,23));
        badge.addView(new Art(this,kind,color),
            new FrameLayout.LayoutParams(d(24),d(24),Gravity.CENTER));
        space(row,13);
        LinearLayout texts=put(row,box(true),0,-2,0,1);
        add(texts,text(title,15,WHITE,true),-1,-2);
        TextView d=put(texts,text(detail,13,SUB,false),-1,-2,3,0);
        d.setLineSpacing(d(2),1);
        line(content);
    }
    void recoverySheet(){
        LinearLayout content=sheet("Crash Recovery",
            "Your recording stays safe if the app stops unexpectedly.");
        recoveryPoint289(content,SHIELD,RED,0xff3a2226,
            "If app stops, recording protected.",
            "Your video is saved in small parts while recording.");
        recoveryPoint289(content,CHECK,GREEN,0xff17352f,
            "Open app again, video recovered.",
            "The completed part of your video comes back.");
        recoveryPoint289(content,TIMER,0xffff985b,0xff3a2a1c,
            "Last few seconds may be missing.",
            "Only the final moments before the stop may not be saved.");
        if(!Recovery.status.isEmpty()){
            TextView st=put(content,text(Recovery.status,13,0xffffc26c,false),-1,-2,10,0);
            st.setLineSpacing(d(2),1);
        }
        // Protection card: status + toggle (same pref/logic as before).
        LinearLayout card=put(content,box(false),-1,-2,14,0);
        card.setPadding(d(14),d(12),d(10),d(12));
        GradientDrawable cardShape=shape(0xff202733,20);cardShape.setStroke(d(1),0xff2b3444);
        card.setBackground(cardShape);
        FrameLayout badge=add(card,new FrameLayout(this),44,44);
        badge.setBackground(shape(0xff3a2226,22));
        badge.addView(new Art(this,SHIELD,RED),
            new FrameLayout.LayoutParams(d(24),d(24),Gravity.CENTER));
        space(card,12);
        LinearLayout texts=put(card,box(true),0,-2,0,1);
        TextView status=add(texts,text("",15,WHITE,true),-1,-2);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        TextView sub=put(texts,text("",13,SUB,false),-1,-2,3,0);
        sub.setLineSpacing(d(2),1);
        Switch toggle=add(card,new Switch(this),-2,-2);
        toggle.setContentDescription("Crash Recovery");
        toggle.setShowText(false);toggle.setSwitchPadding(d(8));
        // v0.2.90 (Alien): tinted default switch made On look dull like
        // Off. Explicit drawables: On = bright green track + white knob,
        // Off = dull grey track + light knob. Logic/pref unchanged.
        GradientDrawable trackOn=shape(0xff1fc98b,14);trackOn.setSize(d(52),d(30));
        GradientDrawable trackOff=shape(0xff454d5d,14);trackOff.setSize(d(52),d(30));
        android.graphics.drawable.StateListDrawable track=new android.graphics.drawable.StateListDrawable();
        track.addState(new int[]{android.R.attr.state_checked},trackOn);
        track.addState(new int[]{},trackOff);
        GradientDrawable thumbOn=shape(WHITE,12);thumbOn.setSize(d(24),d(24));
        thumbOn.setStroke(d(1),0xff0e7a52);
        GradientDrawable thumbOff=shape(0xffccd2df,12);thumbOff.setSize(d(24),d(24));
        android.graphics.drawable.StateListDrawable thumb=new android.graphics.drawable.StateListDrawable();
        thumb.addState(new int[]{android.R.attr.state_checked},thumbOn);
        thumb.addState(new int[]{},thumbOff);
        toggle.setTrackDrawable(track);toggle.setThumbDrawable(thumb);
        toggle.setTrackTintList(null);toggle.setThumbTintList(null);
        toggle.setEnabled(canChangeRecovery());toggle.setChecked(MovieSink.enabled(this));
        Runnable paint=()->{
            boolean on=toggle.isChecked();
            status.setText(on?"Protection active  \u2022  On":"Protection off  \u2022  Off");
            sub.setText(on?"Automatically safeguards recordings from crashes.":
                "No protection. A crash can make the whole recording unusable.");
        };
        paint.run();
        toggle.setOnCheckedChangeListener((button,on)->{
            if(!canChangeRecovery()){
                button.setChecked(MovieSink.enabled(this));button.setEnabled(false);paint.run();return;
            }
            prefs(this).edit().putBoolean(MovieSink.PREF,on).apply();
            paint.run();protection.setText(recoveryLabel());
        });
        // Recommended card.
        LinearLayout rec=put(content,box(false),-1,-2,12,0);
        rec.setPadding(d(14),d(12),d(14),d(12));
        GradientDrawable recShape=shape(0xff2a2126,20);recShape.setStroke(d(1),0x66ff8070);
        rec.setBackground(recShape);
        FrameLayout recBadge=add(rec,new FrameLayout(this),44,44);
        recBadge.setBackground(shape(0xff3a2226,22));
        recBadge.addView(new Art(this,HELP,RED),
            new FrameLayout.LayoutParams(d(24),d(24),Gravity.CENTER));
        space(rec,12);
        LinearLayout recTexts=put(rec,box(true),0,-2,0,1);
        add(recTexts,text("Keep On recommended",15,RED,true),-1,-2);
        put(recTexts,text("Best protection with no extra effort.",13,SUB,false),-1,-2,3,0);
        TextView pill=add(rec,text("RECOMMENDED",10,RED,true),-2,-2);
        pill.setPadding(d(9),d(5),d(9),d(5));
        GradientDrawable pillShape=shape(0x00000000,12);pillShape.setStroke(d(1),RED);
        pill.setBackground(pillShape);
        TextView done=put(content,center("Done",16,WHITE,true),-1,-2,16,0);
        done.setMinHeight(d(54));done.setBackground(shape(RED,27));
        done.setContentDescription("Done");click(done,v->panel.dismiss());
    }
    void advancedSheet(){
        LinearLayout content=sheet("Advanced","");
        if(settings.mode==MAX)option(content,"Max priority",settings.nativeFirst?"Native first":"Balanced",
            ()->picker("Max priority","Native first prefers full resolution when cadence is competitive. Balanced gives motion more weight.",
                new String[]{"Native first","Balanced"},settings.nativeFirst?0:1,i->settings.nativeFirst=i==0));
        if(settings.mode==CUSTOM)option(content,"Encoder fallback",customFallback259()==1?"On":"Exact only",this::customFallbackSheet259);
        int idle=prefs(this).getInt("idleMode265",1)==0?0:1;
        String[] idleOptions={"Previous behavior","Automatic"};
        option(content,"Idle seeking",idleOptions[idle],()->picker("Idle seeking",
            "Automatic requests a keyframe during long pauses in motion and verifies an optional still after recording. It never disconnects the screen. Previous behavior keeps the original post-stop check only.",
            idleOptions,idle,i->prefs(this).edit().putInt("idleMode265",i).apply()));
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
            "\u2022 Some phones stop background recording to save battery.\n\u2022 If your recording stops by itself, allow background usage below.\n\u2022 If recording works fine, change nothing.\n\u2022 Allowing background usage can use more battery.");
        batteryDetails=put(content,text("",14,WHITE,true),-1,-2,4,0);
        batteryDetails.setLineSpacing(d(5),1);
        batteryDetails.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        batteryGuidance=put(content,text("",13,SUB,false),-1,-2,10,0);
        batteryGuidance.setLineSpacing(d(3),1);
        batteryGuidance.setPadding(0,0,0,d(12));
        batteryGuidance.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        put(content,text("In app info, look for Battery, then Allow background usage or Unrestricted.",13,SUB,false),-1,-2,2,0);
        option(content,"Open app settings","Battery",()->openBatteryReliability(false));
        option(content,"Battery optimization","System list",()->openBatteryReliability(true));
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
        if(!BatteryReliability.open(this,list))notice("Open your phone's Settings → Apps → 1MB Screen Recorder → Battery.");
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
        option(content,"Test encoder","",this::tune);
        option(content,"Test recording performance","",()->{panel.dismiss();startActivity(new Intent(this,DeviceBenchmark.class));});
        if(!p.getString("performanceReport","").isEmpty())option(content,"Last performance test","Report",
            ()->showReport("Performance test",p.getString("performanceReport","")));
        option(content,"Reset tuning","",this::resetSheet);
    }
    void resetSheet(){
        LinearLayout content=sheet("Reset tuning?",
            "\u2022 Clears learned phone performance data.\n\u2022 Auto and Max will test again and choose fresh settings.\n\u2022 Your videos and saved settings stay safe.");
        LinearLayout buttons=row(content,52);
        TextView cancel=put(buttons,text("Cancel",15,WHITE,true),0,-2,0,1);
        cancel.setGravity(Gravity.CENTER);cancel.setMinHeight(d(52));
        GradientDrawable cancelShape=shape(0xff2a3240,16);cancel.setBackground(cancelShape);
        cancel.setContentDescription("Cancel");click(cancel,v->diagnosticsSheet());
        space(buttons,12);
        TextView reset=put(buttons,text("Reset tuning",15,WHITE,true),0,-2,0,1);
        reset.setGravity(Gravity.CENTER);reset.setMinHeight(d(52));
        GradientDrawable resetShape=shape(RED,16);reset.setBackground(resetShape);
        reset.setContentDescription("Reset tuning");
        click(reset,v->{
            SharedPreferences p=prefs(this);
            SharedPreferences.Editor edit=p.edit();
            for(String key:p.getAll().keySet())if(key.equals("check957")||key.startsWith("good956.")||key.startsWith("adaptive5.") || key.startsWith("adaptive52.") || key.startsWith("adaptive8.") || key.startsWith("adaptive81.") || key.startsWith("tested8.") || key.startsWith("smart9.") || key.startsWith("learn9.") || key.startsWith("adaptive9.") || key.startsWith("real96.")||key.startsWith("impact94.")||key.startsWith("custom93.")||key.startsWith("capture92.")||key.startsWith("adaptive10.") || key.startsWith("smart10.") || key.startsWith("learn10.") || key.startsWith("tested10.")||key.startsWith("pressure910.")||key.startsWith("real910.")||key.startsWith("impact910.")||key.startsWith("customMatrix950.")||key.startsWith("customMatrix953."))edit.remove(key);
            edit.apply();changed();panel.dismiss();notice("Performance tuning reset");
        });
    }
    void soundSheet(){
        String[] options=Build.VERSION.SDK_INT>=29?SOUNDS:new String[]{"Off","Microphone"};
        cardPicker("Audio source",Build.VERSION.SDK_INT>=29?
                "Only apps that allow audio capture can be recorded. Use headphones when combining device audio and microphone.":
                "Device audio capture needs Android 10 or newer.",options,
                Build.VERSION.SDK_INT>=29?new String[]{"No sound in the recording.","Your voice from the microphone.","Sound playing on this device.","Device sound plus your voice."}
                    :new String[]{"No sound in the recording.","Your voice from the microphone."},
                Build.VERSION.SDK_INT>=29?new int[]{MUTE,SOUND,SOUND,SOUND}:new int[]{MUTE,SOUND},
                settings.audio,i->settings.audio=i);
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
    void createVideosPage(FrameLayout wrapper,int width){
        historyBox=box(true);historyBox.setBackgroundColor(BG);
        wrapper.addView(historyBox,new FrameLayout.LayoutParams(width,-1,Gravity.CENTER_HORIZONTAL));
        historyBox.setPadding(d(20),d(8),d(20),0);
        LinearLayout bar=row(historyBox,56);
        Art back=icon(bar,ARROW,WHITE,48);back.setRotation(180);back.setPadding(d(14),0,d(14),0);
        GradientDrawable backShape=shape(PANEL,24);backShape.setStroke(d(1),0xff2b3444);
        back.setBackground(backShape);
        back.setContentDescription("Back to home");click(back,v->closeVideos());
        space(bar,13);historyTitle=put(bar,text("Recorded Videos",21,WHITE,true),0,-2,0,1);
        // v0.2.77: no refresh button; the list reloads on open/return.
        galleryScroll=put(historyBox,new ScrollView(this),-1,0,0,1);
        galleryScroll.setFillViewport(true);galleryScroll.setVerticalScrollBarEnabled(false);galleryScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout list=box(true);list.setPadding(0,0,0,d(20));galleryScroll.addView(list);
        LinearLayout stats=put(list,box(true),-1,-2,10,0);
        GradientDrawable statsShape=shape(PANEL,18);statsShape.setStroke(d(1),0xff374353);
        stats.setBackground(statsShape);stats.setPadding(d(14),d(11),d(14),d(11));
        LinearLayout storageHead=row(stats,28);
        FrameLayout dbBadge=add(storageHead,new FrameLayout(this),28,28);
        dbBadge.setBackground(shape(0xff2a3352,9)); // v0.2.102: soft blue badge, no harsh red
        dbBadge.addView(new Art(this,DB,0xff93aaff),
            new FrameLayout.LayoutParams(d(17),d(17),Gravity.CENTER));
        space(storageHead,9);
        TextView storageTitle=put(storageHead,text("Storage",15,WHITE,true),0,-2,0,1);
        storageTitle.setSingleLine(true);
        galleryCapacity=add(storageHead,text("—",14,WHITE,true),-2,-2);
        galleryCapacity.setSingleLine(true);
        // v0.2.102 (Alien): storage soft professional colours, no harsh
        // red: used periwinkle blue, videos sky blue, free mint.
        // v0.2.79: small horizontal 3-colour bar (used blue, videos blue,
        // free green), exactly proportional. Text is fixed readable size
        // (autosize shrank it unreadably small in v0.2.78) and every line
        // is short enough to never cut on a narrow phone.
        storageBar=put(stats,new StorageBar272(this),-1,6,9,0); // v0.2.80: thin bar (Alien)
        LinearLayout legend=put(stats,box(false),-1,-2,8,0);
        View usedDot=add(legend,new View(this),8,8);usedDot.setBackground(shape(0xff8aa6ff,4));
        space(legend,6);TextView usedLabel=add(legend,text("Used",13,SUB,false),-2,-2);
        usedLabel.setSingleLine(true);space(legend,6);
        galleryUsed=add(legend,text("—",14,0xff8aa6ff,true),-2,-2);galleryUsed.setSingleLine(true);
        put(legend,new View(this),0,1,0,1);
        View freeDot=add(legend,new View(this),8,8);freeDot.setBackground(shape(GREEN,4));
        space(legend,6);TextView freeLabel=add(legend,text("Free",13,SUB,false),-2,-2);
        freeLabel.setSingleLine(true);space(legend,6);
        galleryFree=add(legend,text("—",14,GREEN,true),-2,-2);galleryFree.setSingleLine(true);
        LinearLayout totals=put(stats,box(false),-1,-2,7,0);
        View videosDot=add(totals,new View(this),8,8);videosDot.setBackground(shape(0xff5db9ff,4));
        space(totals,7);
        galleryBytes=put(totals,text("…",14,WHITE,true),0,-2,0,1);
        galleryBytes.setSingleLine(true);
        galleryCount=add(totals,text("",12,SUB,false),-2,-2);
        galleryCount.setSingleLine(true);
        LinearLayout search=put(list,box(false),-1,54,14,0);
        GradientDrawable searchShape=shape(PANEL,18);searchShape.setStroke(d(1),0xff2b3444);
        search.setBackground(searchShape);search.setPadding(d(15),0,d(10),0);
        icon(search,SEARCH,DIM,21);space(search,10);
        gallerySearch=put(search,new EditText(this),0,-1,0,1);
        gallerySearch.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(256)});
        gallerySearch.setHint("Search recordings…");gallerySearch.setHintTextColor(DIM);
        gallerySearch.setTextColor(WHITE);gallerySearch.setTextSize(14);
        gallerySearch.setSingleLine(true);gallerySearch.setBackgroundColor(Color.TRANSPARENT);
        gallerySearch.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        gallerySearch.setContentDescription("Search recordings");
        gallerySearch.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            public void onTextChanged(CharSequence t,int a,int b,int c){
                galleryQuery=t.toString().trim();
                if(galleryOpen)filterChanged284();
            }
            public void afterTextChanged(android.text.Editable t){}
        });
        LinearLayout chips=put(list,box(false),-1,46,12,0);
        String[] chipLabels={"All","Today","Favorites"};
        for(int i=0;i<chipLabels.length;i++){
            final int index=i;
            if(i>0)space(chips,10);
            // v0.2.90 (Alien): chips equal thirds, centre balanced full width.
            TextView chip=put(chips,center(chipLabels[i],14,SUB,true),0,42,0,1);
            chip.setPadding(d(6),0,d(6),0);
            galleryChips[i]=chip;
            chip.setContentDescription(chipLabels[i]+" recordings");
            click(chip,v->{galleryFilter275=index;paintGalleryChips();filterChanged284();});
        }
        paintGalleryChips();
        clipList=put(list,box(true),-1,-2,12,0);
        // v0.2.101 (Alien): Recorded Videos bottom fixed button, simple
        // professional dark panel. Left exact Femilaa logo only here,
        // "Compress video" + clear "With Femilaa \u00b7 keep original
        // quality", right arrow, same lite shine sweep as the Home
        // Recorded Videos button (shine289, stops while recording).
        // Fixed below the scroll list with the same 12dp gap above the
        // navigation inset as Home, so it never overlaps the list or
        // the navigation area in gesture/button modes.
        FrameLayout compressButton=new FrameLayout(this){
            @Override protected void dispatchDraw(Canvas canvas){
                super.dispatchDraw(canvas);
                if(shine289<0)return;
                float w=getWidth(),h=getHeight(),x=-w*.35f+shine289*w*1.7f;
                Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                paint.setShader(new LinearGradient(x,0,x+w*.35f,h,
                    new int[]{0x00ffffff,0x14ffffff,0x00ffffff},null,Shader.TileMode.CLAMP));
                canvas.save();Path clip=new Path();
                clip.addRoundRect(new RectF(0,0,w,h),d(20),d(20),Path.Direction.CW);
                canvas.clipPath(clip);canvas.drawRect(0,0,w,h,paint);canvas.restore();
            }
        };
        compressButton101=compressButton;
        put(historyBox,compressButton,-1,68,10,0);
        ((LinearLayout.LayoutParams)compressButton.getLayoutParams()).bottomMargin=d(12);
        GradientDrawable compressShape=shape(0xff202733,20);
        compressShape.setStroke(d(1),0xff374353);
        compressButton.setBackground(compressShape);
        LinearLayout compressRow=box(false);
        compressRow.setGravity(Gravity.CENTER_VERTICAL);
        compressRow.setPadding(d(16),0,d(12),0);
        compressButton.addView(compressRow,
            new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        femilaaLogo(compressRow,38);space(compressRow,18);
        LinearLayout compressTexts=put(compressRow,box(true),0,-2,0,1);
        TextView compressTitle=add(compressTexts,text("Compress video",17,WHITE,true),-1,-2);
        compressTitle.setSingleLine(true);
        TextView compressSub=put(compressTexts,
            text("With Femilaa \u00b7 keep original quality",13,0xffc7d0de,false),-1,-2,4,0);
        compressSub.setSingleLine(true);
        icon(compressRow,ARROW,SUB,20);
        compressButton.setContentDescription("Compress video with Femilaa");
        click(compressButton,v->openFemilaa());
        historyBox.setVisibility(View.GONE);
    }
    void paintGalleryChips(){
        for(int i=0;i<galleryChips.length;i++){
            boolean picked=i==galleryFilter275;
            galleryChips[i].setTextColor(picked?WHITE:SUB);
            // v0.2.101 (Alien): selected chip soft coral professional,
            // not harsh red. Gentle salmon gradient, white bold text.
            GradientDrawable g;
            if(picked){
                g=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0xffff9d7e,0xfff67c66});
                g.setCornerRadius(d(14));g.setStroke(d(1),0x33ffffff);
            }else{
                g=shape(PANEL,14);g.setStroke(d(1),0xff2b3444);
            }
            galleryChips[i].setBackground(g);galleryChips[i].setSelected(picked);
        }
    }
    boolean favorite275(ClipStore.Clip clip){
        return prefs(this).getBoolean("fav275."+clipKey(clip),false);
    }
    String clipDate275(ClipStore.Clip clip){
        java.util.Calendar when=java.util.Calendar.getInstance();
        when.setTimeInMillis(clip.date);
        java.util.Calendar today=java.util.Calendar.getInstance();
        boolean sameDay=when.get(java.util.Calendar.YEAR)==today.get(java.util.Calendar.YEAR)&&
            when.get(java.util.Calendar.DAY_OF_YEAR)==today.get(java.util.Calendar.DAY_OF_YEAR);
        String time=new SimpleDateFormat("hh:mm a",Locale.getDefault()).format(new Date(clip.date));
        return sameDay?"Today, "+time:
            new SimpleDateFormat("dd MMM yyyy",Locale.getDefault()).format(new Date(clip.date))+", "+time;
    }
    void openVideos(){
        if(RecorderService.current!=null||requesting||waiting!=0||tuning!=null)return;
        if(galleryOpen)return;
        galleryOpen=true;galleryPage=0;galleryLoading=true;gallery=new ClipStore.Page();homePage.setVisibility(View.GONE);
        historyBox.setVisibility(View.VISIBLE);registerGalleryBack();
        galleryScroll.scrollTo(0,0);renderClips();loadClips();
    }
    void closeVideos(){
        if(!galleryOpen)return;
        highlightName276="";
        galleryOpen=false;cancelClips();cancelThumbs(true);unregisterGalleryBack();
        historyBox.setVisibility(View.GONE);clipList.removeAllViews();homePage.setVisibility(View.VISIBLE);
    }
    @Override public void onBackPressed(){if(galleryOpen)closeVideos();else super.onBackPressed();}
    void registerGalleryBack(){
        if(Build.VERSION.SDK_INT>=33&&galleryBack==null)galleryBack=GalleryBack33.register(this);
    }
    void unregisterGalleryBack(){
        if(Build.VERSION.SDK_INT>=33&&galleryBack!=null){GalleryBack33.unregister(this,galleryBack);galleryBack=null;}
    }
    private static final class GalleryBack33{
        static Object register(MainActivity a){
            android.window.OnBackInvokedCallback callback=a::closeVideos;
            a.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,callback);
            return callback;
        }
        static void unregister(MainActivity a,Object callback){
            a.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback)callback);
        }
    }
    void filterChanged284(){
        if(!galleryOpen)return;
        cancelClips();galleryPage=0;galleryLoading=true;galleryScroll.scrollTo(0,0);
        renderClips();
        if(active)ui.postDelayed(galleryReload284,180);
    }
    void cancelClips(){
        ui.removeCallbacks(galleryReload284);
        cancelThumbs(false);loadVersion++;
        if(clipQuery!=null){clipQuery.cancel();clipQuery=null;}
    }
    void loadClips(){
        cancelClips();
        if(!active||requesting||waiting!=0||clipIo.isShutdown()||RecorderService.current!=null)return;
        Context app=getApplicationContext();
        // Preserve the previous idle publication retry without enumerating
        // videos or opening media metadata while the home page is visible.
        if(!galleryOpen){clipIo.execute(()->{try{ClipStore.retryPublish(app);}catch(RuntimeException unavailable){/* retry on next idle check */}});return;}
        final int id=loadVersion,page=galleryPage,filter=galleryFilter275;
        final String query=galleryQuery;
        final boolean all=true;
        galleryLoading=true;renderClips();
        final CancellationSignal signal=new CancellationSignal();
        clipQuery=signal;
        clipIo.execute(()->{
            try{
                ClipStore.Page found=ClipStore.recent(app,all,page,signal,filter,query);
                ui.post(()->{
                    if(!galleryOpen||!active||isDestroyed()||id!=loadVersion||RecorderService.current!=null||waiting!=0)return;
                    clipQuery=null;galleryLoading=false;
                    gallery=found;galleryPage=found.start/ClipPage960.SIZE;
                    renderClips();
                });
            }catch(OperationCanceledException cancelled){
                // Replaced by a newer page or leaving the recorder.
            }catch(RuntimeException unavailable){
                ui.post(()->{if(galleryOpen&&active&&id==loadVersion){clipQuery=null;galleryLoading=false;gallery=new ClipStore.Page();renderClips();}});
            }
        });
    }
    void stepPage(int step){
        if(galleryLoading)return;
        galleryPage=Math.max(0,gallery.start/ClipPage960.SIZE+step);
        galleryScroll.scrollTo(0,0);loadClips();
    }
    void renderClips(){
        List<ClipStore.Clip> clips=gallery.rows;
        cancelThumbs(false);clipList.removeAllViews();
        if(!gallery.available){
            galleryBytes.setText("…");
            galleryFree.setText("—");galleryUsed.setText("—");galleryCapacity.setText("—");galleryCount.setText("");storageBar.volume(-1,-1,0);
            put(clipList,center(galleryLoading?"Loading recordings…":"Could not read recordings. Reopen Recorded Videos to retry.",14,SUB,false),-1,-2,18,0);
            return;
        }
        galleryBytes.setText(gallery.libraryTotal+(gallery.libraryTotal==1?" video : ":" videos : ")+
            HomeScreen271.recordedSize(gallery.storage));
        galleryFree.setText(HomeScreen271.bytes(gallery.free));
        long usedBytes=gallery.volumeTotal>0&&gallery.free>=0&&gallery.free<=gallery.volumeTotal?gallery.volumeTotal-gallery.free:-1;
        galleryCapacity.setText(usedBytes<0?"—":Math.round(100.0*usedBytes/gallery.volumeTotal)+"% used");
        galleryCount.setText(usedBytes<0?"":"Total "+HomeScreen271.bytes(gallery.volumeTotal));
        galleryUsed.setText(HomeScreen271.bytes(usedBytes));
        storageBar.volume(gallery.volumeTotal,gallery.free,gallery.storage.bytes);
        if(galleryLoading){
            put(clipList,center("Loading recordings…",14,SUB,false),-1,-2,18,0);
            return;
        }
        if(gallery.total>ClipPage960.SIZE){
            LinearLayout nav=row(clipList,52);
            TextView prev=put(nav,center("Previous",14,RED,true),0,48,0,1);
            put(nav,center((gallery.start+1)+"–"+(gallery.start+clips.size())+" / "+gallery.total,13,SUB,false),0,48,0,1);
            TextView next=put(nav,center("Next",14,RED,true),0,48,0,1);
            click(prev,v->stepPage(-1));click(next,v->stepPage(1));
            prev.setEnabled(gallery.start>0);next.setEnabled(gallery.start+clips.size()<gallery.total);
            prev.setAlpha(prev.isEnabled()?1f:.35f);next.setAlpha(next.isEnabled()?1f:.35f);
        }
        if(clips.isEmpty()){
            LinearLayout empty=add(clipList,box(false),-1,76);
            GradientDrawable emptyShape=shape(PANEL,18);emptyShape.setStroke(d(1),0xff2b3444);
            empty.setBackground(emptyShape);
            space(empty,17);icon(empty,FILES,DIM,26);space(empty,14);
            String emptyText=gallery.libraryTotal==0?"Your recordings will appear here":
                !galleryQuery.isEmpty()?"No matches in this filter":
                galleryFilter275==2?"No favorite recordings yet":
                galleryFilter275==1?"No recordings today":"No recordings match your search";
            put(empty,text(emptyText,14,SUB,false),0,-2,0,1);return;
        }
        List<ThumbJob> jobs=new ArrayList<>();
        for(int i=0;i<clips.size();i++){
            ClipStore.Clip clip=clips.get(i);
            LinearLayout row=put(clipList,box(false),-1,-2,i==0?0:10,0);
            row.setMinimumHeight(d(104));row.setPadding(d(10),d(10),d(8),d(10));
            // v0.2.90 (Alien): no red border/tint on the new video; every
            // card uses the same normal panel + thin border.
            GradientDrawable rowShape=shape(PANEL,18);
            rowShape.setStroke(d(1),0xff2b3444);
            row.setBackground(rowShape);
            FrameLayout thumb=add(row,new FrameLayout(this),100,76);
            thumb.setBackground(shape(0xff10151e,12));thumb.setClipToOutline(true);
            ImageView picture=new ImageView(this);picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
            picture.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            thumb.addView(picture,new FrameLayout.LayoutParams(-1,-1));
            FrameLayout playBadge=new FrameLayout(this);
            playBadge.setBackground(shape(0xaa141a24,17));
            playBadge.addView(new Art(this,PLAY,WHITE),
                new FrameLayout.LayoutParams(d(17),d(17),Gravity.CENTER));
            thumb.addView(playBadge,new FrameLayout.LayoutParams(d(34),d(34),Gravity.CENTER));
            Art fallback=new Art(this,PLAY,RED);fallback.setVisibility(View.GONE);
            thumb.addView(fallback,new FrameLayout.LayoutParams(d(30),d(30),Gravity.CENTER));
            TextView duration= center(RecorderService.time(clip.seconds),11,WHITE,true);
            duration.setPadding(d(7),d(2),d(7),d(2));duration.setBackground(shape(0xcc141a24,8));
            FrameLayout.LayoutParams durationLp=new FrameLayout.LayoutParams(-2,-2,
                Gravity.END|Gravity.BOTTOM);
            durationLp.setMargins(0,0,d(5),d(5));thumb.addView(duration,durationLp);
            space(row,12);
            LinearLayout meta=put(row,box(true),0,-1,0,1);meta.setGravity(Gravity.CENTER_VERTICAL);
            String name=displayName277(clip);
            TextView title=add(meta,text(name,14,WHITE,true),-1,-2);
            title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView timing=put(meta,text(clipDate275(clip),12,SUB,false),-1,-2,5,0);
            TextView facts=put(meta,text(HomeScreen271.bytes(clip.bytes)+" · Checking FPS…",12,SUB,false),-1,-2,4,0);
            row.setContentDescription(name+", "+clipDate275(clip));
            click(row,v->open(clip,false));
            // v0.2.79 measured side column: fixed 84dp (the row content
            // height) split into two equal 42dp halves. The dot is centred
            // in the top half and the 3-dot in the bottom half, so both
            // centres sit the same distance from the card centre with a
            // clear gap between them, top/bottom balanced.
            LinearLayout side=put(row,box(true),40,84,0,0);
            boolean opened=prefs(this).getBoolean("opened277."+clipKey(clip),false);
            FrameLayout dotHalf=put(side,new FrameLayout(this),-1,0,0,1);
            View dot=new View(this);
            dot.setBackground(shape(opened?WHITE:GREEN,5));
            dot.setContentDescription(opened?"Opened":"Not opened yet");
            dotHalf.addView(dot,new FrameLayout.LayoutParams(d(10),d(10),Gravity.CENTER));
            FrameLayout menuHalf=put(side,new FrameLayout(this),-1,0,0,1);
            Art options=new Art(this,MORE,SUB);options.setPadding(d(10),0,d(10),0);
            menuHalf.addView(options,new FrameLayout.LayoutParams(d(40),d(40),Gravity.CENTER));
            options.setContentDescription("Options for "+name);click(options,v->clipMenu(options,clip));
            ThumbJob job=new ThumbJob(clip,picture,fallback,timing,facts);
            GalleryMedia272.Info cached=mediaCache.get(job.key);
            if(cached!=null)paintThumb(job,cached);else jobs.add(job);
        }
        loadThumbnails(jobs);
        if(gallery.start+clips.size()<gallery.total){
            TextView next=put(clipList,center("Next page  ›",14,RED,true),-1,48,12,0);
            click(next,v->stepPage(1));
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
            if(!share){prefs(this).edit().putBoolean("opened277."+clipKey(clip),true).apply();
                if(galleryOpen)renderClips();}
        }catch(RuntimeException e){notice(share?"Unable to share this file.":"No video player available.");}
    }
    String clipKey(ClipStore.Clip clip){return clip.uri+"|"+clip.name+"|"+clip.date;}
    String clipTitle(ClipStore.Clip clip){return prefs(this).getString("clipTitle272."+clipKey(clip),clip.name);}
    // v0.2.77: display name DD-MM-YY-HH:MM (display only; the saved file
    // name and file logic are unchanged). A user rename still wins.
    String displayName277(ClipStore.Clip clip){
        String custom=prefs(this).getString("clipTitle272."+clipKey(clip),null);
        if(custom!=null)return custom;
        return "Record "+new SimpleDateFormat("dd-MM-yy-HH:mm",Locale.getDefault()).format(new Date(clip.date));
    }
    String mediaKey(ClipStore.Clip clip){return clipKey(clip)+"|"+clip.bytes+"|"+clip.durationMillis;}
    final class ThumbJob{
        final ClipStore.Clip clip;final String key;final ImageView image;final Art placeholder;final TextView timing,facts;
        ThumbJob(ClipStore.Clip c,ImageView im,Art p,TextView t,TextView f){clip=c;key=mediaKey(c);image=im;placeholder=p;timing=t;facts=f;}
    }
    void paintThumb(ThumbJob job,GalleryMedia272.Info info){
        job.facts.setText(HomeScreen271.bytes(job.clip.bytes)+" · "+
            info.fps().replace(" fps"," FPS")+" · "+info.quality());
        job.facts.setContentDescription(info.quality()+", average encoded file rate "+info.fps());
        if(info.image!=null){job.image.setImageBitmap(info.image);job.placeholder.setVisibility(View.GONE);}
    }
    void cancelThumbs(boolean clear){
        thumbGeneration++;
        if(thumbSignal!=null){try{thumbSignal.cancel();}catch(RuntimeException unavailable){}thumbSignal=null;}
        if(thumbTask!=null){thumbTask.cancel(true);thumbTask=null;thumbnailIo.purge();}
        if(clear)mediaCache.evictAll();
    }
    void loadThumbnails(List<ThumbJob> jobs){
        if(jobs.isEmpty()||!galleryOpen||!active||RecorderService.current!=null||thumbnailIo.isShutdown())return;
        final int token=thumbGeneration;final CancellationSignal signal=new CancellationSignal();thumbSignal=signal;
        final Context app=getApplicationContext();
        thumbTask=thumbnailIo.submit(()->{
            for(ThumbJob job:jobs){
                if(signal.isCanceled()||Thread.currentThread().isInterrupted()||RecorderService.current!=null)break;
                GalleryMedia272.Info got;
                try{got=GalleryMedia272.read(app,job.clip.uri,job.clip.durationMillis,signal);}
                catch(OperationCanceledException cancelled){break;}
                catch(RuntimeException|OutOfMemoryError unavailable){got=new GalleryMedia272.Info();got.durationMs=job.clip.durationMillis;}
                final GalleryMedia272.Info info=got;
                ui.post(()->{
                    if(!galleryOpen||!active||isDestroyed()||token!=thumbGeneration||signal.isCanceled()||RecorderService.current!=null)return;
                    mediaCache.put(job.key,info);paintThumb(job,info);
                });
            }
        });
    }
    void clipMenu(View anchor,ClipStore.Clip clip){
        PopupMenu menu=new PopupMenu(this,anchor);
        String[] labels={"Open",favorite275(clip)?"Remove favorite":"Add to favorites",
            "Rename","Save","Save as","Details","Share","Delete"};
        for(int i=0;i<labels.length;i++)menu.getMenu().add(0,i, i,labels[i]);
        if(Build.VERSION.SDK_INT>=29)menu.getMenu().add(0,8,6,"Repair playback…");
        menu.setOnMenuItemClickListener(item->{
            switch(item.getItemId()){
                case 8:new AlertDialog.Builder(this).setTitle("Repair playback?")
                    .setMessage("Use this if a recording stops playing early or will not seek. A separate compatibility copy is checked without changing the original. Keep this screen open; free space for another video is needed.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Create copy",(d,w)->seekCopy285(clip)).show();break;
                case 0:open(clip,false);break;
                case 1:prefs(this).edit().putBoolean("fav275."+clipKey(clip),!favorite275(clip)).apply();
                    if(galleryOpen){if(galleryFilter275==GalleryFilter284.FAVORITES)loadClips();else renderClips();}break;
                case 2:renameClip(clip);break;
                case 3:new AlertDialog.Builder(this).setTitle("Already saved").setMessage("Movies / 1MB Screen Recorder / "+clip.name)
                        .setPositiveButton("OK",null).show();break;
                case 4:saveAs(clip);break;
                case 5:clipDetails(clip);break;
                case 6:open(clip,true);break;
                case 7:deleteClip(clip);break;
            }
            return true;
        });
        menu.show();
    }
    void renameClip(ClipStore.Clip clip){
        EditText name=new EditText(this);name.setSingleLine(true);name.setText(displayName277(clip));
        LinearLayout body=box(true);body.setPadding(d(20),d(8),d(20),0);
        TextView detail=add(body,text("Changes the title in Recorded Videos. The original saved file is not moved or overwritten.",13,SUB,false),-1,-2);
        add(body,name,-1,-2);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Rename recording").setView(body)
                .setNegativeButton("Cancel",null).setPositiveButton("Rename",null).create();
        dialog.setOnShowListener(x->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=name.getText().toString().trim();
            if(value.isEmpty()||value.length()>100||value.indexOf('/')>=0||value.indexOf('\\')>=0||java.util.regex.Pattern.compile("[\\p{Cntrl}]").matcher(value).find()){
                name.setError("Enter a valid file title");return;
            }
            if(!value.toLowerCase(Locale.ROOT).endsWith(".mp4"))value+=".mp4";
            prefs(this).edit().putString("clipTitle272."+clipKey(clip),value).apply();dialog.dismiss();if(galleryOpen){if(!galleryQuery.isEmpty())loadClips();else renderClips();}
        }));
        dialog.show();
    }
    void clipDetails(ClipStore.Clip clip){
        GalleryMedia272.Info info=mediaCache.get(mediaKey(clip));
        LinearLayout p=sheet("Recording details","");
        statRow(p,"Name",displayName277(clip));statRow(p,"Stored file",clip.name);
        TextView durationRow=statRow(p,"Duration",RecorderService.time(info!=null&&info.durationMs>0?info.durationMs/1000:clip.seconds));
        statRow(p,"File size",HomeScreen271.bytes(clip.bytes));
        TextView resolutionRow=statRow(p,"Resolution",info==null?"Checking…":info.quality());
        TextView fpsRow=statRow(p,"Average file FPS",info==null?"Checking…":info.fps());
        statRow(p,"Location","Movies / 1MB Screen Recorder");
        TextView samplesRow=statRow(p,"Video samples",info!=null&&info.samples>0?""+info.samples:"—");
        if(clip.name.equals(prefs(this).getString("savedName",prefs(this).getString("lastName",""))))option(p,"Session report","",this::savedReport);
        if(info!=null)return;
        // v0.2.111: Details must never sit on Checking… forever. Load the
        // facts if the card had not cached them yet, and after 4 seconds
        // show Unavailable instead (reopening Details retries).
        final boolean[] settled={false};
        Runnable timeout=()->{
            if(settled[0]||isDestroyed())return;settled[0]=true;
            resolutionRow.setText("Unavailable");fpsRow.setText("Unavailable");
        };
        ui.postDelayed(timeout,4000);
        final Context app=getApplicationContext();final String key=mediaKey(clip);
        try{io.execute(()->{
            GalleryMedia272.Info got;
            try{got=GalleryMedia272.read(app,clip.uri,clip.durationMillis,new CancellationSignal());}
            catch(RuntimeException|OutOfMemoryError unavailable){got=null;}
            final GalleryMedia272.Info loaded=got;
            ui.post(()->{
                if(settled[0]||isDestroyed())return;settled[0]=true;ui.removeCallbacks(timeout);
                if(loaded==null){resolutionRow.setText("Unavailable");fpsRow.setText("Unavailable");return;}
                mediaCache.put(key,loaded);
                if(loaded.durationMs>0)durationRow.setText(RecorderService.time(loaded.durationMs/1000));
                resolutionRow.setText(loaded.quality());fpsRow.setText(loaded.fps());
                if(loaded.samples>0)samplesRow.setText(""+loaded.samples);
            });
        });}catch(RuntimeException unavailable){ui.removeCallbacks(timeout);timeout.run();}
    }
    void saveAs(ClipStore.Clip clip){
        if(GalleryExport272.busy.get()){notice("A copy is already being saved.");return;}
        exportSource=clip.uri;
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/mp4")
                .putExtra(Intent.EXTRA_TITLE,clipTitle(clip));
        try{startActivityForResult(intent,SAVE_AS_272);}catch(RuntimeException e){exportSource=null;notice("File picker unavailable.");}
    }
    void finishSaveAs(int result,Intent data){
        android.net.Uri from=exportSource;exportSource=null;
        if(result!=RESULT_OK||data==null||data.getData()==null||from==null)return;
        if(RecorderService.current!=null||RecorderService.savingLate()){notice("Finish recording before saving a copy.");return;}
        android.net.Uri to=data.getData();
        if(!GalleryExport272.busy.compareAndSet(false,true)){notice("A copy is already being saved.");return;}
        notice("Saving a separate copy…");
        Context app=getApplicationContext();
        try{new Thread(()->{
            String message;
            try{GalleryExport272.copy(app,from,to);message="Copy saved. Original unchanged.";}
            catch(Exception|OutOfMemoryError e){message="Copy could not finish. Destination may be incomplete. Original unchanged.";}
            finally{GalleryExport272.busy.set(false);}
            final String done=message;ui.post(()->{if(!isDestroyed()){notice(done);loadClips();}
                else Toast.makeText(app,done,Toast.LENGTH_LONG).show();});
        },"Save recording copy").start();}catch(RuntimeException|OutOfMemoryError e){GalleryExport272.busy.set(false);notice("Could not start copy. Original unchanged.");}
    }
    void seekCopy285(ClipStore.Clip clip){
        if(requesting||waiting!=0||RecorderService.current!=null||RecorderService.savingLate()){
            notice("Finish recording first.");return;
        }
        if(!GalleryExport272.busy.compareAndSet(false,true)){notice("A copy is already being saved.");return;}
        Context app=getApplicationContext();
        try{
            Thread worker=new Thread(()->{
                String message;
                try{message=FlatSave117.manual(app,clip);}
                catch(Exception|OutOfMemoryError failure){message=IdleTail264.reason285(failure);}
                finally{GalleryExport272.busy.set(false);}
                String result=message;
                ui.post(()->{
                    if(!isDestroyed()){notice(result);if(galleryOpen&&active)loadClips();}
                    else Toast.makeText(app,result,Toast.LENGTH_LONG).show();
                });
            },"Verify recording playback");
            worker.start();notice("Checking playback compatibility…");
        }catch(RuntimeException|OutOfMemoryError failure){GalleryExport272.busy.set(false);notice("Could not start copy.");}
    }
    void deleteClip(ClipStore.Clip clip){
        if(GalleryExport272.busy.get()){notice("Finish saving the copy first.");return;}
        new AlertDialog.Builder(this).setTitle("Delete this recording?")
            .setMessage("This removes the video from your device.")
            .setNegativeButton("Cancel",null).setPositiveButton("Delete",(dlg,which)->io.execute(()->{
                boolean ok;
                try{ok=getContentResolver().delete(clip.uri,null,null)>0;}
                catch(RuntimeException e){ok=false;}
                if(ok)prefs(this).edit().remove("clipTitle272."+clipKey(clip)).remove("fav275."+clipKey(clip)).remove("opened277."+clipKey(clip)).apply();
                String msg=ok?"Recording deleted":"Could not delete the recording";
                ui.post(()->{if(!isDestroyed()){mediaCache.remove(mediaKey(clip));notice(msg);loadClips();}});
            })).show();
    }
}
