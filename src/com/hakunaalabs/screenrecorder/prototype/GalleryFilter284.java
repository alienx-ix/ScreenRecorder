package com.hakunaalabs.screenrecorder.prototype;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/** Pure metadata predicate. Construct on the gallery worker; do not use during capture. */
final class GalleryFilter284 {
    static final int ALL=0, TODAY=1, FAVORITES=2;
    // One instance is confined to one query/worker. SimpleDateFormat is not thread-safe.
    private final int mode;
    private final Locale locale;
    private final String query;
    private final Map<String, ?> prefs;
    private final long dayStart, dayEnd;
    private final SimpleDateFormat labelDate;

    GalleryFilter284(int mode,String query,Map<String,?> prefs,
                     long now, Locale locale, TimeZone zone) {
        if(mode<ALL||mode>FAVORITES)throw new IllegalArgumentException("Unknown gallery filter");
        this.mode=mode;this.locale=locale;
        this.query=query==null?"":query.trim().toLowerCase(locale);
        this.prefs=prefs;
        Calendar day=Calendar.getInstance(zone,locale);
        day.setTimeInMillis(now);
        day.set(Calendar.HOUR_OF_DAY,0);day.set(Calendar.MINUTE,0);
        day.set(Calendar.SECOND,0);day.set(Calendar.MILLISECOND,0);
        dayStart=day.getTimeInMillis();
        day.add(Calendar.DATE,1);dayEnd=day.getTimeInMillis();
        labelDate=new SimpleDateFormat("dd-MM-yy-HH:mm",locale);
        labelDate.setTimeZone(zone);
    }
    boolean active(){ return mode!=ALL || !query.isEmpty(); }
    static String key(String uri,String original,long date){return uri+"|"+original+"|"+date;}
    boolean matches(String uri,String original,long date){
        if(mode==TODAY && (date<dayStart||date>=dayEnd))return false;
        if(!active())return true;
        String key=key(uri,original,date);
        if(mode==FAVORITES && !Boolean.TRUE.equals(prefs.get("fav275."+key)))return false;
        if(query.isEmpty())return true;
        Object value=prefs.get("clipTitle272."+key);
        String title=value instanceof String?(String)value:original;
        String display=value instanceof String?title:"Record "+labelDate.format(new Date(date));
        return contains(display)||contains(title)||contains(original);
    }
    private boolean contains(String text){return text!=null&&text.toLowerCase(locale).contains(query);}
}
