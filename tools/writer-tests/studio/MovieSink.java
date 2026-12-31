package com.hakunaalabs.screenrecorder.studio;
final class MovieSink extends android.media.MediaMuxer {
 long reorderHintUs;
 void idle(long now){}
 void checkpoint(long activeUs){}
 void stop(long boundary){stop();}
 long finalizedUs(){return 0;}
 boolean keep(){return false;}
 void completed(boolean done){}
}
