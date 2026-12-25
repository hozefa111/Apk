package com.hozefa.threepattipro.nativeapp;

import android.view.*;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import java.lang.reflect.*;
import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;

/** Points against computers stay apart from the main points on every screen. Synthetic data only; the gateway is stopped first. */
public class ScoreKindScreensTest {
    private static Object get(MainActivity a,String name){try{Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(a);}catch(Exception e){throw new AssertionError(e);}}
    private static void set(MainActivity a,String name,Object value){try{Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);f.set(a,value);}catch(Exception e){throw new AssertionError(e);}}
    private static Object call(MainActivity a,String name,Class<?>[] types,Object... values){try{Method m=MainActivity.class.getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(a,values);}catch(Exception e){throw new AssertionError(e);}}
    private static void open(MainActivity a,int tab){set(a,"tab",tab);call(a,"render",new Class<?>[]{boolean.class},true);}
    private static void texts(View v,List<String> out){if(v.getVisibility()!=View.VISIBLE)return;if(v instanceof TextView)out.add(((TextView)v).getText().toString());if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)texts(((ViewGroup)v).getChildAt(i),out);}
    private static List<String> shown(MainActivity a){List<String> out=new ArrayList<>();texts((View)get(a,"content"),out);return out;}
    private static void has(MainActivity a,String... wanted){List<String> all=shown(a);for(String w:wanted)assertTrue(w+" is missing in "+all,all.contains(w));}
    private static void hasNot(MainActivity a,String... unwanted){List<String> all=shown(a);for(String w:unwanted)assertFalse(w+" must not be in "+all,all.contains(w));}
    private static View described(View v,String text){if(text.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){View found=described(((ViewGroup)v).getChildAt(i),text);if(found!=null)return found;}return null;}
    private static void choose(MainActivity a,boolean computer){View choice=described((View)get(a,"content"),computer?"Computer scores":"Main scores");assertNotNull("The switch is on this page",choice);assertTrue(choice.performClick());assertEquals(computer,get(a,"computerScores"));}
    private static Map<String,Object> seat(String id,String kind){return FirebaseGateway.map("playerId",id,"kind",kind);}
    private static Map<String,Object> round(String id,String source,int minute,Map<String,Object> scores,Object participants){
        Map<String,Object> r=FirebaseGateway.map("id",id,"type","hukum","source",source,"timestamp","2026-10-20T10:"+minute+":00Z","bid",155,"playerIds",scores.containsKey("b")?Arrays.asList("a","b","c"):Arrays.asList("a"),"hukumId","a","hukumName","Player a","partnerIds",Arrays.asList("b"),"partnerNames",Arrays.asList("Player b"),"nonPartnerIds",Arrays.asList("c"),"nonPartnerNames",Arrays.asList("Player c"),"result","win","scoreChanges",scores);
        if(participants!=null)r.put("participants",participants);return r;
    }
    /** a: 310 at the real table, 40 online with friends, 1000 against computers. */
    private static void seed(MainActivity a){
        assertTrue(BuildConfig.USE_EMULATORS);((FirebaseGateway)get(a,"api")).stop();a.syncProblem(null,0,false);a.syncState(false);
        List<Map<String,Object>> p=new ArrayList<>();for(String id:Arrays.asList("a","b","c"))p.add(FirebaseGateway.map("id",id,"name","Player "+id,"active",true));
        List<Map<String,Object>> r=new ArrayList<>();
        r.add(round("manual","manual",10,FirebaseGateway.map("a",310,"b",155,"c",0),null));
        r.add(round("friends","online",20,FirebaseGateway.map("a",40,"b",20,"c",0),Arrays.asList(seat("a","human"),seat("b","human"),seat("c","human"))));
        r.add(round("computers","online",30,FirebaseGateway.map("a",1000,"bot_x",500,"bot_y",0),Arrays.asList(seat("a","human"),seat("bot_x","bot"),seat("bot_y","bot"))));
        List<Map<String,Object>> s=new ArrayList<>();s.add(FirebaseGateway.map("id","table","sessionName","Friday table","source","manual","startTime","2026-10-20T09:00:00Z","endTime",null));
        a.dataUpdated(p,r,s);a.syncTimestamp(1000);a.syncState(true);set(a,"ranksSessions",false);set(a,"rankFilter","all");
    }
    @Test public void everyScreenKeepsTheTwoScoresApart(){
        try(ActivityScenario<MainActivity> s=ActivityScenario.launch(MainActivity.class)){s.onActivity(a->{
            seed(a);assertEquals("The app opens with the main scores",false,get(a,"computerScores"));
            open(a,0);has(a,"✓ Main","vs Computer","Player a (+350)");hasNot(a,"Player a (+1350)","Player a (+1000)");choose(a,true);has(a,"✓ vs Computer","Player a (+1000)","Lifetime points against the computer");
            open(a,3);has(a,"✓ vs Computer","+1000");hasNot(a,"+350","+1350","No saved lifetime rounds available yet.");for(String t:shown(a))assertFalse("A table session is running, so this would be wrong: "+t,t.contains("No active session"));
            choose(a,false);has(a,"✓ Main","+350","+175");hasNot(a,"+1000","+1350");assertTrue("The running session is named for the main scores",shown(a).stream().anyMatch(t->t.startsWith("Current session  ")));
            open(a,1);has(a,"+350","+1000","Main","vs Computer","+175");
            set(a,"profileId","a");open(a,5);has(a,"+350 · 2 rounds","+1000 · 1 round","+350");choose(a,true);has(a,"+1000","1W / 0L");choose(a,false);has(a,"2W / 0L");
            open(a,4);assertEquals("History keeps every round",3L,shown(a).stream().filter(t->t.startsWith("Bid 155")).count());assertEquals("Only the computer round is marked",1L,shown(a).stream().filter(t->t.startsWith("Bid 155")&&t.endsWith(" · vs Computer")).count());
            open(a,10);hasNot(a,"+1000","+1350");choose(a,true);has(a,"+1000");choose(a,false);
            open(a,11);assertNotNull(described((View)get(a,"content"),"Computer scores"));open(a,8);assertNotNull(described((View)get(a,"content"),"Computer scores"));open(a,0);
        });}
    }
    @Test public void nothingIsLostBetweenTheTwoScores(){
        try(ActivityScenario<MainActivity> s=ActivityScenario.launch(MainActivity.class)){s.onActivity(a->{
            seed(a);Class<?>[] types={String.class,boolean.class};int[] old={1350,175,0};String[] ids={"a","b","c"};
            for(int i=0;i<3;i++)assertEquals(ids[i],old[i],(int)call(a,"balanceOf",types,ids[i],false)+(int)call(a,"balanceOf",types,ids[i],true));
            @SuppressWarnings("unchecked") List<Object> all=(List<Object>)get(a,"cachedGames"),main=(List<Object>)get(a,"mainGames"),computer=(List<Object>)get(a,"computerGames");assertEquals(3,all.size());assertEquals(2,main.size());assertEquals(1,computer.size());
        });}
    }
    @Test public void theChosenScoreSurvivesTurningThePhone(){
        try(ActivityScenario<MainActivity> s=ActivityScenario.launch(MainActivity.class)){
            s.onActivity(a->{seed(a);open(a,3);choose(a,true);});s.recreate();s.onActivity(a->{assertEquals(true,get(a,"computerScores"));((FirebaseGateway)get(a,"api")).stop();set(a,"computerScores",false);});
        }
    }
}
