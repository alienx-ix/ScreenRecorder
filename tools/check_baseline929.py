"""Validate narrow source-level ordering of the original media path."""
from pathlib import Path
root=Path(__file__).resolve().parents[1]
base=root/'app/src/main/java/com/hakunaalabs/screenrecorder/studio'
s=(base/'RecorderService.java').read_text()
drain=s[s.index('private void drainVideo()'):]
copy=drain.index('writer.stageVideo(codec.getOutputBuffer(index),info,pts);')
defer=drain.index('deferredStats=true;sourcePts=info.presentationTimeUs;arrivalUs=dequeued;')
release=drain.index('} finally {codec.releaseOutputBuffer(index,false);}')
apply=drain.index('if(deferredStats){')
stats=drain.index('pacing.add(sourcePts,arrivalUs);frames++;',apply)
assert copy<defer<release<drain.index("writer.commitStaged();")<apply<stats
assert drain.count('writer.stageVideo(codec.getOutputBuffer(index),info,pts);')==1
assert drain.count('codec.releaseOutputBuffer(index,false);')==1
assert "pacing.add(" not in drain[:release]
assert drain.count("pacing.add(")==1 and "motion.gap(" not in drain[:release]
assert 'sourcePts-pacing.prev' in drain
assert 'boolean deferredStats=false,confirmLive255=false;' in drain
assert drain.index('writer.stageVideo(packet,info,pts);') < release
assert drain.index('writer.commitStaged();') < drain.index('if(confirmLive255){',drain.index('writer.commitStaged();')) < apply
assert drain.count('writer.stageVideo(packet,info,pts);')==1
assert 'if(end){videoEnded=true' in drain
assert 'baselineScope929=c.getPackageName().endsWith(".v0925");' in (base/'Profiles.java').read_text()
assert 'baselineScope929=other.baselineScope929' in (base/'Profiles.java').read_text()
assert '.baseline929' in (base/'Profiles.java').read_text()
print('15 focused source invariants passed: staged queue/release path, local post-release stats, scoped learning.')
