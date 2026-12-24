package com.hozefa.threepattipro.nativeapp;

import static org.junit.Assert.*;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.junit.*;

/** Regressions found by reading the code. Synthetic local data only; no Firebase writes. */
public class BugSweepTest {
    @Before public void sandboxOnly(){Assume.assumeTrue(BuildConfig.USE_EMULATORS);}
    private static java.lang.reflect.Field field(String name)throws Exception{java.lang.reflect.Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);return f;}
    private static Object get(MainActivity a,String name){try{return field(name).get(a);}catch(Exception e){throw new AssertionError(e);}}
    private static void set(MainActivity a,String name,Object value){try{field(name).set(a,value);}catch(Exception e){throw new AssertionError(e);}}
    private static Object call(MainActivity a,String name,Class<?>[] types,Object... args){try{java.lang.reflect.Method m=MainActivity.class.getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(a,args);}catch(Exception e){throw new AssertionError(e);}}
    private static List<Map<String,Object>> roster(String benched){
        List<Map<String,Object>> out=new ArrayList<>();
        for(String id:Arrays.asList("a","b","c","d","e"))out.add(FirebaseGateway.map("id",id,"name","Player "+id,"active",!id.equals(benched),"createdAt","2026-01-01T00:00:00Z"));
        return out;
    }
    private static void offline(MainActivity a){((FirebaseGateway)get(a,"api")).stop();}
    @Test public void benchingASelectedPartnerDoesNotLockTheRoundForm(){
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(a->{
                offline(a);set(a,"loggedIn",true);set(a,"tab",2);call(a,"resetRound",new Class<?>[]{});
                a.dataUpdated(roster(null),new ArrayList<>(),new ArrayList<>());a.syncState(true);
                set(a,"hukum","a");set(a,"outcome","win");@SuppressWarnings("unchecked") Set<String> partners=(Set<String>)get(a,"partners");partners.addAll(Arrays.asList("b","c"));
                assertEquals(true,call(a,"validRound",new Class<?>[]{}));
                a.dataUpdated(roster("c"),new ArrayList<>(),new ArrayList<>());
                assertEquals(Collections.singleton("b"),partners);
                assertEquals("The round can still be saved with the remaining partner",true,call(a,"validRound",new Class<?>[]{}));
                a.dataUpdated(roster("a"),new ArrayList<>(),new ArrayList<>());
                assertNull("A benched Hukum must be chosen again",get(a,"hukum"));call(a,"resetRound",new Class<?>[]{});
            });
        }
    }
    @Test public void adminCanOpenRoundEditorAndReviewCorrectedPoints(){
        Map<String,Object> round=FirebaseGateway.map("id","r","type","hukum","source","manual","timestamp","2026-01-01T00:00:00Z","_updateTime","sdk1:test","bid",155,"hukumId","a","hukumName","Player a","partnerIds",Arrays.asList("b"),"partnerNames",Arrays.asList("Player b"),"nonPartnerIds",Arrays.asList("c"),"nonPartnerNames",Arrays.asList("Player c"),"playerIds",Arrays.asList("a","b","c"),"result","win","scoreChanges",new HashMap<>(ScoreRules.calculate(Arrays.asList("a","b","c"),155,"a",Arrays.asList("b"),"win")));
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(a->{offline(a);a.dataUpdated(roster(null),new ArrayList<>(Collections.singletonList(round)),new ArrayList<>());set(a,"loggedIn",true);call(a,"roundActions",new Class<?>[]{Map.class},round);});
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Edit round")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(androidx.test.espresso.action.ViewActions.click());
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Hukum Lose")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(androidx.test.espresso.action.ViewActions.scrollTo(),androidx.test.espresso.action.ViewActions.click());
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Review changes")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(androidx.test.espresso.action.ViewActions.click());
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText(org.hamcrest.CoreMatchers.containsString("Player a: -465"))).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
        }
    }
    @Test public void restoredSessionIsVisibleAgain(){
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(a->{
                offline(a);Map<String,Object> session=FirebaseGateway.map("id","restored","sessionName","Restored","startTime","2026-01-01T00:00:00Z","endTime","2026-01-01T01:00:00Z");
                a.dataUpdated(roster(null),new ArrayList<>(),new ArrayList<>());
                @SuppressWarnings("unchecked") Set<String> removed=(Set<String>)get(a,"removedSessionIds");removed.add("restored");
                a.dataUpdated(roster(null),new ArrayList<>(),new ArrayList<>(Collections.singletonList(session)));
                assertEquals(1,((List<?>)call(a,"rankSessions",new Class<?>[]{})).size());
            });
        }
    }
    @Test public void backupSurvivesScreenRecreationWhileChoosingTheFile()throws Exception{
        byte[] backup="{\"synthetic\":true}".getBytes(StandardCharsets.UTF_8);
        File target=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir(),"backup-target.json");
        Files.write(target.toPath(),"an older and much longer file that must be replaced completely".getBytes(StandardCharsets.UTF_8));
        try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
            scenario.onActivity(a->{try{Files.write(((File)call(a,"pendingExportFile",new Class<?>[]{})).toPath(),backup);}catch(Exception e){throw new AssertionError(e);}});
            scenario.recreate();
            scenario.onActivity(a->a.onActivityResult(700,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(target))));
            long end=System.currentTimeMillis()+10000;
            while(System.currentTimeMillis()<end&&!Arrays.equals(backup,Files.readAllBytes(target.toPath())))Thread.sleep(100);
            assertArrayEquals(backup,Files.readAllBytes(target.toPath()));
        }finally{target.delete();}
    }
}
