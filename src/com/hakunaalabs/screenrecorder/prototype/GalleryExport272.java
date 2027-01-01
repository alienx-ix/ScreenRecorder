package com.hakunaalabs.screenrecorder.prototype;
import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Save As copies to a new selected empty document; never writes the original. */
final class GalleryExport272 {
    static final AtomicBoolean busy=new AtomicBoolean();
    static long copy(Context c,Uri source,Uri dest)throws Exception{
        if(source==null||dest==null||source.equals(dest))throw new IOException("Choose a new destination");
        try(ParcelFileDescriptor from=c.getContentResolver().openFileDescriptor(source,"r");
            ParcelFileDescriptor to=c.getContentResolver().openFileDescriptor(dest,"rw")){
            if(from==null||to==null)throw new IOException("Could not open files");
            StructStat a=Os.fstat(from.getFileDescriptor()),b=Os.fstat(to.getFileDescriptor());
            if(!OsConstants.S_ISREG(a.st_mode)||!OsConstants.S_ISREG(b.st_mode)||a.st_size<=0||b.st_size!=0||
                    a.st_dev==b.st_dev&&a.st_ino==b.st_ino)
                throw new IOException("Choose a new empty local file. Original unchanged.");
            try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(from);
                FileOutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(to)){
                byte[] buffer=new byte[128*1024];long copied=0;int n;
                while((n=in.read(buffer))!=-1){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Copy interrupted");
                    if(n==0)continue;if(copied>a.st_size-n)throw new IOException("Original size changed");
                    out.write(buffer,0,n);copied+=n;
                }
                out.flush();out.getFD().sync();
                if(copied!=a.st_size||Os.fstat(to.getFileDescriptor()).st_size!=copied)throw new IOException("Incomplete copy");
                return copied;
            }
        }
    }
}
