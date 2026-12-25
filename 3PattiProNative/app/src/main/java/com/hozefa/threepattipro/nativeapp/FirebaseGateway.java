package com.hozefa.threepattipro.nativeapp;

import android.content.Context;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.google.android.gms.tasks.Tasks;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.util.concurrent.TimeUnit;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import com.google.firebase.firestore.FirebaseFirestoreException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public final class FirebaseGateway {
    public interface Listener {
        void dataUpdated(List<Map<String,Object>> players, List<Map<String,Object>> rounds, List<Map<String,Object>> sessions);
        void authChanged(boolean loggedIn);
        void notice(String message);
        void busy(boolean active);
        void syncState(boolean online);
        /** Presentation only: false seeds a new animation baseline after cache/reconnect. */
        default void snapshotContinuity(boolean continuous) {}
        /** Bounded initial sync progress; partial history never authorizes scores/writes. */
        default void dataLoading(String collection,int loaded) {}
        default void historyDeferred(boolean deferred) {}
        default void syncTimestamp(long timestamp) {}
        default void operationProgress(String message) {}
        /** A read-only connection problem; retryAt is a wall-clock deadline, not a write queue. */
        default void syncProblem(String message,long retryAt,boolean quota) {}
    }
    public static final class Stamp {
        public final String value;
        public Stamp(String v) { value = v; }
    }
    private final String project = BuildConfig.USE_EMULATORS?"demo-three-patti":"patti-pro-a61d8";
    private final Context context;
    private final Listener listener;
    private final Object snapshotLock=new Object();
    private final Map<String,List<PagedFirestoreCollection.Snapshot>> liveCollections=new HashMap<>();
    private final Map<String,Boolean> collectionComplete=new HashMap<>();
    private final Map<String,List<String>> liveBoundaries=new HashMap<>();
    private volatile Map<String,List<String>> cacheBoundaries=Collections.emptyMap();
    private final Map<String,Map<String,CachedDocument>> decodedDocuments=new HashMap<>();
    private final ExecutorService snapshotExecutor=Executors.newSingleThreadExecutor();
    private final java.util.concurrent.Executor snapshotDispatch=task->{
        try{snapshotExecutor.execute(task);}catch(java.util.concurrent.RejectedExecutionException stopped){/* Removed SDK listeners can race lifecycle shutdown. */}
    };
    private final int pageSize;
    private long lastPublishedRevision=-1,cacheRevision=-1;
    private long lastDeliveredContent=-1;
    private long contentRevision;
    private final Runnable cacheFlush=()->dispatch(this::flushCache);
    private volatile Map<String,String> cacheRows;
    private long cacheSnapshotAt;
    private final TrackerCache trackerCache;
    private volatile long decodedCount,metadataReuses,cacheWrites,queryStarts,maxPageDocuments,cacheRecordWrites;
    private volatile long decodeNanos;
    private final ArrayDeque<Long> pageLatencies=new ArrayDeque<>();
    private static final class CachedDocument {
        final DocumentSnapshot source;final Map<String,Object> row;final JSONObject raw;final String token;final String cachedRow;
        CachedDocument(DocumentSnapshot source,Map<String,Object> row,JSONObject raw,String token){this.source=source;this.row=row;this.raw=raw;this.token=token;this.cachedRow=new JSONObject(row).toString();}
    }
    /** Changed on the UI thread, read by both workers. */
    private volatile int subscriptionGeneration,legacyEpoch;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final LongSupplier retryClock;
    private final SyncRetryPolicy retry;
    private final android.content.SharedPreferences retryStore;
    private final AtomicBoolean readQueued=new AtomicBoolean(),readAgain=new AtomicBoolean();
    private volatile boolean foreground=true;
    private volatile long lastRefreshRequestAt;
    private final Runnable backgroundStop=this::stopInBackground;
    private void stopInBackground(){if(!foreground){removeSubscriptions();animationContinuity=false;freshSnapshot=false;if(running)listener.syncState(false);}}
    private final FirebaseAuth auth;
    private FirebaseAuth.AuthStateListener authObserver;
    private final FirebaseFirestore firestore;
    private final List<PagedFirestoreCollection> subscriptions=new ArrayList<>();
    private volatile Map<String,String> versions=Collections.emptyMap();
    private volatile Map<String,JSONObject> rawDocuments=Collections.emptyMap();
    private static final class CollectionSnapshot {
        final List<Map<String,Object>> rows=new ArrayList<>();
        final Map<String,JSONObject> documents=new HashMap<>();
        final Map<String,String> versions=new HashMap<>();
    }
    private final java.util.concurrent.atomic.AtomicLong liveRevision=new java.util.concurrent.atomic.AtomicLong();
    private volatile long snapshotAt=0;
    private volatile boolean animationContinuity;
    private long animationSnapshotAt;
    private volatile boolean signingOut=false;
    private final Runnable liveRefresh=()->{if(!this.freshSnapshot)queueLoad(true);};
    private static final class AdminSession {
        final String uid,token;final boolean administrator,claimAdmin;final long expiresAt;
        AdminSession(String uid,String token,boolean administrator,boolean claimAdmin,long expiresAt){this.uid=uid;this.token=token;this.administrator=administrator;this.claimAdmin=claimAdmin;this.expiresAt=expiresAt;}
    }
    private volatile AdminSession adminSession;
    interface TokenLookup {com.google.android.gms.tasks.Task<com.google.firebase.auth.GetTokenResult> get(com.google.firebase.auth.FirebaseUser user,boolean force);}
    TokenLookup tokenLookup=(user,force)->user.getIdToken(force);
    okhttp3.EventListener sessionEvents=okhttp3.EventListener.NONE;
    int sessionClientCreations;private okhttp3.OkHttpClient sessionHttp;
    private synchronized okhttp3.OkHttpClient sessionClient(){if(sessionHttp==null){sessionClientCreations++;sessionHttp=SessionHistoryHttp.clientBuilder().eventListener(sessionEvents).build();}return sessionHttp;}
    private final ExecutorService authRoleWorker=Executors.newSingleThreadExecutor();
    private static final class JournalEncoding {
        final Map<String,Object> source;final JSONObject document;final String version,cached;
        JournalEncoding(Map<String,Object> source,JSONObject document,String version,String cached){this.source=source;this.document=document;this.version=version;this.cached=cached;}
    }
    private Map<String,JournalEncoding> journalEncodings=Collections.emptyMap();
    private long journalProjections,journalNoopReuses,journalEncodedRows,journalReusedRows;private boolean journalProjectionReady;
    private Map<String,List<Map<String,Object>>> journalViewGroups;
    long[] journalWorkCounters(){return new long[]{journalProjections,journalNoopReuses,journalEncodedRows,journalReusedRows};}
    interface AdminRoleLookup {boolean read(String uid,Source source)throws Exception;}
    AdminRoleLookup adminRoleLookup=this::readAdminRole;
    private boolean readAdminRole(String uid,Source source)throws Exception{
        DocumentSnapshot role=Tasks.await(firestore.collection("admins").document(uid).get(source),20,TimeUnit.SECONDS);
        return role.exists()&&!role.getMetadata().hasPendingWrites();
    }
    private volatile boolean running;
    private final AtomicBoolean stopped=new AtomicBoolean();
    private volatile boolean freshSnapshot=false;
    private volatile boolean historyRequested=true;
    private ListenerRegistration journalHead;
    private volatile boolean journalHeadKnown=false,journalActive=false;
    private Map<String,Map<String,Object>> journalDocuments=new LinkedHashMap<>();
    private volatile long journalEpoch=-1,journalRevision=-1;
    long[] trackerCheckpoint(){return new long[]{journalEpoch,journalRevision};}
    private volatile Map<String,Object> journalLatestHead;
    private ListenerRegistration recentPreview;
    private final AtomicBoolean writeInFlight=new AtomicBoolean(false);
    private final Runnable refreshLoop=()->{startSubscriptions();queueLoad(true);};
    private final String documentRoot = "projects/" + project + "/databases/(default)/documents";

    public FirebaseGateway(Context c, Listener l, String key) {
        this(c,l,key,System::currentTimeMillis);
    }
    FirebaseGateway(Context c,Listener l,String key,LongSupplier clock) {
        this(c,l,key,clock,BuildConfig.FIRESTORE_PAGE_SIZE);
    }
    FirebaseGateway(Context c,Listener l,String key,LongSupplier clock,int batchSize) {
        if(batchSize<2||batchSize>500)throw new IllegalArgumentException("Invalid Firestore page size");
        pageSize=batchSize;
        retryClock=clock;
        context = c.getApplicationContext();
        trackerCache=new TrackerCache(context);
        listener = l;
        retryStore=context.getSharedPreferences("firebase_sdk_retry_v1",Context.MODE_PRIVATE);
        retry=new SyncRetryPolicy(retryClock.getAsLong(),retryStore.getLong("quota_until",0),retryStore.getInt("quota_failures",0));
        String apiKey = BuildConfig.USE_EMULATORS?"demo-key":key;
        FirebaseOptions options=new FirebaseOptions.Builder().setProjectId(project)
                .setApiKey(apiKey).setApplicationId("1:570573461138:web:4414d0ce87282b91b2f84b").build();
        FirebaseApp firebase;boolean initialized=false;
        try { firebase=FirebaseApp.getInstance("three-patti-native"); }
        catch(IllegalStateException missing){firebase=FirebaseApp.initializeApp(context,options,"three-patti-native");initialized=true;}
        auth=FirebaseAuth.getInstance(firebase);
        firestore=FirebaseFirestore.getInstance(firebase);
        if(BuildConfig.USE_EMULATORS && initialized){
            auth.useEmulator("10.0.2.2",9099);
            firestore.useEmulator("10.0.2.2",8080);
        }
        // Legacy REST refresh tokens are discarded; Firebase Auth owns session persistence.
        context.getSharedPreferences("patti_native_auth",Context.MODE_PRIVATE).edit().clear().apply();
        // Old REST-only cooldowns must not prevent a healthy SDK connection.
        context.getSharedPreferences("firebase_sync_retry",Context.MODE_PRIVATE).edit().clear().apply();
    }
    public void start() {
        if(running||stopped.get())return;
        running=true;lastRefreshRequestAt=retryClock.getAsLong();
        ui.post(() -> listener.authChanged(false));
        readQueued.set(true);
        dispatch(()->{try{readCachedSnapshot();load();}finally{finishQueuedRead();}});
        authObserver=state->{
            if(!running)return;
            animationContinuity=false;liveRevision.incrementAndGet();freshSnapshot=false;listener.syncState(false);
            if(state.getCurrentUser()==null){adminSession=null;listener.authChanged(false);}
            else {if(!loggedIn())listener.authChanged(false);dispatch(()->{try{loginUnconfirmed=false;ensureIdToken();}catch(Exception failure){loginCheckFailed(failure);}});}
            removeSubscriptions();startSubscriptions();scheduleNext();
        };
        auth.addAuthStateListener(authObserver);
        // AuthStateListener always emits its initial state; it owns initial attach,
        // avoiding an attach/remove/attach race and duplicate cold-start queries.
    }
    private void startJournalHead(){
        if(journalHead!=null||!running||!foreground||retry.remaining(retryClock.getAsLong())>0)return;
        final int generation=subscriptionGeneration;
        journalHead=firestore.document("trackerSync/state").addSnapshotListener(MetadataChanges.INCLUDE,(head,error)->{
            if(!running||generation!=subscriptionGeneration)return;
            if(error!=null){onListenFailure(error);return;}
            if(head.getMetadata().isFromCache()||head.getMetadata().hasPendingWrites()){journalLatestHead=null;freshSnapshot=false;listener.syncState(false);return;}
            // The internet is back. Waiting out the rest of an old pause would lock saving for minutes.
            retry.reconnected(retryClock.getAsLong());
            journalLatestHead=TrackerJournalSync.head(head);
            journalHeadKnown=true;boolean active="incremental".equals(journalLatestHead.get("mode"))&&Boolean.TRUE.equals(journalLatestHead.get("enforced"));
            if(active!=journalActive){journalActive=active;legacyEpoch++;synchronized(snapshotLock){liveCollections.clear();collectionComplete.clear();liveBoundaries.clear();}listener.syncState(false);for(PagedFirestoreCollection p:subscriptions)snapshotDispatch.execute(p::close);subscriptions.clear();freshSnapshot=false;}
            listener.historyDeferred(false);
            if(active){freshSnapshot=false;listener.syncState(false);queueLoad(true);}else{startSubscriptions();queueLoad(true);}
        });
    }
    private void startSubscriptions(){
        startJournalHead();if(!journalHeadKnown||journalActive)return;
        if(!running||!foreground||!subscriptions.isEmpty()||retry.remaining(retryClock.getAsLong())>0)return;
        if(!historyRequested){
            listener.historyDeferred(true);listener.syncState(false);
            if(recentPreview==null){queryStarts++;recentPreview=firestore.collection("rounds").orderBy("timestamp",Query.Direction.DESCENDING).limit(25).addSnapshotListener(snapshotDispatch,(snapshot,error)->{
                if(!running||historyRequested)return;
                if(error!=null){ui.post(()->onListenFailure(error));return;}
                // This bounded preview only signals freshness. It never replaces the
                // complete ledger cache or supplies partial lifetime totals.
                ui.post(()->{if(running&&!historyRequested){listener.historyDeferred(true);listener.syncState(false);}});
            });}
            return;
        }
        listener.historyDeferred(false);
        if(recentPreview!=null){recentPreview.remove();recentPreview=null;}
        final int generation=subscriptionGeneration,streamEpoch=legacyEpoch;
        for(String collection:Arrays.asList("players","rounds","sessions")){
            PagedFirestoreCollection stream=new PagedFirestoreCollection(firestore.collection(collection),pageSize,snapshotDispatch,new PagedFirestoreCollection.Observer(){
                public void requested(){queryStarts++;}
                public void response(long nanos){synchronized(snapshotLock){if(pageLatencies.size()==200)pageLatencies.removeFirst();pageLatencies.addLast(nanos/1_000_000);}}
                public void changed(List<PagedFirestoreCollection.Snapshot> pages,boolean complete,int loaded,List<String> boundaries){
                    for(PagedFirestoreCollection.Snapshot page:pages)maxPageDocuments=Math.max(maxPageDocuments,page.size());
                    final boolean invalidates;
                    synchronized(snapshotLock){
                        if(!running||generation!=subscriptionGeneration||streamEpoch!=legacyEpoch||journalActive)return;
                        List<PagedFirestoreCollection.Snapshot> previous=liveCollections.get(collection);
                        boolean dataChanged=previous==null||previous.size()!=pages.size();
                        if(!dataChanged)for(int i=0;i<pages.size();i++)if(previous.get(i)!=pages.get(i)&&!pages.get(i).getDocumentChanges().isEmpty()){dataChanged=true;break;}
                        invalidates=!complete||dataChanged;
                        liveCollections.put(collection,pages);collectionComplete.put(collection,complete);liveBoundaries.put(collection,boundaries);
                        if(invalidates){liveRevision.incrementAndGet();freshSnapshot=false;}
                    }
                    ui.post(()->{
                        if(!running||generation!=subscriptionGeneration)return;
                        if(invalidates)listener.syncState(false);
                        if(!complete)listener.dataLoading(collection,loaded);
                        ui.removeCallbacks(liveRefresh);ui.postDelayed(liveRefresh,150);
                    });
                }
                public void failed(FirebaseFirestoreException error){ui.post(()->{if(running&&generation==subscriptionGeneration&&streamEpoch==legacyEpoch&&!journalActive)onListenFailure(error);});}
            });
            subscriptions.add(stream);dispatch(()->{if(running&&generation==subscriptionGeneration)snapshotDispatch.execute(()->stream.start(cacheBoundaries.get(collection)));});
        }
        scheduleNext();
    }
    /** Shared SDK listener error path; package visibility permits emulator-only fault injection. */
    void onListenFailure(FirebaseFirestoreException error){
        synchronized(snapshotLock){animationContinuity=false;freshSnapshot=false;liveRevision.incrementAndGet();}
        listener.syncState(false);
        if(error.getCode()==FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED){recordQuota(null);return;}
        synchronized(snapshotLock){retry.unavailable(retryClock.getAsLong());}
        String message=error.getCode()==FirebaseFirestoreException.Code.PERMISSION_DENIED?
                "This account is not allowed to do that. Log in with the admin account and try again.":
                "The connection was interrupted. Your saved scores stay visible.";
        publishProblem(message);removeSubscriptions();scheduleNext();
    }
    private void removeSubscriptions(){
        if(journalHead!=null){journalHead.remove();journalHead=null;}journalHeadKnown=false;journalLatestHead=null;
        if(recentPreview!=null){recentPreview.remove();recentPreview=null;}
        subscriptionGeneration++;
        for(PagedFirestoreCollection registration:subscriptions)snapshotDispatch.execute(registration::close);
        subscriptions.clear();
        synchronized(snapshotLock){liveCollections.clear();collectionComplete.clear();liveBoundaries.clear();liveRevision.incrementAndGet();}
        freshSnapshot=false;
    }
    public void setForeground(boolean visible){
        foreground=visible;ui.removeCallbacks(backgroundStop);
        if(!running)return;
        if(!visible){ui.removeCallbacks(refreshLoop);ui.removeCallbacks(liveRefresh);ui.postDelayed(backgroundStop,60000);return;}
        startSubscriptions();if(loginUnconfirmed)ui.post(loginCheck);
        if(!freshSnapshot||readAgain.get())queueLoad(false);
        else scheduleNext();
    }
    private void queueLoad(boolean followUp){
        if(!running||!foreground)return;
        if(!readQueued.compareAndSet(false,true)){if(followUp)readAgain.set(true);return;}
        dispatch(()->{try{if(running&&foreground){load();confirmLogin();}}finally{finishQueuedRead();}});
    }
    private void finishQueuedRead(){
        readQueued.set(false);
        if(readAgain.getAndSet(false)&&running&&foreground&&retry.remaining(retryClock.getAsLong())==0)queueLoad(false);
    }
    public void stop() { if(!stopped.compareAndSet(false,true))return;running=false;
        if(authObserver!=null)auth.removeAuthStateListener(authObserver);
        removeSubscriptions();ui.removeCallbacksAndMessages(null);
        snapshotExecutor.shutdown();executor.execute(()->{flushCache();trackerCache.close();authRoleWorker.shutdown();});executor.shutdown();
    }
    private boolean dispatch(Runnable task){
        if(!running||stopped.get())return false;
        try{executor.execute(()->{if(running&&!stopped.get())task.run();});return true;}
        catch(java.util.concurrent.RejectedExecutionException closing){return false;}
    }
    private void notify(String msg) { ui.post(() -> { if (running) listener.notice(msg); }); }
    private void setBusy(boolean b) { ui.post(() -> { if (running) listener.busy(b); }); }
    /** All preconditions are read and checked before any write in this SDK transaction. */
    private final Map<JSONArray,String[]> trackerWriteIntents=new WeakHashMap<>();
    private static final class TrackerConflict extends IllegalStateException {TrackerConflict(Exception cause){super(cause.getMessage(),cause);}}
    private void commit(JSONArray requestWrites)throws Exception {commit(requestWrites,false,null);}
    private void commit(JSONArray requestWrites,boolean manualRound,Long startRevision)throws Exception {
        final JSONArray writes=new JSONArray(requestWrites.toString());
        if(retry.remaining(retryClock.getAsLong())>0)throw new IOException("Still reconnecting. Try again in a moment.");
        final String owner=bulkOwner();
        final String fingerprint=DocumentVersion.of(new JSONObject().put("owner",owner).put("writes",writes).put("manualRound",manualRound));final String commandId;
        synchronized(trackerWriteIntents){String[] intent=trackerWriteIntents.get(requestWrites);if(intent==null){intent=new String[]{UUID.randomUUID().toString().replace("-",""),fingerprint};trackerWriteIntents.put(requestWrites,intent);}if(!intent[1].equals(fingerprint))throw new IOException("This save has changed. Check it and save again.");commandId=intent[0];}
        final DocumentReference journalEvent=firestore.collection("trackerChanges").document("native2_"+(manualRound?"round_":"")+commandId);
        for(int attempt=0;attempt<6;attempt++){
        final java.util.concurrent.atomic.AtomicReference<Map<String,Object>> attempted=new java.util.concurrent.atomic.AtomicReference<>();
        try{
        Tasks.await(firestore.runTransaction(transaction->{
            try{
                if(signingOut||!owner.equals(bulkOwner()))throw new IOException("Login changed");
                if(transaction.get(journalEvent).exists())return null;
                DocumentReference syncRef=firestore.document("trackerSync/state");DocumentSnapshot syncSnapshot=transaction.get(syncRef);Map<String,Object> sync=TrackerJournalSync.head(syncSnapshot);attempted.set(sync);
                boolean sessionEdits=false;for(int i=0;i<writes.length();i++){JSONObject w=writes.getJSONObject(i);String name=w.has("delete")?w.getString("delete"):w.getJSONObject("update").getString("name");if(name.contains("/documents/sessions/"))sessionEdits=true;}
                DocumentReference guardRef=firestore.document("meta/manualSession");DocumentSnapshot guard=manualRound||sessionEdits?transaction.get(guardRef):null;
                if(startRevision!=null&&(guard==null||!guard.exists())&&TrackerJournalSync.number(sync,"revision")!=startRevision)throw new IOException("The session has changed. Refresh before starting another.");
                String pointer=guard!=null&&guard.exists()?guard.getString("sessionId"):null;
                Map<String,Map<String,Object>> sessionAfter=new LinkedHashMap<>();
                List<DocumentReference> refs=new ArrayList<>();
                List<Map<String,Object>> edits=new ArrayList<>();
                for(int i=0;i<writes.length();i++){
                    JSONObject write=writes.getJSONObject(i);
                    String name=write.has("delete")?write.getString("delete"):write.getJSONObject("update").getString("name");
                    String path=BackupArchive.path(new JSONObject().put("name",name),project);
                    DocumentReference ref=firestore.document(path);refs.add(ref);
                    DocumentSnapshot current=transaction.get(ref);
                    JSONObject expected=write.getJSONObject("currentDocument");
                    if(expected.has("exists")){
                        if(current.exists()!=expected.getBoolean("exists"))throw new IOException("This was already added or removed. Refresh and try again.");
                    }else{
                        String token=expected.getString("updateTime");
                        if(!token.startsWith("sdk1:"))throw new IOException("This change was started by an older app version. Save the last automatic backup, then stop it in Settings.");
                        if(!current.exists()||!token.equals(DocumentVersion.of(SdkDocuments.fields(current.getData()))))
                            throw new IOException("Someone changed this in the meantime. Refresh and try again. The newer version was kept.");
                    }
                    if(write.has("delete")){edits.add(null);if(path.startsWith("sessions/"))sessionAfter.put(ref.getId(),null);continue;}
                    Map<String,Object> values=SdkDocuments.decode(write.getJSONObject("update").getJSONObject("fields"),firestore);
                    JSONArray transforms=write.optJSONArray("updateTransforms");
                    if(transforms!=null)for(int j=0;j<transforms.length();j++)values.put(transforms.getJSONObject(j).getString("fieldPath"),FieldValue.serverTimestamp());
                    if(manualRound&&guard!=null&&guard.exists()&&path.startsWith("rounds/"))values.put("sessionId",pointer);
                    if(path.startsWith("sessions/")){Map<String,Object> after=new HashMap<>();if(write.has("updateMask")&&current.exists())after.putAll(current.getData());after.putAll(values);sessionAfter.put(ref.getId(),after);}
                    edits.add(values);
                }
                String nextPointer=guard!=null&&guard.exists()?ManualSessionGuard.next(pointer,sessionAfter):pointer;
                // SDK transactions fail offline; unlike batches they cannot queue an offline save.
                for(int i=0;i<writes.length();i++){
                    JSONObject write=writes.getJSONObject(i);DocumentReference ref=refs.get(i);
                    if(write.has("delete"))transaction.delete(ref);
                    else if(write.has("updateMask")){
                        Map<FieldPath,Object> updates=new HashMap<>();
                        for(Map.Entry<String,Object> edit:edits.get(i).entrySet())updates.put(FieldPath.of(edit.getKey()),edit.getValue());
                        // set with explicit FieldPaths preserves literal keys containing dots.
                        transaction.set(ref,edits.get(i),SetOptions.mergeFieldPaths(new ArrayList<>(updates.keySet())));
                    }else transaction.set(ref,edits.get(i));
                }
                if(guard!=null&&guard.exists()&&!Objects.equals(pointer,nextPointer))transaction.set(guardRef,TrackerJournalSync.values("sessionId",nextPointer));
                List<String> paths=new ArrayList<>();for(DocumentReference ref:refs)if(!paths.contains(ref.getPath()))paths.add(ref.getPath());Collections.sort(paths);
                if(paths.size()>450)throw new IOException("Split tracker changes into smaller batches");
                long revision=TrackerJournalSync.number(sync,"revision")+1;
                transaction.set(journalEvent,TrackerJournalSync.values("epoch",sync.get("epoch"),"revision",revision,"paths",paths));
                Map<String,Object> next=new HashMap<>(sync);next.put("revision",revision);next.put("eventId",journalEvent.getId());next.put("paths",paths);transaction.set(syncRef,next);
                return null;
            }catch(FirebaseFirestoreException error){throw error;}
            catch(Exception conflict){
                // A stale dialog/payload is final; only the SDK's real concurrency/network
                // failures should trigger its automatic transaction retries.
                throw new TrackerConflict(conflict);
            }
        }),60,TimeUnit.SECONDS);return;
        }catch(Exception failure){
            for(Throwable t=failure;t!=null;t=t.getCause())if(t instanceof TrackerConflict)throw failure;
            Throwable cause=failure;while(!(cause instanceof FirebaseFirestoreException)&&cause.getCause()!=null)cause=cause.getCause();
            if(!(cause instanceof FirebaseFirestoreException)||attempted.get()==null)throw failure;
            FirebaseFirestoreException.Code code=((FirebaseFirestoreException)cause).getCode();
            if(!Arrays.asList(FirebaseFirestoreException.Code.PERMISSION_DENIED,FirebaseFirestoreException.Code.ABORTED,FirebaseFirestoreException.Code.UNAVAILABLE,FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,FirebaseFirestoreException.Code.UNKNOWN).contains(code))throw failure;
            Map<String,Object> latest;
            try{if(Tasks.await(journalEvent.get(Source.SERVER),15,TimeUnit.SECONDS).exists())return;latest=TrackerJournalSync.head(Tasks.await(firestore.document("trackerSync/state").get(Source.SERVER),15,TimeUnit.SECONDS));}catch(Exception unavailable){throw failure;}
            Map<String,Object> old=attempted.get();boolean advanced=Objects.equals(latest.get("epoch"),old.get("epoch"))&&Objects.equals(latest.get("mode"),old.get("mode"))&&Objects.equals(latest.get("enforced"),old.get("enforced"))&&TrackerJournalSync.number(latest,"revision")>TrackerJournalSync.number(old,"revision");
            if(attempt==5||code==FirebaseFirestoreException.Code.PERMISSION_DENIED&&!advanced)throw failure;
            Thread.sleep(Math.min(400,25L<<attempt)+java.util.concurrent.ThreadLocalRandom.current().nextInt(25));
        }}
    }
    private JSONObject readDocument(String collection,String id)throws Exception{
        DocumentSnapshot doc=Tasks.await(firestore.collection(collection).document(id).get(Source.SERVER),25,TimeUnit.SECONDS);
        if(!doc.exists())throw new IOException("This was removed in the meantime. Refresh and check.");
        return new JSONObject().put("fields",SdkDocuments.fields(doc.getData()));
    }
    private static boolean invalidAuthentication(Throwable error){
        for(Throwable cause=error;cause!=null;cause=cause.getCause())if(cause instanceof com.google.firebase.auth.FirebaseAuthInvalidUserException||cause instanceof com.google.firebase.auth.FirebaseAuthInvalidCredentialsException)return true;
        return false;
    }
    /** Set while a saved login could not be checked because the server was out of reach. */
    private volatile boolean loginUnconfirmed;
    private final Runnable loginCheck=()->{if(foreground&&loginUnconfirmed)dispatch(this::confirmLogin);};
    private void loginCheckFailed(Exception failure){
        loginUnconfirmed=!invalidAuthentication(failure);ui.removeCallbacks(loginCheck);
        if(loginUnconfirmed)ui.postDelayed(loginCheck,15000);else adminSession=null;
        publishAuthentication();
    }
    /** Opened without internet, the admin looked logged out until the app was restarted. Ask again once the server answers. */
    private void confirmLogin(){
        if(!loginUnconfirmed||!freshSnapshot)return;
        try{loginUnconfirmed=false;ensureIdToken();}catch(Exception failure){loginCheckFailed(failure);}
    }
    private void publishAuthentication(){ui.post(()->{if(running)listener.authChanged(loggedIn());});}
    private void ensureIdToken()throws Exception{ensureIdToken(false);}
    private AdminSession ensureIdToken(boolean verifyWrite)throws Exception{
        com.google.firebase.auth.FirebaseUser user=auth.getCurrentUser();
        if(signingOut||user==null){adminSession=null;publishAuthentication();return null;}
        java.util.concurrent.Future<Boolean> role=null;
        try{
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);
            com.google.android.gms.tasks.Task<com.google.firebase.auth.GetTokenResult> token=tokenLookup.get(user,verifyWrite);
            AdminSession prior=adminSession;
            // Overlap only when the SDK already has a valid token for this same UID.
            // Both fresh-token and server-role results are still required before mutation.
            if(verifyWrite&&!user.isAnonymous()&&prior!=null&&prior.uid.equals(user.getUid())&&!prior.claimAdmin&&prior.expiresAt>System.currentTimeMillis()+60000)
                role=authRoleWorker.submit(()->adminRoleLookup.read(user.getUid(),Source.SERVER));
            com.google.firebase.auth.GetTokenResult result=Tasks.await(token,20,TimeUnit.SECONDS);
            boolean claimAdmin=Boolean.TRUE.equals(result.getClaims().get("admin"));
            boolean administrator=!user.isAnonymous()&&(claimAdmin||(role!=null?role.get(Math.max(1,deadline-System.nanoTime()),TimeUnit.NANOSECONDS):adminRoleLookup.read(user.getUid(),verifyWrite?Source.SERVER:Source.DEFAULT)));
            com.google.firebase.auth.FirebaseUser current=auth.getCurrentUser();
            if(signingOut||current==null||!user.getUid().equals(current.getUid()))throw new IOException("Your account changed. Please log in again before saving changes.");
            AdminSession next=new AdminSession(user.getUid(),result.getToken(),administrator,claimAdmin,result.getExpirationTimestamp()*1000L);
            adminSession=next;publishAuthentication();return next;
        }catch(java.util.concurrent.TimeoutException timedOut){throw new IOException("Checking your login took too long. Check your connection and try again.",timedOut);}
        catch(Exception failure){if(invalidAuthentication(failure)){adminSession=null;publishAuthentication();}throw failure;}
        finally{if(role!=null&&!role.isDone())role.cancel(true);}
    }
    public boolean loggedIn(){
        AdminSession session=adminSession;com.google.firebase.auth.FirebaseUser user=auth.getCurrentUser();
        return !signingOut&&session!=null&&session.administrator&&session.token!=null&&user!=null&&!user.isAnonymous()&&session.uid.equals(user.getUid());
    }
    private AdminSession authorizeWrite(String uid,boolean refresh)throws Exception{
        AdminSession session=ensureIdToken(refresh);
        if(session==null||signingOut)throw new IOException("Login expired. Please log in again before saving changes.");
        if(!session.uid.equals(uid))throw new IOException("Your account changed. Please log in again before saving changes.");
        if(!session.administrator)throw new IOException("This account no longer has administrator access. Please log in with an authorized admin account.");
        return session;
    }
    public void signIn(String email,String password){
        setBusy(true);
        dispatch(()->{
            try{
                Tasks.await(auth.signInWithEmailAndPassword(email,password),25,TimeUnit.SECONDS);
                signingOut=false;ensureIdToken();if(!loggedIn())throw new IOException("This account has no administrator role. Contact the existing app administrator.");load();notify("Admin login successful");
            }catch(Exception error){
                // "Check credentials" sent people with a correct password in circles.
                String reason=String.valueOf(error.getMessage()),why=PlainError.text(error);
                notify(reason.startsWith("This account has no administrator role")?reason:"Login failed. "+(invalidAuthentication(error)?"The email or the password is wrong.":why.equals(PlainError.SLOW)?PlainError.CONNECTION:why));
            }
            finally{setBusy(false);}
        });
    }
    public void signOut(){
        // Block new mutations immediately, before the serialized work queue runs.
        signingOut=true;adminSession=null;freshSnapshot=false;
        ui.post(()->{if(running)listener.authChanged(false);});
        dispatch(()->{auth.signOut();adminSession=null;signingOut=false;load();notify("Logged out");});
    }
    public boolean refresh() {
        if(!running)return false;
        long now=retryClock.getAsLong();
        if(retry.remaining(now)>0&&!retry.reconnected(now)){publishProblem(quotaMessage());scheduleNext();return false;}
        synchronized(this){if(historyRequested&&now-lastRefreshRequestAt<10000)return false;lastRefreshRequestAt=now;historyRequested=true;}
        ui.removeCallbacks(refreshLoop);ui.post(()->{startSubscriptions();queueLoad(false);});return true;
    }
    private void scheduleNext() {
        ui.removeCallbacks(refreshLoop);
        if(!running||!foreground||!historyRequested)return;
        long delay=retry.remaining(retryClock.getAsLong());
        // A healthy listener already delivers real changes. No minute-by-minute full scans.
        if(delay==0&&freshSnapshot)return;
        ui.postDelayed(refreshLoop,delay>0?delay:30000);
    }
    private String quotaMessage(){return "The daily limit for loading data is used up. The app tries again by itself.";}
    private void publishProblem(String message){
        long deadline=retry.deadline();boolean quota=retry.quota();
        ui.post(()->{if(running){listener.snapshotContinuity(false);listener.syncState(false);listener.syncProblem(message,deadline,quota);}});
    }
    private void recordQuota(String retryAfter){
        synchronized(snapshotLock){
            liveRevision.incrementAndGet();retry.rateLimited(retryClock.getAsLong(),retryAfter);
            // Serialize cooldown persistence against successful snapshot publication.
            retryStore.edit().putLong("quota_until",retry.deadline()).putInt("quota_failures",retry.quotaFailures()).commit();
            freshSnapshot=false;animationContinuity=false;
        }
        publishProblem(quotaMessage());
        ui.post(()->{if(running){removeSubscriptions();ui.removeCallbacks(liveRefresh);scheduleNext();}});
    }
    private void load() {
        if(!running)return;
        if(!journalHeadKnown)return;
        if(journalActive){loadJournal();return;}
        if(!historyRequested&&retry.remaining(retryClock.getAsLong())==0){ui.post(()->{if(running){listener.historyDeferred(true);listener.syncState(false);}});return;}
        if(retry.remaining(retryClock.getAsLong())>0){publishProblem(retry.quota()?quotaMessage():"The app reconnects by itself.");scheduleNext();return;}
        try{
            Map<String,List<PagedFirestoreCollection.Snapshot>> collections;Map<String,Boolean> complete;Map<String,List<String>> bounds;long revision;
            synchronized(snapshotLock){collections=new HashMap<>(liveCollections);complete=new HashMap<>(collectionComplete);bounds=new HashMap<>(liveBoundaries);revision=liveRevision.get();}
            if(collections.size()!=3||complete.size()!=3||complete.containsValue(false)){scheduleNext();return;}
            boolean server=true;
            List<CollectionSnapshot> decoded=new ArrayList<>();
            for(String name:Arrays.asList("players","rounds","sessions")){
                List<PagedFirestoreCollection.Snapshot> pages=collections.get(name);
                for(PagedFirestoreCollection.Snapshot snapshot:pages)server&=!snapshot.getMetadata().isFromCache()&&!snapshot.getMetadata().hasPendingWrites();
                decoded.add(decodeSnapshots(name,pages));
            }
            if(!server){
                freshSnapshot=false;animationContinuity=false;
                publishProblem("Waiting for the internet. The app reconnects by itself.");
                scheduleNext();return;
            }
            CollectionSnapshot ps=decoded.get(0),rs=decoded.get(1),ss=decoded.get(2);
            Map<String,String> nextVersions=new HashMap<>();Map<String,JSONObject> nextDocuments=new HashMap<>();
            for(CollectionSnapshot collection:decoded){nextVersions.putAll(collection.versions);nextDocuments.putAll(collection.documents);}
            final boolean continuous;
            synchronized(snapshotLock){
                // A listener error or newer snapshot must never be overwritten by
                // decoding an older snapshot that was already on the worker queue.
                if(revision!=liveRevision.get()||retry.remaining(retryClock.getAsLong())>0)return;
                versions=nextVersions;rawDocuments=nextDocuments;snapshotAt=System.currentTimeMillis();freshSnapshot=true;
                continuous=animationContinuity&&snapshotAt-animationSnapshotAt<75000;
                animationContinuity=true;animationSnapshotAt=snapshotAt;
                retry.succeeded();retryStore.edit().clear().apply();
            }
            if(contentRevision!=lastPublishedRevision){
                lastPublishedRevision=contentRevision;
                Map<String,String> pending=new LinkedHashMap<>();
                for(Map.Entry<String,Map<String,CachedDocument>> collection:decodedDocuments.entrySet())
                    for(Map.Entry<String,CachedDocument> doc:collection.getValue().entrySet())pending.put(collection.getKey()+"/"+doc.getKey(),doc.getValue().cachedRow);
                cacheRows=pending;cacheBoundaries=bounds;cacheSnapshotAt=snapshotAt;
                ui.removeCallbacks(cacheFlush);ui.postDelayed(cacheFlush,1000);
            }
            final boolean online=true;
            final long deliveredContent=contentRevision;
            ui.post(()->{
                if(!running||revision!=liveRevision.get())return;
                if(online)listener.syncProblem(null,0,false);
                listener.snapshotContinuity(continuous);
                if(lastDeliveredContent!=deliveredContent||!continuous){
                    lastDeliveredContent=deliveredContent;listener.dataUpdated(ps.rows,rs.rows,ss.rows);
                }
                listener.syncTimestamp(snapshotAt);listener.syncState(online);
            });
            scheduleNext();
        }catch(Exception error){freshSnapshot=false;animationContinuity=false;retry.unavailable(retryClock.getAsLong());publishProblem("The scores could not be loaded. The app tries again by itself.");scheduleNext();}
    }
    private void loadJournal(){
        if(!foreground||retry.remaining(retryClock.getAsLong())>0){scheduleNext();return;}
        final int generation=subscriptionGeneration;
        try{
            TrackerJournalSync engine=new TrackerJournalSync(firestore,pageSize,25);
            Map<String,Object> supplied=journalLatestHead;if(supplied!=null&&TrackerJournalSync.number(supplied,"revision")<journalRevision)supplied=null;
            TrackerJournalSync.Result result=engine.pull(journalDocuments,journalEpoch,journalRevision,supplied,()->!running||!foreground||generation!=subscriptionGeneration);
            if(result==null){journalActive=false;ui.post(this::startSubscriptions);return;}
            if(!running||!foreground||generation!=subscriptionGeneration||!journalActive)return;
            // A successful pull can verify an unchanged, already-complete in-memory ledger.
            // Startup must build the projection; reuse still requires a successful server pull and identical epoch/revision/data.
            if(journalProjectionReady&&result.epoch==journalEpoch&&result.revision==journalRevision&&result.documents.equals(journalDocuments)){
                boolean reseed=!freshSnapshot;final Map<String,List<Map<String,Object>>> views=journalViewGroups;
                journalNoopReuses++;queryStarts+=engine.queries;snapshotAt=System.currentTimeMillis();freshSnapshot=true;retry.succeeded();retryStore.edit().clear().apply();
                ui.post(()->{if(running&&generation==subscriptionGeneration){listener.syncProblem(null,0,false);if(reseed&&views!=null)listener.dataUpdated(new ArrayList<>(views.get("players")),new ArrayList<>(views.get("rounds")),new ArrayList<>(views.get("sessions")));listener.syncTimestamp(snapshotAt);listener.syncState(true);}});return;
            }
            journalProjections++;
            Map<String,List<Map<String,Object>>> groups=new HashMap<>();for(String col:TrackerJournalSync.COLLECTIONS)groups.put(col,new ArrayList<>());
            Map<String,String> rows=new LinkedHashMap<>(),newVersions=new HashMap<>();Map<String,JSONObject> documents=new HashMap<>();
            Map<String,JournalEncoding> encodings=new LinkedHashMap<>();
            for(Map.Entry<String,Map<String,Object>> item:result.documents.entrySet()){
                String path=item.getKey();JournalEncoding encoded=journalEncodings.get(path);
                boolean reuse=encoded!=null&&encoded.source==item.getValue();
                JSONObject fields=reuse?encoded.document.getJSONObject("fields"):SdkDocuments.fields(item.getValue());String token=reuse?encoded.version:DocumentVersion.of(fields);
                // UI receives a fresh decoded row; cached source/JSON never becomes editable UI state.
                Map<String,Object> row=decodeFields(fields);row.put("id",path.substring(path.indexOf('/')+1));row.put("_updateTime",token);groups.get(path.substring(0,path.indexOf('/'))).add(row);
                if(!reuse){JSONObject saved=new JSONObject(row);saved.put("_journalFields",fields.toString());encoded=new JournalEncoding(item.getValue(),new JSONObject().put("name",documentRoot+"/"+path).put("fields",fields).put("updateTime",token),token,saved.toString());journalEncodedRows++;}else journalReusedRows++;
                encodings.put(path,encoded);rows.put(path,encoded.cached);newVersions.put(path,encoded.version);documents.put(path,encoded.document);
            }
            long now=System.currentTimeMillis();ui.removeCallbacks(cacheFlush);cacheRows=null;
            cacheRecordWrites+=trackerCache.write(rows,Collections.emptyMap(),now,result.epoch,result.revision);
            if(!running||generation!=subscriptionGeneration||!journalActive)return;
            journalEncodings=encodings;journalViewGroups=new HashMap<>();for(String col:TrackerJournalSync.COLLECTIONS)journalViewGroups.put(col,new ArrayList<>(groups.get(col)));
            journalDocuments=result.documents;journalEpoch=result.epoch;journalRevision=result.revision;journalProjectionReady=true;
            if(journalLatestHead==null||TrackerJournalSync.number(journalLatestHead,"revision")<result.revision)journalLatestHead=TrackerJournalSync.values("mode","incremental","enforced",true,"epoch",result.epoch,"revision",result.revision);versions=newVersions;rawDocuments=documents;snapshotAt=now;freshSnapshot=true;retry.succeeded();retryStore.edit().clear().apply();queryStarts+=engine.queries;
            ui.post(()->{if(!running||generation!=subscriptionGeneration)return;listener.historyDeferred(false);listener.syncProblem(null,0,false);listener.dataUpdated(groups.get("players"),groups.get("rounds"),groups.get("sessions"));listener.syncTimestamp(snapshotAt);listener.syncState(true);});
        }catch(java.util.concurrent.CancellationException cancelled){/* Resume keeps the durable checkpoint. */}
        catch(Exception failure){handleJournalFailure(failure);}
    }
    /** Preserve the SDK status: its deepest cause may be a transport IOException. */
    void handleJournalFailure(Exception failure){
        journalLatestHead=null;freshSnapshot=false;
        if(failure.getMessage()!=null&&failure.getMessage().contains("journal gap")){journalEpoch=-1;journalRevision=-1;}
        Throwable cause=failure;
        while(!(cause instanceof FirebaseFirestoreException)&&cause.getCause()!=null)cause=cause.getCause();
        if(cause instanceof FirebaseFirestoreException&&((FirebaseFirestoreException)cause).getCode()==FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED){recordQuota(null);return;}
        retry.unavailable(retryClock.getAsLong());publishProblem("The connection was interrupted. The app reconnects by itself.");scheduleNext();
    }
    // A private read-only offline snapshot. It NEVER queues or replays mutations.
    private File snapshotFile(){return new File(context.getFilesDir(),"3patti_snapshot.json");}
    private void readCachedSnapshot(){
        try{
            Map<String,String> cached=trackerCache.read();cacheBoundaries=trackerCache.boundaries();
            if(cached!=null){
                final long cachedAt=trackerCache.lastSyncedAt();ui.post(()->listener.syncTimestamp(cachedAt));
                journalEpoch=trackerCache.journalEpoch();journalRevision=trackerCache.journalRevision();journalDocuments.clear();
                Map<String,List<Map<String,Object>>> rows=new HashMap<>();
                for(String name:Arrays.asList("players","rounds","sessions"))rows.put(name,new ArrayList<>());
                for(Map.Entry<String,String> item:cached.entrySet()){
                    String name=item.getKey().substring(0,item.getKey().indexOf('/'));
                    if(!rows.containsKey(name))throw new IOException("Invalid local cache collection");
                    JSONObject saved=new JSONObject(item.getValue());
                    if(saved.has("_journalFields")){
                        // Decode exactly like the live path, so an unchanged table is recognised
                        // after sync and the first screen is not rebuilt a second time.
                        JSONObject fields=new JSONObject(saved.getString("_journalFields"));
                        Map<String,Object> row=decodeFields(fields);row.put("id",item.getKey().substring(name.length()+1));row.put("_updateTime",saved.getString("_updateTime"));rows.get(name).add(row);
                        continue;
                    }
                    journalEpoch=-1;journalRevision=-1;
                    Object value=unwrapCached(saved);
                    if(!(value instanceof Map))throw new IOException("Invalid local cache row");
                    @SuppressWarnings("unchecked") Map<String,Object> row=(Map<String,Object>)value;rows.get(name).add(row);
                }
                ui.post(()->{if(running){listener.syncState(false);listener.dataUpdated(rows.get("players"),rows.get("rounds"),rows.get("sessions"));}});
                // Saved scores are already on screen; now prepare the sync checkpoint. If it cannot
                // be decoded, keep showing the verified rows and download a complete ledger.
                // Parse one record at a time: holding every parsed record as well doubled startup memory.
                try{for(Map.Entry<String,String> entry:cached.entrySet()){JSONObject saved=new JSONObject(entry.getValue());if(saved.has("_journalFields"))journalDocuments.put(entry.getKey(),SdkDocuments.decode(new JSONObject(saved.getString("_journalFields")),firestore));}}
                catch(Exception invalid){journalDocuments.clear();journalEpoch=-1;journalRevision=-1;}
                return;
            }
        }catch(Exception ignored){journalDocuments.clear();journalEpoch=-1;journalRevision=-1;/* Never reuse a partially decoded cache checkpoint. */}
        // Existing installs can show their prior JSON cache until a full live sync
        // commits the new SQLite cache. No remote migration or write replay occurs.
        File file=snapshotFile();
        if(!file.isFile()||file.length()>8_000_000||file.length()==0)return;
        try{
            byte[] raw=Files.readAllBytes(file.toPath());
            JSONObject snapshot=new JSONObject(new String(raw,StandardCharsets.UTF_8));
            List<Map<String,Object>> p=decodeCachedCollection(snapshot.getJSONArray("players"));
            List<Map<String,Object>> r=decodeCachedCollection(snapshot.getJSONArray("rounds"));
            List<Map<String,Object>> ss=decodeCachedCollection(snapshot.getJSONArray("sessions"));
            ui.post(()->{
                if(running){
                    listener.syncState(false);
                    listener.dataUpdated(p,r,ss);
                    // The connection label already identifies cached/offline state.
                }
            });
        }catch(Exception ex){
            // A corrupt or incompatible snapshot is ignored, not interpreted as empty data.
            file.delete();
        }
    }
    @SuppressWarnings("unchecked")
    private List<Map<String,Object>> decodeCachedCollection(JSONArray json) throws Exception{
        List<Map<String,Object>> out=new ArrayList<>();
        for(int i=0;i<json.length();i++){
            Object row=unwrapCached(json.get(i));
            if(!(row instanceof Map))throw new IOException("Invalid cached collection");
            out.add((Map<String,Object>)row);
        }
        return out;
    }
    private Object unwrapCached(Object value) throws Exception{
        if(value==null||value==JSONObject.NULL)return null;
        if(value instanceof JSONArray){
            JSONArray arr=(JSONArray)value;
            List<Object> decoded=new ArrayList<>();
            for(int i=0;i<arr.length();i++)decoded.add(unwrapCached(arr.get(i)));
            return decoded;
        }
        if(value instanceof JSONObject){
            JSONObject obj=(JSONObject)value;
            Map<String,Object> decoded=new LinkedHashMap<>();
            Iterator<String> keys=obj.keys();
            while(keys.hasNext()){
                String key=keys.next();
                decoded.put(key,unwrapCached(obj.get(key)));
            }
            return decoded;
        }
        return value;
    }
    private CollectionSnapshot decodeSnapshots(String name,List<PagedFirestoreCollection.Snapshot> pages)throws Exception {
        long started=System.nanoTime();
        CollectionSnapshot out=new CollectionSnapshot();
        Map<String,CachedDocument> previous=decodedDocuments.getOrDefault(name,Collections.emptyMap());
        Map<String,CachedDocument> next=new LinkedHashMap<>();
        for(PagedFirestoreCollection.Snapshot snapshot:pages)for(DocumentSnapshot doc:snapshot.getDocuments()){
            CachedDocument entry=previous.get(doc.getId());
            // SDK equality includes data + metadata, so compare immutable data to reuse
            // both server-confirmation events and unchanged documents in a changed page.
            if(entry==null||!Objects.equals(entry.source.getData(),doc.getData())){
                JSONObject fields=SdkDocuments.fields(doc.getData());String token=DocumentVersion.of(fields);
                Map<String,Object> row=decodeFields(fields);row.put("id",doc.getId());row.put("_updateTime",token);
                String path=name+"/"+doc.getId();
                entry=new CachedDocument(doc,row,new JSONObject().put("name",documentRoot+"/"+path).put("fields",fields).put("updateTime",token),token);
                decodedCount++;contentRevision++;
            }else metadataReuses++;
            next.put(doc.getId(),entry);
        }
        if(!previous.keySet().equals(next.keySet()))contentRevision++;
        decodedDocuments.put(name,next);
        for(Map.Entry<String,CachedDocument> item:next.entrySet()){
            String path=name+"/"+item.getKey();CachedDocument entry=item.getValue();
            out.rows.add(entry.row);out.versions.put(path,entry.token);out.documents.put(path,entry.raw);
        }
        decodeNanos+=System.nanoTime()-started;
        return out;
    }
    private void flushCache(){
        if(cacheRows==null)return;
        long revision=lastPublishedRevision;
        if(cacheRevision==revision)return;
        try{
            cacheRecordWrites+=trackerCache.write(cacheRows,cacheBoundaries,cacheSnapshotAt);cacheRevision=revision;cacheWrites++;
        }catch(Exception ignored){/* Cache remains disposable; never block a live save. */}
    }
    /** Numeric, local-only counters for emulator validation; contains no user data. */
    long[] performanceCounters(){return new long[]{decodedCount,metadataReuses,cacheWrites,queryStarts,maxPageDocuments,decodeNanos,cacheRecordWrites};}
    List<String> rangeBoundaries(String collection){synchronized(snapshotLock){return new ArrayList<>(liveBoundaries.getOrDefault(collection,Collections.emptyList()));}}
    public String performanceSummary(){
        List<Long> samples;synchronized(snapshotLock){samples=new ArrayList<>(pageLatencies);}Collections.sort(samples);
        String timing=samples.isEmpty()?"Waiting for a confirmed page response":
            "Median "+samples.get((samples.size()-1)/2)+" ms · p95 "+samples.get((int)Math.ceil(samples.size()*.95)-1)+" ms ("+samples.size()+" samples)";
        return "Cloud Firestore · "+(freshSnapshot?"Live and complete":"Loading / read-only")+
            "\nConfigured batch: "+pageSize+" documents\nLargest received batch: "+maxPageDocuments+
            "\nPage queries attached: "+queryStarts+"\nDecoded records: "+decodedCount+
            "\nUnchanged record reuse: "+metadataReuses+"\nOffline cache transactions: "+cacheWrites+"\nIndividual cached rows changed: "+cacheRecordWrites+
            "\nDecode work: "+(decodeNanos/1_000_000)+" ms\n\nFirst confirmed page response\n"+timing+
            "\n\nIncludes Firebase SDK, cache confirmation and network time; not database execution time alone. Up to 200 numeric samples stay in this app process. No names, IDs, cards or tokens are recorded. Complete history is required for lifetime totals; it loads in bounded pages before changes are enabled.";
    }
    private Map<String,Object> decodeFields(JSONObject fields) throws Exception {
        Map<String,Object> result=new HashMap<>();
        if(fields==null) return result;
        Iterator<String> keys=fields.keys();
        while(keys.hasNext()) {
            String k=keys.next();
            result.put(k,decodeValue(fields.getJSONObject(k)));
        }
        return result;
    }
    private Object decodeValue(JSONObject field) throws Exception {
        if(field.has("nullValue")) return null;
        if(field.has("stringValue")) return field.optString("stringValue");
        if(field.has("referenceValue")) return field.optString("referenceValue");
        if(field.has("timestampValue")) return field.optString("timestampValue");
        if(field.has("integerValue")) return field.optLong("integerValue");
        if(field.has("doubleValue")) return field.optDouble("doubleValue");
        if(field.has("booleanValue")) return field.optBoolean("booleanValue");
        if(field.has("mapValue")) return decodeFields(field.getJSONObject("mapValue").optJSONObject("fields"));
        if(field.has("arrayValue")) {
            List<Object> data=new ArrayList<>();
            JSONArray values=field.getJSONObject("arrayValue").optJSONArray("values");
            if(values!=null) for(int i=0;i<values.length();i++) data.add(decodeValue(values.getJSONObject(i)));
            return data;
        }
        return null;
    }
    private JSONObject encodeFields(Map<String,Object> data) throws Exception {
        JSONObject fields=new JSONObject();
        for(Map.Entry<String,Object> e:data.entrySet()) fields.put(e.getKey(),encodeValue(e.getValue()));
        return fields;
    }
    private JSONObject encodeValue(Object value) throws Exception {
        JSONObject out=new JSONObject();
        if(value==null) out.put("nullValue",JSONObject.NULL);
        else if(value instanceof Stamp) out.put("timestampValue",((Stamp)value).value);
        else if(value instanceof Boolean) out.put("booleanValue",value);
        else if(value instanceof Float || value instanceof Double) out.put("doubleValue",value);
        else if(value instanceof Number) out.put("integerValue",String.valueOf(value));
        else if(value instanceof Map) {
            @SuppressWarnings("unchecked") Map<String,Object> m=(Map<String,Object>)value;
            JSONObject embedded=new JSONObject();
            embedded.put("fields",encodeFields(m));
            out.put("mapValue",embedded);
        } else if(value instanceof List) {
            JSONArray vals=new JSONArray();
            for(Object o:(List<?>)value) vals.put(encodeValue(o));
            JSONObject arr=new JSONObject();
            arr.put("values",vals);
            out.put("arrayValue",arr);
        } else out.put("stringValue",String.valueOf(value));
        return out;
    }
    /**
     * Version-checked rename. Large histories use the same recoverable journal as restore.
     */
    public void renamePlayer(String playerId,String newName,List<Map<String,Object>> rounds,String playerVersion) {
        final Map<String,String> expected=new HashMap<>(versions);
        expected.put("players/"+playerId,playerVersion);
        for(Map<String,Object> round:rounds)expected.put("rounds/"+round.get("id"),String.valueOf(round.get("_updateTime")));
        write("Player renamed",token->{
            JSONArray operations=new JSONArray();
            JSONObject playerUpdate=new JSONObject();
            playerUpdate.put("name",documentRoot+"/players/"+playerId);
            playerUpdate.put("fields",encodeFields(map("name",newName)));
            operations.put(new JSONObject()
                    .put("update",playerUpdate)
                    .put("updateMask",new JSONObject().put("fieldPaths",new JSONArray().put("name")))
                    .put("currentDocument",precondition(expected,"players/"+playerId)));
            for(Map<String,Object> round:rounds){
                if("online".equals(round.get("source")))continue;
                String rid=String.valueOf(round.get("id"));
                Map<String,Object> edits=new LinkedHashMap<>();
                if(playerId.equals(round.get("hukumId")))edits.put("hukumName",newName);
                List<?> partners=round.get("partnerIds") instanceof List?
                        (List<?>)round.get("partnerIds"):Collections.emptyList();
                if(partners.contains(playerId)){
                    List<String> names=new ArrayList<>();
                    for(Object item:partners)names.add(playerId.equals(item)?newName:
                            findRoundName(round,"partnerIds","partnerNames",item));
                    edits.put("partnerNames",names);
                }
                List<?> opponents=round.get("nonPartnerIds") instanceof List?
                        (List<?>)round.get("nonPartnerIds"):Collections.emptyList();
                if(opponents.contains(playerId)){
                    List<String> names=new ArrayList<>();
                    for(Object item:opponents)names.add(playerId.equals(item)?newName:
                            findRoundName(round,"nonPartnerIds","nonPartnerNames",item));
                    edits.put("nonPartnerNames",names);
                }
                if(edits.isEmpty())continue;
                JSONObject update=new JSONObject();
                update.put("name",documentRoot+"/rounds/"+rid);
                update.put("fields",encodeFields(edits));
                JSONArray fields=new JSONArray();
                for(String field:edits.keySet()){fields.put(field);}
                operations.put(new JSONObject()
                        .put("update",update)
                        .put("updateMask",new JSONObject().put("fieldPaths",fields))
                        .put("currentDocument",precondition(expected,"rounds/"+rid)));
            }
            startBulk("rename",operations,token);
        });
    }
    private String findRoundName(Map<String,Object> round,String idsKey,String namesKey,Object target){
        Object ids=round.get(idsKey),names=round.get(namesKey);
        if(ids instanceof List && names instanceof List){
            int i=((List<?>)ids).indexOf(target);
            if(i>=0 && i<((List<?>)names).size())return String.valueOf(((List<?>)names).get(i));
        }
        return "Unknown";
    }
    private JSONObject precondition(Map<String,String> expected,String path) throws Exception{
        String version=expected.get(path);
        if(version==null||version.isEmpty())throw new IOException("Refresh before changing this");
        return new JSONObject().put("updateTime",version);
    }
    public void deleteDocument(String collection,String id,String success){deleteDocument(collection,id,success,versions.get(collection+"/"+id));}
    public void deleteDocument(String collection,String id,String success,String expectedVersion){
        final Map<String,String> expected=new HashMap<>(versions);expected.put(collection+"/"+id,expectedVersion);
        write(success,token->{
            JSONObject deletion=new JSONObject().put("delete",documentRoot+"/"+collection+"/"+id)
                .put("currentDocument",precondition(expected,collection+"/"+id));
            preserveBackup();
            commit(new JSONArray().put(deletion));
        });
    }
    /** Version-checked correction of one round, with a recovery copy of the table first. */
    public void editRound(String id,Map<String,Object> fields,String expectedVersion){
        final Map<String,String> expected=Collections.singletonMap("rounds/"+id,expectedVersion);
        write("Round updated",token->{
            JSONObject update=updateWrite("rounds",id,fields,precondition(expected,"rounds/"+id),true);
            preserveBackup();
            commit(new JSONArray().put(update));
        });
    }
    /** Metadata and destructive session actions share server-side authority. */
    private JSONObject sessionRequest(Map<String,Object> session,String action,String name,String token,JSONObject preview)throws Exception{
        return sessionRequest(session,action,name,token,preview,UUID.randomUUID().toString());
    }
    private JSONObject sessionRequest(Map<String,Object> session,String action,String name,String token,JSONObject preview,String commandId)throws Exception{
        String endpoint;
        if(BuildConfig.USE_EMULATORS)endpoint="http://10.0.2.2:5001/demo-three-patti/asia-south1/kaliApi";
        else try(Reader reader=new InputStreamReader(context.getAssets().open("kali/config.js"),StandardCharsets.UTF_8)){
            StringBuilder config=new StringBuilder();char[] buffer=new char[1024];int count;
            while((count=reader.read(buffer))!=-1)config.append(buffer,0,count);endpoint=OnlineEndpoint.api(config.toString());
        }
        JSONObject payload=new JSONObject().put("clientProtocol",2).put("operation","sessionHistory").put("sessionId",String.valueOf(session.get("id")))
                .put("action",action).put("name",name==null?JSONObject.NULL:name).put("expectedName",session.get("sessionName")).put("commandId",commandId);
        if(preview!=null)payload.put("deleteRounds",true).put("previewToken",preview.getString("previewToken"));
        okhttp3.OkHttpClient http=sessionClient();
        okhttp3.Request request=new okhttp3.Request.Builder().url(endpoint).header("Authorization","Bearer "+token)
                .post(okhttp3.RequestBody.create(payload.toString(),okhttp3.MediaType.get("application/json"))).build();
        return SessionHistoryHttp.execute(http,request,action);
    }
    public void onlineSessionHistory(Map<String,Object> session,String action,String name){
        write("Session updated",token->sessionRequest(session,action,name,token,null));
    }
    public void previewSessionDeletion(Map<String,Object> session,java.util.function.Consumer<JSONObject> ready){
        write(null,token->{JSONObject preview=sessionRequest(session,"previewDelete",null,token,null);ui.post(()->{if(running)ready.accept(preview);});});
    }
    public void previewSessionDeletions(List<Map<String,Object>> sessions,java.util.function.Consumer<List<JSONObject>> ready){
        final List<Map<String,Object>> selected=new ArrayList<>();for(Map<String,Object> s:sessions)selected.add(new HashMap<>(s));
        write(null,token->{
            List<JSONObject> previews=new ArrayList<>();String owner=bulkOwner();
            for(Map<String,Object> session:selected){operationProgress("Reviewing session "+(previews.size()+1)+" of "+selected.size());previews.add(sessionRequest(session,"previewDelete",null,authorizeWrite(owner,false).token,null));}
            ui.post(()->{if(running)ready.accept(previews);});
        });
    }
    public void deleteSessionRounds(Map<String,Object> session,JSONObject preview){
        deleteSessions(Collections.singletonList(session),Collections.singletonList(preview));
    }
    public void deleteSessions(List<Map<String,Object>> sessions,List<JSONObject> previews){
        final List<Map<String,Object>> selected=new ArrayList<>();for(Map<String,Object> s:sessions)selected.add(new HashMap<>(s));
        final List<JSONObject> reviewed=new ArrayList<>(previews);
        write("Selected sessions, rounds and their points deleted",token->{
            SessionDeletePlan plan=SessionDeletePlan.create(project,bulkOwner(),selected,reviewed);
            preserveBackup();atomicSave(sessionDeleteFile(),plan.bytes());runSessionDeletes(plan);
        });
    }
    public void deleteDocuments(String collection,List<Map<String,Object>> records){
        final List<Map<String,Object>> selected=new ArrayList<>();for(Map<String,Object> row:records)selected.add(new HashMap<>(row));
        write("Selected "+collection+" deleted",token->{
            if(!Arrays.asList("players","rounds").contains(collection)||selected.isEmpty())throw new IOException("Invalid deletion selection");
            JSONArray writes=new JSONArray();Map<String,String> expected=new HashMap<>();
            for(Map<String,Object> row:selected){
                String path=collection+"/"+row.get("id");expected.put(path,(String)row.get("_updateTime"));
                if("rounds".equals(collection)&&"online".equals(row.get("source")))throw new IOException("Online hands cannot be deleted one by one. Delete their finished session instead.");
                writes.put(new JSONObject().put("delete",documentRoot+"/"+path).put("currentDocument",precondition(expected,path)));
            }
            startBulk("delete",writes,token);
        });
    }
    private void operationProgress(String message){ui.post(()->{if(running)listener.operationProgress(message);});}
    private static final class PendingDataOperation extends IOException {
        PendingDataOperation(String message,Exception cause){super(message,cause);}
    }
    private android.util.AtomicFile sessionDeleteFile(){return new android.util.AtomicFile(new File(context.getFilesDir(),"pending-session-deletion.json"));}
    private boolean hasSessionDeletePlan(){File file=sessionDeleteFile().getBaseFile();return file.exists()||new File(file.getPath()+".bak").exists();}
    private void runSessionDeletes(SessionDeletePlan plan)throws Exception{
        try{
            while(plan.remaining.length()>0){
                JSONObject target=plan.remaining.getJSONObject(0),s=target.getJSONObject("session");
                Map<String,Object> session=map("id",s.getString("id"),"sessionName",s.optString("sessionName",null));JSONObject result;
                operationProgress("Deleting session "+(plan.total-plan.remaining.length()+1)+" of "+plan.total+" · "+s.optString("sessionName","Game Session"));
                do{
                    result=sessionRequest(session,"delete",null,authorizeWrite(plan.owner,false).token,target.getJSONObject("preview"),target.getString("commandId"));
                    if(result.optBoolean("pending")&&s.getString("id").startsWith("cf2_"))Thread.sleep(1000);
                }while(result.optBoolean("pending"));
                plan=plan.acknowledged();atomicSave(sessionDeleteFile(),plan.bytes());
            }
            sessionDeleteFile().delete();if(hasSessionDeletePlan())throw new IOException("This phone could not finish the deletion");
        }catch(Exception error){throw new PendingDataOperation("Deletion paused ("+(plan.total-plan.remaining.length())+"/"+plan.total+" done). Finish it in Settings with the same account. "+PlainError.text(error),error);}
    }
    public interface Action { void run(String token) throws Exception; }
    public void write(String success,Action action) {
        write(success,action,null,null);
    }
    public void write(String success,Action action,Runnable onSuccess,Runnable onFailure) {
        write(success,action,onSuccess,onFailure,false);
    }
    private void write(String success,Action action,Runnable onSuccess,Runnable onFailure,boolean resumeBulk) {
        com.google.firebase.auth.FirebaseUser user=auth.getCurrentUser();
        if(signingOut||user==null||user.isAnonymous()){
            adminSession=null;publishAuthentication();notify("Please log in before saving changes");
            onUi(onFailure);
            return;
        }
        if(!freshSnapshot){
            notify("Not connected yet, so nothing was saved. Try again in a moment.");
            onUi(onFailure);
            return;
        }
        if(!writeInFlight.compareAndSet(false,true)){
            notify("Another save is already in progress");
            onUi(onFailure);
            return;
        }
        final String expectedUid=user.getUid();
        setBusy(true);
        dispatch(() -> {
            try {
                AdminSession authorized=authorizeWrite(expectedUid,true);
                if(!freshSnapshot || System.currentTimeMillis()-snapshotAt>60000){load();}
                if(!freshSnapshot)throw new IOException("Data changed. Refresh and retry.");
                if(hasPendingBulkOperation()&&!resumeBulk)throw new IOException("A change was interrupted. Finish or stop it in Settings first.");
                if(!loggedIn()||!expectedUid.equals(auth.getCurrentUser().getUid()))throw new IOException("Your account changed. Please log in again before saving changes.");
                action.run(authorized.token);journalLatestHead=null;
                if(success!=null&&!success.isEmpty())notify(success);
                onUi(onSuccess);
                load();
            }catch(Exception error){
                freshSnapshot=false;
                ui.post(()->{if(running)listener.syncState(false);});
                notify(invalidAuthentication(error)?"Login expired. Please log in again before saving changes.":error instanceof SessionHistoryHttp.PendingDeletion||error instanceof PendingDataOperation?error.getMessage():"Not saved: "+PlainError.text(error));
                if(running)ui.postDelayed(liveRefresh,200);
                onUi(onFailure);
            }finally{
                writeInFlight.set(false);
                setBusy(false);
            }
        });
    }
    private void onUi(Runnable callback){
        if(callback!=null)ui.post(()->{if(running)callback.run();});
    }
    public interface BackupCallback{void ready(byte[] bytes);}
    public void exportBackup(BackupCallback callback){
        setBusy(true);
        dispatch(()->{
            try{
                load();if(!freshSnapshot)throw new IOException("No connection. Try again in a moment.");
                JSONObject backup=new JSONObject().put("format","3patti-firestore-v1").put("project",project)
                    .put("exportedAt",Instant.now().toString()).put("documents",new JSONArray(rawDocuments.values()));
                byte[] bytes=backup.toString().getBytes(StandardCharsets.UTF_8);
                BackupArchive.validate(bytes,project);
                ui.post(()->{if(running)callback.ready(bytes);});
            }catch(Exception error){notify("Backup failed: "+PlainError.text(error));}
            finally{setBusy(false);}
        });
    }
    public void exportRecoveryBackup(BackupCallback callback){
        dispatch(()->{
            try{
                File[] files=new File(context.getFilesDir(),"recovery").listFiles((dir,name)->name.endsWith(".json"));
                if(files==null||files.length==0)throw new IOException("No automatic backup on this phone yet");
                Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
                byte[] bytes=Files.readAllBytes(files[0].toPath());ui.post(()->{if(running)callback.ready(bytes);});
            }catch(Exception error){notify("Backup: "+PlainError.text(error));}
        });
    }
    private String fingerprint(){return new TreeMap<>(versions).toString();}
    public String backupFingerprint(){return fingerprint();}
    static final int RECOVERY_COPIES=20;
    private void preserveBackup()throws Exception{
        JSONObject backup=new JSONObject().put("format","3patti-firestore-v1").put("project",project)
            .put("exportedAt",Instant.now().toString()).put("documents",new JSONArray(rawDocuments.values()));
        File folder=new File(context.getFilesDir(),"recovery");if(!folder.exists()&&!folder.mkdirs())throw new IOException("This phone could not save the backup");
        File target=new File(folder,"backup-"+System.currentTimeMillis()+"-"+UUID.randomUUID()+".json");
        byte[] bytes=backup.toString().getBytes(StandardCharsets.UTF_8);BackupArchive.validate(bytes,project);
        atomicSave(new android.util.AtomicFile(target),bytes);
        // Each copy holds the whole table. Keep the newest ones instead of filling the phone.
        File[] saved=folder.listFiles((dir,name)->name.startsWith("backup-")&&name.endsWith(".json"));
        if(saved!=null&&saved.length>RECOVERY_COPIES){Arrays.sort(saved,Comparator.comparing(File::getName).reversed());for(int i=RECOVERY_COPIES;i<saved.length;i++)saved[i].delete();}
    }
    private android.util.AtomicFile bulkFile(){return new android.util.AtomicFile(new File(context.getFilesDir(),"pending-data-operation.json"));}
    private static void atomicSave(android.util.AtomicFile file,byte[] bytes)throws IOException{
        FileOutputStream out=null;
        try{out=file.startWrite();out.write(bytes);out.getFD().sync();file.finishWrite(out);}
        catch(IOException error){if(out!=null)file.failWrite(out);throw error;}
    }
    public boolean hasPendingBulkOperation(){
        File file=bulkFile().getBaseFile();return hasSessionDeletePlan()||file.exists()||new File(file.getPath()+".bak").exists();
    }
    private String bulkOwner()throws IOException{
        if(auth.getCurrentUser()==null)throw new IOException("Login required");return auth.getCurrentUser().getUid();
    }
    private void startBulk(String kind,JSONArray writes,String token)throws Exception{
        BulkWritePlan plan=BulkWritePlan.create(project,bulkOwner(),kind,writes);
        // Validate the complete plan before any remote write, including batch size limits.
        plan=plan.reconcile(rawDocuments);
        preserveBackup();atomicSave(bulkFile(),plan.bytes());runBulk(plan,token);
    }
    private void runBulk(BulkWritePlan plan,String token)throws Exception{
        try{
            while(plan.remaining.length()>0){
                operationProgress("Processing "+plan.kind+" · "+(plan.total-plan.remaining.length())+" of "+plan.total+" confirmed");
                if(signingOut||auth.getCurrentUser()==null||!plan.owner.equals(bulkOwner()))throw new IOException("Login changed");
                JSONArray batch=plan.batch();
                commit(batch);
                plan=plan.acknowledged(batch.length());
                // If this save fails, replay reconciles already committed document contents.
                atomicSave(bulkFile(),plan.bytes());
            }
            bulkFile().delete();
            if(hasPendingBulkOperation())throw new IOException("This phone could not finish the change");
        }catch(Exception error){
            throw new PendingDataOperation("Change paused ("+(plan.total-plan.remaining.length())+"/"+plan.total+" done). Finish it in Settings. A backup is saved. "+PlainError.text(error),error);
        }
    }
    public void resumeBulkOperation(){
        write("The change is finished",token->{
            if(!hasPendingBulkOperation())throw new IOException("There is nothing to finish");
            if(hasSessionDeletePlan()){
                byte[] saved;try(FileInputStream in=sessionDeleteFile().openRead()){saved=readAll(in);}
                runSessionDeletes(SessionDeletePlan.parse(saved,project,bulkOwner()));return;
            }
            byte[] bytes;try(FileInputStream in=bulkFile().openRead()){bytes=readAll(in);}
            BulkWritePlan plan=BulkWritePlan.parse(bytes,project,bulkOwner());
            load();if(!freshSnapshot)throw new IOException("No connection. Try again in a moment.");
            plan=plan.reconcile(rawDocuments);atomicSave(bulkFile(),plan.bytes());runBulk(plan,token);
        },null,null,true);
    }
    private static byte[] readAll(InputStream in)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int count;
        while((count=in.read(buffer))!=-1)out.write(buffer,0,count);return out.toByteArray();
    }
    /** Explicitly stops further batches; completed remote batches remain in place. */
    public void abandonBulkOperation(){
        write("Stopped. What was already done stays done.",token->{
            if(hasSessionDeletePlan()){
                byte[] saved;try(FileInputStream in=sessionDeleteFile().openRead()){saved=readAll(in);}
                SessionDeletePlan.parse(saved,project,bulkOwner());sessionDeleteFile().delete();
                if(hasSessionDeletePlan())throw new IOException("This phone could not stop the deletion");
                notify("Stopped. A session that was already being deleted will still be deleted.");return;
            }
            byte[] bytes;try(FileInputStream in=bulkFile().openRead()){bytes=readAll(in);}
            BulkWritePlan.parse(bytes,project,bulkOwner());bulkFile().delete();
            if(hasPendingBulkOperation())throw new IOException("This phone could not stop the change");
        },null,null,true);
    }
    public void clearHistory(String exportedFingerprint){
        write("All rounds and sessions cleared",token->{
            if(!fingerprint().equals(exportedFingerprint))throw new IOException("The scores changed since your backup. Save a new backup first.");
            Map<String,String> expected=new TreeMap<>(versions);
            JSONArray writes=new JSONArray();
            for(String path:expected.keySet())if(path.startsWith("rounds/")||path.startsWith("sessions/")){
                JSONObject raw=rawDocuments.get(path);
                if(raw!=null&&"online".equals(decodeFields(raw.optJSONObject("fields")).get("source")))continue;
                writes.put(new JSONObject().put("delete",documentRoot+"/"+path).put("currentDocument",precondition(expected,path)));
            }
            startBulk("clear",writes,token);
        });
    }
    public void restoreBackup(byte[] bytes){restoreBackup(bytes,false);}
    public void restoreBackup(byte[] bytes,boolean legacy){
        write("Backup restored. Nothing you already had was changed.",token->{
            List<JSONObject> documents=BackupArchive.validate(bytes,project);JSONArray writes=new JSONArray();
            // Load live state first; conflicts fail before any mutation.
            load();if(!freshSnapshot)throw new IOException("No connection. Try again in a moment.");
            if(legacy)for(String path:rawDocuments.keySet())if(path.startsWith("players/"))throw new IOException("This old backup can only be restored when there are no players yet.");
            Set<String> activeIds=new HashSet<>();for(Map<String,Object> session:cachedSessionRows()){String sid=String.valueOf(session.get("id"));if(ManualSessionGuard.active(sid,session))activeIds.add(sid);}
            List<JSONObject> activeSessionWrites=new ArrayList<>();
            for(JSONObject doc:documents){
                String path=BackupArchive.path(doc,project);
                JSONObject normalized=SdkDocuments.fields(SdkDocuments.decode(doc.getJSONObject("fields"),firestore));
                if("online".equals(decodeFields(normalized).get("source")))continue;
                if(rawDocuments.containsKey(path)){
                    if(!BulkWritePlan.sameJson(rawDocuments.get(path).getJSONObject("fields"),normalized))
                        throw new IOException("The backup has other values for "+BulkWritePlan.what(path)+" than your current scores. Nothing was changed.");
                    continue;
                }
                JSONObject candidate=new JSONObject().put("update",new JSONObject().put("name",documentRoot+"/"+path).put("fields",normalized)).put("currentDocument",new JSONObject().put("exists",false));
                if(path.startsWith("sessions/")&&ManualSessionGuard.active(path.substring(9),decodeFields(normalized))){activeIds.add(path.substring(9));activeSessionWrites.add(candidate);}else writes.put(candidate);
            }
            if(activeIds.size()>1)throw new IOException("The backup has another running session. End the current one first. Nothing was changed.");
            // Claim any restored active session before adding points. A concurrent
            // start then fails this first atomic chunk instead of partially importing rounds.
            JSONArray ordered=new JSONArray();for(JSONObject candidate:activeSessionWrites)ordered.put(candidate);for(int i=0;i<writes.length();i++)ordered.put(writes.get(i));
            startBulk("restore",ordered,token);
        });
    }
    public static Map<String,Object> map(Object... v) {
        Map<String,Object> m=new LinkedHashMap<>();
        for(int i=0;i+1<v.length;i+=2) m.put(String.valueOf(v[i]),v[i+1]);
        return m;
    }
    public static Stamp now() { return new Stamp(Instant.now().toString()); }
    private JSONObject updateWrite(String collection,String id,Map<String,Object> fields,JSONObject condition,boolean masked)throws Exception{
        Map<String,Object> values=new LinkedHashMap<>(fields);JSONArray transforms=new JSONArray();
        for(Map.Entry<String,Object> entry:fields.entrySet())if(entry.getValue() instanceof Stamp){
            values.remove(entry.getKey());transforms.put(new JSONObject().put("fieldPath",entry.getKey()).put("setToServerValue","REQUEST_TIME"));
        }
        JSONObject write=new JSONObject().put("update",new JSONObject().put("name",documentRoot+"/"+collection+"/"+id).put("fields",encodeFields(values))).put("currentDocument",condition);
        if(masked)write.put("updateMask",new JSONObject().put("fieldPaths",new JSONArray(fields.keySet())));
        if(transforms.length()>0)write.put("updateTransforms",transforms);
        return write;
    }
    public void addDocument(String collection, Map<String,Object> fields,String success) {
        addDocument(collection,fields,success,null);
    }
    public void addDocument(String collection,Map<String,Object> fields,String success,Runnable onSaved){
        addDocument(collection,fields,success,onSaved,null);
    }
    public void addDocument(String collection,Map<String,Object> fields,String success,
                            Runnable onSaved,Runnable onFailed) {
        final String documentId=UUID.randomUUID().toString();
        write(success,token->{
            JSONObject update=updateWrite(collection,documentId,fields,new JSONObject().put("exists",false),false);
            Long startRevision=null;
            if("sessions".equals(collection)&&ManualSessionGuard.active(documentId,fields)){
                DocumentSnapshot head=Tasks.await(firestore.document("trackerSync/state").get(Source.SERVER),20,TimeUnit.SECONDS);
                startRevision=head.exists()?TrackerJournalSync.number(head.getData(),"revision"):0L;
                for(DocumentSnapshot open:Tasks.await(firestore.collection("sessions").whereEqualTo("endTime",null).get(Source.SERVER),20,TimeUnit.SECONDS))if(ManualSessionGuard.active(open.getId(),open.getData()))throw new IOException("A session is already running. Refresh before starting another.");
            }
            commit(new JSONArray().put(update),false,startRevision);
        },onSaved,onFailed);
    }
    /**
     * Idempotent creation for Hukum rounds. The same stable document ID is
     * reused across an ambiguous network failure and a user retry.
     * No writes are generated by reads or unit tests.
     */
    public void addRoundWithId(String id,Map<String,Object> fields,
                               Runnable onSaved,Runnable onFailed) {
        Map<String,Object> tagged=new HashMap<>(fields);tagged.put("source","manual");
        if(!tagged.containsKey("sessionId")) {
            for(Map<String,Object> session:cachedSessionRows())if(session.get("endTime")==null&&!"online".equals(session.get("source"))){tagged.put("sessionId",session.get("id"));break;}
        }
        write("Round saved successfully",token->{
            JSONObject update=updateWrite("rounds",id,tagged,new JSONObject().put("exists",false),false);
            try {
                commit(new JSONArray().put(update),true,null);
            }catch(Exception failure){
                // A timeout might occur AFTER the backend committed the write.
                // Verify our unique UUID before offering a retry, to avoid
                // inserting the same round twice into the source of truth.
                try{
                    JSONObject existing=readDocument("rounds",id);
                    if(!sameRound(decodeFields(existing.optJSONObject("fields")),fields))
                        throw new IOException("This round was already saved with other values. Refresh and check History.");
                }catch(Exception verificationFailure){
                    throw failure;
                }
            }
        },onSaved,onFailed);
    }
    private List<Map<String,Object>> cachedSessionRows(){
        List<Map<String,Object>> rows=new ArrayList<>();
        for(Map.Entry<String,JSONObject> entry:rawDocuments.entrySet())if(entry.getKey().startsWith("sessions/")){
            try{Map<String,Object> data=decodeFields(entry.getValue().optJSONObject("fields"));data.put("id",entry.getKey().substring(9));rows.add(data);}catch(Exception malformed){throw new IllegalStateException("Invalid cached session",malformed);}
        }
        rows.sort((a,b)->String.valueOf(b.get("startTime")).compareTo(String.valueOf(a.get("startTime"))));return rows;
    }
    static boolean sameRound(Map<String,Object> a,Map<String,Object> b){
        for(String key:Arrays.asList("type","bid","hukumId","partnerIds","nonPartnerIds","playerIds","result","scoreChanges")){
            if(!equivalent(a.get(key),b.get(key)))return false;
        }
        return true;
    }
    private static boolean equivalent(Object a,Object b){
        if(a instanceof Number && b instanceof Number)return Double.compare(((Number)a).doubleValue(),((Number)b).doubleValue())==0;
        if(a instanceof Map && b instanceof Map){
            Map<?,?> left=(Map<?,?>)a,right=(Map<?,?>)b;
            if(!left.keySet().equals(right.keySet()))return false;
            for(Object key:left.keySet())if(!equivalent(left.get(key),right.get(key)))return false;
            return true;
        }
        return Objects.equals(a,b);
    }
    public void patchDocument(String collection,String id,Map<String,Object> fields,String success){patchDocument(collection,id,fields,success,null);}
    public void patchDocument(String collection,String id,Map<String,Object> fields,String success,Runnable onSaved){patchDocument(collection,id,fields,success,versions.get(collection+"/"+id),onSaved);}
    public void patchDocument(String collection,String id,Map<String,Object> fields,String success,String expectedVersion,Runnable onSaved) {
        final Map<String,String> expected=new HashMap<>(versions);expected.put(collection+"/"+id,expectedVersion);
        write(success,token -> {
            JSONObject update=updateWrite(collection,id,fields,precondition(expected,collection+"/"+id),true);
            commit(new JSONArray().put(update));
        },onSaved,null);
    }
}
