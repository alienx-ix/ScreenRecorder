package com.hakunaalabs.screenrecorder.prototype;

import java.util.*;

/** Separates test-first UI readiness from actual recording permission. */
final class CustomGate951 {
    private String testedScope;
    void lock(){testedScope=null;}
    boolean unlocked(String scope){return testedScope!=null&&testedScope.equals(scope);}
    boolean unlock(String scope,Collection<CustomMatrix950.Entry> entries,boolean cancelled){
        if(cancelled||CustomMatrix950.confirmed(entries).isEmpty()){lock();return false;}
        testedScope=scope;return true;
    }
    /** Every displayed field value belongs to at least one complete confirmed tuple. */
    static int[] options(Collection<CustomMatrix950.Entry> entries,int field){
        TreeSet<Integer> values=new TreeSet<>();
        for(CustomMatrix950.Entry e:entries)if(e.confirmed())values.add(e.field(field));
        int[] result=new int[values.size()];int i=0;
        for(int value:values)result[i++]=value;
        return result;
    }
    static CustomMatrix950.Entry choice(Collection<CustomMatrix950.Entry> entries,CustomMatrix950.Entry wanted,int field){
        CustomMatrix950.Entry exact=CustomMatrix950.exact(entries,wanted);
        return exact!=null?exact:CustomMatrix950.alternative(entries,wanted,field);
    }
    static boolean mayRecord(Collection<CustomMatrix950.Entry> entries,CustomMatrix950.Entry current){
        return CustomMatrix950.exact(entries,current)!=null;
    }
}
