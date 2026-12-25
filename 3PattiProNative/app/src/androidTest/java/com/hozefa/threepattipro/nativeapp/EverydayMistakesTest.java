package com.hozefa.threepattipro.nativeapp;

import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.lang.reflect.*;
import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;

/** Small mistakes found while reading the whole app, each kept fixed. Synthetic data only; the gateway is stopped first. */
public class EverydayMistakesTest {
    private static Object get(Object target,String name){try{Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}catch(Exception e){throw new AssertionError(e);}}
    private static void set(MainActivity a,String name,Object value){try{Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);f.set(a,value);}catch(Exception e){throw new AssertionError(e);}}
    private static void call(MainActivity a,String name){try{Method m=MainActivity.class.getDeclaredMethod(name);m.setAccessible(true);m.invoke(a);}catch(Exception e){throw new AssertionError(e);}}
    private static void open(MainActivity a,int tab){try{set(a,"tab",tab);Method m=MainActivity.class.getDeclaredMethod("render",boolean.class);m.setAccessible(true);m.invoke(a,true);}catch(Exception e){throw new AssertionError(e);}}
    private static View find(View root,String text){if(root instanceof TextView&&((TextView)root).getText().toString().equals(text))return root;if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){View found=find(g.getChildAt(i),text);if(found!=null)return found;}}return null;}
    private static EditText field(View root){if(root instanceof EditText)return (EditText)root;if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){EditText found=field(g.getChildAt(i));if(found!=null)return found;}}return null;}
    private static void idle(){InstrumentationRegistry.getInstrumentation().waitForIdleSync();}
    private static void seed(MainActivity a){
        assertTrue(BuildConfig.USE_EMULATORS);((FirebaseGateway)get(a,"api")).stop();a.syncProblem(null,0,false);a.syncState(false);
        List<Map<String,Object>> p=new ArrayList<>();for(String id:Arrays.asList("a","b","c","d"))p.add(FirebaseGateway.map("id",id,"name","Player "+id,"active",true));
        List<Map<String,Object>> r=new ArrayList<>();r.add(FirebaseGateway.map("id","only-round","type","hukum","timestamp","2026-10-20T10:00:00Z","playerIds",Arrays.asList("a","b","c","d"),"hukumId","a","partnerIds",Arrays.asList("b"),"result","win","scoreChanges",FirebaseGateway.map("a",360,"b",180,"c",0,"d",0)));
        a.dataUpdated(p,r,new ArrayList<>());a.syncTimestamp(1000);a.syncState(true);
    }
    private static View content(MainActivity a){return (View)get(a,"content");}
    @Test public void saveLooksOffAndExplainsItselfWhileThereIsNoConnection(){
        try(ActivityScenario<MainActivity> s=ActivityScenario.launch(MainActivity.class)){s.onActivity(a->{
            seed(a);a.authChanged(true);set(a,"playing",new LinkedHashSet<>(Arrays.asList("a","b","c","d")));set(a,"hukum","a");set(a,"outcome","win");
            @SuppressWarnings("unchecked") Set<String> partners=(Set<String>)get(a,"partners");partners.clear();partners.add("b");open(a,2);
            TextView save=(TextView)get(a,"roundSaveView"),hint=(TextView)get(a,"roundHintView");
            assertEquals(View.VISIBLE,save.getVisibility());assertTrue(save.isEnabled());assertEquals(1f,save.getAlpha(),.01f);assertEquals("Check the scores, then save.",hint.getText().toString());
            a.syncState(false);assertFalse(save.isEnabled());assertTrue("A dead button must not look alive",save.getAlpha()<.7f);assertTrue(hint.getText().toString().startsWith("The scores are updating"));
            a.syncProblem("Synthetic offline",0,false);assertTrue(hint.getText().toString().startsWith("No connection right now"));
            a.syncProblem(null,0,false);a.syncState(true);assertTrue(save.isEnabled());assertEquals(1f,save.getAlpha(),.01f);assertEquals("Check the scores, then save.",hint.getText().toString());
            call(a,"resetRound");a.authChanged(false);
        });}
    }
    @Test public void emptyFilterTiedRankAndEndDateAreAllShownCorrectly(){
        try(ActivityScenario<MainActivity> s=ActivityScenario.launch(MainActivity.class)){s.onActivity(a->{
            seed(a);set(a,"rosterFilter","benched");open(a,1);assertNotNull(find(content(a),"No benched players. Everyone is active."));
            set(a,"rosterFilter","all");open(a,1);assertNull(find(content(a),"No benched players. Everyone is active."));assertNotNull(find(content(a),"Player a"));
            for(String[] expected:new String[][]{{"a","#1"},{"b","#2"},{"c","Joint #3"},{"d","Joint #3"}}){set(a,"profileId",expected[0]);open(a,5);assertNotNull(expected[0],find(content(a),expected[1]));}
            // The only round is from 20 October: an end date before it must hide it, also without a start date.
            set(a,"rankFilter","custom");set(a,"customStart",0L);set(a,"customEnd",java.time.Instant.parse("2026-10-10T12:00:00Z").toEpochMilli());open(a,5);
            assertNotNull(find(content(a),"No completed rounds in this period."));set(a,"rankFilter","all");set(a,"customEnd",0L);open(a,0);
        });}
    }
    @Test public void aLongExplanationWaitsInItsOwnWindowUntilItIsRead(){
        String reason="Someone changed this in the meantime. Refresh and try again. The newer version was kept.";
        try(ActivityScenario<MainActivity> s=ActivityScenario.launch(MainActivity.class)){
            s.onActivity(a->{seed(a);a.notice("Player added");assertNull("Short news stays a toast",get(a,"noticeDialog"));a.notice("Not saved: "+reason);});idle();
            s.onActivity(a->{AlertDialog d=(AlertDialog)get(a,"noticeDialog");assertNotNull(d);assertTrue(d.isShowing());View root=d.getWindow().getDecorView();assertNotNull(find(root,"Not saved"));assertNotNull(find(root,reason));
                a.notice("Not saved: "+reason+" ");assertFalse("Only the newest one stays",d.isShowing());});idle();
            s.onActivity(a->{AlertDialog d=(AlertDialog)get(a,"noticeDialog");d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();});idle();
            s.onActivity(a->assertNull(get(a,"noticeDialog")));
        }
    }
    @Test public void aTakenNameKeepsTheWindowAndTheTypedText()throws Exception{
        AlertDialog[] shown={null};String[] saved={null};
        try(ActivityScenario<MainActivity> s=ActivityScenario.launch(MainActivity.class)){
            s.onActivity(a->{seed(a);try{Method ask=MainActivity.class.getDeclaredMethod("askName",String.class,String.class,String.class,String.class,java.util.function.Function.class,java.util.function.Consumer.class),problem=MainActivity.class.getDeclaredMethod("playerNameProblem",String.class,String.class);ask.setAccessible(true);problem.setAccessible(true);
                java.util.function.Function<String,String> check=v->{try{return (String)problem.invoke(a,v,"");}catch(Exception e){throw new AssertionError(e);}};java.util.function.Consumer<String> save=v->saved[0]=v;
                assertEquals("Enter a name",check.apply(""));assertEquals("This name is already taken",check.apply("PLAYER A"));assertNull(check.apply("Player e"));assertNotNull(check.apply(String.join("",Collections.nCopies(41,"x"))));
                shown[0]=(AlertDialog)ask.invoke(a,"Add Player",null,"","Add",check,save);}catch(ReflectiveOperationException e){throw new AssertionError(e);}});idle();
            s.onActivity(a->{EditText input=field(shown[0].getWindow().getDecorView());input.setText("Player a");shown[0].getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                assertTrue(shown[0].isShowing());assertEquals("Player a",input.getText().toString());assertEquals("This name is already taken",String.valueOf(input.getError()));assertNull(saved[0]);
                input.setText("  Player e ");shown[0].getButton(AlertDialog.BUTTON_POSITIVE).performClick();assertFalse(shown[0].isShowing());assertEquals("Player e",saved[0]);});
        }
    }
}
