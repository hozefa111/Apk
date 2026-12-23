package com.hozefa.threepattipro.nativeapp;

import static org.junit.Assert.*;
import java.time.Instant;
import java.util.*;
import org.junit.Test;

public class TimestampsTest {
    @Test public void cachedValuesMatchDirectParsingIncludingPrecisionAndInvalidInput(){
        for(int pass=0;pass<2;pass++){
            for(String value:Arrays.asList("2026-10-29T16:18:00Z","2026-10-29T16:18:00.123456789Z","1969-12-31T23:59:59.999Z"))
                assertEquals(Instant.parse(value),Timestamps.instant(value));
            for(Object value:Arrays.asList(null,"","not a date",42L,"2026-10-29"))assertNull(Timestamps.instant(value));
            assertEquals(-7,Timestamps.millis("broken",-7));
            assertEquals("Unrepresentable milliseconds use the fallback",5,Timestamps.millis("+1000000000-12-31T23:59:59Z",5));
            assertEquals(5,Timestamps.millis(Instant.MIN.toString(),5));
        }
        assertEquals(Long.MIN_VALUE,AdvancedAnalytics.time("broken"));
    }
    @Test public void cacheStaysBounded(){
        for(int i=0;i<Timestamps.LIMIT+50;i++)Timestamps.instant(Instant.ofEpochSecond(i).toString());
        assertTrue(Timestamps.size()<=Timestamps.LIMIT);
    }
    @Test public void membershipCheckMatchesTheSetItReplaced(){
        List<Object> ids=Arrays.asList("a",null,"",7L,"b");
        for(String id:Arrays.asList("a","b","7","","c",null,"null"))
            assertEquals(String.valueOf(id),AdvancedAnalytics.ids(ids).contains(id),AdvancedAnalytics.has(ids,id));
        assertFalse(AdvancedAnalytics.has("a","a"));assertFalse(AdvancedAnalytics.has(null,"a"));
    }
}
