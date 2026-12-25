package com.hozefa.threepattipro.nativeapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;
import android.text.InputType;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class MainActivity extends Activity implements FirebaseGateway.Listener {
    private int BG = 0xFF0A0A0C, PANEL = 0xFF18181C, PANEL2 = 0xFF222228;
    private static final int BORDER = 0xFF35343A, WHITE = 0xFFFFFFFF, MUTED = 0xFF8A8D93;
    private int GOLD = 0xFFF6D365, GREEN = 0xFF2ECD71, RED = 0xFFE74C3C;
    private static final int BLUE = 0xFF4FACFE;
    private FirebaseGateway api;
    private MotionEngine motion;
    private VoiceRoundGuide voiceGuide;
    private final MotionEvents motionEvents=new MotionEvents();
    private boolean resumed, launchReveal, screenEntry;
    private int displayedTab=-1;
    private Map<String,MotionEngine.Before> scoreMotion;
    private String previousLeader="";
    private long sessionStartRevealUntil;
    private Map<String,Object> deferredRoundResult,deferredSessionSummary;

    private AlertDialog authDialog;
    private AlertDialog operationDialog;
    private android.content.SharedPreferences settings;
    private final AdvancedAnalyticsPage.State analyticsState=new AdvancedAnalyticsPage.State();
    private String rosterFilter="all",searchQuery="";
    private Runnable refreshSearch;
    private String pendingRoundTimestamp=null,pendingRoundJson=null;
    private final android.os.Handler clock=new android.os.Handler(android.os.Looper.getMainLooper());
    private TextView sessionTimer;
    private final Runnable tick=new Runnable(){public void run(){
        Map<String,Object> session=activeSession();
        if(sessionTimer!=null&&session!=null)sessionTimer.setText("Duration  "+duration(System.currentTimeMillis()-time(session.get("startTime"))));
        clock.postDelayed(this,1000);
    }};
    private String duration(long ms){long n=Math.max(0,ms/1000);return String.format(Locale.ROOT,"%02d:%02d:%02d",n/3600,n/60%60,n%60);}

    private final List<Map<String,Object>> players = new ArrayList<>();
    private final List<Map<String,Object>> rounds = new ArrayList<>();
    private final List<Map<String,Object>> sessions = new ArrayList<>();
    private LinearLayout root, content, navigation, toolbar;
    private ScrollView scroll;
    private final Map<String,Map<String,Object>> correctedManualSessions=new HashMap<>();
    private Map<String,List<Map<String,Object>>> manualSummaryIndex;
    private final Map<String,ScoreboardModel> savedScoreboardModels=new HashMap<>();
    private String analyticsCacheKey,analyticsPendingKey,analyticsFailureKey,analyticsRenderedKey;private AdvancedAnalytics.Report analyticsCache;
    private long dataGeneration;
    private java.util.concurrent.Future<?> analyticsTask;
    private final java.util.concurrent.ThreadPoolExecutor analyticsWorker=new java.util.concurrent.ThreadPoolExecutor(1,1,0L,java.util.concurrent.TimeUnit.MILLISECONDS,new java.util.concurrent.ArrayBlockingQueue<Runnable>(1),new java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy());
    private boolean loggedIn=false, busy=false, hasData=false, liveConnected=false, historyDeferred=true;
    private long lastSyncedAt=0;
    private String syncProblem;
    private String syncProgress="Connecting to your shared table";
    private TextView syncProgressView,toolbarSyncTimestamp;
    private LinearLayout syncBannerSlot;
    private String syncBannerSignature;
    private long syncRetryAt;
    private boolean quotaPaused;
    private int tab=0, historyTab=0;
    private String scoreboardScope="all",lastScoreboardContext="";
    private boolean ranksSessions,sessionScreenVisible;private String selectedSessionId="";private SessionLiveScores sessionScores;private android.app.AlertDialog sessionPicker;private LinearLayout sessionPickerList;private ScrollView sessionPickerScroll;private String sessionPickerSignature="";private final Set<String> removedSessionIds=new HashSet<>();
    private boolean bigKeepAwake,scoreboardLeaderChanged;
    private int bigOriginScroll;
    private int chartOriginScroll;
    private final Map<String,ScoreTrendChart.State> chartStates=new LinkedHashMap<>();
    private final Map<String,Integer> scoreboardMoves=new HashMap<>();
    private final Runnable clearScoreboardMoves=()->{scoreboardMoves.clear();scoreboardLeaderChanged=false;if(tab==0||tab==3||tab==10)render(false);};
    private String profileId=null, rankFilter="all";
    private long customStart=0L, customEnd=0L;
    private int profileRoundVisible=20;
    private List<Map<String,Object>> currentRankData=null;
    private int visibleRoundCount=25, visibleSessionCount=20, visibleRankCount=35;
    private List<Map<String,Object>> cachedGames = Collections.emptyList();
    /** cachedGames split by ScoreKind. Totals and rankings use one of these; history and sessions use cachedGames. */
    private List<Map<String,Object>> mainGames = Collections.emptyList(),computerGames = Collections.emptyList();
    private boolean computerScores;
    private static final class Totals {final Map<String,Integer> scores=new HashMap<>(),plays=new HashMap<>(),wins=new HashMap<>();void clear(){scores.clear();plays.clear();wins.clear();}}
    private final Totals mainTotals=new Totals(),computerTotals=new Totals();
    /** Main balance including settlements, which are never computer rounds. */
    private final Map<String,Integer> cachedScores=new HashMap<>();
    private Set<String> playing=null;
    private final LinkedHashSet<String> partners=new LinkedHashSet<>();
    private String hukum=null, outcome=null;
    private int bid=155;
    private String pendingRoundId=null,pendingRoundKey=null;

    // Round form views live across taps; data changes update these controls in place.
    // Rebuilding the entire Activity on every bid/partner tap caused UI jank.
    private final Map<String,TextView> roundPlayingButtons=new LinkedHashMap<>();
    private final Map<String,TextView> roundHukumButtons=new LinkedHashMap<>();
    private final Map<String,TextView> roundPartnerButtons=new LinkedHashMap<>();
    private LinearLayout roundHukumSection,roundPartnerSection,roundResultSection,roundPreviewSection;
    private TextView roundBidView,roundWinView,roundLoseView,roundSaveView,roundHintView,roundSaveNote;
    private boolean roundSaving=false;
    private final DateTimeFormatter dateFormat=DateTimeFormatter.ofPattern("dd MMM, hh:mm a").withZone(ZoneId.systemDefault());

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        settings=getSharedPreferences("preferences",MODE_PRIVATE);
        motion=new MotionEngine(this);launchReveal=state==null;
        applyAppearance();
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        restoreDraft();
        if(state!=null){tab=state.getInt("tab",0);historyTab=state.getInt("historyTab",0);rankFilter=state.getString("rankFilter","all");profileId=state.getString("profileId");customStart=state.getLong("customStart");customEnd=state.getLong("customEnd");searchQuery=state.getString("searchQuery","");}
        if(state!=null){analyticsState.restore(state);scoreboardScope=state.getString("scoreboardScope","all");computerScores=state.getBoolean("computerScores",false);bigKeepAwake=state.getBoolean("bigKeepAwake");bigOriginScroll=state.getInt("bigOriginScroll");}
        ranksSessions=state!=null?state.getBoolean("ranksSessions",false):settings.getBoolean("ranks_sessions",false);selectedSessionId=state!=null?state.getString("selectedSessionId",""):settings.getString("ranks_session_id","");
        buildShell();
        voiceGuide=new VoiceRoundGuide(this,motion,this::saveVoiceRound);
        voiceGuide.restore(state);
        api=new FirebaseGateway(this,this,getString(R.string.firebase_web_api_key));
        api.start();
        if(state==null)openOnlineInvite(getIntent());
    }
    private void openOnlineInvite(Intent intent){
        android.net.Uri uri=intent.getData();
        if(uri==null||!"https".equals(uri.getScheme())||!"hozefa111.github.io".equals(uri.getHost())||uri.getPath()==null||!uri.getPath().startsWith("/hh/online/"))return;
        String fragment=uri.getFragment();
        String code=fragment!=null&&fragment.startsWith("join=")?fragment.substring(5):uri.getQueryParameter("join");
        if(code!=null&&code.matches("[A-Z2-9]{8}"))startActivity(new Intent(this,OnlineGameActivity.class).putExtra("roomCode",code));
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);openOnlineInvite(intent);}
    @Override protected void onDestroy() {
        persistDraft();
        if(sessionScores!=null)sessionScores.close();if(sessionPicker!=null)sessionPicker.dismiss();
        if(voiceGuide!=null)voiceGuide.destroy();
        if(authDialog!=null){authDialog.dismiss();authDialog=null;}
        if(operationDialog!=null){operationDialog.dismiss();operationDialog=null;}
        if(noticeDialog!=null)noticeDialog.dismiss();
        if(motion!=null)motion.close();
        clock.removeCallbacksAndMessages(null);
        analyticsWorker.shutdownNow();
        if (api != null) api.stop();
        super.onDestroy();
    }
    @Override public void dataUpdated(List<Map<String,Object>> p,List<Map<String,Object>> r,List<Map<String,Object>> s) {
        p.sort(GameOrder.PLAYERS);
        r.sort(GameOrder.ROUNDS);
        s.sort(GameOrder.SESSIONS);

        Map<String,Long> timestamps=new HashMap<>();
        for(Map<String,Object> round:r)if(!"settlement".equals(str(round,"type")))timestamps.put(id(round),time(round.get("timestamp")));
        boolean freshRound=motionEvents.update(timestamps,liveConnected&&resumed,System.currentTimeMillis());
        // A no-op coherent refresh still seeds motion after resume/reconnect.
        if(hasData && players.equals(p) && rounds.equals(r) && sessions.equals(s)) return;
        correctedManualSessions.clear();manualSummaryIndex=null;dataGeneration++;
        if(analyticsTask!=null)analyticsTask.cancel(true);analyticsWorker.getQueue().clear();analyticsPendingKey=null;analyticsFailureKey=null;
        ScoreboardModel oldBoard=hasData&&(tab==0||tab==3||tab==10)?scoreboardModel(tab==0):null;
        savedScoreboardModels.clear();analyticsCache=null;analyticsCacheKey=null;
        motion.cancelTree(content);
        scoreMotion=freshRound?motion.capture(content):null;
        List<Map<String,Object>> oldRanks=rankedFor(filteredRounds());
        previousLeader=oldRanks.isEmpty()?"":id(oldRanks.get(0));
        boolean firstData=!hasData;
        boolean rosterChanged=!players.equals(p);
        if(sessionScores!=null){Set<String> incoming=new HashSet<>();for(Map<String,Object> value:s)incoming.add(id(value));for(Map<String,Object> old:sessions)if(!incoming.contains(id(old))){sessionScores.forget(id(old));removedSessionIds.add(id(old));}}
        // A restored session is a new arrival, not the deleted one whose late updates must stay hidden.
        if(hasData&&!removedSessionIds.isEmpty()){Set<String> known=new HashSet<>();for(Map<String,Object> old:sessions)known.add(id(old));for(Map<String,Object> value:s)if(!known.contains(id(value)))removedSessionIds.remove(id(value));}
        players.clear();players.addAll(p);
        rounds.clear();rounds.addAll(r);
        sessions.clear();sessions.addAll(s);
        cachedGames=new ArrayList<>();mainGames=new ArrayList<>();computerGames=new ArrayList<>();
        cachedScores.clear();mainTotals.clear();computerTotals.clear();
        for(Map<String,Object> round:rounds) {
            boolean settlement="settlement".equals(str(round,"type")),computer=!settlement&&ScoreKind.computer(round);
            Totals totals=computer?computerTotals:mainTotals;
            if(!settlement){cachedGames.add(round);(computer?computerGames:mainGames).add(round);}
            Map<String,Object> scores=map(round.get("scoreChanges"));
            if(!computer)for(Map.Entry<String,Object> entry:scores.entrySet()) {
                cachedScores.merge(entry.getKey(),num(entry.getValue()),Integer::sum);
            }
            if(settlement) continue;
            for(Map.Entry<String,Object> entry:scores.entrySet())totals.scores.merge(entry.getKey(),num(entry.getValue()),Integer::sum);
            boolean hukumWin="win".equals(str(round,"result"));
            String leader=str(round,"hukumId");
            List<String> partners=strings(round.get("partnerIds"));
            for(String pid:strings(round.get("playerIds"))) {
                totals.plays.merge(pid,1,Integer::sum);
                if(hukumWin==(pid.equals(leader)||partners.contains(pid))) {
                    totals.wins.merge(pid,1,Integer::sum);
                }
            }
        }
        hasData=true;
        if(freshRound&&oldBoard!=null){
            ScoreboardModel next=scoreboardModel(tab==0);scoreboardMoves.clear();
            for(ScoreboardModel.Row row:next.rows){ScoreboardModel.Row prior=oldBoard.byId.get(row.id);if(prior!=null&&prior.played>0&&prior.rank>0&&prior.rank!=row.rank)scoreboardMoves.put(row.id,prior.rank-row.rank);}
            scoreboardLeaderChanged=!oldBoard.leaders.isEmpty()&&!oldBoard.leaders.equals(next.leaders);
            clock.removeCallbacks(clearScoreboardMoves);clock.postDelayed(clearScoreboardMoves,5000);
        }
        if(playing!=null && pendingRoundId==null){
            playing.retainAll(activeIds());
            // A benched or deleted player has no button left to deselect; keeping them here hid Save for good.
            partners.retainAll(playing);if(hukum!=null&&!playing.contains(hukum))hukum=null;
        }
        // New rounds and sessions can arrive while the form is open. Update only
        // its score preview unless the player roster itself changed.
        if(tab==6 && refreshSearch!=null)refreshSearch.run();
        else if(tab==2 && !rosterChanged && roundBidView!=null && roundPreviewSection!=null)
            updateRoundForm();
        else render(false);
        scoreMotion=null;
        if(firstData)motion.enter(content,0);
    }
    @Override public void authChanged(boolean value) {
        if(loggedIn==value) return;
        loggedIn=value;
        if(value&&authDialog!=null){authDialog.dismiss();authDialog=null;}
        updateToolbar();
        if(!loggedIn && tab==2) tab=0;
        render(false);
    }
    @Override public void syncTimestamp(long timestamp){
        lastSyncedAt=timestamp;
        if(toolbarSyncTimestamp!=null){toolbarSyncTimestamp.setText(lastSyncLabel());toolbarSyncTimestamp.setVisibility(timestamp>0?View.VISIBLE:View.GONE);}
        updateSyncBanner();
    }
    @Override public void historyDeferred(boolean deferred){if(historyDeferred!=deferred){historyDeferred=deferred;/* Only the History session list depends on this. */if(tab==4&&historyTab==1)render(false);}}
    @Override public void snapshotContinuity(boolean continuous){if(!continuous)motionEvents.invalidate();}
    @Override public void dataLoading(String collection,int loaded){
        syncProgress="Loading "+collection+" · "+loaded+" so far";
        if(syncProgressView!=null&&!hasData)syncProgressView.setText(syncProgress);
    }
    @Override public void syncState(boolean online) {
        if(liveConnected==online)return;
        liveConnected=online;

        updateToolbar();updateSyncBanner();if(tab==10||tab==11||tab==3&&ranksSessions)render(false);
        if(tab==2&&roundSaveView!=null&&roundHintView!=null&&roundPreviewSection!=null)updateRoundForm();
    }
    @Override public void syncProblem(String message,long retryAt,boolean quota){
        boolean changed=!Objects.equals(syncProblem,message)||syncRetryAt!=retryAt||quotaPaused!=quota;
        syncProblem=message;syncRetryAt=retryAt;quotaPaused=quota;
        if(changed){
            updateToolbar();
            if(hasData)updateSyncBanner();else render(false);
            if(tab==2&&roundSaveView!=null&&roundHintView!=null&&roundPreviewSection!=null)updateRoundForm();
        }
    }
    @Override public void notice(String msg) {
        if("Session started".equals(msg))sessionStartRevealUntil=resumed?android.os.SystemClock.uptimeMillis()+10000:0;
        // Android 12 and newer cut a toast after two lines. A longer explanation gets a window that waits to be read.
        if(msg.length()>80&&resumed&&!isFinishing())longNotice(msg);else Toast.makeText(this,msg,Toast.LENGTH_LONG).show();
        if(motion!=null&&toolbar!=null){String lower=msg.toLowerCase(Locale.ROOT);if(lower.contains("failed")||lower.contains("error")||lower.contains("cannot")||lower.contains("not saved"))motion.error(toolbar);}
        // Toast messages must not reset the current view or move the page.
    }
    private AlertDialog noticeDialog;
    private void longNotice(String msg){
        boolean notSaved=msg.startsWith("Not saved: ");
        if(noticeDialog!=null)noticeDialog.dismiss();
        final AlertDialog shown=new MotionDialogBuilder(this,motion).setTitle(notSaved?"Not saved":"Please note").setMessage(notSaved?msg.substring(11):msg).setPositiveButton("Close",null).create();
        noticeDialog=shown;shown.setOnDismissListener(d->{if(noticeDialog==shown)noticeDialog=null;});shown.show();
    }
    @Override public void busy(boolean b) {
        busy=b;
        if(!b&&operationDialog!=null){operationDialog.dismiss();operationDialog=null;}
        updateToolbar();
        if(!b&&tab==9&&api!=null&&shownPendingBulk!=api.hasPendingBulkOperation())render(false);
        if(tab==2&&roundSaveView!=null&&roundPreviewSection!=null&&roundHintView!=null)
            updateRoundForm();
    }
    @Override public void operationProgress(String message){
        if(isFinishing()||isDestroyed())return;
        if(operationDialog==null){operationDialog=new MotionDialogBuilder(this,motion).setTitle("Please wait").setMessage(message).setCancelable(false).create();operationDialog.show();}
        else operationDialog.setMessage(message);
    }
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putBoolean("ranksSessions",ranksSessions);state.putString("selectedSessionId",selectedSessionId);state.putString("scoreboardScope",scoreboardScope);state.putBoolean("computerScores",computerScores);state.putBoolean("bigKeepAwake",bigKeepAwake);state.putInt("bigOriginScroll",bigOriginScroll);if(voiceGuide!=null)voiceGuide.saveState(state);analyticsState.save(state);persistDraft();state.putInt("tab",tab);state.putInt("historyTab",historyTab);state.putString("rankFilter",rankFilter);state.putString("profileId",profileId);state.putLong("customStart",customStart);state.putLong("customEnd",customEnd);state.putString("searchQuery",searchQuery);}
    @Override protected void onResume(){
        super.onResume();resumed=true;clock.removeCallbacks(tick);clock.post(tick);if(settings.getBoolean("online_sign_in_requested",false)){settings.edit().remove("online_sign_in_requested").apply();clock.post(this::loginDialog);}applyScoreboardWake();if(voiceGuide!=null)voiceGuide.resume();motion.resume();motionEvents.invalidate();if((hasData||ranksSessions)&&(tab==0||tab==3||tab==10||tab==11))render(false);if(api!=null)api.setForeground(true);
        if(tab==7&&analyticsCache!=null&&!Objects.equals(analyticsRenderedKey,analyticsCacheKey))render(false);
        if(launchReveal){launchReveal=false;motion.enter(root,0);}
        if(!BuildConfig.USE_EMULATORS&&System.currentTimeMillis()-settings.getLong("update_checked_at",0)>86400000L)checkForUpdate(false);
        if(!onlinePrepared){onlinePrepared=true;clock.postDelayed(this::prepareOnlineTable,2500);}
        if(deferredRoundResult!=null){Map<String,Object> result=deferredRoundResult;deferredRoundResult=null;showRoundSaved(result,false);}
        if(deferredSessionSummary!=null){Map<String,Object> result=deferredSessionSummary;deferredSessionSummary=null;showSessionSummary(result,false);}
    }
    @Override protected void onPause(){clock.removeCallbacks(tick);if(sessionScores!=null)sessionScores.pause();sessionScreenVisible=false;if(sessionPicker!=null)sessionPicker.dismiss();clock.removeCallbacks(clearScoreboardMoves);scoreboardMoves.clear();scoreboardLeaderChanged=false;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(voiceGuide!=null)voiceGuide.pause();if(api!=null)api.setForeground(false);resumed=false;sessionStartRevealUntil=0;motionEvents.invalidate();if(motion!=null)motion.pause();persistDraft();super.onPause();}
    MotionEngine motionEngine(){return motion;}
    private AppUpdate availableUpdate(){
        String version=settings.getString("update_version",""),url=settings.getString("update_url","");
        return AppUpdate.trusted(url)&&AppUpdate.newer(version,BuildConfig.VERSION_NAME)?new AppUpdate(version,url):null;
    }
    private boolean checkingUpdate;
    /** Reads the public release list. The download and install stay in Android's own, visible hands. */
    private void checkForUpdate(boolean asked){
        if(checkingUpdate)return;checkingUpdate=true;
        new Thread(()->{
            AppUpdate found=null;boolean reached=false;
            try{
                java.net.HttpURLConnection http=(java.net.HttpURLConnection)new java.net.URL(AppUpdate.RELEASES).openConnection();
                http.setConnectTimeout(10000);http.setReadTimeout(10000);http.setRequestProperty("Accept","application/vnd.github+json");
                try(java.io.InputStream in=http.getInputStream();java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
                    byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>4_000_000)throw new java.io.IOException("Too large");out.write(buffer,0,n);}
                    found=AppUpdate.newest(out.toString("UTF-8"),BuildConfig.VERSION_NAME);reached=true;
                }finally{http.disconnect();}
            }catch(Exception offline){/* An update check must never disturb the game. */}
            final AppUpdate update=found;final boolean ok=reached;
            runOnUiThread(()->{
                checkingUpdate=false;if(isFinishing()||isDestroyed())return;
                if(ok)settings.edit().putLong("update_checked_at",System.currentTimeMillis()).putString("update_version",update==null?"":update.version).putString("update_url",update==null?"":update.url).apply();
                if(asked){if(!ok)notice("Could not check for updates. Check your connection.");else if(update==null)notice("You have the latest version");else offerUpdate(update);}
                if(ok&&resumed&&(asked&&tab==9||tab==0&&update!=null))render(false);
            });
        },"update-check").start();
    }
    private void offerUpdate(AppUpdate update){
        new MotionDialogBuilder(this,motion).setTitle("Update to v"+update.version+"?").setMessage("You have v"+BuildConfig.VERSION_NAME+". Your browser will download the new APK from the official release page. Open it to install over this app; your scores and login stay.")
            .setNegativeButton("Later",null).setPositiveButton("Download",(d,w)->{
                try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(update.url)));}
                catch(android.content.ActivityNotFoundException missing){notice("No browser is available to download the update.");}
            }).show();
    }
    private static boolean onlinePrepared;
    /** Loads Android's WebView library off the UI thread, so the first Play Online tap does not wait for it. */
    private void prepareOnlineTable(){
        final android.content.Context app=getApplicationContext();
        Thread worker=new Thread(()->{try{android.webkit.WebSettings.getDefaultUserAgent(app);}catch(Throwable unavailable){/* Play Online reports a missing WebView itself. */}},"prepare-online-table");
        worker.setPriority(Thread.MIN_PRIORITY);worker.start();
    }

    private boolean persistDraft(){
        if(settings==null)return false;
        try{
            org.json.JSONObject draft=new org.json.JSONObject();
            if(playing!=null)draft.put("playing",new org.json.JSONArray(playing));
            draft.put("partners",new org.json.JSONArray(partners));draft.put("hukum",hukum);
            draft.put("outcome",outcome);draft.put("bid",bid);
            draft.put("pendingId",pendingRoundId);draft.put("pendingKey",pendingRoundKey);draft.put("pendingTimestamp",pendingRoundTimestamp);draft.put("pendingPayload",pendingRoundJson);
            return settings.edit().putString("draft",draft.toString()).commit();
        }catch(Exception ignored){return false;}
    }
    private void restoreDraft(){
        try{
            org.json.JSONObject draft=new org.json.JSONObject(settings.getString("draft","{}"));
            if(draft.has("playing")){playing=new LinkedHashSet<>();org.json.JSONArray a=draft.getJSONArray("playing");for(int i=0;i<a.length();i++)playing.add(a.getString(i));}
            org.json.JSONArray a=draft.optJSONArray("partners");if(a!=null)for(int i=0;i<a.length();i++)partners.add(a.getString(i));
            hukum=draft.optString("hukum",null);outcome=draft.optString("outcome",null);bid=draft.optInt("bid",155);
            pendingRoundId=draft.optString("pendingId",null);pendingRoundKey=draft.optString("pendingKey",null);pendingRoundTimestamp=draft.optString("pendingTimestamp",null);pendingRoundJson=draft.optString("pendingPayload",null);
        }catch(Exception ignored){settings.edit().remove("draft").apply();}
    }
    private int dp(int n) {return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int fill,int radius,int stroke) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(fill);d.setCornerRadius(dp(radius));
        if(stroke!=0) d.setStroke(dp(1),stroke);
        return d;
    }
    private GradientDrawable gradient(int start,int end,int radius) {
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{start,end});
        d.setCornerRadius(dp(radius));return d;
    }
    private String str(Map<String,Object> map,String k) {Object v=map.get(k);return v==null?"":String.valueOf(v);}
    private String id(Map<String,Object> m) {return str(m,"id");}
    private int num(Object v) {
        if(v instanceof Number)return ((Number)v).intValue();
        try{return Integer.parseInt(String.valueOf(v));}catch(Exception e){return 0;}
    }
    private double val(Object v) {
        if(v instanceof Number)return ((Number)v).doubleValue();
        try{return Double.parseDouble(String.valueOf(v));}catch(Exception e){return 0;}
    }
    private long time(Object v) {
        return v==null?0:Timestamps.millis(v,0);
    }
    private String when(Object v) {long t=time(v);return t==0?"—":dateFormat.format(Instant.ofEpochMilli(t));}
    @SuppressWarnings("unchecked") private Map<String,Object> map(Object data) {
        return data instanceof Map?(Map<String,Object>)data:Collections.emptyMap();
    }
    private List<String> strings(Object obj) {
        ArrayList<String> out=new ArrayList<>();
        if(obj instanceof List) for(Object o:(List<?>)obj)if(o!=null)out.add(String.valueOf(o));
        return out;
    }
    private String nameOf(String pid) {
        for(Map<String,Object> p:players)if(id(p).equals(pid))return str(p,"name");
        return "Unknown player";
    }
    private List<Map<String,Object>> activePlayers() {
        List<Map<String,Object>> out=new ArrayList<>();
        for(Map<String,Object> p:players)if(!Boolean.FALSE.equals(p.get("active")))out.add(p);
        return out;
    }
    private Set<String> activeIds() {
        Set<String> set=new LinkedHashSet<>();
        for(Map<String,Object> p:activePlayers())set.add(id(p));
        return set;
    }
    /** Every saved game round, for history, sessions, search and deletion. */
    private List<Map<String,Object>> gameRounds() { return cachedGames; }
    /** Rounds of the score being viewed. Main and computer points are never added together. */
    private List<Map<String,Object>> scoredRounds() { return computerScores?computerGames:mainGames; }
    private Totals totalsOf(List<Map<String,Object>> source){return source==mainGames?mainTotals:source==computerGames?computerTotals:null;}
    /** Home and Players balance: the main one keeps including settlements. */
    private int balanceOf(String pid,boolean computer){return computer?computerTotals.scores.getOrDefault(pid,0):cachedScores.getOrDefault(pid,0);}
    private String kindSuffix(Map<String,Object> round){return ScoreKind.computer(round)?" · "+ScoreKind.COMPUTER:"";}
    private void setScoreKind(boolean computer){
        if(computerScores==computer)return;
        computerScores=computer;scoreboardMoves.clear();scoreboardLeaderChanged=false;scoreMotion=null;profileRoundVisible=20;studioRoundVisible=20;visibleRankCount=35;render(false);
    }
    private void scoreKindControls(LinearLayout target){
        LinearLayout choices=row();choices.setPadding(dp(3),dp(3),dp(3),dp(3));choices.setBackground(DialogUi.background(this,0xFF17191F,13));
        for(boolean computer:new boolean[]{false,true}){
            boolean selected=computerScores==computer;TextView choice=text((selected?"✓ ":"")+ScoreKind.name(computer),13,selected?GOLD:MUTED,true);
            choice.setGravity(Gravity.CENTER);choice.setMinHeight(dp(48));choice.setPadding(dp(6),dp(8),dp(6),dp(8));choice.setFocusable(true);choice.setClickable(true);choice.setSelected(selected);
            choice.setContentDescription(computer?"Computer scores":"Main scores");
            if(selected)choice.setBackground(DialogUi.background(this,0xFF393126,10));choice.setForeground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x35FFFFFF),null,null));
            choice.setOnClickListener(v->{if(settings.getBoolean("haptics",false))v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);motion.tap(v);setScoreKind(computer);});
            choices.addView(choice,new LinearLayout.LayoutParams(0,-2,1));
        }
        target.addView(choices);gap(target,10);
    }
    private Map<String,Object> activeSession() {
        for(Map<String,Object> s:sessions)if(s.get("endTime")==null&&!"online".equals(str(s,"source")))return s;
        return null;
    }
    private int scoreOf(String pid,List<Map<String,Object>> source) {
        Totals totals=totalsOf(source);if(totals!=null) return totals.scores.getOrDefault(pid,0);
        int score=0;
        for(Map<String,Object> r:source)score+=num(map(r.get("scoreChanges")).get(pid));
        return score;
    }
    private int played(String pid,List<Map<String,Object>> source) {
        Totals totals=totalsOf(source);if(totals!=null) return totals.plays.getOrDefault(pid,0);
        int n=0; for(Map<String,Object> r:source)if(strings(r.get("playerIds")).contains(pid))n++; return n;
    }
    private int wins(String pid,List<Map<String,Object>> source) {
        Totals totals=totalsOf(source);if(totals!=null) return totals.wins.getOrDefault(pid,0);
        int n=0;
        for(Map<String,Object> r:source) {
            if(!strings(r.get("playerIds")).contains(pid))continue;
            if(RoundAnalytics.won(r,pid))n++;
        }
        return n;
    }
    private int winningStreak(String pid,List<Map<String,Object>> source){
        return RoundAnalytics.winningStreak(pid,source);
    }
    private boolean idIsHukum(Map<String,Object> r,String pid) {return str(r,"hukumId").equals(pid);}
    private TextView text(String label,int size,int color,boolean bold) {
        TextView t=new TextView(this);
        t.setText(label);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        if(bold)t.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        t.setIncludeFontPadding(false);
        return t;
    }
    private LinearLayout column() {LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);return c;}
    private LinearLayout row() {LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
    private LinearLayout.LayoutParams lp(int w,int h) {return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
    private void pad(View v,int l,int top,int r,int bottom){v.setPadding(dp(l),dp(top),dp(r),dp(bottom));}
    private void gap(LinearLayout c,int height) {View v=new View(this);c.addView(v,lp(1,height));}
    private LinearLayout panel() {
        LinearLayout c=column();
        c.setBackground(shape(PANEL,20,BORDER));
        pad(c,17,17,17,17);
        return c;
    }
    private void leadingIcon(TextView view,int drawable,int size,int tint){
        android.graphics.drawable.Drawable icon=getDrawable(drawable).mutate();icon.setTint(tint);icon.setBounds(0,0,dp(size),dp(size));
        view.setCompoundDrawablesRelative(icon,null,null,null);view.setCompoundDrawablePadding(dp(7));
    }
    private TextView button(String label,boolean primary,Runnable action) {
        TextView b=text(label,14,primary?BG:WHITE,true);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));
        pad(b,18,12,18,12);
        b.setBackground(primary?gradient(GOLD,settings.getString("appearance","gold").equals("gold")?0xFFFDA085:GOLD,14):shape(PANEL2,14,BORDER));
        b.setForeground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x40FFFFFF),null,null));
        b.setClickable(true);
        b.setFocusable(true);
        b.setOnClickListener(v->{if(settings.getBoolean("haptics",false))v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);motion.tap(v);if(action!=null) action.run();});
        return b;
    }
    private TextView chip(String name,boolean selected,boolean gold,Runnable action) {
        int fill=selected?(gold?0xFF60492E:0xFF1A4B43):PANEL2;
        int fg=selected?(gold?GOLD:GREEN):WHITE;
        TextView t=text(name,13,fg,selected);
        t.setGravity(Gravity.CENTER);pad(t,15,10,15,10);
        t.setBackground(shape(fill,12,selected?(gold?GOLD:GREEN):BORDER));
        t.setForeground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x35FFFFFF),null,null));
        t.setClickable(true);
        t.setFocusable(true);
        t.setMinHeight(dp(48));
        t.setOnClickListener(v->{if(settings.getBoolean("haptics",false))v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);motion.tap(v);if(action!=null)action.run();});
        return t;
    }
    private void title(LinearLayout c,String head,String sub) {
        c.addView(text(head,23,WHITE,true));
        if(sub!=null&&!sub.isEmpty()){gap(c,6);c.addView(text(sub,12,MUTED,false));}
        gap(c,18);
    }
    private void label(LinearLayout c,String heading) {
        c.addView(text(heading.toUpperCase(Locale.ROOT),11,GOLD,true));gap(c,12);
    }
    private TextView line(LinearLayout c,String left,String right,int rightColor) {
        LinearLayout r=row();
        TextView l=text(left,13,MUTED,false);
        if(getResources().getConfiguration().fontScale>1.3f){
            r.setOrientation(LinearLayout.VERTICAL);r.setGravity(Gravity.START);
            r.addView(l,lp(-1,-2));gap(r,4);TextView value=text(right,14,rightColor,true);r.addView(value,lp(-1,-2));gap(r,12);c.addView(r);return value;
        }
        l.setMinHeight(dp(30));r.addView(l,new LinearLayout.LayoutParams(0,-2,1));
        TextView value=text(right,14,rightColor,true);value.setGravity(Gravity.END);
        r.addView(value,new LinearLayout.LayoutParams(0,-2,right.length()>14?1.6f:1));
        c.addView(r);return value;
    }
    private boolean compactShell(){return getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE||getResources().getConfiguration().screenHeightDp<450;}
    private void buildShell() {
        motion.cancelAll();
        root=column();root.setBackgroundColor(BG);
        toolbar=row();pad(toolbar,18,compactShell()?7:15,18,compactShell()?7:15);toolbar.setBackgroundColor(BG);
        toolbar.setMinimumHeight(dp(66));root.addView(toolbar,lp(-1,-2));updateToolbar();
        View bar=new View(this);bar.setBackgroundColor(BORDER);root.addView(bar,lp(-1,1));
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);
        scroll.setSmoothScrollingEnabled(false);
        content=column();pad(content,18,20,18,35);scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        navigation=row();pad(navigation,7,compactShell()?4:7,7,compactShell()?4:7);
        navigation.setMinimumHeight(dp(compactShell()?48:64));
        navigation.setBackgroundColor(0xFF121215);
        root.addView(navigation,lp(-1,-2));
        setContentView(root);
        render(true);
    }
    private void updateToolbar() {
        if(toolbar==null)return;
        toolbar.removeAllViews();
        boolean largeText=getResources().getConfiguration().fontScale>1.3f&&!compactShell();
        toolbar.setOrientation(largeText?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        toolbar.setGravity(largeText?Gravity.START:Gravity.CENTER_VERTICAL);
        LinearLayout heading=column();
        TextView appName=text("3 PATTI PRO",19,GOLD,true);leadingIcon(appName,R.drawable.ic_spade,20,GOLD);
        appName.setMaxLines(1);appName.setAutoSizeTextTypeUniformWithConfiguration(14,21,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        heading.addView(appName);
        gap(heading,5);
        boolean verified=verifiedSync();
        heading.addView(text(verified?"●  LIVE":quotaPaused?"○  PAUSED · DAILY LIMIT":hasData?"○  SAVED SCORES · UPDATING":"○  LOADING YOUR TABLE",9,
                verified?GREEN:MUTED,true));
        toolbarSyncTimestamp=text(lastSyncLabel(),9,MUTED,false);toolbarSyncTimestamp.setVisibility(lastSyncedAt>0?View.VISIBLE:View.GONE);heading.addView(toolbarSyncTimestamp);
        toolbar.addView(heading,largeText?lp(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout actions=largeText?row():toolbar;
        if(largeText){gap(toolbar,8);toolbar.addView(actions,lp(-1,-2));}
        TextView status=text(busy?"SAVING…":loggedIn?"ADMIN":"LOGIN",11,loggedIn?GREEN:GOLD,true);
        status.setGravity(Gravity.CENTER);status.setMinHeight(dp(48));pad(status,12,10,12,10);
        status.setBackground(shape(PANEL2,12,BORDER));
        status.setOnClickListener(v->{if(busy)return;if(loggedIn)confirmLogout();else loginDialog();});
        actions.addView(status);
        if(busy&&motion.full()){android.widget.ProgressBar saving=new android.widget.ProgressBar(this);saving.setContentDescription("Saving progress");actions.addView(saving,lp(22,22));}
        if(largeText)actions.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        TextView refresh=text("↻",23,GOLD,true);
        refresh.setGravity(Gravity.CENTER);refresh.setContentDescription("Refresh table");refresh.setMaxLines(1);refresh.setAutoSizeTextTypeUniformWithConfiguration(16,23,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        refresh.setBackground(shape(PANEL2,12,BORDER));
        refresh.setMinWidth(dp(48));refresh.setMinHeight(dp(48));
        refresh.setOnClickListener(v->refreshScores(refresh));
        LinearLayout.LayoutParams rp=lp(48,48);rp.leftMargin=dp(8);
        actions.addView(refresh,rp);
        TextView more=text("⋮",24,GOLD,true);more.setGravity(Gravity.CENTER);more.setContentDescription("More options");
        more.setMinWidth(dp(40));more.setMinHeight(dp(48));more.setMaxLines(1);more.setAutoSizeTextTypeUniformWithConfiguration(16,24,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        more.setOnClickListener(v->new MotionDialogBuilder(this,motion).setTitle("Your table")
            .setItems(new String[]{"Search","Analytics","Share Studio","Settings"},(d,which)->{tab=6+which;render(true);})
            .setNegativeButton("Close",null).show());actions.addView(more);

    }
    /** Every tap gets an answer, also when a refresh just ran or has to wait. */
    private void refreshScores(View icon){
        if(api==null)return;
        if(api.refresh()){if(icon!=null)motion.refresh(icon);Toast.makeText(this,"Refreshing scores...",Toast.LENGTH_SHORT).show();}
        else if(syncProblem!=null)new MotionDialogBuilder(this,motion).setTitle(quotaPaused?"Daily limit reached":"No connection").setMessage(syncProblem+retryDescription()).setPositiveButton("Close",null).show();
        else Toast.makeText(this,verifiedSync()?"The scores are up to date":"Still updating, one moment",Toast.LENGTH_SHORT).show();
    }
    private String retryDescription(){
        return syncRetryAt>0?"\nNext try: "+DateTimeFormatter.ofPattern("dd MMM, hh:mm a").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(syncRetryAt))+(quotaPaused?". Refreshing does not make it faster.":". Tap ↻ to try now."):"";
    }
    private boolean verifiedSync(){return liveConnected&&syncProblem==null&&!quotaPaused;}
    private String lastSyncLabel(){return lastSyncedAt>0?"Updated "+new java.text.SimpleDateFormat("dd MMM, h:mm a",java.util.Locale.ENGLISH).format(new java.util.Date(lastSyncedAt)):"";}
    // Only this status slot changes on connectivity callbacks. Keep screen/form/scroll views intact.
    private void updateSyncBanner(){
        if(syncBannerSlot==null)return;
        String signature=verifiedSync()?"live":hasData+"|"+lastSyncedAt+"|"+quotaPaused+"|"+syncProblem+"|"+syncRetryAt;
        if(Objects.equals(signature,syncBannerSignature))return;
        syncBannerSignature=signature;syncBannerSlot.removeAllViews();
        syncBannerSlot.setVisibility(verifiedSync()?View.GONE:View.VISIBLE);
        if(verifiedSync())return;
        if(syncProblem==null){
            LinearLayout saved=panel();saved.addView(text(hasData?"Saved scores · updating":"Loading your scores…",16,GOLD,true));gap(saved,8);
            saved.addView(text((lastSyncedAt>0?lastSyncLabel()+". ":"")+"This updates by itself. You can play online in the meantime.",13,MUTED,false));gap(saved,10);
            syncBannerSlot.addView(saved);gap(syncBannerSlot,14);
        }else{
            LinearLayout banner=panel();
            banner.addView(text(quotaPaused?"Paused · Daily limit reached":"No connection",16,GOLD,true));gap(banner,10);
            banner.addView(text(syncProblem+retryDescription(),13,MUTED,false));
            if(hasData){gap(banner,8);banner.addView(text("You can look at the saved scores, but not change them until then.",13,WHITE,false));}
            syncBannerSlot.addView(banner);gap(syncBannerSlot,14);
        }
    }
    private void render(boolean reset) {
        syncSessionView();
        if(content==null||navigation==null)return;
        if(reset){scoreboardMoves.clear();scoreboardLeaderChanged=false;}
        int oldTab=displayedTab;screenEntry=reset||oldTab!=tab;displayedTab=tab;
        if(tab==5&&oldTab!=5){profileOrigin=oldTab==0||oldTab==1||oldTab==6||oldTab==7||oldTab==10?oldTab:3;profileRoundVisible=20;}
        motion.cancelTree(content);
        sessionTimer=null;refreshSearch=null;
        applyScoreboardWake();
        toolbar.setVisibility(tab==10||tab==11?View.GONE:View.VISIBLE);navigation.setVisibility(tab==10||tab==11?View.GONE:View.VISIBLE);
        int prev=reset?0:scroll.getScrollY();
        content.removeAllViews();
        syncBannerSlot=column();syncBannerSlot.setTag("sync-status-banner");
        syncBannerSignature=null;content.addView(syncBannerSlot);updateSyncBanner();
        if(!hasData && tab==0){
            TextView onlineFallback=button("Play Online · Kali Ki Tidi",true,()->startActivity(new Intent(this,OnlineGameActivity.class)));onlineFallback.setContentDescription("Play Online Kali Ki Tidi");content.addView(onlineFallback);gap(content,16);
        }
        if(!hasData && tab!=3 && tab<6 && syncProblem!=null){
            gap(content,24);content.addView(text("Your table has not loaded yet",20,GOLD,true));gap(content,12);
            content.addView(text("Your points are safe. Connect to the internet once; after that the scores also show offline. The app tries again by itself.",14,MUTED,false));
        }else if(!hasData && tab!=3 && tab<6) {
            // The banner above says what is loading; these lines show how far it is.
            gap(content,8);syncProgressView=text(syncProgress,13,MUTED,false);content.addView(syncProgressView);
            for(int i=0;i<3;i++){gap(content,16);View skeleton=new View(this);skeleton.setBackground(shape(PANEL2,16,0));content.addView(skeleton,lp(-1,64));motion.loading(skeleton);}
        } else {
            switch(tab) {
                case 0:home();break;
                case 1:playersPage();break;
                case 2:roundPage();break;
                case 3:ranksPage();break;
                case 4:historyPage();break;
                case 5:profilePage();break;
                case 6:searchPage();break;
                case 7:analyticsPage();break;
                case 8:shareStudioPage();break;
                case 9:settingsPage();break;
                case 10:bigScoreboardPage();break;
                case 11:scoreChartPage();break;
                default:home();
            }
        }
        renderNavigation();
        scroll.post(()->scroll.scrollTo(0,prev));
        // One short page animation: animating every card as well kept a new screen busy for ~450 ms.
        if(screenEntry)motion.enter(content,Integer.compare(tab,oldTab));
        else if(scoreMotion!=null)motion.reconcile(content,scoreMotion);
        refreshSessionPicker();
    }
    private int profileOrigin=3;
    private String profileOriginName(){return profileOrigin==0?"Home":profileOrigin==1?"Players":profileOrigin==6?"Search":profileOrigin==7?"Analytics":profileOrigin==10?"Big Scoreboard":"Ranks";}
    private String navigationSignature;private LinearLayout navigationOwner;
    /** The five tabs change only with the selected tab, theme or layout, not with every score update. */
    private void renderNavigation(){
        String signature=tab+"|"+compactShell()+"|"+GOLD+"|"+PANEL2;
        if(navigationOwner==navigation&&signature.equals(navigationSignature))return;
        navigationOwner=navigation;navigationSignature=signature;navigation.removeAllViews();
        String[] navNames={"Home","Players","Round","Ranks","History"};
        // Drawn icons: letters and emoji had a different size and colour on every phone.
        int[] symbols={R.drawable.ic_nav_home,R.drawable.ic_nav_players,R.drawable.ic_nav_round,R.drawable.ic_nav_ranks,R.drawable.ic_nav_history};
        for(int i=0;i<navNames.length;i++){
            final int destination=i;
            LinearLayout item=column();item.setGravity(Gravity.CENTER);if(compactShell())item.setOrientation(LinearLayout.HORIZONTAL);
            android.widget.ImageView sym=new android.widget.ImageView(this);sym.setImageResource(symbols[i]);sym.setImageTintList(android.content.res.ColorStateList.valueOf((tab==i||tab==11&&i==3)?GOLD:MUTED));sym.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            TextView text=text(navNames[i],11,(tab==i||tab==11&&i==3)?GOLD:MUTED,(tab==i||tab==11&&i==3));text.setGravity(Gravity.CENTER);
            text.setMaxLines(1);text.setAutoSizeTextTypeUniformWithConfiguration(8,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            item.addView(sym,lp(compactShell()?20:24,compactShell()?20:24));if(compactShell()){View spacer=new View(this);item.addView(spacer,lp(5,1));item.addView(text,new LinearLayout.LayoutParams(0,-2,1));}else{gap(item,2);item.addView(text);}
            if(tab==i||tab==11&&i==3)item.setBackground(shape(PANEL2,12,0));
            item.setMinimumHeight(dp(compactShell()?48:52));item.setSelected(tab==i||tab==11&&i==3);item.setContentDescription(navNames[i]);
            navigation.addView(item,new LinearLayout.LayoutParams(0,-2,1));
            item.setOnClickListener(v->{
                if(destination==2&&!loggedIn){loginDialog();return;}
                motion.tap(item);profileId=null;
                tab=destination;render(true);
            });
        }
    }
    private void home() {
        title(content,"Table Status","3 Patti PRO · Live Game Dashboard");
        AppUpdate update=availableUpdate();
        if(update!=null){content.addView(button("↓  Update available · v"+update.version,true,()->offerUpdate(update)));gap(content,16);}
        LinearLayout onlineCard=panel();
        onlineCard.setBackground(gradient(0xFF234C36,0xFF10271F,22));
        TextView onlineTitle=text("PLAY ONLINE",23,GOLD,true);leadingIcon(onlineTitle,R.drawable.ic_spade,24,GOLD);onlineCard.addView(onlineTitle);gap(onlineCard,8);
        onlineCard.addView(text("Kali Ki Tidi · Friends & computers · 250 points",12,WHITE,false));
        onlineCard.setContentDescription("Play Online Kali Ki Tidi");
        onlineCard.setFocusable(true);
        onlineCard.setForeground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x35FFE197),null,null));
        onlineCard.setOnClickListener(v->startActivity(new Intent(this,OnlineGameActivity.class)));
        content.addView(onlineCard);gap(content,16);
        scoreKindControls(content);
        List<Map<String,Object>> games=scoredRounds(),recent=gameRounds();
        List<Map<String,Object>> active=activePlayers();
        String winner="—";
        int maxBalance=0,money=0;
        for(Map<String,Object> p:active){
            int balance=balanceOf(id(p),computerScores);
            if(balance>0)money+=balance;
            if(balance>maxBalance){maxBalance=balance;winner=str(p,"name")+" (+"+balance+")";}
        }
        LinearLayout hero=column();
        hero.setBackground(gradient(0xFF28221C,0xFF151519,20));
        pad(hero,16,18,16,18);
        hero.addView(text("♛  3 PATTI PRO",12,GOLD,true));gap(hero,15);
        LinearLayout top=row();
        LinearLayout p1=statTile("PLAYERS",String.valueOf(active.size()),GOLD);
        LinearLayout p2=statTile("ROUNDS",String.valueOf(games.size()),WHITE);
        LinearLayout.LayoutParams h1=new LinearLayout.LayoutParams(0,-2,1);
        h1.rightMargin=dp(9);top.addView(p1,h1);
        top.addView(p2,new LinearLayout.LayoutParams(0,-2,1));
        hero.addView(top);gap(hero,10);
        LinearLayout bottom=row();
        LinearLayout p3=statTile("TOP WINNER",winner,GREEN);
        LinearLayout p4=statTile("ON TABLE",String.valueOf(money),GOLD);
        LinearLayout.LayoutParams h3=new LinearLayout.LayoutParams(0,-2,1);
        h3.rightMargin=dp(9);bottom.addView(p3,h3);
        bottom.addView(p4,new LinearLayout.LayoutParams(0,-2,1));
        hero.addView(bottom);
        content.addView(hero);
        gap(content,15);

        Map<String,Object> session=activeSession();
        if(loggedIn){
            LinearLayout sessionBar=panel();
            String status=session==null?"○  No active session":
                    "●  SESSION ACTIVE · "+str(session,"sessionName");
            TextView sessionStatus=text(status,13,session==null?MUTED:GREEN,true);
            sessionBar.addView(sessionStatus);
            boolean revealStart=session!=null&&android.os.SystemClock.uptimeMillis()<sessionStartRevealUntil;
            if(session!=null&&(screenEntry||revealStart))motion.pulse(sessionStatus);
            if(revealStart){motion.enter(sessionBar,0);sessionStartRevealUntil=0;}
            if(session!=null) {
                gap(sessionBar,7);
                sessionBar.addView(text("Started "+when(session.get("startTime")),12,MUTED,false));
                sessionTimer=text("Duration  "+duration(System.currentTimeMillis()-time(session.get("startTime"))),13,GOLD,true);
                gap(sessionBar,8);sessionBar.addView(sessionTimer);
            }
            gap(sessionBar,12);
            sessionBar.addView(button(session==null?"▶  Start Session":"■  End Session",
                    session==null,session==null?this::startSessionDialog:this::endSessionDialog));
            // Clear-all is intentionally not exposed in this build: user forbids data deletion.
            content.addView(sessionBar);
            gap(content,16);
        }else {
            LinearLayout viewOnly=panel();
            viewOnly.addView(text("Viewing scores · Log in to add rounds and manage sessions",12,MUTED,false));
            content.addView(viewOnly);gap(content,16);
        }
        scoreboardControls(content,false);scoreboardPage(content,scoreboardModel(true),true).podium(()->{tab=3;render(true);});gap(content,16);
        label(content,"Quick Actions");
        quickActions("New Round",()->{if(loggedIn){tab=2;render(true);}else loginDialog();},
                "Players",()->{tab=1;render(true);});
        quickActions("Rankings",()->{tab=3;render(true);},
                "History",()->{tab=4;render(true);});
        quickActions("Search",()->{tab=6;render(true);},"Analytics",()->{tab=7;render(true);});
        gap(content,13);
        content.addView(text("RECENT ACTIVITY",15,WHITE,true));gap(content,12);
        if(recent.isEmpty())empty("No rounds yet. Add players and start playing!");
        else for(int i=0;i<Math.min(8,recent.size());i++){
            Map<String,Object> round=recent.get(i);
            LinearLayout card=panel();
            String result=str(round,"result");
            card.addView(text("Bid "+num(round.get("bid"))+" · "+("win".equals(result)?"Hukum Win":"Hukum Lose"),
                    15,"win".equals(result)?GREEN:RED,true));
            gap(card,7);
            card.addView(text("Hukum: "+str(round,"hukumName")+" · "+when(round.get("timestamp"))+kindSuffix(round),12,MUTED,false));
            card.setOnClickListener(v->roundDetails(round));
            content.addView(card);gap(content,9);
        }
    }
    private void quickActions(String a,Runnable left,String b,Runnable right) {
        LinearLayout row=row();
        LinearLayout.LayoutParams lp1=new LinearLayout.LayoutParams(0,dp(72),1);
        lp1.rightMargin=dp(10);
        row.addView(button(a,false,left),lp1);
        row.addView(button(b,false,right),new LinearLayout.LayoutParams(0,dp(72),1));
        content.addView(row);
        gap(content,10);
    }
    private LinearLayout statTile(String label,String value,int valueColor){
        LinearLayout tile=column();
        tile.setBackground(shape(0xFF202024,13,0));
        pad(tile,12,12,12,12);
        tile.addView(text(label,10,MUTED,true));
        gap(tile,8);
        TextView number=text(value, label.equals("TOP WINNER")?13:22,valueColor,true);
        number.setSingleLine(false);
        number.setMaxLines(2);
        if(!label.equals("TOP WINNER"))try{number.setTag(new MotionEngine.Anchor("home:"+label,Integer.parseInt(value),false));}catch(NumberFormatException ignored){}
        tile.addView(number);
        return tile;
    }
    private void empty(String message) {
        LinearLayout p=panel();
        p.addView(text(message,14,MUTED,false));
        content.addView(p);gap(content,12);motion.enter(p,0);
    }
    private void deleteMany(String label,Runnable action){
        gap(content,14);TextView delete=button(label,false,action);delete.setTextColor(RED);content.addView(delete);gap(content,8);
    }
    private void playersPage() {
        title(content,"Players",loggedIn?"Tap a player for options":"Tap a player to see the profile");
        if(loggedIn){
            content.addView(button("＋  Add a Player",true,this::addPlayerDialog));gap(content,18);
        }
        if(players.isEmpty()){empty("No players yet. Add the first player as admin.");return;}
        LinearLayout filters=row();
        for(String f:new String[]{"all","active","benched"}){TextView c=chip(f.toUpperCase(Locale.ROOT),rosterFilter.equals(f),true,()->{rosterFilter=f;render(false);});c.setMaxLines(1);c.setPadding(dp(4),0,dp(4),0);c.setAutoSizeTextTypeUniformWithConfiguration(9,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);LinearLayout.LayoutParams part=new LinearLayout.LayoutParams(0,dp(48),1);if(filters.getChildCount()>0)part.leftMargin=dp(8);filters.addView(c,part);}
        content.addView(filters);gap(content,16);
        List<Map<String,Object>> roster=new ArrayList<>(players);
        roster.sort(Comparator.comparing(p->Boolean.FALSE.equals(p.get("active"))));
        int rosterCount=0;
        for(Map<String,Object> p:roster) {
            boolean isActive=!Boolean.FALSE.equals(p.get("active"));
            if("active".equals(rosterFilter)&&!isActive || "benched".equals(rosterFilter)&&isActive)continue;
            rosterCount++;
            String id=id(p),name=str(p,"name");boolean active=!Boolean.FALSE.equals(p.get("active"));
            LinearLayout card=panel();
            LinearLayout top=row();
            TextView avatar=text(initials(name),16,GOLD,true);
            avatar.setGravity(Gravity.CENTER);
            avatar.setBackground(shape(0xFF35405C,100,0));
            top.addView(avatar,lp(48,48));
            LinearLayout names=column();pad(names,12,0,5,0);
            names.addView(text(name,16,WHITE,true));gap(names,5);
            names.addView(text(active?"● Active":"● Benched",12,active?GREEN:MUTED,false));
            top.addView(names,new LinearLayout.LayoutParams(0,-2,1));
            int score=balanceOf(id,false);
            TextView points=text(ScoreboardModel.points(score),17,score>0?GREEN:score<0?RED:MUTED,true);
            points.setTag(new MotionEngine.Anchor("player-score:"+id,score,true));
            if(played(id,computerGames)==0)top.addView(points);
            else{
                int computer=balanceOf(id,true);LinearLayout both=column();both.setGravity(Gravity.END);
                both.addView(text(ScoreKind.MAIN,10,MUTED,false),lp(-2,-2));both.addView(points,lp(-2,-2));gap(both,5);
                both.addView(text(ScoreKind.COMPUTER,10,MUTED,false),lp(-2,-2));both.addView(text(ScoreboardModel.points(computer),14,computer>0?GREEN:computer<0?RED:MUTED,true),lp(-2,-2));
                top.addView(both,lp(-2,-2));
            }
            TextView open=text("›",20,MUTED,false);pad(open,10,0,0,2);open.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);top.addView(open);
            card.addView(top);
            card.setClickable(true);
            card.setFocusable(true);
            card.setOnClickListener(v->playerActions(p));
            content.addView(card);gap(content,10);
        }
        if(rosterCount==0)empty("benched".equals(rosterFilter)?"No benched players. Everyone is active.":"No active players. Restore a benched player first.");
        if(loggedIn)deleteMany("Delete Multiple Players",()->selectMultipleDeletion("players",players));
    }
    private void playerActions(Map<String,Object> player) {
        if(!loggedIn) {
            profileId=id(player);tab=5;render(true);
            return;
        }
        boolean active=!Boolean.FALSE.equals(player.get("active"));
        String[] options={"View Profile","Edit Name",active?"Bench Player":"Restore Player","Remove Player"};
        new MotionDialogBuilder(this,motion)
                .setTitle(str(player,"name"))
                .setItems(options,(dialog,choice)->{
                    switch(choice) {
                        case 0:profileId=id(player);tab=5;render(true);break;
                        case 1:editPlayerDialog(player);break;
                        case 2:confirmPlayerStatus(player,!active);break;
                        case 3:confirmRemove("players",player,"player");break;
                    }
                }).setNegativeButton("Close",null).show();
    }
    private String initials(String name) {
        String clean=name.trim();if(clean.isEmpty())return "?";
        String[] parts=clean.split("\\s+");
        return (firstLetter(parts[0])+(parts.length>1?firstLetter(parts[parts.length-1]):"")).toUpperCase(Locale.ROOT);
    }
    private static String firstLetter(String word){
        return word.substring(0,word.offsetByCodePoints(0,1));
    }
    private List<Map<String,Object>> rankedPlayers() {
        return rankedFor(scoredRounds());
    }

    private List<Map<String,Object>> rankedFor(List<Map<String,Object>> games) {
        List<Map<String,Object>> result=new ArrayList<>(players);
        result.sort((a,b)->Integer.compare(scoreOf(id(b),games),scoreOf(id(a),games)));
        result.removeIf(p->played(id(p),games)==0 && scoreOf(id(p),games)==0);
        return result;
    }

    private List<Map<String,Object>> filteredRounds() {
        return filteredRounds(computerScores);
    }
    private List<Map<String,Object>> filteredRounds(boolean computer) {
        List<Map<String,Object>> source=computer?computerGames:mainGames;
        if("all".equals(rankFilter))return source;
        DateRange range=DateRange.of(rankFilter,Instant.now(),ZoneId.systemDefault(),customStart,customEnd);
        List<Map<String,Object>> result=new ArrayList<>();
        for(Map<String,Object> round:source)if(range.contains(time(round.get("timestamp"))))result.add(round);
        return result;
    }

    private void dateFilterBar(LinearLayout target) { dateFilterBar(target,false); }
    private void dateFilterBar(LinearLayout target,boolean compact) {
        HorizontalScrollView hsv=new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout items=row();
        String[][] options={{"all","All Time"},{"today","Today"},{"yesterday","Yesterday"},
                {"week","This Week"},{"month","This Month"},{"year","This Year"},{"custom","Custom"}};
        for(String[] opt:options) {
            TextView item=chip(opt[1],rankFilter.equals(opt[0]),true,()->{
                rankFilter=opt[0];render(false);motion.enter(content,0);
            });
            if(compact){item.setTextSize(12);item.setMinHeight(dp(48));item.setPadding(dp(13),dp(8),dp(13),dp(8));}
            LinearLayout.LayoutParams one=lp(-2,-2);one.rightMargin=dp(8);
            items.addView(item,one);
        }
        hsv.addView(items);
        target.addView(hsv);gap(target,12);
        if("custom".equals(rankFilter)) {
            LinearLayout dates=row();
            TextView first=button(customStart==0?"Start Date":dateOnly(customStart),false,()->selectDate(true));
            TextView last=button(customEnd==0?"End Date":dateOnly(customEnd),false,()->selectDate(false));
            LinearLayout.LayoutParams part=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1);
            part.rightMargin=dp(8);dates.addView(first,part);
            dates.addView(last,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
            target.addView(dates);gap(target,14);
        }
    }
    private String dateOnly(long ms) {
        return DateTimeFormatter.ofPattern("dd MMM yyyy").withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(ms));
    }
    private void selectDate(boolean isStart) {
        java.util.Calendar c=java.util.Calendar.getInstance();
        long selected=isStart?customStart:customEnd;
        if(selected>0)c.setTimeInMillis(selected);
        android.app.DatePickerDialog dialog=new android.app.DatePickerDialog(this,R.style.Theme_ThreePatti_Dialog,(picker,year,month,day)->{
            java.util.Calendar picked=java.util.Calendar.getInstance();
            picked.clear();picked.set(year,month,day);
            long value=picked.getTimeInMillis();
            if(isStart&&customEnd>0&&value>customEnd){
                Toast.makeText(this,"Start date must be before end date",Toast.LENGTH_LONG).show();return;
            }
            if(!isStart&&customStart>0&&value<customStart){
                Toast.makeText(this,"End date must be after start date",Toast.LENGTH_LONG).show();return;
            }
            if(isStart)customStart=value;
            else customEnd=value;
            render(false);
        },c.get(java.util.Calendar.YEAR),c.get(java.util.Calendar.MONTH),c.get(java.util.Calendar.DAY_OF_MONTH));
        motion.dialog(dialog);DialogUi.install(dialog);dialog.show();
    }

    private void profilePage() {
        Map<String,Object> target=null;
        for(Map<String,Object> p:players)if(id(p).equals(profileId)){target=p;break;}
        if(target==null){title(content,"Profile unavailable","Player not found");return;}
        String pid=id(target);
        TextView back=button("←  Back to "+profileOriginName(),false,()->{tab=profileOrigin;render(true);});
        content.addView(back);gap(content,16);
        title(content,str(target,"name"),"Player profile · Detailed statistics");
        int streak=winningStreak(pid,filteredRounds());
        if(streak>=2){content.addView(text(streak+"-round winning streak",14,GOLD,true));gap(content,12);}
        dateFilterBar(content);
        LinearLayout both=panel();
        for(boolean computer:new boolean[]{false,true}){
            List<Map<String,Object>> source=filteredRounds(computer);int points=scoreOf(pid,source),count=played(pid,source);
            line(both,computer?"Computer Score":"Main Score",ScoreboardModel.points(points)+" · "+count+(count==1?" round":" rounds"),points>0?GREEN:points<0?RED:MUTED);
        }
        content.addView(both);gap(content,12);scoreKindControls(content);
        List<Map<String,Object>> filtered=filteredRounds();
        List<Map<String,Object>> individual=new ArrayList<>();
        for(Map<String,Object> r:filtered)if(strings(r.get("playerIds")).contains(pid))individual.add(r);
        int totalScore=scoreOf(pid,individual),wins=0,losses=0,hukumWins=0,hukumLosses=0;
        int partnerWins=0,partnerLosses=0,otherWins=0,otherLosses=0;
        Map<String,Integer> alongside=new HashMap<>(),against=new HashMap<>();
        Map<String,int[]> head=new HashMap<>();
        Map<String,Object> best=null,worst=null;
        int max=Integer.MIN_VALUE,min=Integer.MAX_VALUE;
        for(Map<String,Object> r:individual) {
            boolean roleH=pid.equals(str(r,"hukumId"));
            boolean roleP=strings(r.get("partnerIds")).contains(pid);
            boolean win=RoundAnalytics.won(r,pid);
            if(win)wins++;else losses++;
            if(roleH){if(win)hukumWins++;else hukumLosses++;}
            else if(roleP){if(win)partnerWins++;else partnerLosses++;}
            else{if(win)otherWins++;else otherLosses++;}
            int score=num(map(r.get("scoreChanges")).get(pid));
            if(score>max){max=score;best=r;}
            if(score<min){min=score;worst=r;}
            for(String other:strings(r.get("playerIds"))) {
                if(other.equals(pid))continue;
                boolean otherSide=other.equals(str(r,"hukumId"))||strings(r.get("partnerIds")).contains(other);
                int[] h=head.computeIfAbsent(other,k->new int[4]);
                if(otherSide==(roleH||roleP))h[0]++;
                else {h[1]++;if(win)h[2]++;else h[3]++;}
            }
        }
        LinearLayout stats=panel();
        List<Map<String,Object>> ranked=rankedFor(filtered);int rankIndex=ranked.indexOf(target),same=0;
        // Equal points share a place, exactly as on the Ranks page.
        if(rankIndex>=0){int own=scoreOf(pid,filtered);for(Map<String,Object> other:ranked)if(scoreOf(id(other),filtered)==own)same++;while(rankIndex>0&&scoreOf(id(ranked.get(rankIndex-1)),filtered)==own)rankIndex--;}
        line(stats,"Rank",rankIndex<0?"—":(same>1?"Joint #":"#")+(rankIndex+1),GOLD);
        line(stats,"Total Score",ScoreboardModel.points(totalScore),totalScore>0?GREEN:totalScore<0?RED:MUTED).setTag(new MotionEngine.Anchor("profile-score:"+computerScores+":"+pid+":"+rankFilter+":"+customStart+":"+customEnd,totalScore,true));
        line(stats,"Rounds",String.valueOf(individual.size()),WHITE);
        line(stats,"Win Rate",individual.isEmpty()?"0%":Math.round(100.0*wins/individual.size())+"%",GOLD);
        line(stats,"Wins / Losses",wins+"W / "+losses+"L",WHITE);
        content.addView(stats);gap(content,16);
        label(content,"PLAYING ROLES");
        final int hw=hukumWins,hl=hukumLosses,pw=partnerWins,pl=partnerLosses,ow=otherWins,ol=otherLosses;
        roleCard("♛  Hukum",hw,hl,()->showRoleRounds(pid,"hukum",individual));
        roleCard("◈  Partner",pw,pl,()->showRoleRounds(pid,"partner",individual));
        roleCard("○  Non-partner",ow,ol,()->showRoleRounds(pid,"nonpartner",individual));
        gap(content,10);
        label(content,"BEST & WORST ROUND");
        if(best!=null) {
            final Map<String,Object> bestR=best;
            content.addView(button("Best round  "+ScoreboardModel.points(max)+"  ›",false,()->roundDetails(bestR)));
            gap(content,8);
            final Map<String,Object> worstR=worst;
            content.addView(button("Worst round  "+(min>0?"+":"")+min+"  ›",false,()->roundDetails(worstR)));
        }else empty("No completed rounds in this period.");
        gap(content,18);
        label(content,"HEAD TO HEAD");
        if(head.isEmpty())empty("No head-to-head data.");
        else {
            List<String> rivals=new ArrayList<>(head.keySet());
            rivals.sort((a,b)->Integer.compare(head.get(b)[1],head.get(a)[1]));
            for(String rival:rivals) {
                int[] h=head.get(rival);
                LinearLayout panel=panel();
                panel.addView(text("vs  "+nameOf(rival),15,WHITE,true));gap(panel,7);
                line(panel,h[0]+" together · "+h[1]+" against",h[2]+"W / "+h[3]+"L",GOLD);
                content.addView(panel);gap(content,9);
            }
        }
        gap(content,12);
        label(content,"PLAYER ROUND HISTORY");
        int maxRows=Math.min(profileRoundVisible,individual.size());
        for(int i=0;i<maxRows;i++) {
            Map<String,Object> game=individual.get(i);
            content.addView(button(when(game.get("timestamp"))+"  ·  "+str(game,"hukumName")+
                    "  ·  "+num(map(game.get("scoreChanges")).get(pid)),false,()->roundDetails(game)));
            gap(content,7);
        }
        if(maxRows<individual.size())content.addView(button("Show More Rounds",false,()->{profileRoundVisible+=20;render(false);}));
    }
    private void roleCard(String title,int wins,int losses,Runnable click) {
        LinearLayout panel=panel();
        panel.addView(text(title,17,GOLD,true));gap(panel,8);
        line(panel,"Rounds",String.valueOf(wins+losses),WHITE);
        line(panel,"Results",wins+"W / "+losses+"L",wins>losses?GREEN:wins<losses?RED:WHITE);
        panel.setOnClickListener(v->click.run());
        content.addView(panel);gap(content,10);
    }
    private void showRoleRounds(String pid,String role,List<Map<String,Object>> source) {
        List<Map<String,Object>> selected=RoleHistory.select(pid,role,source);
        String heading="hukum".equals(role)?"Hukum":"partner".equals(role)?"Partner":"Non-partner";
        MotionDialogBuilder builder=new MotionDialogBuilder(this,motion);
        if(selected.isEmpty()){
            LinearLayout body=DialogUi.body(this);DialogUi.fact(body,"Player",nameOf(pid),WHITE);
            body.addView(DialogUi.text(this,"No rounds in this role for the selected period.",15,MUTED,false));
            builder.setView(DialogUi.scroll(this,body));
        }else{
            ListView list=new DialogUi.BoundedList(this);list.setContentDescription("Role round history");list.setFastScrollEnabled(selected.size()>30);
            LinearLayout header=DialogUi.body(this);DialogUi.fact(header,"Player",nameOf(pid),WHITE);
            long points=0;for(Map<String,Object> round:selected)points+=num(map(round.get("scoreChanges")).get(pid));
            header.addView(DialogUi.text(this,selected.size()+" rounds · Total points "+(points>0?"+":"")+points,13,MUTED,false));DialogUi.gap(header,8);
            list.addHeaderView(header,null,false);list.setAdapter(new RoleHistoryAdapter(this,selected,r->when(r.get("timestamp")),r->num(map(r.get("scoreChanges")).get(pid))));
            list.setOnItemClickListener((parent,view,position,itemId)->{Object item=parent.getItemAtPosition(position);if(item instanceof Map)roundDetails(map(item));});
            builder.setView(list);
        }
        builder.setTitle(heading+" · "+selected.size()+" rounds").setPositiveButton("Close",null).show();
    }
    private View roundDetailBody(Map<String,Object> round,boolean includeScores){
        LinearLayout body=DialogUi.body(this);
        DialogUi.fact(body,"Date",when(round.get("timestamp")),WHITE);
        DialogUi.fact(body,"Counts in",ScoreKind.computer(round)?"Computer score":"Main score",WHITE);
        DialogUi.fact(body,"Hukum",str(round,"hukumName"),GOLD);
        DialogUi.fact(body,"Bid",str(round,"bid"),WHITE);
        boolean win="win".equals(str(round,"result"));
        DialogUi.fact(body,"Result",win?"Hukum win":"Hukum loss",win?GREEN:RED);
        DialogUi.fact(body,"Partners",android.text.TextUtils.join(", ",strings(round.get("partnerNames"))),WHITE);
        DialogUi.fact(body,"Non-partners",android.text.TextUtils.join(", ",strings(round.get("nonPartnerNames"))),WHITE);
        if(includeScores){
            DialogUi.heading(body,"SCORE CHANGES");Map<String,Object> changes=map(round.get("scoreChanges"));
            LinkedHashSet<String> order=new LinkedHashSet<>(strings(round.get("playerIds")));order.addAll(changes.keySet());
            for(String pid:order)if(changes.containsKey(pid)){
                String role=pid.equals(str(round,"hukumId"))?"Hukum":strings(round.get("partnerIds")).contains(pid)?"Partner":"Non-partner";
                DialogUi.score(body,roundName(round,pid),role,num(changes.get(pid)));
            }
        }
        return DialogUi.scroll(this,body);
    }
    private void roundDetails(Map<String,Object> round) {
        new MotionDialogBuilder(this,motion).setTitle("Round details").setView(roundDetailBody(round,true))
            .setPositiveButton("Close",null).show();
    }

    private void addRankCard(Map<String,Object> p,int position) {
        LinearLayout card=panel();
        LinearLayout r=row();
        TextView rank=text("#"+(position+1),22,position==0?GOLD:MUTED,true);
        rank.setGravity(Gravity.CENTER);r.addView(rank,lp(45,42));
        LinearLayout middle=column();
        middle.addView(text(str(p,"name"),16,WHITE,true));gap(middle,5);
        List<Map<String,Object>> source=(tab==3 && currentRankData!=null)?currentRankData:scoredRounds();
        int streak=winningStreak(id(p),source);
        middle.addView(text(played(id(p),source)+" played"+
                (streak>=2?"  ·  "+streak+" wins in a row":""),12,MUTED,false));
        r.addView(middle,new LinearLayout.LayoutParams(0,-2,1));
        int score=scoreOf(id(p),source);
        String context=computerScores+":"+rankFilter+":"+customStart+":"+customEnd;
        TextView points=text(ScoreboardModel.points(score),19,score>0?GREEN:score<0?RED:MUTED,true);
        points.setTag(new MotionEngine.Anchor("rank-score:"+context+":"+id(p),score,true));r.addView(points);
        card.setTag(new MotionEngine.Anchor("rank:"+context+":"+id(p)));
        if(position==0&&scoreMotion!=null&&!previousLeader.isEmpty()&&!previousLeader.equals(id(p)))motion.leader(card);
        card.addView(r);
        card.setClickable(true);
        card.setOnClickListener(v->{profileId=id(p);tab=5;profileRoundVisible=20;render(true);});
        content.addView(card);gap(content,11);
    }
    private void applyScoreboardWake(){
        if(settings==null)return;
        boolean on=tab==10?bigKeepAwake:settings.getBoolean("keep_awake",false)&&activeSession()!=null;
        if(on)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private List<Map<String,Object>> scoreboardSource(boolean home){
        if(!home)return ranksSessions?SessionLeaderboard.rounds(gameRounds(),sessions,selectedSessionId):AdvancedAnalytics.games(scoredRounds());
        return AdvancedAnalytics.scope(AdvancedAnalytics.games(scoredRounds()),sessions,homeScope());
    }
    /** The active session is always a manual one, so computer scores only have a lifetime view on Home. */
    private String homeScope(){return computerScores?"all":scoreboardScope;}
    private ScoreboardModel scoreboardModel(boolean home){
        if(!home&&ranksSessions)return SessionLeaderboard.model(players,gameRounds(),sessions,selectedRankSession(),sessionScores==null?null:sessionScores.boards.get(selectedSessionId));
        // Live/session projections stay uncached. Saved all-time models change only
        // when the coherent tracker dataset changes, which clears this bounded map.
        String key=home&&"current".equals(homeScope())?"home:current":computerScores?"lifetime:computer":"lifetime";
        return savedScoreboardModels.computeIfAbsent(key,k->{ScoreboardModel built=new ScoreboardModel(players,scoreboardSource(home),AdvancedAnalytics.scope(scoredRounds(),sessions,"current"));built.withoutSession=computerScores;return built;});
    }
    private String scoreboardContext(boolean home){
        if(!home)return ranksSessions?"session:"+selectedSessionId:computerScores?"lifetime:computer":"lifetime";
        if(computerScores)return "home:computer";
        Map<String,Object> session=activeSession();String scope="current".equals(scoreboardScope)?"current:"+(session==null?"none":id(session))+":":"";
        String range=home?"home":rankFilter+":"+customStart+":"+customEnd;
        if(!home&&!"all".equals(rankFilter))range+=":"+DateRange.of(rankFilter,Instant.now(),ZoneId.systemDefault(),customStart,customEnd).start;
        return scope+range;
    }
    private ScoreboardPage scoreboardPage(LinearLayout target,ScoreboardModel model,boolean home){
        String context=scoreboardContext(home);
        if(!context.equals(lastScoreboardContext)){scoreboardMoves.clear();scoreboardLeaderChanged=false;lastScoreboardContext=context;}
        return new ScoreboardPage(this,motion,target,model,scoreboardContext(home),scoreboardMoves,model.sessionView||activeSession()!=null&&(!computerScores||!home&&ranksSessions),scoreboardLeaderChanged&&scoreMotion!=null,pid->{boolean exists=false;for(Map<String,Object> p:players)if(pid.equals(id(p)))exists=true;if(!exists){Toast.makeText(this,"This name only played in this session",Toast.LENGTH_SHORT).show();return;}profileId=pid;tab=5;profileRoundVisible=20;render(true);});
    }
    private void scoreboardControls(LinearLayout target,boolean dates){
        if(dates){rankSessionControls(target);return;}
        if(computerScores){target.addView(text("Lifetime points against the computer",13,MUTED,false));gap(target,12);return;}
        LinearLayout choices=row();choices.setPadding(dp(3),dp(3),dp(3),dp(3));choices.setBackground(DialogUi.background(this,0xFF17191F,13));
        for(String scope:new String[]{"all","current"}){
            boolean selected=scope.equals(scoreboardScope);TextView choice=text((selected?"✓ ":"")+("all".equals(scope)?"Lifetime":"Current Session"),13,selected?GOLD:MUTED,true);
            choice.setGravity(Gravity.CENTER);choice.setMinHeight(dp(48));choice.setPadding(dp(6),dp(8),dp(6),dp(8));choice.setFocusable(true);choice.setClickable(true);choice.setSelected(selected);
            if(selected)choice.setBackground(DialogUi.background(this,0xFF393126,10));choice.setForeground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x35FFFFFF),null,null));choice.setOnClickListener(v->{if(settings.getBoolean("haptics",false))v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);motion.tap(v);setScoreboardScope(scope);});
            choices.addView(choice,new LinearLayout.LayoutParams(0,-2,1));
        }
        target.addView(choices);gap(target,8);
        target.addView(text("current".equals(scoreboardScope)?activeSession()==null?"No active session":"Current session points"+(dates&&!"all".equals(rankFilter)?" · "+rankFilter:""):dates&&!"all".equals(rankFilter)?"Total points · "+rankFilter+" · all sessions":"Lifetime game points",13,MUTED,false));gap(target,12);
    }
    private void setScoreboardScope(String scope){scoreboardScope=scope;scoreboardMoves.clear();scoreboardLeaderChanged=false;scoreMotion=null;render(true);}
    private List<Map<String,Object>> rankSessions(){List<Map<String,Object>> list=SessionLeaderboard.catalog(sessions,sessionScores==null?Collections.emptyList():sessionScores.boards.values());list.removeIf(row->removedSessionIds.contains(SessionLeaderboard.id(row)));return list;}
    private Map<String,Object> selectedRankSession(){for(Map<String,Object> value:rankSessions())if(selectedSessionId.equals(SessionLeaderboard.id(value)))return value;return null;}
    private void syncSessionView(){
        boolean wanted=resumed&&ranksSessions&&(tab==3||tab==10||tab==11);
        if(wanted){if(sessionScores==null)sessionScores=new SessionLiveScores(this,new SessionLiveScores.Listener(){
            public void changed(){if(!resumed||!ranksSessions||(tab!=3&&tab!=10&&tab!=11))return;render(false);}
            public void removed(String id){removedSessionIds.add(id);if(id.equals(selectedSessionId)){selectedSessionId="";settings.edit().remove("ranks_session_id").apply();}if(resumed){render(false);}}
        });if(!sessionScreenVisible){sessionScreenVisible=true;sessionScores.resume();sessionScores.discover(false);}Map<String,Object> selected=selectedRankSession();if(selected==null&&!selectedSessionId.isEmpty()&&hasData){selectedSessionId="";settings.edit().remove("ranks_session_id").apply();}sessionScores.select(SessionLeaderboard.needsLive(selected,gameRounds(),sessions,sessionScores.boards.get(selectedSessionId))?selected:null);}
        else if(sessionScreenVisible&&sessionScores!=null){sessionScreenVisible=false;sessionScores.pauseAfterDelay();}
    }
    private boolean selectedSessionLive(Map<String,Object> session){if(!SessionLeaderboard.active(session))return false;if(!SessionLeaderboard.online(session)||!SessionLeaderboard.id(session).startsWith("cf2_"))return liveConnected;return sessionScores!=null&&selectedSessionId.equals(SessionLeaderboard.id(session))&&sessionScores.connected;}
    private void rankSessionControls(LinearLayout target){
        LinearLayout toggle=row();toggle.setBackground(DialogUi.background(this,0xFF17191F,13));toggle.setPadding(dp(3),dp(3),dp(3),dp(3));for(boolean session:new boolean[]{false,true}){TextView option=text((ranksSessions==session?"✓ ":"")+(session?"Sessions":"Lifetime"),13,ranksSessions==session?GOLD:MUTED,true);option.setGravity(Gravity.CENTER);option.setMinHeight(dp(48));option.setFocusable(true);if(ranksSessions==session)option.setBackground(DialogUi.background(this,0xFF393126,10));option.setOnClickListener(v->{ranksSessions=session;settings.edit().putBoolean("ranks_sessions",session).apply();scoreboardMoves.clear();scoreMotion=null;render(true);});toggle.addView(option,new LinearLayout.LayoutParams(0,-2,1));}target.addView(toggle);gap(target,10);
        if(!ranksSessions){scoreKindControls(target);target.addView(text(computerScores?"Lifetime points against the computer":"All-time lifetime game points",13,MUTED,false));gap(target,12);return;}
        Map<String,Object> selected=selectedRankSession();String label=selected==null?"Select Session  ▾":str(selected,"sessionName")+"  ▾";TextView choose=button(label,false,this::showSessionPicker);choose.setContentDescription("Select Session");choose.setBackground(DialogUi.background(this,0xFF24262E,14));target.addView(choose);gap(target,7);
        if(selected!=null){boolean live=selectedSessionLive(selected);String status=live?"● LIVE":SessionLeaderboard.active(selected)?"Active · saved scores":"Completed";Map<String,Object> remote=sessionScores==null?null:sessionScores.boards.get(selectedSessionId);if(remote!=null&&AdvancedAnalytics.number(remote.get("pendingExports"))>0)status+=" · history still updating";if(live&&Boolean.TRUE.equals(selected.get("paused")))status+=" · paused";status+=" · "+sessionDate(selected);target.addView(text(status,12,live?GREEN:MUTED,false));if(SessionLeaderboard.online(selected)&&sessionScores!=null&&!sessionScores.connected&&!sessionScores.message.isEmpty())target.addView(text(sessionScores.message,11,MUTED,false));}
        gap(target,12);
    }
    private String sessionDate(Map<String,Object> value){long t=SessionLeaderboard.time(value.get("startTime"));return t==Long.MIN_VALUE?"Date unavailable":dateFormat.format(Instant.ofEpochMilli(t));}
    private boolean sessionPickerLive(Map<String,Object> session){String id=SessionLeaderboard.id(session);return SessionLeaderboard.active(session)&&(!SessionLeaderboard.online(session)?liveConnected:sessionScores!=null&&(sessionScores.discoveredLive.contains(id)||id.equals(selectedSessionId)&&sessionScores.connected));}
    private void showSessionPicker(){
        if(sessionScores!=null)sessionScores.discover(false);
        if(sessionPicker!=null&&sessionPicker.isShowing()){refreshSessionPicker();return;}
        final android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle("Select Session").setNegativeButton("Close",null).create();
        sessionPickerList=DialogUi.body(this);sessionPickerScroll=DialogUi.scroll(this,sessionPickerList);sessionPickerSignature="";sessionPicker=dialog;
        dialog.setView(sessionPickerScroll);dialog.setOnDismissListener(d->{if(sessionPicker==dialog){sessionPicker=null;sessionPickerList=null;sessionPickerScroll=null;sessionPickerSignature="";}});
        refreshSessionPicker();DialogUi.install(dialog);dialog.show();
    }
    private void refreshSessionPicker(){
        if(sessionPicker==null||sessionPickerList==null)return;
        List<Map<String,Object>> available=rankSessions();List<String> signature=new ArrayList<>();signature.add(selectedSessionId);signature.add(String.valueOf(sessionScores!=null&&sessionScores.next!=null));
        for(Map<String,Object> session:available)signature.add(Arrays.asList(SessionLeaderboard.id(session),str(session,"sessionName"),sessionDate(session),SessionLeaderboard.active(session),sessionPickerLive(session)).toString());
        String next=signature.toString();if(next.equals(sessionPickerSignature))return;sessionPickerSignature=next;
        final android.app.AlertDialog dialog=sessionPicker;final ScrollView scroller=sessionPickerScroll;int y=scroller.getScrollY();LinearLayout list=sessionPickerList;list.removeAllViews();
        if(available.isEmpty())list.addView(text("No saved sessions yet. Live online sessions require your room identity.",14,MUTED,false));
        for(Map<String,Object> session:available){String id=SessionLeaderboard.id(session);LinearLayout entry=column();pad(entry,14,12,14,12);entry.setBackground(DialogUi.background(this,id.equals(selectedSessionId)?0xFF393126:PANEL2,12));LinearLayout top=row();TextView name=text(str(session,"sessionName").isEmpty()?"Game Session":str(session,"sessionName"),16,id.equals(selectedSessionId)?GOLD:WHITE,true);top.addView(name,new LinearLayout.LayoutParams(0,-2,1));boolean live=sessionPickerLive(session);if(live){TextView badge=text("LIVE",10,GREEN,true);pad(badge,8,5,8,5);badge.setBackground(DialogUi.background(this,0xFF103B2E,8));top.addView(badge);}entry.addView(top);gap(entry,5);entry.addView(text(sessionDate(session)+(SessionLeaderboard.active(session)?" · Active":" · Completed"),12,MUTED,false));entry.setFocusable(true);entry.setContentDescription(str(session,"sessionName")+", "+(live?"LIVE":"Saved")+", "+sessionDate(session));entry.setOnClickListener(v->{selectedSessionId=id;settings.edit().putString("ranks_session_id",id).apply();scoreboardMoves.clear();scoreMotion=null;dialog.dismiss();render(true);});list.addView(entry);gap(list,9);}
        if(sessionScores!=null&&sessionScores.next!=null)list.addView(button("More online sessions",false,()->{sessionScores.discover(true);}));
        scroller.post(()->{if(sessionPicker==dialog&&sessionPickerScroll==scroller)scroller.scrollTo(0,y);});
    }
    private void ranksPage() {
        title(content,"Leaderboard","Every point. Every position.");scoreboardControls(content,true);
        List<Map<String,Object>> games=scoreboardSource(false);currentRankData=games;ScoreboardModel model=scoreboardModel(false);
        if(model.rows.isEmpty())empty(ranksSessions?(selectedRankSession()==null?"Select a session to see its leaderboard.":"No completed rounds available yet."):computerScores?"No rounds against the computer yet.":"No saved lifetime rounds available yet.");
        ScoreboardPage page=scoreboardPage(content,model,false);page.podium(()->{visibleRankCount=model.rows.size();render(false);});
        gap(content,10);quickActions("Big Scoreboard",()->{bigOriginScroll=scroll.getScrollY();bigKeepAwake=settings.getBoolean("keep_awake",false);tab=10;render(true);},"Score Chart",()->{chartOriginScroll=scroll.getScrollY();tab=11;render(true);});gap(content,5);
        page.cards(false,visibleRankCount);
        if(visibleRankCount<model.rows.size())content.addView(button("Show More Players",false,()->{visibleRankCount+=35;render(false);}));
        content.addView(button("Share Rankings Image",false,this::shareLeaderboard));
    }
    private void exitBigScoreboard(){tab=3;render(true);scroll.post(()->scroll.scrollTo(0,bigOriginScroll));}
    private void exitScoreChart(){tab=3;render(true);scroll.post(()->scroll.scrollTo(0,chartOriginScroll));}
    private void scoreChartPage(){
        LinearLayout header=row();header.addView(text("Score Chart",22,WHITE,true),new LinearLayout.LayoutParams(0,-2,1));TextView close=button("×",false,this::exitScoreChart);close.setContentDescription("Close Score Chart");header.addView(close,lp(48,48));content.addView(header);gap(content,12);
        scoreboardControls(content,true);Map<String,Object> selected=selectedRankSession();
        if(ranksSessions&&selected==null){empty("Select a session to see all players on one chart.");return;}
        ScoreboardModel board=scoreboardModel(false);if(board.rows.isEmpty()){empty(!hasData&&!ranksSessions?"Loading the history. Your saved scores are safe.":"No completed rounds available for this chart yet.");return;}
        Map<String,Object> remote=ranksSessions&&selectedSessionId.startsWith("cf2_")&&sessionScores!=null?sessionScores.boards.get(selectedSessionId):null;
        String key=scoreboardContext(false);if(!chartStates.containsKey(key)&&chartStates.size()>=12)chartStates.remove(chartStates.keySet().iterator().next());ScoreTrendChart.State state=chartStates.computeIfAbsent(key,k->new ScoreTrendChart.State());
        try{ScoreChartPage.add(this,content,new ScoreTrendModel(scoreboardSource(false),board,players,remote),state);}catch(ArithmeticException invalid){empty("Saved scores could not be plotted safely. Refresh to verify the table.");}
    }
    private void bigScoreboardPage(){
        LinearLayout heading=row();TextView name=text("Big Scoreboard",22,WHITE,true);heading.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        TextView close=button("×",false,this::exitBigScoreboard);close.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP,24);close.setContentDescription("Close Big Scoreboard");pad(close,4,4,4,4);heading.addView(close,lp(48,48));content.addView(heading);gap(content,10);
        boolean scoreLive=ranksSessions?selectedSessionLive(selectedRankSession()):liveConnected;String liveLabel=ranksSessions?(scoreLive?"● LIVE session scores":selectedRankSession()!=null&&!SessionLeaderboard.active(selectedRankSession())?"Completed session scores":"Saved session scores"):(liveConnected?"● Live scores":"Offline · saved scores");
        LinearLayout status=row();TextView live=text(liveLabel,11,scoreLive?GREEN:MUTED,false);status.addView(live,new LinearLayout.LayoutParams(0,-2,1));
        TextView awake=button("Screen on · "+(bigKeepAwake?"On":"Off"),false,()->{bigKeepAwake=!bigKeepAwake;render(false);});awake.setTextSize(11);pad(awake,10,8,10,8);status.addView(awake,lp(-2,-2));content.addView(status);gap(content,10);
        scoreboardControls(content,true);
        if(!hasData&&!ranksSessions){empty("No saved table is available yet.");return;}
        ScoreboardModel model=scoreboardModel(false);
        if(model.rows.isEmpty())empty(ranksSessions?(selectedRankSession()==null?"Select a session to see its leaderboard.":"No completed rounds available yet."):computerScores?"No rounds against the computer yet.":"No saved lifetime rounds available yet.");
        scoreboardPage(content,model,false).cards(true,model.rows.size());
    }
    private void historyPage() {
        title(content,"History","Every saved round and previous session");
        LinearLayout toggle=row();
        TextView roundTab=chip("Game Rounds",historyTab==0,true,()->{historyTab=0;render(false);motion.enter(content,0);});
        TextView sessionTab=chip("Sessions",historyTab==1,true,()->{historyTab=1;render(false);motion.enter(content,0);});
        LinearLayout.LayoutParams l1=new LinearLayout.LayoutParams(0,dp(48),1);l1.rightMargin=dp(10);
        toggle.addView(roundTab,l1);toggle.addView(sessionTab,new LinearLayout.LayoutParams(0,dp(48),1));
        content.addView(toggle);gap(content,18);
        if(historyTab==0) {
            List<Map<String,Object>> history=gameRounds();
            if(history.isEmpty())empty("No rounds recorded yet.");
            int count=Math.min(visibleRoundCount,history.size());
            for(int i=0;i<count;i++)addRoundCard(history.get(i));
            if(count<history.size()) {
                content.addView(button("Show "+Math.min(25,history.size()-count)+" More Rounds",false,()->{
                    visibleRoundCount+=25;render(false);
                }));
            }
        } else {
            if(sessions.isEmpty())empty("No previous sessions yet.");
            int count=Math.min(visibleSessionCount,sessions.size());
            for(int i=0;i<count;i++) {
                Map<String,Object> s=effectiveSession(sessions.get(i));
                LinearLayout card=panel();
                card.addView(text(str(s,"sessionName").isEmpty()?"Game Session":str(s,"sessionName"),17,WHITE,true));
                gap(card,10);
                line(card,"Started",when(s.get("startTime")),MUTED);
                line(card,"Ended",s.get("endTime")==null?"Active":when(s.get("endTime")),s.get("endTime")==null?GREEN:WHITE);
                line(card,"Rounds",String.valueOf(num(s.get("totalRounds"))),GOLD);
                if(s.get("endTime")!=null)line(card,"Duration",duration(s.get("duration") instanceof Number?((Number)s.get("duration")).longValue():time(s.get("endTime"))-time(s.get("startTime"))),MUTED);
                Map<String,Object> mvp=map(s.get("mvp"));
                if(!mvp.isEmpty())line(card,"MVP",str(mvp,"name"),GREEN);
                gap(card,9);
                card.addView(text(loggedIn?"Tap for session options  ›":"Tap to view summary  ›",12,GOLD,false));
                card.setClickable(true);
                card.setOnClickListener(v->sessionActions(s));
                content.addView(card);gap(content,12);
            }
            if(count<sessions.size()) {
                content.addView(button("Show "+Math.min(20,sessions.size()-count)+" More Sessions",false,()->{
                    visibleSessionCount+=20;render(false);
                }));
            }
        }
        if(loggedIn)deleteMany(historyTab==0?"Delete Multiple Rounds":"Delete Multiple Sessions",()->selectMultipleDeletion(historyTab==0?"rounds":"sessions",historyTab==0?gameRounds():sessions));
    }
    private void sessionActions(Map<String,Object> session) {
        if(!loggedIn){showSessionSummary(session);return;}
        new MotionDialogBuilder(this,motion)
                .setTitle(str(session,"sessionName"))
                .setItems(new String[]{"View Summary","Share Summary Image","Edit Session Name","Delete Session"},
                        (dialog,which)->{
                            switch(which){
                                case 0:showSessionSummary(session);break;
                                case 1:shareSession(session);break;
                                case 2:editSessionDialog(session);break;
                                case 3:confirmRemove("sessions",session,"session");break;
                            }
                        }).setNegativeButton("Close",null).show();
    }
    private void addRoundCard(Map<String,Object> r) {
        LinearLayout card=panel();
        LinearLayout head=row();
        boolean victory="win".equals(str(r,"result"));
        TextView title=text("♛  "+str(r,"hukumName"),15,WHITE,true);
        title.setMaxLines(3);
        head.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView flag=text(victory?"WIN":"LOSE",12,victory?GREEN:RED,true);
        flag.setGravity(Gravity.CENTER);
        flag.setBackground(shape(victory?0xFF1C443B:0xFF492633,9,0));
        pad(flag,10,7,10,7);
        head.addView(flag);
        card.addView(head);gap(card,5);
        card.addView(text("Bid "+str(r,"bid")+"  •  "+when(r.get("timestamp"))+kindSuffix(r),12,MUTED,false));
        gap(card,8);
        String team=android.text.TextUtils.join(", ",strings(r.get("partnerNames")));
        card.addView(text("Partners: "+(team.isEmpty()?"—":team),12,MUTED,false));
        card.addView(text("Opponents: "+android.text.TextUtils.join(", ",strings(r.get("nonPartnerNames"))),12,MUTED,false));
        if(!settings.getBoolean("compact",false)){
            gap(card,8);
            for(Map.Entry<String,Object> entry:map(r.get("scoreChanges")).entrySet()){
                int change=num(entry.getValue());
                line(card,roundName(r,entry.getKey()),(change>0?"+":"")+change,change>0?GREEN:change<0?RED:MUTED);
            }
        }
        card.setClickable(true);card.setFocusable(true);
        card.setForeground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x25FFFFFF),null,null));
        card.setOnClickListener(v->roundActions(r));
        content.addView(card);gap(content,10);
    }
    private String roundName(Map<String,Object> round,String pid){
        for(Map<String,Object> p:players)if(id(p).equals(pid))return str(p,"name");
        return AdvancedAnalytics.historicalName(round,pid);
    }
    private void roundActions(Map<String,Object> round) {
        final AlertDialog[] shown={null};View details=roundDetailBody(round,true);
        LinearLayout body=(LinearLayout)((ViewGroup)details).getChildAt(0);
        if(loggedIn&&RoundEdit.allowed(round)){
            TextView edit=button("Edit round",false,()->{if(shown[0]!=null)shown[0].dismiss();editRound(round);});
            LinearLayout.LayoutParams space=lp(-1,-2);space.bottomMargin=dp(10);body.addView(edit,0,space);
        }
        if(loggedIn&&!"online".equals(str(round,"source"))){
            TextView delete=button("Delete round",false,()->{if(shown[0]!=null)shown[0].dismiss();confirmRemove("rounds",round,"round");});delete.setTextColor(RED);
            gap(body,10);body.addView(delete);
        }
        AlertDialog.Builder dialog=new MotionDialogBuilder(this,motion)
                .setTitle("Round · "+when(round.get("timestamp")))
                .setView(details)
                .setNeutralButton("Share Image",(d,w)->shareRound(round))
                .setPositiveButton("Close",null);
        shown[0]=dialog.show();
    }
    private void editRound(Map<String,Object> round){
        if(!loggedIn||busy)return;
        final RoundEdit edit=new RoundEdit(round);final LinearLayout body=DialogUi.body(this);final android.widget.ScrollView scroller=DialogUi.scroll(this,body);
        final AlertDialog dialog=new MotionDialogBuilder(this,motion).setTitle("Edit round").setView(scroller).setNegativeButton("Cancel",null).setPositiveButton("Review changes",null).create();
        final Runnable[] draw={null};
        draw[0]=()->{
            int y=scroller.getScrollY();body.removeAllViews();
            body.addView(DialogUi.text(this,when(round.get("timestamp"))+" · Players and time stay the same",12,MUTED,false));
            DialogUi.heading(body,"BID");LinearLayout bids=row();
            bids.addView(button("− 5",false,()->{edit.changeBid(-5);draw[0].run();}),new LinearLayout.LayoutParams(0,-2,1));
            TextView amount=text(String.valueOf(edit.bid),22,GOLD,true);amount.setGravity(Gravity.CENTER);bids.addView(amount,new LinearLayout.LayoutParams(0,-2,1));
            bids.addView(button("+ 5",false,()->{edit.changeBid(5);draw[0].run();}),new LinearLayout.LayoutParams(0,-2,1));body.addView(bids);
            DialogUi.heading(body,"HUKUM");
            PairGrid heads=new PairGrid(this),partnersGrid=new PairGrid(this),results=new PairGrid(this);
            for(String pid:edit.players){boolean on=pid.equals(edit.hukum);TextView pick=chip(roundName(round,pid),on,true,()->{edit.chooseHukum(pid);draw[0].run();});updateRoundChoice(pick,roundName(round,pid),on,true);pick.setContentDescription("Edit Hukum "+roundName(round,pid));heads.addView(pick);}
            body.addView(heads,lp(-1,-2));
            DialogUi.heading(body,"PARTNERS");
            for(String pid:edit.players)if(!pid.equals(edit.hukum)){boolean on=edit.partners.contains(pid);TextView pick=chip(roundName(round,pid),on,false,()->{edit.togglePartner(pid);draw[0].run();});updateRoundChoice(pick,roundName(round,pid),on,false);pick.setContentDescription("Edit Partner "+roundName(round,pid));partnersGrid.addView(pick);}
            body.addView(partnersGrid,lp(-1,-2));
            DialogUi.heading(body,"RESULT");
            for(String result:new String[]{"win","loss"})results.addView(chip("win".equals(result)?"Hukum Win":"Hukum Lose",result.equals(edit.result),false,()->{edit.result=result;draw[0].run();}));
            body.addView(results,lp(-1,-2));
            Map<String,Integer> scores=edit.scores();
            if(scores==null)body.addView(text("Choose at least one partner and leave at least one opponent.",13,RED,false));
            else{DialogUi.heading(body,"POINTS · SAVED → NEW");for(String pid:edit.players)line(body,roundName(round,pid),ScoreboardModel.points(edit.before(pid))+" → "+ScoreboardModel.points(scores.get(pid)),scores.get(pid)==edit.before(pid)?MUTED:GOLD);}
            android.widget.Button review=dialog.getButton(AlertDialog.BUTTON_POSITIVE);if(review!=null)review.setEnabled(scores!=null&&edit.changed());
            scroller.post(()->scroller.scrollTo(0,y));
        };
        dialog.setOnShowListener(d->{
            draw[0].run();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                Map<String,Integer> scores=edit.scores();if(scores==null||!edit.changed())return;
                StringBuilder message=new StringBuilder("Lifetime points and rankings will change:\n");
                for(String pid:edit.players){long change=scores.get(pid)-edit.before(pid);if(change!=0)message.append("\n").append(roundName(round,pid)).append(": ").append(ScoreboardModel.points(change));}
                message.append("\n\nA backup is saved on this phone first.");
                new MotionDialogBuilder(this,motion).setTitle("Save corrected round?").setMessage(message.toString()).setNegativeButton("Go back",null)
                    .setPositiveButton("Save correction",(d2,w)->{dialog.dismiss();api.editRound(id(round),edit.fields(pid->roundName(round,pid)),str(round,"_updateTime"));}).show();
            });
        });
        dialog.show();
    }
    private void roundPage() {
        if(!loggedIn){empty("Admin login is required to add rounds.");return;}
        title(content,"New Round","Choose the players, the bid and the result");
        final List<Map<String,Object>> active=activePlayers();
        if(playing==null)playing=activeIds();
        if(active.size()<3){empty("At least 3 active players are required.");return;}
        roundPlayingButtons.clear();roundHukumButtons.clear();roundPartnerButtons.clear();
        content.addView(button("Add round by voice",false,this::startVoiceRound));
        gap(content,18);

        label(content,"01  •  Who's playing");
        PairGrid participantGrid=new PairGrid(this);
        for(Map<String,Object> player:active){
            final String pid=id(player);
            TextView pick=chip(str(player,"name"),playing.contains(pid),false,()->{
                if(roundSaving||busy||pendingRoundId!=null)return;
                if(!playing.add(pid)){
                    playing.remove(pid);
                    if(pid.equals(hukum))hukum=null;
                    partners.remove(pid);
                }
                updateRoundForm();
            });
            participantGrid.addView(pick);
            roundPlayingButtons.put(pid,pick);
        }
        content.addView(participantGrid,lp(-1,-2));gap(content,20);

        label(content,"02  •  Bid (155 – 250)");
        LinearLayout bidding=panel();pad(bidding,17,9,9,9);
        roundBidView=text("",27,GOLD,true);
        roundBidView.setClickable(true);roundBidView.setFocusable(true);roundBidView.setMinHeight(dp(50));roundBidView.setGravity(Gravity.CENTER_VERTICAL);
        roundBidView.setContentDescription("Choose bid amount");
        roundBidView.setOnClickListener(v->chooseBid());
        TextView less=button("− 5",false,()->{
            if(roundSaving||busy||pendingRoundId!=null)return;
            bid=Math.max(155,bid-5);updateRoundForm();
        }),more=button("+ 5",false,()->{
            if(roundSaving||busy||pendingRoundId!=null)return;
            bid=Math.min(250,bid+5);updateRoundForm();
        });
        less.setPadding(0,0,0,0);more.setPadding(0,0,0,0);
        LinearLayout stepper=row();
        // One line on normal screens; very large text or a narrow phone gets the buttons below.
        boolean oneLine=getResources().getConfiguration().fontScale<=1.15f&&getResources().getConfiguration().screenWidthDp>=350;
        LinearLayout.LayoutParams first=oneLine?lp(68,50):new LinearLayout.LayoutParams(0,dp(50),1),second=oneLine?lp(68,50):new LinearLayout.LayoutParams(0,dp(50),1);
        second.leftMargin=dp(8);
        if(oneLine)stepper.addView(roundBidView,new LinearLayout.LayoutParams(0,-2,1));else{bidding.addView(roundBidView);gap(bidding,6);}
        stepper.addView(less,first);stepper.addView(more,second);
        bidding.addView(stepper);content.addView(bidding);gap(content,20);

        roundHukumSection=column();
        label(roundHukumSection,"03  •  Choose Hukum");
        PairGrid hukumGrid=new PairGrid(this);
        for(Map<String,Object> player:active){
            String pid=id(player);
            TextView pick=chip(str(player,"name"),false,true,()->{
                if(roundSaving||busy||pendingRoundId!=null)return;
                hukum=pid;partners.remove(pid);updateRoundForm();
            });
            hukumGrid.addView(pick);
            roundHukumButtons.put(pid,pick);
        }
        roundHukumSection.addView(hukumGrid,lp(-1,-2));gap(roundHukumSection,20);
        content.addView(roundHukumSection);

        roundPartnerSection=column();
        label(roundPartnerSection,"04  •  Choose Partner(s)");
        PairGrid partnerGrid=new PairGrid(this);
        for(Map<String,Object> player:active){
            String pid=id(player);
            TextView pick=chip(str(player,"name"),false,false,()->{
                if(roundSaving||busy||pendingRoundId!=null)return;
                if(!partners.add(pid))partners.remove(pid);
                updateRoundForm();
            });
            partnerGrid.addView(pick);
            roundPartnerButtons.put(pid,pick);
        }
        roundPartnerSection.addView(partnerGrid,lp(-1,-2));gap(roundPartnerSection,20);
        content.addView(roundPartnerSection);

        roundResultSection=column();
        label(roundResultSection,"05  •  Hukum result");
        LinearLayout results=row();
        roundWinView=chip("✓   Hukum Win",false,false,()->{
            if(roundSaving||busy||pendingRoundId!=null)return;
            outcome="win";updateRoundForm();
        });
        roundLoseView=chip("✕   Hukum Lose",false,false,()->{
            if(roundSaving||busy||pendingRoundId!=null)return;
            outcome="loss";updateRoundForm();
        });
        LinearLayout.LayoutParams half=new LinearLayout.LayoutParams(0,dp(50),1);
        half.rightMargin=dp(10);
        results.addView(roundWinView,half);
        results.addView(roundLoseView,new LinearLayout.LayoutParams(0,dp(50),1));
        roundResultSection.addView(results);gap(roundResultSection,18);
        content.addView(roundResultSection);

        roundPreviewSection=column();
        label(roundPreviewSection,"Score preview");
        content.addView(roundPreviewSection);
        roundHintView=text("",12,MUTED,false);
        content.addView(roundHintView);gap(content,14);
        roundSaveView=button("✓  Save this round",true,this::saveRound);
        content.addView(roundSaveView);gap(content,12);
        roundSaveNote=text("You can check everything once more before it is saved.",11,MUTED,false);content.addView(roundSaveNote);
        updateRoundForm();
    }
    /** One name in a two-column list: the icon keeps its place, so long names wrap beside it. */
    private void updateRoundChoice(TextView view,String name,boolean selected,boolean gold){
        updateRoundChip(view,name,selected,gold);
        view.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);view.setPaddingRelative(dp(12),dp(8),dp(8),dp(8));
        leadingIcon(view,selected?gold?R.drawable.ic_crown:R.drawable.ic_check:R.drawable.ic_ring,18,selected?gold?GOLD:GREEN:MUTED);
    }
    private void updateRoundChip(TextView view,String label,boolean selected,boolean gold){
        if(view==null)return;
        boolean loss=view==roundLoseView;
        motion.selection(view,selected,loss?RED:gold?GOLD:GREEN);
        view.setText(label);
        view.setTextColor(selected?(loss?RED:gold?GOLD:GREEN):WHITE);
        view.setTypeface(Typeface.create("sans-serif",selected?Typeface.BOLD:Typeface.NORMAL));
        view.setBackground(shape(selected?(loss?0xFF4B2426:gold?0xFF60492E:0xFF1A4B43):PANEL2,
                12,selected?(loss?RED:gold?GOLD:GREEN):BORDER));
    }
    private void updateRoundForm(){
        if(roundBidView==null||tab!=2)return;
        motion.bid(roundBidView,bid);
        for(Map.Entry<String,TextView> item:roundPlayingButtons.entrySet()){
            String pid=item.getKey();
            item.getValue().setContentDescription("Playing "+nameOf(pid));
            updateRoundChoice(item.getValue(),nameOf(pid),
                    playing.contains(pid),false);
        }
        boolean enough=playing!=null && playing.size()>=3;
        if(!enough) {hukum=null;partners.clear();}
        motion.show(roundHukumSection,enough);
        boolean hasHukum=enough&&hukum!=null&&playing.contains(hukum);
        motion.show(roundPartnerSection,hasHukum);
        motion.show(roundResultSection,hasHukum);
        for(Map.Entry<String,TextView> item:roundHukumButtons.entrySet()){
            String pid=item.getKey();
            TextView control=item.getValue();control.setContentDescription("Hukum "+nameOf(pid));
            control.setVisibility(playing.contains(pid)?View.VISIBLE:View.GONE);
            updateRoundChoice(control,nameOf(pid),
                    pid.equals(hukum),true);
        }
        for(Map.Entry<String,TextView> item:roundPartnerButtons.entrySet()){
            String pid=item.getKey();
            TextView control=item.getValue();control.setContentDescription("Partner "+nameOf(pid));
            control.setVisibility(hasHukum&&playing.contains(pid)&&!pid.equals(hukum)?View.VISIBLE:View.GONE);
            updateRoundChoice(control,nameOf(pid),
                    partners.contains(pid),false);
        }
        updateRoundChip(roundWinView,"✓   Hukum Win","win".equals(outcome),false);
        updateRoundChip(roundLoseView,"✕   Hukum Lose","loss".equals(outcome),false);
        roundPreviewSection.removeViews(2,Math.max(0,roundPreviewSection.getChildCount()-2));
        boolean ready=validRound();
        motion.show(roundPreviewSection,ready);
        if(ready){
            LinearLayout card=panel();
            Map<String,Integer> preview=scoreChanges();
            for(Map<String,Object> player:activePlayers()){
                String pid=id(player);
                if(!playing.contains(pid))continue;
                int delta=preview.getOrDefault(pid,0);
                String role=pid.equals(hukum)?" (Hukum)":partners.contains(pid)?" (Partner)":"";
                line(card,str(player,"name")+role,delta==0?"0":(delta>0?"+":"")+delta,
                        delta>0?GREEN:delta<0?RED:MUTED);
            }
            roundPreviewSection.addView(card);gap(roundPreviewSection,12);
        }
        String hint=!enough?"Select at least 3 players.":!hasHukum?"Choose Hukum to continue.":
                partners.isEmpty()?"Choose at least one partner.":
                playing.size()-partners.size()-1<1?"At least one non-partner must be playing.":
                outcome==null?"Select Hukum Win or Lose.":"Check the scores, then save.";
        // Without a connection Save cannot work. It used to look normal and simply ignore the tap.
        boolean waiting=ready&&!liveConnected&&!roundSaving;
        roundHintView.setText(roundSaving?"Saving the round…":waiting?syncProblem!=null?"No connection right now. Your choices are kept. You can save as soon as it is back.":"The scores are updating. You can save in a moment."
                :pendingRoundId!=null?"This round may not be saved yet. Tap Save to try the same round again.":hint);
        roundHintView.setTextColor(waiting?GOLD:MUTED);
        roundSaveView.setVisibility(ready?View.VISIBLE:View.GONE);roundSaveNote.setVisibility(ready?View.VISIBLE:View.GONE);
        roundSaveView.setEnabled(ready&&liveConnected&&!roundSaving&&!busy);
        roundSaveView.setAlpha(roundSaveView.isEnabled()?1f:0.55f);
        roundSaveView.setText(roundSaving?"Saving…":"✓  Save this round");
    }
    private void chooseBid(){
        if(roundSaving||busy||pendingRoundId!=null)return;
        String[] values=new String[20];
        for(int i=0;i<values.length;i++)values[i]=String.valueOf(155+i*5);
        new MotionDialogBuilder(this,motion)
                .setTitle("Select Bid")
                .setSingleChoiceItems(values,(bid-155)/5,(dialog,selected)->{
                    bid=155+selected*5;
                    dialog.dismiss();
                    updateRoundForm();
                }).setNegativeButton("Cancel",null).show();
    }
    private boolean validRound() {
        if(!loggedIn||hukum==null||outcome==null||playing==null||playing.size()<3||partners.isEmpty())return false;
        if(!playing.contains(hukum)||partners.contains(hukum))return false;
        for(String p:partners)if(!playing.contains(p))return false;
        return playing.size()-partners.size()-1>=1;
    }
    private Map<String,Integer> scoreChanges() {
        return ScoreRules.calculate(new ArrayList<>(playing),bid,hukum,new ArrayList<>(partners),outcome);
    }
    private void saveRound() {saveRound(false);}
    private void saveRound(boolean voiceConfirmed) {
        if(roundSaving||busy){Toast.makeText(this,"A save is already in progress",Toast.LENGTH_SHORT).show();return;}
        if(!validRound()){motion.error(roundHintView);Toast.makeText(this,"Complete the round details first",Toast.LENGTH_SHORT).show();return;}
        List<String> pIds=new ArrayList<>(playing), partnerIds=new ArrayList<>(partners), opponentIds=new ArrayList<>();
        List<String> partnerNames=new ArrayList<>(),opponentNames=new ArrayList<>();
        for(String pid:partnerIds)partnerNames.add(nameOf(pid));
        for(String pid:pIds)if(!pid.equals(hukum)&&!partners.contains(pid)){opponentIds.add(pid);opponentNames.add(nameOf(pid));}
        Map<String,Object> scores=new HashMap<>();scores.putAll(scoreChanges());
        Map<String,Object> body=FirebaseGateway.map(
                "type","hukum","timestamp",FirebaseGateway.now(),"bid",bid,
                "hukumId",hukum,"hukumName",nameOf(hukum),
                "partnerIds",partnerIds,"partnerNames",partnerNames,
                "nonPartnerIds",opponentIds,"nonPartnerNames",opponentNames,
                "playerIds",pIds,"result",outcome,"scoreChanges",scores);
        Runnable confirmedSave=()->{
            String key=bid+"|"+hukum+"|"+outcome+"|"+
                    new TreeSet<>(playing)+"|"+new TreeSet<>(partners);
            if(pendingRoundKey!=null&&!key.equals(pendingRoundKey)){
                notice("An earlier round may not be saved yet. Choose the same players and result again, then save.");return;
            }
            if(pendingRoundId==null){pendingRoundKey=key;pendingRoundId=UUID.randomUUID().toString();pendingRoundTimestamp=Instant.now().toString();}
            if(pendingRoundJson==null){Map<String,Object> durable=new LinkedHashMap<>(body);durable.put("timestamp",pendingRoundTimestamp);pendingRoundJson=new org.json.JSONObject(durable).toString();}
            if(!persistDraft()){notice("This phone has no free storage. Free some space and try again.");return;}
            sendPendingRound();
        };
        if(voiceConfirmed){confirmedSave.run();return;}
        new MotionDialogBuilder(this,motion)
                .setTitle("Save this round?")
                .setMessage("Bid "+bid+" · "+nameOf(hukum)+" · "+("win".equals(outcome)?"Hukum win":"Hukum lose")+
                        "\n\nThis adds one new round to everyone's scores.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Save Round",(d,w)->confirmedSave.run()).show();
    }
    private void startVoiceRound(){
        if(!loggedIn||roundSaving||busy||pendingRoundId!=null){notice("Finish the open round first, then use voice.");return;}
        Map<String,String> roster=new LinkedHashMap<>();for(Map<String,Object> p:activePlayers())roster.put(id(p),str(p,"name"));
        if(roster.size()<3){notice("At least 3 active players are required.");return;}
        Collection<String> previous=playing==null?Collections.emptyList():playing;
        if(!cachedGames.isEmpty())previous=strings(cachedGames.get(0).get("playerIds"));
        voiceGuide.open(new VoiceRoundDraft(roster,previous));
    }
    private boolean saveVoiceRound(VoiceRoundDraft draft){
        if(!loggedIn||!hasData||!liveConnected||roundSaving||busy||pendingRoundId!=null)return false;
        Set<String> active=activeIds();
        for(String pid:draft.players)if(!active.contains(pid)||!nameOf(pid).equals(draft.name(pid))){notice("The players changed. Cancel and start voice again.");return false;}
        try{draft.scores();}catch(IllegalArgumentException invalid){notice(invalid.getMessage());return false;}
        playing=new LinkedHashSet<>(draft.players);hukum=draft.hukum;bid=draft.bid;partners.clear();partners.addAll(draft.partners);outcome=draft.result;
        updateRoundForm();persistDraft();saveRound(true);return pendingRoundId!=null||roundSaving;
    }
    private void retryPendingRound(){
        if(pendingRoundId==null||pendingRoundJson==null){notice("There is no open round");return;}
        new MotionDialogBuilder(this,motion).setTitle("Save this round again?").setMessage("If it was already saved, it is not counted twice.").setNegativeButton("Cancel",null).setPositiveButton("Retry",(d,w)->sendPendingRound()).show();
    }
    private void sendPendingRound(){
        if(roundSaving||busy)return;
        try{
            Map<String,Object> preview=JsonValues.object(new org.json.JSONObject(pendingRoundJson));
            Map<String,Object> body=new LinkedHashMap<>(preview);body.put("timestamp",new FirebaseGateway.Stamp(pendingRoundTimestamp));
            roundSaving=true;if(tab==2)updateRoundForm();
            final String savedId=pendingRoundId;
            api.addRoundWithId(savedId,body,()->{
                roundSaving=false;resetRound(true);tab=2;render(true);
                Set<String> acknowledged=new LinkedHashSet<>(settings.getStringSet("motion_acknowledged_rounds",Collections.emptySet()));
                boolean first=acknowledged.add(savedId);while(acknowledged.size()>128)acknowledged.remove(acknowledged.iterator().next());
                settings.edit().putStringSet("motion_acknowledged_rounds",acknowledged).apply();
                if(resumed&&!isFinishing())showRoundSaved(preview,first);else deferredRoundResult=preview;
            },()->{roundSaving=false;if(tab==2)updateRoundForm();});
        }catch(Exception error){roundSaving=false;notice("Cannot open the unfinished round: "+PlainError.text(error));}
    }
    private void showRoundSaved(Map<String,Object> preview,boolean celebrate){
        LinearLayout display=column();pad(display,22,16,22,16);
        TextView check=text("✓  SAVED",25,"win".equals(str(preview,"result"))?GREEN:GOLD,true);check.setGravity(Gravity.CENTER);display.addView(check);
        gap(display,10);TextView result=text("win".equals(str(preview,"result"))?"Hukum Win":"Hukum Lose",16,"win".equals(str(preview,"result"))?GREEN:RED,true);result.setGravity(Gravity.CENTER);display.addView(result);
        if(celebrate)motion.staged(display);
        new MotionDialogBuilder(this,motion).setTitle("Round saved successfully").setMessage("Your round is saved. Share its image?").setView(display)
            .setNegativeButton("Not Now",null).setPositiveButton("Share Result",(d,w)->shareRound(preview)).show();
    }
    private void resetRound(){resetRound(false);}
    private void resetRound(boolean keepPlayers){
        if(!keepPlayers)playing=null;
        partners.clear();hukum=null;outcome=null;bid=155;
        pendingRoundId=null;pendingRoundKey=null;pendingRoundTimestamp=null;pendingRoundJson=null;persistDraft();
    }
    /** Stays open, with the reason beside the field, until the name can be used. A wrong name used to close it and lose the text. */
    private AlertDialog askName(String title,String message,String current,String action,java.util.function.Function<String,String> problem,java.util.function.Consumer<String> save){
        EditText field=new EditText(this);field.setSingleLine(true);field.setHint("Name");field.setText(current);field.setSelectAllOnFocus(true);
        final AlertDialog dialog=new MotionDialogBuilder(this,motion).setTitle(title).setView(field).setMessage(message).setNegativeButton("Cancel",null).setPositiveButton(action,null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=field.getText().toString().trim(),wrong=problem.apply(value);
            if(wrong!=null){field.requestFocus();/* Android shows the reason only beside the active field. */field.setError(wrong);motion.error(field);return;}
            dialog.dismiss();if(!value.equals(current))save.accept(value);
        }));
        dialog.show();return dialog;
    }
    private String playerNameProblem(String value,String ownId){
        if(value.isEmpty())return "Enter a name";
        if(value.length()>40)return "At most 40 characters";
        for(Map<String,Object> other:players)if(!id(other).equals(ownId)&&str(other,"name").equalsIgnoreCase(value))return "This name is already taken";
        return null;
    }
    private void addPlayerDialog() {
        askName("Add Player",null,"","Add",value->playerNameProblem(value,""),
                value->api.addDocument("players",FirebaseGateway.map("name",value,"active",true,"createdAt",FirebaseGateway.now()),"Player added"));
    }
    private void editPlayerDialog(Map<String,Object> player) {
        askName("Edit Player Name","The name also changes in all past rounds. If the connection drops, you can finish it in Settings.",str(player,"name"),"Save",value->playerNameProblem(value,id(player)),
                value->api.renamePlayer(id(player),value,new ArrayList<>(rounds),str(player,"_updateTime")));
    }
    private void editSessionDialog(Map<String,Object> session) {
        askName("Edit Session Name",null,str(session,"sessionName"),"Save",value->value.isEmpty()?"Enter a name":value.length()>80?"At most 80 characters":null,value->{
            if("online".equals(str(session,"source")))api.onlineSessionHistory(session,"rename",value);
            else api.patchDocument("sessions",id(session),FirebaseGateway.map("sessionName",value),"Session updated",str(session,"_updateTime"),null);
        });
    }
    private void confirmRemove(String collection,Map<String,Object> record,String noun) {
        if(!loggedIn)return;
        if("sessions".equals(collection)){
            api.previewSessionDeletion(record,preview->{
                StringBuilder message=new StringBuilder("Delete ").append(str(record,"sessionName")).append(" and ALL ").append(preview.optInt("roundCount")).append(" rounds?\n\nTheir points will be removed from lifetime totals and rankings. Other sessions stay unchanged.\n");
                org.json.JSONArray impacts=preview.optJSONArray("impacts");
                if(impacts!=null)for(int i=0;i<impacts.length();i++){org.json.JSONObject item=impacts.optJSONObject(i);if(item!=null){int change=item.optInt("lifetimeChange");message.append("\n").append(item.optString("name")).append(": ").append(change>0?"+":"").append(change);}}
                message.append("\n\nA device backup is saved before deletion.");
                new MotionDialogBuilder(this,motion).setTitle("Delete session & rounds?").setMessage(message.toString())
                    .setNegativeButton("Keep",null).setPositiveButton("Continue",(d,w)->new MotionDialogBuilder(this,motion)
                    .setTitle("Final confirmation").setMessage("Permanently delete this session and its "+preview.optInt("roundCount")+" rounds and points?")
                    .setNegativeButton("Cancel",null).setPositiveButton("Delete all",(dialog,which)->api.deleteSessionRounds(record,preview)).show()).show();
            });return;
        }
        // Deliberately NEVER deletes without an explicit, named confirmation.
        new MotionDialogBuilder(this,motion)
                .setTitle("Permanently delete "+noun+"?")
                .setMessage("This will remove the selected "+noun+" for everyone. A backup is saved on this phone first. You can find it in Settings.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Continue",(d,w)->new MotionDialogBuilder(this,motion)
                        .setTitle("Final confirmation")
                        .setMessage("Delete only this "+noun+"?\n"+("player".equals(noun)?str(record,"name"):
                                when(record.get("timestamp"))))
                        .setNegativeButton("Keep",null)
                        .setPositiveButton("Delete",(dlg,which)->{
                            api.deleteDocument(collection,id(record),noun+" deleted",str(record,"_updateTime"));
                        }).show())
                .show();
    }
    private void selectMultipleDeletion(String collection,List<Map<String,Object>> source){
        if(!loggedIn||busy)return;
        final List<Map<String,Object>> eligible=new ArrayList<>();
        for(Map<String,Object> record:source){
            if("rounds".equals(collection)&&"online".equals(record.get("source")))continue;
            if("sessions".equals(collection)&&record.get("endTime")==null)continue;
            eligible.add(new HashMap<>(record));
        }
        if(eligible.isEmpty()){notice("sessions".equals(collection)?"Stop a session before deleting it.":"No removable "+collection+" available.");return;}
        CharSequence[] labels=new CharSequence[eligible.size()];boolean[] checked=new boolean[eligible.size()];
        for(int i=0;i<eligible.size();i++){Map<String,Object> r=eligible.get(i);labels[i]="players".equals(collection)?str(r,"name"):"sessions".equals(collection)?str(r,"sessionName")+" · "+when(r.get("startTime")):when(r.get("timestamp"))+" · "+str(r,"hukumName")+" · Bid "+num(r.get("bid"));}
        final AlertDialog dialog=new MotionDialogBuilder(this,motion).setTitle("Select "+collection+" to delete")
            .setMultiChoiceItems(labels,checked,(d,which,value)->{checked[which]=value;int n=0;for(boolean c:checked)if(c)n++;((AlertDialog)d).getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(n>0);((AlertDialog)d).getButton(AlertDialog.BUTTON_POSITIVE).setText("Review ("+n+")");})
            .setNegativeButton("Cancel",null).setNeutralButton("Select all",null).setPositiveButton("Review",null).create();
        dialog.setOnShowListener(d->{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{boolean all=true;for(boolean c:checked)all&=c;for(int i=0;i<checked.length;i++){checked[i]=!all;dialog.getListView().setItemChecked(i,!all);}dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!all);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Review ("+(all?0:checked.length)+")");});
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{List<Map<String,Object>> selected=new ArrayList<>();for(int i=0;i<checked.length;i++)if(checked[i])selected.add(eligible.get(i));if(selected.isEmpty())return;dialog.dismiss();reviewMultipleDeletion(collection,selected);});
        });dialog.show();
    }
    private void reviewMultipleDeletion(String collection,List<Map<String,Object>> selected){
        if("sessions".equals(collection)){
            api.previewSessionDeletions(selected,previews->{
                StringBuilder message=new StringBuilder();Map<String,Long> impacts=new LinkedHashMap<>();Map<String,String> names=new HashMap<>();long count=0;
                for(int i=0;i<previews.size();i++){org.json.JSONObject p=previews.get(i);count+=p.optInt("roundCount");message.append("\n• ").append(str(selected.get(i),"sessionName")).append(" · ").append(p.optInt("roundCount")).append(" rounds");org.json.JSONArray changes=p.optJSONArray("impacts");if(changes!=null)for(int n=0;n<changes.length();n++){org.json.JSONObject c=changes.optJSONObject(n);if(c!=null){String id=c.optString("playerId");impacts.merge(id,c.optLong("lifetimeChange"),Long::sum);names.put(id,c.optString("name",id));}}}
                message.insert(0,"Delete "+selected.size()+" sessions and ALL "+count+" rounds?\n");message.append("\n\nLifetime point changes:");for(Map.Entry<String,Long> c:impacts.entrySet())message.append("\n").append(names.get(c.getKey())).append(": ").append(c.getValue()>0?"+":"").append(c.getValue());
                message.append("\n\nA backup is saved first. If the connection drops, you can finish it in Settings.");
                confirmMultipleDeletion(message.toString(),()->api.deleteSessions(selected,previews));
            });return;
        }
        StringBuilder message=new StringBuilder("Delete "+selected.size()+" selected "+collection+"?\n");Map<String,Long> impacts=new LinkedHashMap<>();
        for(Map<String,Object> r:selected){message.append("\n• ").append("players".equals(collection)?str(r,"name"):when(r.get("timestamp"))+" · "+str(r,"hukumName"));if("rounds".equals(collection))for(Map.Entry<String,Object> change:map(r.get("scoreChanges")).entrySet())impacts.merge(change.getKey(),-(long)num(change.getValue()),Long::sum);}
        if("players".equals(collection))message.append("\n\nOnly selected player profiles are removed. Saved rounds remain unchanged.");
        else {message.append("\n\nLifetime point changes:");for(Map.Entry<String,Long> c:impacts.entrySet())message.append("\n").append(nameOf(c.getKey())).append(": ").append(c.getValue()>0?"+":"").append(c.getValue());}
        message.append("\n\nA backup is saved first. If the connection drops, you can finish it in Settings.");
        confirmMultipleDeletion(message.toString(),()->api.deleteDocuments(collection,selected));
    }
    private void confirmMultipleDeletion(String message,Runnable remove){
        new MotionDialogBuilder(this,motion).setTitle("Review selected deletions").setMessage(message).setNegativeButton("Keep",null)
            .setPositiveButton("Continue",(d,w)->new MotionDialogBuilder(this,motion).setTitle("Final confirmation")
                .setMessage("Delete the selected items for good? Only the backup can bring them back.")
                .setNegativeButton("Cancel",null).setPositiveButton("Delete selected",(d2,w2)->remove.run()).show()).show();
    }
    private String sessionParticipantName(Map<String,Object> session,String pid){
        Object board=session.get("leaderboard");
        if(board instanceof List)for(Object item:(List<?>)board){Map<String,Object> p=map(item);if(pid.equals(id(p))||pid.equals(str(p,"playerId")))return str(p,"name");}
        return nameOf(pid);
    }
    private void showSessionSummary(Map<String,Object> session) {showSessionSummary(session,false);}
    private Map<String,Object> effectiveSession(Map<String,Object> session){
        if(!hasData||historyDeferred||id(session).isEmpty()||session.get("endTime")==null||SessionLeaderboard.online(session))return session;
        if(manualSummaryIndex==null)manualSummaryIndex=SessionSummary.indexNewest(gameRounds(),sessions);
        return correctedManualSessions.computeIfAbsent(id(session),key->SessionSummary.fromSelected(session,players,manualSummaryIndex.getOrDefault(key,Collections.emptyList())));
    }
    private void showSessionSummary(Map<String,Object> source,boolean celebrate) {
        Map<String,Object> session=effectiveSession(source);
        ScrollView scroller=new DialogUi.BoundedScroll(this);
        scroller.setFillViewport(false);
        LinearLayout display=column();pad(display,18,14,18,18);
        scroller.addView(display);
        display.addView(text("♛  "+str(session,"sessionName"),23,GOLD,true));
        gap(display,8);
        display.addView(text("Complete Session Overview",12,MUTED,true));
        gap(display,20);

        LinearLayout overview=panel();
        overview.addView(text("OVERVIEW",12,GOLD,true));gap(overview,12);
        line(overview,"Started",when(session.get("startTime")),WHITE);
        line(overview,"Ended",session.get("endTime")==null?"Active":when(session.get("endTime")),WHITE);
        line(overview,"Rounds",String.valueOf(num(session.get("totalRounds"))),GOLD);
        long length=session.get("duration") instanceof Number?
                ((Number)session.get("duration")).longValue():Math.max(0,time(session.get("endTime"))-time(session.get("startTime")));
        if(length>0)
            line(overview,"Duration",(length/3600000)+"h "+(length/60000)%60+"m",WHITE);
        display.addView(overview);gap(display,14);

        LinearLayout awards=panel();
        awards.addView(text("SESSION AWARDS",12,GOLD,true));gap(awards,12);
        Map<String,Object> mvp=map(session.get("mvp"));
        Map<String,Object> bestHukum=map(session.get("bestHukum"));
        Map<String,Object> top=map(session.get("biggestWin"));
        Map<String,Object> bottom=map(session.get("biggestLoss"));
        if(!mvp.isEmpty())line(awards,"★ MVP",str(mvp,"name")+"  "+(num(mvp.get("score"))>=0?"+":"")+str(mvp,"score"),num(mvp.get("score"))>=0?GREEN:RED);
        if(!bestHukum.isEmpty())line(awards,"♛ Best Hukum",
                str(bestHukum,"name")+" · "+str(bestHukum,"winRate")+"%",GOLD);
        if(!top.isEmpty()&&!"-".equals(str(top,"name")))
            line(awards,"↑ Biggest Win",str(top,"name")+" +"+str(top,"score"),GREEN);
        if(!bottom.isEmpty()&&!"-".equals(str(bottom,"name")))
            line(awards,"↓ Biggest Loss",str(bottom,"name")+" "+str(bottom,"score"),RED);
        String[][] labels={{"hukumKing","Hukum King"},{"hotStreak","Hot Streak"},
                {"unlucky","Unlucky"},{"sharpPartner","Sharp Partner"},
                {"mvp","Session MVP"},{"riskTaker","Risk Taker"}};
        Map<String,Object> badges=map(session.get("badges"));
        for(String[] label:labels){
            List<String> ids=strings(badges.get(label[0]));
            if(ids.isEmpty())continue;
            List<String> names=new ArrayList<>();
            for(String pid:ids)names.add(sessionParticipantName(session,pid));
            line(awards,label[1],android.text.TextUtils.join(", ",names),GOLD);
        }
        display.addView(awards);gap(display,14);
        LinearLayout leaderboard=panel();
        leaderboard.addView(text("SESSION LEADERBOARD",12,GOLD,true));gap(leaderboard,12);
        Object items=session.get("leaderboard");
        int place=0,listed=0,above=0;
        if(items instanceof List)for(Object item:(List<?>)items) {
            Map<String,Object> record=map(item);
            int points=num(record.get("score"));
            listed++;if(listed==1||points!=above)place=listed;above=points;
            String name=str(record,"name");
            line(leaderboard,"#"+place+"  "+name,
                    ScoreboardModel.points(points),points>0?GREEN:points<0?RED:MUTED);
        }
        if(place==0)leaderboard.addView(text("No rounds recorded",14,MUTED,false));
        display.addView(leaderboard);
        if(celebrate){
            Object rows=session.get("leaderboard");
            if(rows instanceof List&&!((List<?>)rows).isEmpty()){
                LinearLayout podium=panel();podium.addView(text("SESSION WINNER",13,GOLD,true));gap(podium,12);
                int count=Math.min(3,((List<?>)rows).size()),step=0,higher=0;
                for(int i=0;i<count;i++){
                    Map<String,Object> row=map(((List<?>)rows).get(i));int points=num(row.get("score"));
                    if(i==0||points!=higher)step=i+1;higher=points;
                    TextView winner=text((step==1?"♛  ":"#"+step+"  ")+str(row,"name")+"  "+MotionPolicy.points(points,true),step==1?23:16,step==1?GOLD:WHITE,true);
                    pad(winner,0,8,0,8);podium.addView(winner);
                }
                display.addView(podium,0);motion.staged(podium);
            }
            if(motion.full())display.addView(button("Skip animation",false,()->motion.cancelAll()),1);
            motion.staged(display);motion.revealAwards(awards);
        }
        AlertDialog summaryDialog=new MotionDialogBuilder(this,motion).setTitle("SESSION SUMMARY")
                .setView(scroller)
                .setNeutralButton("Share Image",(dialog,which)->shareSession(session))
                .setPositiveButton("Close",null).create();
        summaryDialog.setOnShowListener(d->{if(celebrate&&resumed){motion.confetti((ViewGroup)summaryDialog.getWindow().getDecorView());}});
        summaryDialog.show();
    }
    private void confirmPlayerStatus(Map<String,Object> p,boolean activate) {
        new MotionDialogBuilder(this,motion)
                .setTitle(activate?"Restore Player?":"Bench Player?")
                .setMessage(str(p,"name")+(activate?" will return to the active table.":" will be temporarily benched. Historic scores will be kept."))
                .setNegativeButton("Cancel",null)
                .setPositiveButton(activate?"Restore":"Bench",(d,w)->api.patchDocument("players",id(p),
                        FirebaseGateway.map("active",activate),"Player status updated",str(p,"_updateTime"),null))
                .show();
    }
    private void loginDialog() {
        if(authDialog!=null&&authDialog.isShowing())return;
        LinearLayout form=column();pad(form,22,6,22,6);
        EditText email=new EditText(this);email.setHint("Admin email");email.setSingleLine(true);
        email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        form.addView(email,lp(-1,54));gap(form,12);
        EditText password=new EditText(this);password.setHint("Password");password.setSingleLine(true);
        password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(password,lp(-1,54));
        final AlertDialog dialog=new MotionDialogBuilder(this,motion).setTitle("3 Patti PRO · Admin Login")
                .setMessage("Use your admin email and password.")
                .setView(form).setNegativeButton("Cancel",null).setPositiveButton("Login",null).create();
        authDialog=dialog;
        dialog.setOnDismissListener(v->{if(authDialog==dialog)authDialog=null;});
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(btn->{
            String value=email.getText().toString().trim();
            if(!android.util.Patterns.EMAIL_ADDRESS.matcher(value).matches()){email.requestFocus();email.setError("Enter a valid email");motion.error(email);return;}
            if(password.length()==0){password.requestFocus();password.setError("Enter your password");motion.error(password);return;}
            if(!busy)api.signIn(value,password.getText().toString());
        }));dialog.show();
    }
    private void confirmLogout() {
        new MotionDialogBuilder(this,motion).setTitle("Logout?")
                .setMessage("This only logs out this phone. Players and scores stay as they are.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Logout",(d,w)->api.signOut()).show();
    }
    private void startSessionDialog() {
        if(activeSession()!=null){Toast.makeText(this,"A session is already active",Toast.LENGTH_SHORT).show();return;}
        EditText input=new EditText(this);
        input.setSingleLine(true);
        input.setText("Session "+DateTimeFormatter.ofPattern("d MMM yyyy",Locale.ENGLISH).withZone(ZoneId.systemDefault()).format(Instant.now()));
        pad(input,18,10,18,10);
        new MotionDialogBuilder(this,motion).setTitle("Start Game Session")
                .setView(input).setNegativeButton("Cancel",null)
                .setPositiveButton("Start",(d,w)->{
                    String n=input.getText().toString().trim();
                    api.addDocument("sessions",FirebaseGateway.map(
                        "sessionName",n.isEmpty()?"Session "+DateTimeFormatter.ofPattern("d MMM yyyy",Locale.ENGLISH).withZone(ZoneId.systemDefault()).format(Instant.now()):n,
                        "startTime",FirebaseGateway.now(),"endTime",null,
                        "totalRounds",0,"leaderboard",new ArrayList<>(),
                        "mvp",null,"bestHukum",null,
                        "biggestWin",FirebaseGateway.map("name","-","score",0),
                        "biggestLoss",FirebaseGateway.map("name","-","score",0),
                        "streaks",new ArrayList<>(),"badges",new HashMap<>()),"Session started");
                }).show();
    }
    private void endSessionDialog() {
        Map<String,Object> active=activeSession();
        if(active==null||busy)return;
        int count=0;
        for(Map<String,Object> round:gameRounds())if(SessionMembership.includes(round,active))count++;
        if(count==0){
            new MotionDialogBuilder(this,motion).setTitle("End empty session?")
                    .setMessage("No rounds were played in this session. End anyway? Your existing rounds remain unchanged.")
                    .setNegativeButton("Keep Active",null)
                    .setPositiveButton("End Session",(d,w)->api.patchDocument(
                            "sessions",id(active),FirebaseGateway.map("endTime",FirebaseGateway.now()),
                            "Empty session ended",str(active,"_updateTime"),null)).show();
            return;
        }
        new MotionDialogBuilder(this,motion).setTitle("End Session?")
                .setMessage(count+(count==1?" round":" rounds")+" will be summarized. No player or round data will be deleted.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("End Session",(d,w)->completeSession(active)).show();
    }
    private void completeSession(Map<String,Object> s) {
        long start=time(s.get("startTime")), end=System.currentTimeMillis();
        if(start<=0){Toast.makeText(this,"Session start time missing",Toast.LENGTH_SHORT).show();return;}
        List<Map<String,Object>> r=new ArrayList<>();
        for(Map<String,Object> game:gameRounds())if(SessionMembership.includes(game,s))r.add(game);
        Map<String,Object> update=SessionSummary.compute(players,r);
        update.put("endTime",FirebaseGateway.now());
        // A phone clock that runs behind must not save a session with less than no time.
        update.put("duration",Math.max(0,end-start));
        api.patchDocument("sessions",id(s),update,"Session ended · Summary saved",str(s,"_updateTime"),()->{Map<String,Object> summary=new HashMap<>(s);summary.putAll(update);summary.put("endTime",Instant.ofEpochMilli(end).toString());if(resumed&&!isFinishing())showSessionSummary(summary,true);else deferredSessionSummary=summary;});
    }
    private List<NativeImageShare.RankRow> shareRankRows(List<Map<String,Object>> games) {
        List<NativeImageShare.RankRow> out=new ArrayList<>();
        for(ScoreboardModel.Row boardRow:new ScoreboardModel(players,games,Collections.emptyList()).rows){
            Map<String,Object> p=FirebaseGateway.map("id",boardRow.id,"name",boardRow.name);String pid=boardRow.id;int w=0,h=0,part=0;
            for(Map<String,Object> round:games){
                if(!strings(round.get("playerIds")).contains(pid))continue;
                boolean isHukum=pid.equals(str(round,"hukumId"));
                boolean isPartner=strings(round.get("partnerIds")).contains(pid);
                if(isHukum)h++;
                if(isPartner)part++;
                if("win".equals(str(round,"result"))==(isHukum||isPartner))w++;
            }
            int n=played(pid,games);
            out.add(new NativeImageShare.RankRow(str(p,"name"),boardRow.points,n,w,n-w,h,part));
        }
        return out;
    }
    private void shareLeaderboard() {
        if(tab==3||tab==10){ScoreboardModel board=scoreboardModel(false);if(board.rows.isEmpty()){Toast.makeText(this,"No session scores to share",Toast.LENGTH_SHORT).show();return;}List<NativeImageShare.RankRow> rows=new ArrayList<>();for(ScoreboardModel.Row r:board.rows)rows.add(new NativeImageShare.RankRow(r.name,r.points,r.played,r.wins,r.losses,r.asHukum,r.asPartner));Map<String,Object> selected=selectedRankSession();NativeImageShare.leaderboard(this,ranksSessions&&selected!=null?str(selected,"sessionName"):ScoreKind.name(computerScores)+" · Lifetime · All Time",rows);return;}
        List<Map<String,Object>> selected=AdvancedAnalytics.scope(AdvancedAnalytics.dates(scoredRounds(),rankFilter,Instant.now(),ZoneId.systemDefault(),customStart,customEnd),sessions,homeScope());
        if(selected.isEmpty()){
            Toast.makeText(this,"No ranks in this period",Toast.LENGTH_SHORT).show();
            return;
        }
        String label="custom".equals(rankFilter)?(customStart==0?"Any start":dateOnly(customStart))+" – "+(customEnd==0?"Any end":dateOnly(customEnd)):"all".equals(rankFilter)?"All Time":
                rankFilter.substring(0,1).toUpperCase(Locale.ROOT)+rankFilter.substring(1);
        NativeImageShare.leaderboard(this,ScoreKind.name(computerScores)+" · "+("current".equals(homeScope())?"Current session · ":"")+label+"  ·  "+dateOnly(System.currentTimeMillis()),shareRankRows(selected));
    }
    private void shareRound(Map<String,Object> round) {
        List<NativeImageShare.ScoreRow> rows=new ArrayList<>();
        String hukumId=str(round,"hukumId");
        List<String> ids=strings(round.get("playerIds")),partners=strings(round.get("partnerIds"));
        Map<String,Object> changes=map(round.get("scoreChanges"));
        if("online".equals(str(round,"source"))||ids.isEmpty())ids=new ArrayList<>(changes.keySet());
        for(String pid:ids)if(changes.containsKey(pid)){
            String role=pid.equals(hukumId)?"hukum":partners.contains(pid)?"partner":"opponent";
            rows.add(new NativeImageShare.ScoreRow(roundName(round,pid),role,num(changes.get(pid))));
        }
        NativeImageShare.round(this,when(round.get("timestamp"))+kindSuffix(round),str(round,"hukumName"),
                str(round,"result"),num(round.get("bid")),rows);
    }
    private void shareSession(Map<String,Object> source) {
        Map<String,Object> session=effectiveSession(source);
        List<NativeImageShare.AwardRow> awards=new ArrayList<>();
        Map<String,Object> mvp=map(session.get("mvp"));
        if(!mvp.isEmpty())awards.add(new NativeImageShare.AwardRow("MVP",str(mvp,"name")+"  "+str(mvp,"score")));
        Map<String,Object> best=map(session.get("bestHukum"));
        if(!best.isEmpty())awards.add(new NativeImageShare.AwardRow("♛ Best Hukum",str(best,"name")+" "+str(best,"winRate")+"%"));
        Map<String,Object> biggest=map(session.get("biggestWin"));
        if(!biggest.isEmpty())awards.add(new NativeImageShare.AwardRow("Biggest Win",str(biggest,"name")+"  +"+str(biggest,"score")));
        Map<String,Object> smallest=map(session.get("biggestLoss"));
        if(!smallest.isEmpty())awards.add(new NativeImageShare.AwardRow("Biggest Loss",str(smallest,"name")+"  "+str(smallest,"score")));
        String[][] types={{"hukumKing","♛ Hukum King"},{"hotStreak","Hot Streak"},{"unlucky","Unlucky"},
                {"sharpPartner","Sharp Partner"},{"mvp","Session MVP"},{"riskTaker","Risk Taker"}};
        Map<String,Object> badges=map(session.get("badges"));
        for(String[] pair:types){
            List<String> names=new ArrayList<>();
            for(String pid:strings(badges.get(pair[0])))names.add(sessionParticipantName(session,pid));
            if(!names.isEmpty())awards.add(new NativeImageShare.AwardRow(pair[1],
                    android.text.TextUtils.join(", ",names)));
        }
        List<NativeImageShare.RankRow> ranking=new ArrayList<>();
        Object list=session.get("leaderboard");
        if(list instanceof List)for(Object item:(List<?>)list){
            Map<String,Object> p=map(item);
            ranking.add(new NativeImageShare.RankRow(str(p,"name"),num(p.get("score")),num(p.get("roundsPlayed")),0,0,0,0));
        }
        NativeImageShare.session(this,str(session,"sessionName"),
                when(session.get("startTime"))+" · "+duration(session.get("duration") instanceof Number?((Number)session.get("duration")).longValue():time(session.get("endTime"))-time(session.get("startTime")))+" · "+num(session.get("totalRounds"))+" rounds",awards,ranking);
    }
    @Override public void onBackPressed() {
        if(tab==10){exitBigScoreboard();}
        else if(tab==11){exitScoreChart();}
        else if(tab==5){tab=profileOrigin;render(true);}
        else if(tab!=0){tab=0;render(true);}
        else new MotionDialogBuilder(this,motion).setTitle("Exit 3 Patti PRO?")
                .setNegativeButton("Stay",null).setPositiveButton("Exit",(d,w)->finish()).show();
    }
    private static final int SEARCH_PAGE=30;
    private int searchVisible=SEARCH_PAGE;
    private List<String> searchIndex;private List<Map<String,Object>> searchIndexed;
    /** Searchable text per round, rebuilt only when the saved rounds change (not on every key press). */
    private List<String> searchIndex(){
        List<Map<String,Object>> games=gameRounds();
        if(searchIndex==null||searchIndexed!=games){
            List<String> built=new ArrayList<>(games.size());
            for(Map<String,Object> round:games)built.add((str(round,"hukumName")+" "+strings(round.get("partnerNames"))+" "+strings(round.get("nonPartnerNames"))+" "+str(round,"bid")+" "+str(round,"result")+" "+when(round.get("timestamp"))).toLowerCase(Locale.ROOT));
            searchIndex=built;searchIndexed=games;
        }
        return searchIndex;
    }
    private void searchPage(){
        title(content,"Search","Players, rounds and sessions across your saved table");
        EditText input=new EditText(this);input.setSingleLine(true);input.setHint("Name, bid, result or session");
        input.setTextColor(WHITE);input.setHintTextColor(MUTED);pad(input,14,10,14,10);input.setBackground(shape(PANEL,14,BORDER));
        content.addView(input,lp(-1,54));gap(content,16);
        LinearLayout results=column();content.addView(results);
        Runnable find=()->{
            results.animate().cancel();results.setAlpha(1);results.removeAllViews();String query=input.getText().toString().trim().toLowerCase(Locale.ROOT);
            if(query.isEmpty()){results.addView(text("Type to search your table",14,MUTED,false));return;}
            int count=0,shown=0,matches=0;
            for(Map<String,Object> player:players)if(str(player,"name").toLowerCase(Locale.ROOT).contains(query)){
                String pid=id(player);results.addView(button(str(player,"name"),false,()->{profileId=pid;tab=5;render(true);}));gap(results,8);count++;
            }
            List<Map<String,Object>> games=gameRounds();List<String> index=searchIndex();
            for(int i=0;i<games.size();i++)if(index.get(i).contains(query)){
                Map<String,Object> round=games.get(i);
                if(shown<searchVisible){shown++;results.addView(button("♛  "+str(round,"hukumName")+" · "+str(round,"bid")+" · "+when(round.get("timestamp"))+kindSuffix(round),false,()->roundActions(round)));gap(results,8);}
                matches++;count++;
            }
            for(Map<String,Object> session:sessions)if(str(session,"sessionName").toLowerCase(Locale.ROOT).contains(query)){
                results.addView(button("◷  "+str(session,"sessionName"),false,()->showSessionSummary(session)));gap(results,8);count++;
            }
            final int hidden=matches-shown;
            if(hidden>0){results.addView(button("Show "+Math.min(SEARCH_PAGE,hidden)+" more rounds",false,()->{searchVisible+=SEARCH_PAGE;if(refreshSearch!=null)refreshSearch.run();}));gap(results,8);}
            results.addView(text(count+" results",12,MUTED,false));motion.enter(results,0);
        };
        refreshSearch=find;
        input.setText(searchQuery);input.setSelection(input.length());
        input.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){} public void onTextChanged(CharSequence s,int a,int b,int c){searchQuery=s.toString();searchVisible=SEARCH_PAGE;find.run();}public void afterTextChanged(android.text.Editable e){}});
        find.run();
    }
    private void analyticsPage(){
        title(content,"Table Analytics","Explore player form, partnerships, bids and session records");
        scoreKindControls(content);
        dateFilterBar(content);
        if(!hasData){empty("No scores loaded yet.");content.addView(text("Connect to the internet once. After that, Analytics also works offline.",14,MUTED,false));return;}
        Instant now=Instant.now();ZoneId zone=ZoneId.systemDefault();DateRange range=DateRange.of(rankFilter,now,zone,customStart,customEnd);
        String key=rankFilter+"|"+range.start+"|"+range.end+"|"+zone.getId()+"|"+analyticsState.scope+"|"+computerScores;
        if(analyticsCache==null||!key.equals(analyticsCacheKey)){
            if(key.equals(analyticsFailureKey)){content.addView(text("Could not calculate analytics. Your saved scores are unchanged.",14,MUTED,false));content.addView(button("Retry analytics",false,()->{analyticsFailureKey=null;render(false);}));return;}
            content.addView(text("Loading analytics…",14,MUTED,false));analyticsRenderedKey=null;
            if(!key.equals(analyticsPendingKey)){
                if(analyticsTask!=null)analyticsTask.cancel(true);analyticsWorker.getQueue().clear();analyticsPendingKey=key;
                final long generation=dataGeneration;final String filter=rankFilter,scopeId=analyticsState.scope;final long from=customStart,to=customEnd;
                final List<Map<String,Object>> people=new ArrayList<>(players),games=new ArrayList<>(scoredRounds()),catalog=new ArrayList<>(sessions);
                analyticsTask=analyticsWorker.submit(()->{try{List<Map<String,Object>> scope=AdvancedAnalytics.scope(AdvancedAnalytics.dates(games,filter,now,zone,from,to),catalog,scopeId);AdvancedAnalytics.Report calculated=new AdvancedAnalytics.Report(people,scope,catalog);
                    clock.post(()->{if(isDestroyed()||isFinishing()||generation!=dataGeneration||!key.equals(analyticsPendingKey))return;analyticsCache=calculated;analyticsCacheKey=key;analyticsPendingKey=null;if(tab==7&&resumed)render(false);});
                }catch(Exception failure){clock.post(()->{if(isDestroyed()||generation!=dataGeneration||!key.equals(analyticsPendingKey))return;analyticsFailureKey=key;analyticsPendingKey=null;if(tab==7&&resumed)render(false);});}});
            }
            return;
        }
        analyticsRenderedKey=key;AdvancedAnalytics.Report report=analyticsCache;
        new AdvancedAnalyticsPage(this,content,analyticsState,report,sessions,PANEL,GOLD,GREEN,RED,BLUE,new AdvancedAnalyticsPage.Host(){
            public void choose(String title,String[] labels,java.util.function.IntConsumer action){
                if(labels.length==0){Toast.makeText(MainActivity.this,"No other options in this scope",Toast.LENGTH_SHORT).show();return;}
                new MotionDialogBuilder(MainActivity.this,motion).setTitle(title).setItems(labels,(d,index)->action.accept(index)).setNegativeButton("Cancel",null).show();
            }
            public void changed(){render(true);}
            public void profile(String id){profileId=id;tab=5;render(true);}
            public void round(Map<String,Object> round){roundDetails(round);}
            public void share(){shareAnalyticsLeaderboard(report);}
            public void draw(View view,java.util.function.Consumer<Float> frame){motion.draw(view,screenEntry,frame);}
            public void tap(View view){motion.tap(view);}
        }).render();
    }
    private void shareAnalyticsLeaderboard(AdvancedAnalytics.Report report){
        List<String> ids=new ArrayList<>(report.names.keySet());ids.removeIf(id->report.players.get(id).played==0);
        ids.sort((a,b)->{int score=Long.compare(report.players.get(b).points,report.players.get(a).points);return score==0?a.compareTo(b):score;});
        List<NativeImageShare.RankRow> rows=new ArrayList<>();
        for(String id:ids){AdvancedAnalytics.Stats stats=report.players.get(id);int hukum=report.roleStats(id,"Hukum").played,partners=report.roleStats(id,"Partner").played;
            rows.add(new NativeImageShare.RankRow(report.names.get(id),stats.points,stats.played,stats.wins,stats.losses,hukum,partners));}
        if(rows.isEmpty()){Toast.makeText(this,"No rounds in this selection",Toast.LENGTH_SHORT).show();return;}
        String scope="all".equals(analyticsState.scope)?"All sessions":"current".equals(analyticsState.scope)?"Current session":"previous".equals(analyticsState.scope)?"Previous session":"unassigned".equals(analyticsState.scope)?"Unassigned rounds":"Selected session";
        String dates="custom".equals(rankFilter)?(customStart==0?"Any start":dateOnly(customStart))+" – "+(customEnd==0?"Any end":dateOnly(customEnd)):"all".equals(rankFilter)?"All Time":rankFilter;
        NativeImageShare.leaderboard(this,ScoreKind.name(computerScores)+" · Analytics · "+dates+" · "+scope,rows);
    }
    private int studioRoundVisible=20,studioSessionVisible=20;
    private void shareStudioPage(){
        title(content,"Share Studio","Preview, save and share your game cards");
        label(content,"CARD STYLE");
        String selected=settings.getString("share_style","classic");
        for(String style:new String[]{"classic","emerald","midnight"}){
            content.addView(button((style.equals(selected)?"●  ":"○  ")+style.toUpperCase(Locale.ROOT),style.equals(selected),()->{settings.edit().putString("share_style",style).apply();render(false);motion.enter(content,0);}));gap(content,8);
        }
        gap(content,12);scoreKindControls(content);dateFilterBar(content);
        content.addView(button("Preview Rankings",true,this::shareLeaderboard));gap(content,12);
        label(content,"ROUNDS IN SELECTED PERIOD");
        List<Map<String,Object>> shareRounds=filteredRounds();int roundCount=Math.min(studioRoundVisible,shareRounds.size());
        if(shareRounds.isEmpty())content.addView(text("No rounds in this period",13,MUTED,false));
        for(int i=0;i<roundCount;i++){Map<String,Object> round=shareRounds.get(i);content.addView(button(str(round,"hukumName")+" · Bid "+str(round,"bid")+" · "+when(round.get("timestamp")),false,()->shareRound(round)));gap(content,8);}
        if(roundCount<shareRounds.size()){content.addView(button("Show more rounds",false,()->{studioRoundVisible+=20;render(false);}));gap(content,8);}
        label(content,"SESSIONS");
        List<Map<String,Object>> ended=new ArrayList<>();for(Map<String,Object> session:sessions)if(session.get("endTime")!=null)ended.add(session);
        if(ended.isEmpty())content.addView(text("No completed sessions yet",13,MUTED,false));
        int sessionCount=Math.min(studioSessionVisible,ended.size());
        for(int i=0;i<sessionCount;i++){Map<String,Object> session=ended.get(i);content.addView(button(str(session,"sessionName"),false,()->shareSession(session)));gap(content,8);}
        if(sessionCount<ended.size())content.addView(button("Show more sessions",false,()->{studioSessionVisible+=20;render(false);}));
    }
    private String exportedFingerprint=null,pendingExportFingerprint=null;
    private java.io.File pendingExportFile(){return new java.io.File(getNoBackupFilesDir(),"pending-export.json");}
    /** Kept in a private file: Android may recreate this screen while the save dialog is open. */
    private void startExport(byte[] bytes,String fingerprint,String fileName){
        try{java.nio.file.Files.write(pendingExportFile().toPath(),bytes);}
        catch(java.io.IOException full){notice("Backup failed: free some storage and try again.");return;}
        pendingExportFingerprint=fingerprint;
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/json");intent.putExtra(Intent.EXTRA_TITLE,fileName);
        try{startActivityForResult(intent,700);}
        catch(android.content.ActivityNotFoundException missing){notice("Backup failed: this phone has no Files app to save with.");}
    }
    private void finishExport(android.net.Uri uri){
        final String fingerprint=pendingExportFingerprint;final java.io.File source=pendingExportFile();
        new Thread(()->{
            try{
                byte[] bytes=java.nio.file.Files.readAllBytes(source.toPath());
                try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new java.io.IOException("Cannot open file");out.write(bytes);}
                source.delete();
                runOnUiThread(()->{exportedFingerprint=fingerprint;notice("Backup saved");});
            }catch(Exception error){
                // Never leave an empty file that looks like a good backup.
                try{android.provider.DocumentsContract.deleteDocument(getContentResolver(),uri);}catch(Exception unsupported){/* The message below still tells the user. */}
                runOnUiThread(()->notice("Backup failed, nothing was saved. "+PlainError.text(error)));
            }
        }).start();
    }
    private boolean shownPendingBulk;
    private static String firstUpper(String word){return word.isEmpty()?word:Character.toUpperCase(word.charAt(0))+word.substring(1);}
    private void settingsPage(){
        shownPendingBulk=api!=null&&api.hasPendingBulkOperation();
        title(content,"Settings","Your preferences and backups");
        LinearLayout info=panel();line(info,"Account",loggedIn?"Admin":"Visitor",loggedIn?GREEN:MUTED);line(info,"Connection",liveConnected?"Live":"Offline",liveConnected?GREEN:RED);line(info,"App version","v"+BuildConfig.VERSION_NAME,WHITE);content.addView(info);gap(content,14);
        AppUpdate ready=availableUpdate();content.addView(button(ready==null?"Check for updates":"↓  Update available · v"+ready.version,ready!=null,()->checkForUpdate(true)));gap(content,14);
        content.addView(button(loggedIn?"Log out":"Admin login",false,loggedIn?this::confirmLogout:this::loginDialog));gap(content,14);
        android.widget.Switch compact=new android.widget.Switch(this);compact.setText("Compact round history");compact.setTextColor(WHITE);compact.setMinHeight(dp(56));compact.setChecked(settings.getBoolean("compact",false));compact.setOnCheckedChangeListener((v,b)->settings.edit().putBoolean("compact",b).apply());content.addView(compact);
        content.addView(button("Appearance · "+firstUpper(settings.getString("appearance","gold")),false,()->new MotionDialogBuilder(this,motion).setTitle("Appearance").setItems(new String[]{"Gold","Emerald","Midnight"},(d,w)->{int previous=BG;settings.edit().putString("appearance",new String[]{"gold","emerald","midnight"}[w]).apply();applyAppearance();buildShell();motion.theme(root,previous,BG);}).show()));gap(content,12);
        String motionLabel=settings.getString("motion","full");
        content.addView(button("Animations · "+firstUpper(motionLabel),false,()->new MotionDialogBuilder(this,motion).setTitle("Animations")
            .setSingleChoiceItems(new String[]{"Full","Reduced","Off"},"reduced".equals(motionLabel)?1:"off".equals(motionLabel)?2:0,(d,w)->{
                settings.edit().putString("motion",new String[]{"full","reduced","off"}[w]).apply();motion.cancelAll();d.dismiss();render(false);
            }).setNegativeButton("Cancel",null).show()));gap(content,8);
        content.addView(text("Reduced uses gentle fades. If animations are off on your phone, they are off here too.",12,MUTED,false));gap(content,12);
        for(String key:new String[]{"haptics","keep_awake"}){
            android.widget.Switch toggle=new android.widget.Switch(this);toggle.setText(key.equals("haptics")?"Vibrate on tap":"Keep screen awake during sessions");toggle.setTextColor(WHITE);toggle.setMinHeight(dp(56));toggle.setChecked(settings.getBoolean(key,false));toggle.setOnCheckedChangeListener((view,value)->settings.edit().putBoolean(key,value).apply());content.addView(toggle);
        }
        content.addView(button("Share Studio",false,()->{tab=8;render(true);}));gap(content,12);
        label(content,"BACKUP & DATA");
        content.addView(button("Save a backup",true,this::exportBackup));gap(content,10);
        content.addView(text("The file holds player names, scores and sessions. Keep it private.",12,MUTED,false));gap(content,12);
        content.addView(button("Save the last automatic backup",false,()->api.exportRecoveryBackup(bytes->{startExport(bytes,null,"3patti-recovery.json");})));gap(content,12);
        content.addView(button("Refresh scores",false,()->refreshScores(null)));gap(content,12);
        content.addView(button("Technical details",false,()->new MotionDialogBuilder(this,motion).setTitle("Technical details").setMessage(api.performanceSummary()).setPositiveButton("Close",null).show()));gap(content,12);
        if(pendingRoundId!=null){content.addView(button("Try saving the round again",true,this::retryPendingRound));gap(content,12);}
        content.addView(button("Clear the unfinished round",false,()->new MotionDialogBuilder(this,motion).setTitle("Clear the unfinished round?").setMessage(pendingRoundId==null?"Your choices on the New Round page are removed.":"This round may already be saved. Check History before you clear it.").setNegativeButton("Keep",null).setPositiveButton("Clear round",(d,w)->{resetRound();notice("Unfinished round cleared");}).show()));
        if(loggedIn){
            if(shownPendingBulk){
                gap(content,12);content.addView(text("A change was interrupted. What is done stays saved. Other changes wait until you finish or stop it.",13,GOLD,false));
                gap(content,12);content.addView(button("Finish the interrupted change",true,api::resumeBulkOperation));
                gap(content,12);content.addView(button("Stop the interrupted change",false,()->new MotionDialogBuilder(this,motion).setTitle("Stop this change?").setMessage("What is already done stays done. Only the rest is stopped. Save the last automatic backup first, so nothing gets lost.").setNegativeButton("Go back",null).setPositiveButton("Stop it",(d,w)->api.abandonBulkOperation()).show()));
            }
            gap(content,12);content.addView(button("Restore a backup",false,()->{Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/json");startActivityForResult(intent,702);}));
            deleteMany("Clear all rounds and sessions",this::clearHistoryDialog);
        }
        gap(content,20);content.addView(text("3 Patti PRO\nYour players, scores and game sessions",12,MUTED,false));
    }
    private void exportBackup(){
        api.exportBackup(bytes->{String fingerprint;try{fingerprint=BackupArchive.fingerprint(bytes,BuildConfig.USE_EMULATORS?"demo-three-patti":"patti-pro-a61d8");}catch(Exception error){notice("Backup failed. Please try again.");return;}startExport(bytes,fingerprint,"3patti-backup-"+java.time.LocalDate.now()+".json");});
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(voiceGuide!=null&&voiceGuide.result(request,result,data))return;
        if(request==700){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null)finishExport(data.getData());else pendingExportFile().delete();
        }
        if(request==702&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            final android.net.Uri uri=data.getData();new Thread(()->{
                try(java.io.InputStream in=getContentResolver().openInputStream(uri);java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
                    if(in==null)throw new java.io.IOException("Cannot read backup");byte[] buffer=new byte[8192];int n;
                    while((n=in.read(buffer))!=-1){if(out.size()+n>16_000_000)throw new java.io.IOException("Backup exceeds 16 MB");out.write(buffer,0,n);}
                    byte[] raw=out.toByteArray();boolean legacy=BackupArchive.parseJson(raw).has("totalPlayers");
                    String project=BuildConfig.USE_EMULATORS?"demo-three-patti":"patti-pro-a61d8";
                    byte[] bytes=legacy?LegacyImport.convert(raw,project):raw;
                    List<org.json.JSONObject> docs=BackupArchive.validate(bytes,project);
                    runOnUiThread(()->{
                        // Turning the phone while the file is read replaces this screen; a window on the old one closed the app.
                        if(isFinishing()||isDestroyed()){Toast.makeText(getApplicationContext(),"Choose the backup file once more.",Toast.LENGTH_LONG).show();return;}
                        new MotionDialogBuilder(this,motion).setTitle("Restore backup?").setMessage(docs.size()+" entries in this backup. Only missing ones are added. Nothing you already have is changed. If the connection drops, you can finish it in Settings.").setNegativeButton("Cancel",null).setPositiveButton("Restore",(d,w)->api.restoreBackup(bytes,legacy)).show();
                    });
                }catch(Exception error){runOnUiThread(()->notice("Cannot restore: "+PlainError.text(error,"This file is not a valid backup.")));}
            }).start();
        }
        NativeImageShare.onActivityResult(this,request,result,data);
    }
    private void clearHistoryDialog(){
        if(exportedFingerprint==null){notice("First tap Save a backup. Then you can clear everything.");return;}
        new MotionDialogBuilder(this,motion).setTitle("Clear all game data?").setMessage("This deletes all rounds and sessions for everyone. Players stay. Your saved backup can bring them back. If the connection drops, you can finish it in Settings.")
            .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->{
                EditText confirm=new EditText(this);confirm.setSingleLine(true);confirm.setHint("Type CONFIRM");
                AlertDialog dialog=new MotionDialogBuilder(this,motion).setTitle("Final confirmation").setView(confirm).setNegativeButton("Cancel",null).setPositiveButton("Clear All",null).create();
                dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(btn->{if(!"CONFIRM".equals(confirm.getText().toString().trim())){confirm.requestFocus();confirm.setError("Type CONFIRM exactly");motion.error(confirm);return;}dialog.dismiss();api.clearHistory(exportedFingerprint);exportedFingerprint=null;}));dialog.show();
            }).show();
    }
    private void applyAppearance(){
        String theme=settings.getString("appearance","gold");
        GOLD="emerald".equals(theme)?0xFF57D9AC:"midnight".equals(theme)?0xFFADB4FF:0xFFF6D365;
        BG="emerald".equals(theme)?0xFF071712:"midnight".equals(theme)?0xFF0B1025:0xFF0A0A0C;
        PANEL="emerald".equals(theme)?0xFF142820:"midnight".equals(theme)?0xFF171F3B:0xFF18181C;
        PANEL2="emerald".equals(theme)?0xFF203C30:"midnight".equals(theme)?0xFF232F50:0xFF222228;
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
    }
}
