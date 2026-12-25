package com.hozefa.threepattipro.nativeapp;
import android.content.Intent;import android.webkit.WebView;import android.view.View;import android.view.ViewGroup;import androidx.test.core.app.ActivityScenario;import androidx.test.platform.app.InstrumentationRegistry;import org.junit.Test;import static org.junit.Assert.*;import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicReference;
public class OnlineGameTest {
 private WebView web(View v){if(v instanceof WebView)return(WebView)v;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){WebView found=web(((ViewGroup)v).getChildAt(i));if(found!=null)return found;}return null;}
 private View described(View v,String text){if(text.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){View found=described(((ViewGroup)v).getChildAt(i),text);if(found!=null)return found;}return null;}
 // WebView animation frames need not leave the whole looper idle. Probe the
 // real UI thread with bounded callbacks, as HybridWebViewTest already does.
 private void onlineUi(java.util.function.Consumer<OnlineGameActivity> action)throws Exception{
  CountDownLatch done=new CountDownLatch(1);AtomicReference<Throwable> failure=new AtomicReference<>();
  new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{try{
   for(androidx.test.runner.lifecycle.Stage stage:new androidx.test.runner.lifecycle.Stage[]{androidx.test.runner.lifecycle.Stage.RESUMED,androidx.test.runner.lifecycle.Stage.STARTED,androidx.test.runner.lifecycle.Stage.CREATED,androidx.test.runner.lifecycle.Stage.PAUSED,androidx.test.runner.lifecycle.Stage.STOPPED})
    for(android.app.Activity a:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage))if(a instanceof OnlineGameActivity){action.accept((OnlineGameActivity)a);return;}
   throw new AssertionError("Online Activity unavailable");
  }catch(Throwable error){failure.set(error);}finally{done.countDown();}});
  assertTrue("WebView UI thread must respond",done.await(15,TimeUnit.SECONDS));if(failure.get()!=null)throw new AssertionError(failure.get());
 }
 private String js(ActivityScenario<OnlineGameActivity> s,String script)throws Exception{CountDownLatch latch=new CountDownLatch(1);AtomicReference<String> value=new AtomicReference<>();onlineUi(a->web(a.getWindow().getDecorView()).evaluateJavascript(script,v->{value.set(v);latch.countDown();}));assertTrue("Javascript result",latch.await(15,TimeUnit.SECONDS));return value.get();}
 // A visible page keeps animating, so ActivityScenario would wait forever for an idle window.
 private void quiesceAndFinish()throws Exception{onlineUi(a->{WebView page=web(a.getWindow().getDecorView());if(page!=null)page.onPause();a.finish();});}
 private static void needsWebView(){org.junit.Assume.assumeTrue("This device image has no WebView",WebView.getCurrentWebViewPackage()!=null);}
 @Test public void missingWebViewExplainsInsteadOfClosingTheApp()throws Exception{
  org.junit.Assume.assumeTrue("Only for device images without WebView",WebView.getCurrentWebViewPackage()==null);
  try(ActivityScenario<OnlineGameActivity> s=ActivityScenario.launch(OnlineGameActivity.class)){
   androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText(org.hamcrest.CoreMatchers.containsString("Android System WebView"))).check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
   s.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);s.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
  }
 }
 @Test public void existingNativeHomeContainsOnlineEntry()throws Exception{try(ActivityScenario<MainActivity> s=ActivityScenario.launch(MainActivity.class)){long until=System.currentTimeMillis()+20000;AtomicReference<View> entry=new AtomicReference<>();while(System.currentTimeMillis()<until){s.onActivity(a->entry.set(described(a.getWindow().getDecorView(),"Play Online Kali Ki Tidi")));if(entry.get()!=null)break;Thread.sleep(200);}assertNotNull(entry.get());assertTrue(entry.get().isClickable());}}
 @Test public void sharedTableLoadsInsideSamePackageWithSafeWebSettings()throws Exception{needsWebView();
  try(ActivityScenario<OnlineGameActivity> s=ActivityScenario.launch(OnlineGameActivity.class)){
   try{
    long until=System.currentTimeMillis()+45000;boolean loaded=false;while(System.currentTimeMillis()<until){if("true".equals(js(s,"typeof KaliRules!=='undefined' && !!document.getElementById('join')"))){loaded=true;break;}Thread.sleep(300);}
    assertTrue("Bundled table loaded",loaded);assertEquals("true",js(s,"!!document.querySelector('#join select[name=playerId]') && !document.querySelector('#join input[name=name]')"));assertEquals("[40,42,30]",js(s,"[KaliRules.deck(4).length,KaliRules.deck(6).length,KaliRules.points('3S')]"));
    js(s,"window.resumeRepairs=0;window.kaliReconnect=()=>window.resumeRepairs++;reduced=true;renderNow()");
    // Quiesce rendering before ActivityScenario's idle-wait, then exercise the real lifecycle.
    onlineUi(a->web(a.getWindow().getDecorView()).onPause());s.moveToState(androidx.lifecycle.Lifecycle.State.CREATED);s.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);
    assertEquals("true",js(s,"window.resumeRepairs>0"));onlineUi(a->{WebView w=web(a.getWindow().getDecorView());assertFalse(w.getSettings().getAllowFileAccess());assertFalse(w.getSettings().getAllowContentAccess());assertTrue(w.getUrl().startsWith("https://appassets.androidplatform.net/assets/kali/"));});
   }finally{onlineUi(android.app.Activity::finish);}
  }
 }
 @Test public void rotationKeepsTheOnlineWebViewAndJavascriptState()throws Exception{needsWebView();
  try(ActivityScenario<OnlineGameActivity> s=ActivityScenario.launch(OnlineGameActivity.class)){
   long end=System.currentTimeMillis()+45000;while(System.currentTimeMillis()<end&&!"true".equals(js(s,"typeof KaliRules!=='undefined'")))Thread.sleep(300);
   assertEquals("true",js(s,"typeof KaliRules!=='undefined'"));js(s,"window.rotationSentinel='same-table'");
   try{
    onlineUi(a->a.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
    java.util.concurrent.atomic.AtomicBoolean landscape=new java.util.concurrent.atomic.AtomicBoolean();end=System.currentTimeMillis()+15000;
    while(System.currentTimeMillis()<end){onlineUi(a->landscape.set(a.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE));if(landscape.get())break;Thread.sleep(100);}assertTrue("Landscape configuration",landscape.get());assertEquals("\"same-table\"",js(s,"window.rotationSentinel"));
   }finally{onlineUi(a->a.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));quiesceAndFinish();}
  }
 }
 private void until(String what,long ms,Callable<Boolean> ready)throws Exception{long end=System.currentTimeMillis()+ms;while(!ready.call()){assertTrue(what,System.currentTimeMillis()<end);Thread.sleep(150);}}
 /** Opens the bundled page and seats a made-up player in a running hand. No server is involved. */
 private void liveHand(ActivityScenario<OnlineGameActivity> s)throws Exception{
  until("Bundled table loaded",45000,()->"true".equals(js(s,"typeof renderNow==='function'")));
  js(s,"auth.onAuthStateChanged(()=>setTimeout(()=>window.authSettled=true,300));0");until("Initial sign-in state",15000,()->"true".equals(js(s,"window.authSettled===true")));
  assertEquals("true",js(s,"(()=>{let n=0;const now=Date.now();let r=KaliRules.create({id:'back_fixture',code:'ABCDEFGH',uid:'owner',playerId:'profile',name:'Owner',mode:4},now);for(let seat=2;seat<=4;seat++)r=KaliRules.command(r,'owner',{type:'bot',seat,botId:'bot_'+seat},now,k=>(n++)%k);r=KaliRules.command(r,'owner',{type:'ready'},now,k=>(n++)%k);clearCollection();window.KALI_NATIVE_PENDING=false;user={uid:'owner',getIdToken:async()=>''};room=KaliRules.publicState(r);previous=room;own=KaliRules.privateState(r,'owner');connectionReady=true;reduced=true;error='';screen='room';subscribedRoomId=room.id;renderNow();return !!document.querySelector('.hand-card');})()"));
 }
 /** Android's large text setting must not break the table, whatever the phone. */
 @Test public void theTableTextGrowsOnlyAsFarAsItFits()throws Exception{needsWebView();
  try(ActivityScenario<OnlineGameActivity> s=ActivityScenario.launch(OnlineGameActivity.class)){try{
   java.lang.reflect.Field view=OnlineGameActivity.class.getDeclaredField("web");view.setAccessible(true);java.util.concurrent.atomic.AtomicReference<String> wrong=new java.util.concurrent.atomic.AtomicReference<>("not checked");
   onlineUi(a->{try{android.webkit.WebView web=(android.webkit.WebView)view.get(a);android.content.res.Configuration screen=a.getResources().getConfiguration();int zoom=web.getSettings().getTextZoom(),most=screen.screenWidthDp>=380&&screen.screenHeightDp>=700?115:100;
    wrong.set(zoom==Math.min(Math.round(screen.fontScale*100),most)?"":"text zoom "+zoom+" on "+screen);}catch(IllegalAccessException e){throw new AssertionError(e);}});assertEquals("",wrong.get());
   until("Bundled table loaded",45000,()->"true".equals(js(s,"typeof renderNow==='function'")));
   // The four suits come from the page's own font: 80 of 100 wide. Android's emoji pictures are wider than 100.
   until("Drawn suits, no emoji",15000,()->"\"80,80,80,80\"".equals(js(s,"(()=>{return [...'\\u2660\\u2665\\u2663\\u2666'].map(c=>{const e=document.createElement('span');e.style.cssText='position:absolute;font-size:100px';e.textContent=c;document.body.appendChild(e);const w=Math.round(e.getBoundingClientRect().width/parseFloat(getComputedStyle(e).fontSize)*100);e.remove();return w;}).join();})()")));
  }finally{quiesceAndFinish();}}
 }
 /** Practice is played on the phone alone: it must work while the app cannot sign in at all. */
 @Test public void practicePlaysAWholeHandWithoutTheServerAndBackKeepsIt()throws Exception{needsWebView();
  try(ActivityScenario<OnlineGameActivity> s=ActivityScenario.launch(OnlineGameActivity.class)){try{
   until("Bundled table loaded",45000,()->"true".equals(js(s,"typeof renderNow==='function'&&!!document.querySelector('[data-action=\"practice-4\"]')")));
   js(s,"rememberSolo(null);reduced=true;window.KALI_NATIVE_PENDING=true;renderNow();document.querySelector('[data-action=\"practice-4\"]').click()");
   until("Cards are dealt",15000,()->"true".equals(js(s,"!!solo&&own.cards.length===10&&document.querySelectorAll('.hand-card').length===10")));
   java.util.concurrent.atomic.AtomicBoolean hidden=new java.util.concurrent.atomic.AtomicBoolean();java.lang.reflect.Field line=OnlineGameActivity.class.getDeclaredField("status");line.setAccessible(true);
   until("The connection line is hidden",10000,()->{onlineUi(a->{try{hidden.set(((View)line.get(a)).getVisibility()==View.GONE);}catch(IllegalAccessException e){throw new AssertionError(e);}});return hidden.get();});
   js(s,"window.player=setInterval(()=>{if(!solo||!R.active(solo))return;if(showingPlayback())clearCollection();else if(solo.hand.turn===SOLO_ME)command(KaliBot.decide(R.publicState(solo),SOLO_ME,own.cards));},60);0");
   until("A whole hand is played",120000,()->"1".equals(js(s,"solo?solo.completed:0")));js(s,"clearInterval(window.player);clearCollection();renderNow();0");
   assertEquals("250",js(s,"Object.values(room.lastResult.captured).reduce((a,b)=>a+b,0)"));
   onlineUi(OnlineGameActivity::onBackPressed);until("Back shows the start page",10000,()->"true".equals(js(s,"!room&&!solo&&!!document.querySelector('.practice-continue')")));
   onlineUi(a->assertFalse("Back must not close Play Online",a.isFinishing()));js(s,"rememberSolo(null);0");
  }finally{quiesceAndFinish();}}
 }
 /** Several tables can be open at the same time: the start page lists them first and every row opens its own table. */
 @Test public void severalOpenTablesComeFirstAndEachOpensItsOwn()throws Exception{needsWebView();
  try(ActivityScenario<OnlineGameActivity> s=ActivityScenario.launch(OnlineGameActivity.class)){try{
   liveHand(s);
   // The sign-in may still finish after this line, so every request gets a normal answer.
   js(s,"window.opened='';window.openRow=(n,name,status)=>({roomId:'cf2_'+String(n).repeat(32),code:'V2TABLE'+n,sessionName:name,status:status,revision:1});api=async b=>b.operation==='liveRooms'?{rooms:[openRow(1,'Friday table','playing'),openRow(2,'Family table','lobby')]}:{serverNow:Date.now()};enter=async id=>{window.opened=id;};admin=true;leaveRoomView();0");
   until("Both tables come first",20000,()->"\"Friday table,Family table\"".equals(js(s,"[...document.querySelectorAll('main>section:first-of-type.open-tables .room-link strong')].map(e=>e.textContent).join()")));
   js(s,"admin=true;renderNow();document.querySelectorAll('.open-tables .room-link')[1].click();0");until("The second table opens",5000,()->"true".equals(js(s,"opened===openRow(2).roomId")));
   js(s,"admin=true;renderNow();document.querySelector('[data-action=\"new-table\"]').click();0");until("The form for another table is on the screen",8000,()->"true".equals(js(s,"(()=>{const name=document.querySelector('#create input[name=sessionName]'),box=name.getBoundingClientRect();return document.activeElement===name&&box.top>=0&&box.bottom<=innerHeight;})()")));
  }finally{quiesceAndFinish();}}
 }
 @Test public void backAsksBeforeLeavingARunningHandAndTheScreenStaysOn()throws Exception{needsWebView();
  try(ActivityScenario<OnlineGameActivity> s=ActivityScenario.launch(OnlineGameActivity.class)){
   java.util.concurrent.atomic.AtomicBoolean seen=new java.util.concurrent.atomic.AtomicBoolean();
   try{
    liveHand(s);until("Screen stays on at the table",10000,()->{onlineUi(a->seen.set(web(a.getWindow().getDecorView()).getKeepScreenOn()));return seen.get();});
    onlineUi(OnlineGameActivity::onBackPressed);until("Back asks first",5000,()->"true".equals(js(s,"!!document.querySelector('.game-dialog')")));onlineUi(a->assertFalse(a.isFinishing()));
    onlineUi(OnlineGameActivity::onBackPressed);until("Second back stays at the table",5000,()->"false".equals(js(s,"!!document.querySelector('.game-dialog')")));onlineUi(a->assertFalse(a.isFinishing()));
    js(s,"room=null;screen='home';renderNow();0");until("Screen may sleep again",10000,()->{onlineUi(a->seen.set(web(a.getWindow().getDecorView()).getKeepScreenOn()));return !seen.get();});
   }finally{quiesceAndFinish();}
  }
 }
 @Test public void aStoppedPageReopensTheTableInsteadOfClosingTheApp()throws Exception{needsWebView();
  org.junit.Assume.assumeTrue("Page runs inside the app process here",androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.MULTI_PROCESS)&&androidx.webkit.WebViewCompat.isMultiProcessEnabled());
  try(ActivityScenario<OnlineGameActivity> s=ActivityScenario.launch(OnlineGameActivity.class)){
   AtomicReference<WebView> first=new AtomicReference<>(),now=new AtomicReference<>();
   try{
    until("Bundled table loaded",45000,()->"true".equals(js(s,"typeof KaliRules!=='undefined'")));Thread.sleep(5500);
    onlineUi(a->{first.set(web(a.getWindow().getDecorView()));first.get().loadUrl("chrome://crash");});
    until("A fresh page opens",30000,()->{try{onlineUi(a->now.set(web(a.getWindow().getDecorView())));}catch(AssertionError reopening){return false;}return now.get()!=null&&now.get()!=first.get();});
    until("The table loads again",45000,()->"true".equals(js(s,"typeof KaliRules!=='undefined'")));
   }finally{quiesceAndFinish();}
  }
 }
 @Test public void amountBasedBiddingAndMaximumStateWorkInsideTheSameApk()throws Exception{
  org.junit.Assume.assumeTrue("Full online emulator required", "true".equals(InstrumentationRegistry.getArguments().getString("kaliOnlineBackend")));
  try(ActivityScenario<OnlineGameActivity> s=ActivityScenario.launch(OnlineGameActivity.class)){
   long end=System.currentTimeMillis()+60000;while(System.currentTimeMillis()<end&&!"true".equals(js(s,"document.documentElement.dataset.nativeIdentity==='ready' && typeof renderNow==='function'")))Thread.sleep(300);
   assertEquals("true",js(s,"document.documentElement.dataset.nativeIdentity==='ready'"));
   for(int mode:new int[]{4,6}){
    String script="(()=>{let serial=0,now=1000,r=KaliRules.create({id:'android_bid_fixture',code:'ABCDEFGH',uid:'owner',playerId:'profile',name:'Hozefa',mode:"+mode+"},now);for(let seat=2;seat<="+mode+";seat++)r=KaliRules.command(r,'owner',{type:'bot',seat,botId:'bot_'+seat},++now,n=>(serial++)%n);r=KaliRules.command(r,'owner',{type:'ready'},++now,n=>(serial++)%n);const local=r.hand.turn;user={uid:local,getIdToken:async()=>''};room=KaliRules.publicState(r);own=KaliRules.privateState(r,local);connectionReady=true;busy=false;reduced=true;error='';renderNow();const first=document.querySelector('#bid select').value,down=document.querySelector('[data-action=bid-down]').disabled;document.querySelector('[data-action=bid-max]').click();const max=document.querySelector('#bid button.gold').textContent==='Bid 250'&&document.querySelector('[data-action=bid-up]').disabled&&room.hand.bid===155;room.hand.bid=250;renderNow();const bidding=first==='160'&&down&&max&&!document.querySelector('#bid select')&&document.querySelector('.max-bid-state').textContent.includes('Maximum bid reached')&&!!document.querySelector('[data-action=pass]')&&document.documentElement.scrollWidth<=innerWidth+1&&document.documentElement.scrollHeight<=innerHeight+1;const cards=own.cards.slice();room.hand.phase='playing';room.hand.trump='S';for(const count of [3,2,1]){own.cards=cards.slice(0,count);room.hand.counts[local]=count;renderNow();const face=document.querySelector('.hand-card .face').getBoundingClientRect(),fan=document.querySelector('.hand-fan').getBoundingClientRect(),hand=document.querySelector('.my-hand').getBoundingClientRect(),ratio=face.width/face.height;if(document.querySelectorAll('.hand-card').length!==count||ratio<.58||ratio>.76||face.width>70||Math.abs(fan.x+fan.width/2-hand.x-hand.width/2)>1||document.documentElement.scrollWidth>innerWidth+1||document.documentElement.scrollHeight>innerHeight+1)return false;}return bidding;})()";
    assertEquals("Bundled bidding and remaining-card proportions for "+mode+" seats","true",js(s,script));
   }
  }
 }
 @Test public void emptySeatsCanBeChosenWithoutAdminApproval()throws Exception{
  org.junit.Assume.assumeTrue("Full online emulator required", "true".equals(InstrumentationRegistry.getArguments().getString("kaliOnlineBackend")));
  try(ActivityScenario<OnlineGameActivity> s=ActivityScenario.launch(OnlineGameActivity.class)){
   long end=System.currentTimeMillis()+60000;while(System.currentTimeMillis()<end&&!"true".equals(js(s,"document.documentElement.dataset.nativeIdentity==='ready' && typeof renderNow==='function'")))Thread.sleep(300);
   for(int mode:new int[]{4,6}){
    String script="(()=>{let now=1000,r=KaliRules.create({id:'selfseat',code:'ABCDEFGH',uid:'owner',playerId:'owner_profile',name:'Owner',mode:"+mode+"},now);r=KaliRules.command(r,'guest',{type:'join',playerId:'guest_profile',name:'Guest'},++now,n=>n-1);user={uid:'guest',getIdToken:async()=>''};room=KaliRules.publicState(r);own=KaliRules.privateState(r,'guest');busy=false;reduced=true;renderNow();const button=document.querySelector('[data-action=\"claim-seat:2\"]'),saved=command;if(!button||room.members.guest.approved!==true||document.querySelector('[data-action=stop]'))return false;let chosen=false;try{command=async action=>{r=KaliRules.command(r,'guest',action,++now,n=>n-1);room=KaliRules.publicState(r);renderNow();chosen=r.members.guest.seat===2;};button.click();return chosen&&!!document.querySelector('[data-action=ready]')&&!document.querySelector('[data-action=\"claim-seat:2\"]');}finally{command=saved;}})()";
    assertEquals("Self-service seat UI for "+mode+" seats","true",js(s,script));
   }
  }
 }
 @Test public void localSpeedReportAndScoresStayUsableDuringPendingMove()throws Exception{
  org.junit.Assume.assumeTrue("Full online emulator required", "true".equals(InstrumentationRegistry.getArguments().getString("kaliOnlineBackend")));
  try(ActivityScenario<OnlineGameActivity> scenario=ActivityScenario.launch(OnlineGameActivity.class)){
   long end=System.currentTimeMillis()+60000;while(System.currentTimeMillis()<end&&!"true".equals(js(scenario,"document.documentElement.dataset.nativeIdentity==='ready' && typeof speedReport==='function'")))Thread.sleep(300);
   for(int mode:new int[]{4,6}){
    String script="(()=>{let now=Date.now(),r=KaliRules.create({id:'native_speed',code:'ABCDEFGH',uid:'owner',playerId:'profile',name:'Private name',mode:"+mode+"},now);for(let i=2;i<="+mode+";i++)r=KaliRules.command(r,'owner',{type:'bot',seat:i,botId:'bot_'+i},++now,n=>n-1);r=KaliRules.command(r,'owner',{type:'ready'},++now,n=>n-1);user={uid:r.hand.turn,getIdToken:async()=>''};room=KaliRules.publicState(r);own=KaliRules.privateState(r,user.uid);connectionReady=true;uncertainCommand=null;busy=false;reduced=true;error='';screen='room';scoreOpen=false;historyOpen=false;speedRows.length=0;speedPending.clear();let sample=speedSample('bid');sample.stages.request=120;sample.stages.auth=12;sample.status=200;renderNow();busy=true;disableControls();renderNow();const blocked=document.querySelector('[data-action=pass]').disabled,viewable=!document.querySelector('[data-action=scores]').disabled;document.querySelector('[data-action=scores]').click();renderNow();const speed=document.querySelector('[data-action=diagnostics]');if(!speed||speed.disabled)return false;speed.click();const dialog=document.querySelector('.game-dialog'),b=dialog.getBoundingClientRect(),report=JSON.stringify(speedReport());const valid=blocked&&viewable&&dialog.textContent.includes('Server identity: median 12 ms')&&b.y>=0&&b.bottom<=innerHeight+1&&!report.includes('Private name')&&!report.includes('profile')&&!report.includes('owner');window.kaliDismissDialog();busy=false;scoreOpen=false;renderNow();return valid;})()";
    assertEquals("Local English timing report and Scores remain available for "+mode+" seats","true",js(scenario,script));
   }
  }
 }
 @Test public void liveUpdatesRetainTheBidControlsAndTable()throws Exception{
  org.junit.Assume.assumeTrue("Full online emulator required", "true".equals(InstrumentationRegistry.getArguments().getString("kaliOnlineBackend")));
  try(ActivityScenario<OnlineGameActivity> s=ActivityScenario.launch(OnlineGameActivity.class)){
   long end=System.currentTimeMillis()+60000;while(System.currentTimeMillis()<end&&!"true".equals(js(s,"document.documentElement.dataset.nativeIdentity==='ready' && typeof renderNow==='function'")))Thread.sleep(300);
   for(int mode:new int[]{4,6}){
    String script="(()=>{let now=Date.now(),r=KaliRules.create({id:'smooth_native',code:'ABCDEFGH',uid:'owner',playerId:'po',name:'Owner',mode:"+mode+"},now);for(let seat=2;seat<="+mode+";seat++)r=KaliRules.command(r,'owner',{type:'bot',seat,botId:'bot_'+seat},++now,n=>n-1);r=KaliRules.command(r,'owner',{type:'ready'},++now,n=>n-1);const local=r.hand.turn;user={uid:local,getIdToken:async()=>''};room=KaliRules.publicState(r);own=KaliRules.privateState(r,local);connectionReady=true;busy=false;reduced=true;error='';screen='room';scoreOpen=false;historyOpen=false;renderNow();const form=document.getElementById('bid'),felt=document.querySelector('.felt'),card=document.querySelector('.hand-card');form.elements.bid.value='250';updateBidControls();for(let i=0;i<30;i++){room.revision++;own={...own,cards:own.cards.slice()};renderNow();}if(document.getElementById('bid')!==form||document.querySelector('.felt')!==felt||document.querySelector('.hand-card')!==card||form.elements.bid.value!=='250')return false;room.sessionName='Updated table';renderNow();if(document.querySelector('.felt')!==felt||document.querySelector('.room-head h1').textContent!=='Updated table')return false;room.hand.bid=180;room.hand.turnGeneration++;renderNow();return document.getElementById('bid')===form&&form.elements.bid.value==='185'&&form.querySelector('button.gold').textContent==='Bid 185';})()";
    assertEquals("Persistent controls and stale bid reset for "+mode+" seats","true",js(s,script));
   }
  }
 }
 @Test public void stopDialogUsesButtonsAndAndroidBackCancelsIt()throws Exception{
  org.junit.Assume.assumeTrue("Full online emulator required", "true".equals(InstrumentationRegistry.getArguments().getString("kaliOnlineBackend")));
  try(ActivityScenario<OnlineGameActivity> s=ActivityScenario.launch(OnlineGameActivity.class)){
   long end=System.currentTimeMillis()+60000;while(System.currentTimeMillis()<end&&!"true".equals(js(s,"document.documentElement.dataset.nativeIdentity==='ready' && typeof renderNow==='function'")))Thread.sleep(300);
   String script="(()=>{let now=Date.now(),r=KaliRules.create({id:'stop_native',code:'ABCDEFGH',uid:'owner',playerId:'po',name:'Owner',mode:4},now);for(let seat=2;seat<=4;seat++)r=KaliRules.command(r,'owner',{type:'bot',seat,botId:'bot_'+seat},++now,n=>n-1);r=KaliRules.command(r,'owner',{type:'ready'},++now,n=>n-1);user={uid:'owner',getIdToken:async()=>''};room=KaliRules.publicState(r);own=KaliRules.privateState(r,'owner');connectionReady=true;busy=false;reduced=true;error='';screen='room';scoreOpen=false;historyOpen=false;renderNow();document.querySelector('[data-action=stop]').click();const dialog=document.querySelector('.game-dialog'),b=dialog.getBoundingClientRect();return !dialog.querySelector('input')&&!!dialog.querySelector('[data-choice=finish]')&&!!dialog.querySelector('[data-choice=void]')&&b.x>=0&&b.y>=0&&b.bottom<=innerHeight+1;})()";
   assertEquals("Stop choices fit inside the same APK", "true",js(s,script));
   androidx.test.espresso.Espresso.pressBack();
   long dismissed=System.currentTimeMillis()+10000;while(System.currentTimeMillis()<dismissed&&!"true".equals(js(s,"!document.querySelector('.game-dialog')")))Thread.sleep(100);
   assertEquals("Back closes the dialog without ending the session","true",js(s,"!document.querySelector('.game-dialog') && room.status!=='stopped' && room.completed===0"));
  }
 }
 @Test public void onlineAndManualHistoryExposeTheSameFourActions()throws Exception{
  try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
   for(String source:new String[]{"manual","online"}){
    long until=System.currentTimeMillis()+20000;java.util.concurrent.atomic.AtomicBoolean focused=new java.util.concurrent.atomic.AtomicBoolean();
    while(System.currentTimeMillis()<until){scenario.onActivity(a->focused.set(a.getWindow().getDecorView().hasWindowFocus()));if(focused.get())break;Thread.sleep(100);}
    assertTrue("History Activity has window focus before opening actions",focused.get());
    scenario.onActivity(a->{try{
     java.lang.reflect.Field gateway=MainActivity.class.getDeclaredField("api");gateway.setAccessible(true);((FirebaseGateway)gateway.get(a)).stop();
     java.lang.reflect.Field role=MainActivity.class.getDeclaredField("loggedIn");role.setAccessible(true);role.setBoolean(a,true);
     java.lang.reflect.Method menu=MainActivity.class.getDeclaredMethod("sessionActions",java.util.Map.class);menu.setAccessible(true);
     menu.invoke(a,FirebaseGateway.map("id","fixture-menu","source",source,"sessionName","Fixture session","endTime","2026-10-20T10:00:00Z"));
    }catch(Exception e){throw new AssertionError(e);}});
    for(String action:new String[]{"View Summary","Share Summary Image","Edit Session Name","Delete Session"})
     androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText(action)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Close")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(androidx.test.espresso.action.ViewActions.click());
   }
  }
 }
 @Test public void invitationPrefillsRoomCodeInBundledTable()throws Exception{
  needsWebView();android.content.Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
  // Not ActivityScenario: it waits for an idle window, and this page animates for as long as it is visible.
  context.startActivity(new Intent(context,OnlineGameActivity.class).putExtra("roomCode","ABCDEFGH").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  try{
   long until=System.currentTimeMillis()+45000;String code="";
   while(System.currentTimeMillis()<until&&!"\"ABCDEFGH\"".equals(code)){
    try{code=js(null,"(function(){var input=document.querySelector('#join input[name=code]');return input?input.value:null;})()");}catch(AssertionError starting){code="";}
    Thread.sleep(300);
   }
   assertEquals("Invite retained","\"ABCDEFGH\"",code);
  }finally{quiesceAndFinish();}
 }
 @Test public void nativeAndEmbeddedAuthRestoreExactlyTheSameIdentity()throws Exception{
  org.junit.Assume.assumeTrue("Full online emulator required", "true".equals(InstrumentationRegistry.getArguments().getString("kaliOnlineBackend")));
  try(ActivityScenario<OnlineGameActivity> scenario=ActivityScenario.launch(OnlineGameActivity.class)){
   long until=System.currentTimeMillis()+60000;boolean ready=false;
   while(System.currentTimeMillis()<until){if("true".equals(js(scenario,"document.documentElement.dataset.nativeIdentity==='ready' && !!user"))){ready=true;break;}Thread.sleep(300);}
   assertTrue("Native auth exchange completed",ready);
   String nativeUid=com.google.firebase.auth.FirebaseAuth.getInstance(com.google.firebase.FirebaseApp.getInstance("three-patti-native")).getCurrentUser().getUid();
   assertEquals(org.json.JSONObject.quote(nativeUid),js(scenario,"user.uid"));
   scenario.recreate();until=System.currentTimeMillis()+60000;ready=false;
   while(System.currentTimeMillis()<until){if("true".equals(js(scenario,"document.documentElement.dataset.nativeIdentity==='ready' && !!user"))){ready=true;break;}Thread.sleep(300);}
   assertTrue("Native auth exchange survives Activity recreation",ready);
   assertEquals(org.json.JSONObject.quote(nativeUid),js(scenario,"user.uid"));
  }
 }
}
