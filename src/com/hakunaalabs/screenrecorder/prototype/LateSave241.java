package com.hakunaalabs.screenrecorder.prototype;

/** Identity gate for a writer whose normal bounded stop timed out.
 * Held until its completion has been observed on the main service thread. */
final class LateSave241 {
    private Object owner;
    synchronized boolean active(){return owner!=null;}
    synchronized boolean hold(Object writer){
        if(writer==null||owner!=null)return false;
        owner=writer;return true;
    }
    synchronized boolean release(Object writer){
        if(owner!=writer||writer==null)return false;
        owner=null;return true;
    }
}
