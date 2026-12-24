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
    @Test(timeout=900000) public void tour()throws Exception{
        Assume.assumeTrue(BuildConfig.USE_EMULATORS);
        s=ActivityScenario.launch(MainActivity.class);
        shot("start-without-data");load(false);tab(0);page("home-visitor",2);tab(1);page("players-visitor",1);
        load(true);tab(0);page("home-admin",5);tab(1);page("players",1);bottom("players-end");
        tab(2);page("round-empty",4);
        on(a->{set(a,"hukum","a");set(a,"outcome","win");@SuppressWarnings("unchecked") Set<String> p=(Set<String>)get(a,"partners");p.add("c");call(a,"render",new Class<?>[]{boolean.class},true);});page("round-filled",5);final int[] tall={0};on(b->tall[0]=Math.round(((android.widget.ScrollView)get(b,"scroll")).getChildAt(0).getHeight()/b.getResources().getDisplayMetrics().density));shot("round-height-"+tall[0]);
        tab(3);page("ranks",4);on(a->{set(a,"rankFilter","custom");call(a,"render",new Class<?>[]{boolean.class},true);});page("ranks-custom",1);on(a->set(a,"rankFilter","all"));
        on(a->{set(a,"ranksSessions",true);call(a,"render",new Class<?>[]{boolean.class},true);});page("ranks-session",2);on(a->set(a,"ranksSessions",false));
        tab(4);page("history",1);bottom("history-end");on(a->{set(a,"historyTab",1);call(a,"render",new Class<?>[]{boolean.class},true);});page("history-sessions",1);bottom("history-sessions-end");on(a->set(a,"historyTab",0));
        on(a->set(a,"profileId","c"));tab(5);page("profile",5);
        tab(6);page("search",3);tab(7);page("analytics",6);tab(8);page("share",4);tab(9);page("settings",5);tab(10);page("big-board",2);tab(11);page("chart",3);tab(1);
        popup("player",a->call(a,"playerActions",MAP,players().get(2)));popup("add-player",a->call(a,"addPlayerDialog",NONE));popup("edit-player",a->call(a,"editPlayerDialog",MAP,players().get(2)));
        popup("remove-player",a->call(a,"confirmRemove",new Class<?>[]{String.class,Map.class,String.class},"players",players().get(2),"player"));popup("bench",a->call(a,"confirmPlayerStatus",new Class<?>[]{Map.class,boolean.class},players().get(2),false));
        popup("round-options",a->call(a,"roundActions",MAP,rounds().get(1)));popup("round-details",a->call(a,"roundDetails",MAP,rounds().get(1)));popup("edit-round",a->call(a,"editRound",MAP,rounds().get(1)));
        popup("session",a->call(a,"sessionActions",MAP,sessions().get(2)));popup("session-summary",a->call(a,"showSessionSummary",MAP,sessions().get(2)));popup("session-name",a->call(a,"editSessionDialog",MAP,sessions().get(2)));
        popup("end-session",a->call(a,"endSessionDialog",NONE));popup("start-session",a->call(a,"startSessionDialog",NONE));popup("login",a->call(a,"loginDialog",NONE));popup("logout",a->call(a,"confirmLogout",NONE));
        popup("delete-many",a->call(a,"selectMultipleDeletion",new Class<?>[]{String.class,List.class},"rounds",rounds()));popup("clear-history",a->call(a,"clearHistoryDialog",NONE));
        on(a->a.syncState(false));tab(0);shot("offline-home");on(a->a.syncProblem("The daily limit for loading data is used up. The app tries again by itself.",System.currentTimeMillis()+7200000L,true));shot("limit-home");
    }
}
