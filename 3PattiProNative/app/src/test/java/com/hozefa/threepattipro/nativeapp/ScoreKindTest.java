package com.hozefa.threepattipro.nativeapp;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ScoreKindTest {
    private Map<String,Object> row(Object... pairs){Map<String,Object> out=new LinkedHashMap<>();for(int i=0;i<pairs.length;i+=2)out.put((String)pairs[i],pairs[i+1]);return out;}
    private Map<String,Object> seat(String id,String kind){return row("playerId",id,"kind",kind);}
    private Map<String,Object> round(int n,String source,List<Map<String,Object>> seats,Map<String,Object> scores){Map<String,Object> r=row("id","r"+n,"type","hukum","source",source,"timestamp","2026-10-20T10:00:0"+n+"Z","playerIds",Arrays.asList("a","b"),"scoreChanges",scores);if(seats!=null)r.put("participants",seats);return r;}
    private final Map<String,Object> manual=round(1,"manual",null,row("a",100L,"b",-100L));
    private final Map<String,Object> friends=round(2,"online",Arrays.asList(seat("a","human"),seat("b","human")),row("a",30L,"b",-30L));
    private final Map<String,Object> computer=round(3,"online",Arrays.asList(seat("a","human"),seat("b","human"),seat("bot_x","bot")),row("a",7L,"b",-5L,"bot_x",-2L));
    private final List<Map<String,Object>> all=Arrays.asList(computer,friends,manual);
    private final List<Map<String,Object>> roster=Arrays.asList(row("id","a","name","Alpha"),row("id","b","name","Beta"));
    private long points(List<Map<String,Object>> rounds,String id){return new ScoreboardModel(roster,rounds,Collections.emptyList()).byId.get(id).points;}
    @Test public void onlyOnlineRoundsWithAComputerAreComputerRounds(){assertFalse(ScoreKind.computer(manual));assertFalse(ScoreKind.computer(friends));assertTrue(ScoreKind.computer(computer));assertFalse(ScoreKind.computer(null));}
    @Test public void legacyRoundWithoutSourceStaysMain(){Map<String,Object> old=new HashMap<>(manual);old.remove("source");assertFalse(ScoreKind.computer(old));}
    @Test public void computerIdsIdentifyRoundsWithoutSeatDetails(){assertTrue(ScoreKind.computer(round(4,"online",null,row("a",1L,"bot_y",-1L))));Map<String,Object> ids=round(5,"online",null,row("a",1L));ids.put("participantIds",Arrays.asList("a","bot_z"));assertTrue(ScoreKind.computer(ids));}
    @Test public void totalsAreSeparateAndAddUpToTheOldTotal(){
        List<Map<String,Object>> main=ScoreKind.select(all,false),bots=ScoreKind.select(all,true);
        assertEquals(130,points(main,"a"));assertEquals(7,points(bots,"a"));
        for(String id:Arrays.asList("a","b"))assertEquals(points(all,id),points(main,id)+points(bots,id));
        assertEquals(all.size(),main.size()+bots.size());assertEquals(Arrays.asList(friends,manual),main);
    }
    @Test public void onlineWinRateCountsOnlyItsOwnRounds(){assertEquals(1,AdvancedAnalytics.stats("a",ScoreKind.select(all,true)).played);assertEquals(2,AdvancedAnalytics.stats("a",ScoreKind.select(all,false)).played);}
}
