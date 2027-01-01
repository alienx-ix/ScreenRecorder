from pathlib import Path
import sys
root=Path(__file__).resolve().parents[1];src=next((root/'app/src/main').rglob('MainActivity.java')).parent
ui=(src/'MainActivity.java').read_text(); clips=(src/'ClipStore.java').read_text()
def check(expr):
 assert expr
checks=[
 'put(homePage,scroll,-1,0,0,1)' in ui,
 'recordingsFooter=add(homePage,box(false),-1,-2)' in ui and 'recordingsFooter.setMinimumHeight(d(HomeLayout272.footerHeight(windowHeight)))' in ui,
 'clipList=put(list,box(true)' in ui and 'galleryScroll=put(historyBox,new ScrollView(this)' in ui,
 'historyBox=put(root' not in ui,
 'homePage.setVisibility(View.GONE)' in ui and 'historyBox.setVisibility(View.VISIBLE)' in ui,
 'galleryOpen=false;cancelClips();cancelThumbs(true);unregisterGalleryBack()' in ui,
 'if(galleryOpen)closeVideos();else super.onBackPressed()' in ui,
 'getOnBackInvokedDispatcher().registerOnBackInvokedCallback' in ui,
 'if(!idle&&galleryOpen)closeVideos()' in ui,
 'if(!galleryOpen){clipIo.execute(()->{try{ClipStore.retryPublish(app)' in ui,
 'if(!galleryOpen||!active||isDestroyed()||id!=loadVersion' in ui,
 'galleryLoading=false;gallery=new ClipStore.Page();renderClips()' in ui,
 'savedReport()' in ui and 'Share recording' in ui and 'Delete this recording?' in ui,
 'Recovery.busy?Recovery.status:homeEstimate()' in ui,
 'PresetPreview249.summary' in ui and 'HomeScreen271.estimate(targetDescription())' in ui,
 'Device temperature (battery sensor)' in ui and 'DisplayStatus948.label' in ui,
 'out.storage.add(cur.isNull(2)?-1:cur.getLong(2))' in clips,
 'out.available=true' in clips and 'if(cur==null)return out' in clips,
 'HomeScreen271.homeNotice(msg)' in ui,
 'HomeLayout272.distribute' in ui and 'scroll.setFillViewport(true)' in ui,
 'fields[f]=put(r,center' in ui and 'click(r,v->chooseField(f))' in ui,
 'out.putInt("galleryPage271",galleryPage)' in ui,
]
checks += [
 'HomeLayout272.footerBottom' in ui and 'HomeLayout272.footerWidth' in ui and 'videosButton.setMinimumHeight(d(48))' in ui and 'homeUsed()' in ui and 'homeBase(preferred)' in ui,
 'storageBar.volume(gallery.volumeTotal,gallery.free)' in ui and 'getTotalBytes()' in clips,
 'PopupMenu menu=new PopupMenu(this,anchor)' in ui and '{"Open","Rename","Save","Save as","Details","Share","Delete"}' in ui,
 'GalleryMedia272.read' in ui and 'token!=thumbGeneration' in ui and 'signal.isCanceled()' in ui,
 'thumbnailIo.shutdownNow()' in ui and 'clipList.removeAllViews();homePage.setVisibility(View.VISIBLE)' in ui,
 'GalleryExport272.busy.get()' in ui and 'Intent.ACTION_CREATE_DOCUMENT' in ui,
 'Original unchanged' in ui and 'Changes the title in Recording Videos' in ui,
]
for x in checks:check(x)
print('PASS',len(checks),'fixed home, page navigation, publication retry, storage and warning source invariants')
if len(sys.argv)>1:
 old=next((Path(sys.argv[1])/'app/src/main').rglob('MainActivity.java')).parent
 for f in old.glob('*.java'):
  if f.name in ['MainActivity.java','ClipStore.java','RecorderService.java']:continue
  assert f.read_bytes()==(src/f.name).read_bytes(),f.name
 assert (old/'RecorderService.java').read_text().replace('0.2.70 / 74','0.2.73 / 77')==(src/'RecorderService.java').read_text()
 old_clip=(old/'ClipStore.java').read_text()
 assert old_clip.split('    static final class Clip {')[0]==clips.split('    static final class Clip {')[0]
 print('PASS all production recording, codec, muxer, recovery and planner source unchanged (report version only); ClipStore changes limited to gallery Page/recent')
