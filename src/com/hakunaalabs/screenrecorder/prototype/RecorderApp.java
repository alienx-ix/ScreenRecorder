package com.hakunaalabs.screenrecorder.prototype;

import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.content.SharedPreferences;
import android.os.Build;
import java.util.List;
import java.util.Date;

/** Local-only crash journal. Android retains authority over process termination. */
public final class RecorderApp extends Application {
    @Override public void onCreate(){
        super.onCreate();
        try{
            java.io.File cache=getCacheDir();
            java.io.File[] leftovers=cache==null?null:cache.listFiles((dir,name)->name.startsWith("recorder-benchmark-")&&name.endsWith(".mp4"));
            if(leftovers!=null)for(java.io.File f:leftovers)f.delete();
        }catch(RuntimeException ignored){}
        SharedPreferences prefs=Profiles.prefs(this);
        long previous=prefs.getLong("processStartedAt",0);
        boolean capturing=prefs.getBoolean("captureInProgress",false);
        String reported=prefs.getString("pendingCrash","");
        Thread.UncaughtExceptionHandler prior=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,problem)->{
            // Best effort only; OOM or native process death can prevent writes.
            try{
                StringBuilder report=new StringBuilder("Unexpected app failure: ")
                        .append(problem.getClass().getSimpleName());
                if(problem.getMessage()!=null)report.append(" · ").append(limit(problem.getMessage(),500));
                report.append("\nThread: ").append(thread.getName()).append("\nTime: ").append(new Date());
                Throwable cause=problem.getCause();
                if(cause!=null && cause!=problem)report.append("\nCause: ").append(cause.getClass().getSimpleName())
                        .append(cause.getMessage()==null?"":" · "+limit(cause.getMessage(),350));
                int count=0;
                for(StackTraceElement frame:problem.getStackTrace()){
                    if(count++>=8)break;
                    report.append("\n  ").append(frame);
                }
                prefs.edit().putString("pendingCrash",report.toString()).commit();
            }catch(Throwable ignored){}
            if(prior!=null)prior.uncaughtException(thread,problem);
            else {android.os.Process.killProcess(android.os.Process.myPid());System.exit(10);}
        });
        try{
            if(reported.isEmpty() && Build.VERSION.SDK_INT>=30 && previous>0){
                ActivityManager manager=getSystemService(ActivityManager.class);
                List<ApplicationExitInfo> exits=manager.getHistoricalProcessExitReasons(getPackageName(),0,4);
                for(ApplicationExitInfo exit:exits){
                    if(exit.getTimestamp()<previous || !getPackageName().equals(exit.getProcessName()))continue;
                    int reason=exit.getReason();
                    if(capturing || abnormal(reason)){
                        reported="Previous session ended: "+exitLabel(reason)+"\nTime: "+new Date(exit.getTimestamp())+
                                "\nAndroid reason code: "+reason+" · status "+exit.getStatus()+
                                (exit.getDescription()==null?"":"\n"+limit(exit.getDescription(),700));
                    }
                    break;
                }
            }
        }catch(RuntimeException ignored){}
        if(capturing && reported.isEmpty())
            reported="Android terminated the recorder before saving completed. Exact system reason unavailable.";
        SharedPreferences.Editor edit=prefs.edit().putLong("processStartedAt",System.currentTimeMillis())
                .putBoolean("captureInProgress",false).remove("pendingCrash");
        if(!reported.isEmpty()){
            if(capturing)reported+="\nRecording may be incomplete.";
            edit.putString("report",reported).putString("crashReport",reported);
            RecorderService.message=reported.split("\n",2)[0];
        }
        edit.apply();
    }
    static String limit(String s,int max){return s.length()>max?s.substring(0,max)+"…":s;}
    static boolean abnormal(int reason){
        return reason==ApplicationExitInfo.REASON_CRASH || reason==ApplicationExitInfo.REASON_CRASH_NATIVE ||
                reason==ApplicationExitInfo.REASON_ANR || reason==ApplicationExitInfo.REASON_INITIALIZATION_FAILURE;
    }
    static String exitLabel(int reason){
        switch(reason){
            case ApplicationExitInfo.REASON_CRASH:return "Java crash";
            case ApplicationExitInfo.REASON_CRASH_NATIVE:return "Native crash";
            case ApplicationExitInfo.REASON_ANR:return "App not responding (ANR)";
            case ApplicationExitInfo.REASON_LOW_MEMORY:return "Android low-memory termination";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:return "Android resource limit";
            case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:return "Application initialization failure";
            case ApplicationExitInfo.REASON_DEPENDENCY_DIED:return "System dependency terminated";
            case ApplicationExitInfo.REASON_SIGNALED:return "Process killed by signal";
            case ApplicationExitInfo.REASON_USER_REQUESTED:
            case ApplicationExitInfo.REASON_USER_STOPPED:return "Stopped by user or Android";
            case ApplicationExitInfo.REASON_PERMISSION_CHANGE:return "Permission changed";
            case ApplicationExitInfo.REASON_PACKAGE_UPDATED:
            case ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE:return "App update or package state change";
            case ApplicationExitInfo.REASON_EXIT_SELF:return "Process exited";
            default:return "Android process termination";
        }
    }
}
