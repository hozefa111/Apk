package com.hozefa.threepattipro.nativeapp;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.concurrent.atomic.AtomicBoolean;

/** Espresso does not automatically wait for our property-animation engine. */
final class NativeTestUi {
    private NativeTestUi() {}

    /** After rotation or recreation Android lays the window out again for the system bars and saved data arrives. */
    static void awaitStableLayout(ActivityScenario<MainActivity> scenario) throws Exception {
        long end = android.os.SystemClock.uptimeMillis() + 15000, since = 0;
        String[] now = {""};
        String last = null;
        while (android.os.SystemClock.uptimeMillis() < end) {
            scenario.onActivity(activity -> {
                android.view.View root = activity.findViewById(android.R.id.content);
                StringBuilder state = new StringBuilder();
                describe(root, state);
                now[0] = state.append(root.isLayoutRequested()).toString();
            });
            long time = android.os.SystemClock.uptimeMillis();
            if (!now[0].equals(last)) { last = now[0]; since = time; }
            else if (time - since >= 1000) return;
            Thread.sleep(50);
        }
        throw new AssertionError("Screen layout did not settle");
    }

    private static void describe(android.view.View view, StringBuilder out) {
        int[] at = new int[2];
        view.getLocationInWindow(at);
        out.append(System.identityHashCode(view)).append('@').append(at[0]).append(',').append(at[1]).append(' ').append(view.getWidth()).append('x').append(view.getHeight()).append(';');
        if (view instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) view).getChildCount(); i++) describe(((android.view.ViewGroup) view).getChildAt(i), out);
    }

    static void awaitMotionIdle(ActivityScenario<MainActivity> scenario) throws Exception {
        long deadline = android.os.SystemClock.uptimeMillis() + 10000;
        long idleSince = 0;
        while (android.os.SystemClock.uptimeMillis() < deadline) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            AtomicBoolean idle = new AtomicBoolean();
            scenario.onActivity(activity -> idle.set(activity.motionEngine().activeCount() == 0
                    && activity.motionEngine().pendingCount() == 0
                    && !activity.getWindow().getDecorView().isLayoutRequested()));
            long now = android.os.SystemClock.uptimeMillis();
            if (!idle.get()) idleSince = 0;
            else if (idleSince == 0) idleSince = now;
            else if (now - idleSince >= 500) return;
            Thread.sleep(50);
        }
        throw new AssertionError("UI motion and layout did not settle before input");
    }
    /**
     * Removes the extra player of the saving tests directly in the test database. A test that ran out of time on a slow
     * machine could not remove it itself, and then every later test that expects three players failed as well.
     */
    static void removeExtraPlayer()throws Exception{
        org.junit.Assert.assertTrue(BuildConfig.USE_EMULATORS);
        okhttp3.Request request=new okhttp3.Request.Builder().url("http://10.0.2.2:8080/v1/projects/demo-three-patti/databases/(default)/documents/players/round-save-extra").header("Authorization","Bearer owner").delete().build();
        try(okhttp3.Response answer=new okhttp3.OkHttpClient().newCall(request).execute()){org.junit.Assert.assertTrue("Emulator HTTP "+answer.code(),answer.isSuccessful());}
    }
}
