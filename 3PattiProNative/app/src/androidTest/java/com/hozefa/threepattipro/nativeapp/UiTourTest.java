package com.hozefa.threepattipro.nativeapp;

import android.graphics.Bitmap;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.time.Instant;
import java.util.*;
import org.junit.*;

/** Photographs every screen with made-up data. Never merged. */
public class UiTourTest {
    interface Step{void run(MainActivity a)throws Exception;}
    private int number;private ActivityScenario<MainActivity> s;
    private static Object get(MainActivity a,String n)throws Exception{java.lang.reflect.Field f=MainActivity.class.getDeclaredField(n);f.setAccessible(true);return f.get(a);}
    private static void set(MainActivity a,String n,Object v)throws Exception{java.lang.reflect.Field f=MainActivity.class.getDeclaredField(n);f.setAccessible(true);f.set(a,v);}
    private static Object call(MainActivity a,String n,Class<?>[] t,Object... v)throws Exception{java.lang.reflect.Method m=MainActivity.class.getDeclaredMethod(n,t);m.setAccessible(true);return m.invoke(a,v);}
    private static final Class<?>[] NONE={},MAP={Map.class};
    private void on(Step step){s.onActivity(a->{try{step.run(a);}catch(Exception e){throw new RuntimeException(e);}});}
    private void shot(String name)throws Exception{
        Thread.sleep(650);Bitmap b=InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();if(b==null)try(InputStream in=new android.os.ParcelFileDescriptor.AutoCloseInputStream(InstrumentationRegistry.getInstrumentation().getUiAutomation().executeShellCommand("screencap -p"))){b=android.graphics.BitmapFactory.decodeStream(in);}if(b==null){System.out.println("TOUR FAILED no picture "+name);return;}
        File d=new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getFilesDir(),"tour");d.mkdirs();
        int w=Math.min(b.getWidth(),name.matches("(round|players|history|settings).*")?840:420);Bitmap c=Bitmap.createScaledBitmap(b.copy(Bitmap.Config.ARGB_8888,false),w,b.getHeight()*w/b.getWidth(),true);
        try(OutputStream o=new FileOutputStream(new File(d,String.format(Locale.US,"%02d-%s.jpg",number++,name)))){c.compress(Bitmap.CompressFormat.JPEG,68,o);}
    }
    private void page(String name,int most)throws Exception{
        shot(name);
        for(int i=2;i<=most;i++){final boolean[] more={false};on(a->{android.widget.ScrollView v=(android.widget.ScrollView)get(a,"scroll");more[0]=v.canScrollVertically(1);v.scrollBy(0,v.getHeight()*9/10);});if(!more[0])return;shot(name+"-"+i);}
    }
    private void bottom(String name)throws Exception{on(a->{android.widget.ScrollView v=(android.widget.ScrollView)get(a,"scroll");v.scrollTo(0,v.getChildAt(0).getHeight());});shot(name);}
    private void tab(int t)throws Exception{on(a->{set(a,"tab",t);call(a,"render",new Class<?>[]{boolean.class},true);});}
    private void popup(String name,Step step){
        try{on(step);shot("popup-"+name);}catch(Throwable e){System.out.println("TOUR FAILED "+name+" "+e+" "+e.getCause());}
        for(int i=0;i<2;i++){final boolean[] focused={true};on(a->focused[0]=a.hasWindowFocus());if(focused[0])break;InstrumentationRegistry.getInstrumentation().getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);try{Thread.sleep(500);}catch(InterruptedException e){return;}}
    }
    private static final String[] IDS={"a","b","c","d","e","f","g","h"},NAMES={"Aarav Sharma","Priya","Mohammed Zubair Khan","Riya","Kabir","Sana Fatima","Dev","Ishaan Malhotra"};
    private static List<Map<String,Object>> players(){List<Map<String,Object>> out=new ArrayList<>();for(int i=0;i<IDS.length;i++)out.add(FirebaseGateway.map("id",IDS[i],"name",NAMES[i],"active",i<7,"createdAt","2026-01-01T00:00:00Z"));return out;}
    private static List<Map<String,Object>> rounds(){
        List<Map<String,Object>> out=new ArrayList<>();Random r=new Random(7);long now=System.currentTimeMillis();
        for(int i=0;i<46;i++){
            List<Integer> order=new ArrayList<>();for(int k=0;k<7;k++)order.add(k);Collections.shuffle(order,r);int size=4+r.nextInt(3),partners=1+r.nextInt(2);
            List<String> ids=new ArrayList<>(),pn=new ArrayList<>(),pi=new ArrayList<>(),on=new ArrayList<>(),oi=new ArrayList<>();
            for(int k=0;k<size;k++){int p=order.get(k);ids.add(IDS[p]);if(k>0&&k<=partners){pi.add(IDS[p]);pn.add(NAMES[p]);}else if(k>partners){oi.add(IDS[p]);on.add(NAMES[p]);}}
            int bid=155+5*r.nextInt(15);String result=r.nextInt(3)>0?"win":"loss";
            out.add(FirebaseGateway.map("id","r"+i,"type","hukum","source",i%3==0?"online":"manual","timestamp",Instant.ofEpochMilli(now-i*5400000L-600000L).toString(),"_updateTime","sdk1:test","bid",bid,"hukumId",IDS[order.get(0)],"hukumName",NAMES[order.get(0)],"partnerIds",pi,"partnerNames",pn,"nonPartnerIds",oi,"nonPartnerNames",on,"playerIds",ids,"result",result,"scoreChanges",new HashMap<>(ScoreRules.calculate(ids,bid,ids.get(0),pi,result))));
        }return out;
    }
    private static List<Map<String,Object>> sessions(){
        List<Map<String,Object>> out=new ArrayList<>();long now=System.currentTimeMillis();
        out.add(FirebaseGateway.map("id","s0","sessionName","Friday night table","startTime",Instant.ofEpochMilli(now-7200000L).toString(),"endTime",null,"totalRounds",2));
        for(int i=1;i<4;i++){List<Map<String,Object>> board=new ArrayList<>();for(int k=0;k<6;k++)board.add(FirebaseGateway.map("rank",k+1,"id",IDS[k],"name",NAMES[k],"score",900-330*k));
            out.add(FirebaseGateway.map("id","s"+i,"sessionName",i==2?"Diwali family tournament at Zubair's house":"Game Session "+i,"startTime",Instant.ofEpochMilli(now-i*86400000L).toString(),"endTime",Instant.ofEpochMilli(now-i*86400000L+9000000L).toString(),"totalRounds",12,"duration",9000000L,"leaderboard",board,"mvp",FirebaseGateway.map("id","a","name",NAMES[0],"score",900)));}
        return out;
    }
    private void load(boolean admin){on(a->{((FirebaseGateway)get(a,"api")).stop();a.authChanged(admin);a.dataUpdated(players(),rounds(),sessions());a.syncState(true);call(a,"render",new Class<?>[]{boolean.class},true);});}
    private static void js(ActivityScenario<OnlineGameActivity> o,String code){o.onActivity(a->{try{java.lang.reflect.Field f=OnlineGameActivity.class.getDeclaredField("web");f.setAccessible(true);((android.webkit.WebView)f.get(a)).evaluateJavascript(code,null);}catch(Exception e){throw new RuntimeException(e);}});}
    /** Only what v2.8.5 changed: practice in the real app, and the fixed screens and windows. */
    @Test(timeout=600000) public void tour()throws Exception{
        Assume.assumeTrue(BuildConfig.USE_EMULATORS);
        s=ActivityScenario.launch(MainActivity.class);on(a->((FirebaseGateway)get(a,"api")).stop());shot("start-without-data");
        load(true);on(a->set(a,"rosterFilter","benched"));tab(1);shot("players-benched-one");
        on(a->{List<Map<String,Object>> all=players();for(Map<String,Object> p:all)p.put("active",true);a.dataUpdated(all,rounds(),sessions());});tab(1);shot("players-benched-none");on(a->set(a,"rosterFilter","all"));
        on(a->{set(a,"tab",2);set(a,"hukum","a");set(a,"outcome","win");@SuppressWarnings("unchecked") Set<String> p=(Set<String>)get(a,"partners");p.clear();p.add("c");call(a,"render",new Class<?>[]{boolean.class},true);});bottom("round-save-ready");
        on(a->{a.syncState(false);a.syncProblem("The connection was interrupted. Your saved scores stay visible.",System.currentTimeMillis()+60000L,false);});bottom("round-save-offline");
        on(a->{a.syncProblem(null,0,false);a.syncState(true);call(a,"resetRound",NONE);});
        on(a->set(a,"profileId","c"));tab(5);shot("profile");tab(1);
        popup("long-notice",a->a.notice("Not saved: Someone changed this in the meantime. Refresh and try again. The newer version was kept."));
        popup("name-taken",a->{android.app.AlertDialog d=(android.app.AlertDialog)call(a,"askName",new Class<?>[]{String.class,String.class,String.class,String.class,java.util.function.Function.class,java.util.function.Consumer.class},"Add Player",null,"Priya","Add",(java.util.function.Function<String,String>)v->"This name is already taken",(java.util.function.Consumer<String>)v->{});new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick(),150);});
        popup("edit-name",a->call(a,"editPlayerDialog",MAP,players().get(2)));
        popup("delete-final",a->call(a,"confirmMultipleDeletion",new Class<?>[]{String.class,Runnable.class},"Delete 2 selected rounds?",(Runnable)()->{}));
        popup("session-summary",a->call(a,"showSessionSummary",MAP,sessions().get(2)));
        if(android.os.Build.VERSION.SDK_INT<30)return;
        try(ActivityScenario<OnlineGameActivity> o=ActivityScenario.launch(OnlineGameActivity.class)){
            Thread.sleep(25000);shot("online-start");js(o,"document.querySelector('.practice-card').scrollIntoView({block:'center'})");shot("online-practice-card");
            js(o,"document.querySelector('[data-action=\"practice-6\"]').click()");Thread.sleep(2500);shot("practice-dealt");
            js(o,"window.p=setInterval(()=>{if(solo&&R.active(solo)&&solo.hand.turn===SOLO_ME&&!showingPlayback()&&own.cards.length>5)command(KaliBot.decide(R.publicState(solo),SOLO_ME,own.cards))},100)");Thread.sleep(26000);shot("practice-playing");
            js(o,"clearInterval(window.p);reduced=true;window.p=setInterval(()=>{if(!solo||!R.active(solo))return;if(showingPlayback())clearCollection();else if(solo.hand.turn===SOLO_ME)command(KaliBot.decide(R.publicState(solo),SOLO_ME,own.cards))},60)");Thread.sleep(38000);shot("practice-result");
        }
    }
}
