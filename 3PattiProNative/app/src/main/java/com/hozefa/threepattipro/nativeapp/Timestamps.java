package com.hozefa.threepattipro.nativeapp;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers parsed ISO timestamps. Sorting and session matching compare the same few
 * hundred dates thousands of times per screen; parsing each comparison froze the UI.
 * Used by the UI thread and the analytics worker. Results equal Instant.parse exactly.
 */
final class Timestamps {
    static final int LIMIT=20_000;
    private static final Instant INVALID=Instant.MIN;
    private static final Map<String,Instant> PARSED=new ConcurrentHashMap<>();
    private Timestamps(){}
    /** The parsed instant, or null when the value is not a valid ISO timestamp. */
    static Instant instant(Object value){
        String text=String.valueOf(value);
        Instant known=PARSED.get(text);
        if(known==null){
            try{known=Instant.parse(text);}catch(RuntimeException invalid){known=INVALID;}
            if(PARSED.size()>=LIMIT)PARSED.clear();
            PARSED.put(text,known);
        }
        return known==INVALID?null:known;
    }
    static long millis(Object value,long fallback){
        Instant parsed=instant(value);
        try{return parsed==null?fallback:parsed.toEpochMilli();}
        catch(ArithmeticException outOfRange){return fallback;}
    }
    static int size(){return PARSED.size();}
}
