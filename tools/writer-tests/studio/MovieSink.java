package com.hakunaalabs.screenrecorder.prototype;
final class MovieSink extends android.media.MediaMuxer {
 long reorderHintUs;
 void idle(long now){}
 boolean keep(){return false;}
 void completed(boolean done){}
}
