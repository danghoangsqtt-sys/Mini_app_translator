package nie.translator.rtranslatordevedition.voice_translation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.Bundle;
import android.os.SystemClock;
import android.preference.PreferenceManager;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.test.InstrumentationRegistry;
import java.util.List;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import nie.translator.rtranslatordevedition.R;
import nie.translator.rtranslatordevedition.tools.CustomLocale;
import nie.translator.rtranslatordevedition.voice_translation._conversation_mode._conversation.ConversationService;
import nie.translator.rtranslatordevedition.voice_translation._walkie_talkie_mode._walkie_talkie.WalkieTalkieService;
import org.junit.Test;

/** Production service smoke; it makes no speech-quality or physical-device claim. */
public class VoiceServiceLifecycleInstrumentedTest {
    @Test
    public void pendingPermissionSurvivesActivityRecreationAndGrantIsConsumedOnce()
            throws Exception {
        Context context = InstrumentationRegistry.getTargetContext();
        final android.app.Instrumentation instrumentation =
                InstrumentationRegistry.getInstrumentation();
        instrumentation.getUiAutomation().grantRuntimePermission(
                context.getPackageName(), Manifest.permission.RECORD_AUDIO);
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putInt(VoiceTranslationActivity.PREF_FRAGMENT,
                        VoiceTranslationActivity.PAIRING_FRAGMENT)
                .commit();
        final VoiceTranslationActivity original = (VoiceTranslationActivity)
                instrumentation.startActivitySync(new Intent(context, VoiceTranslationActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();

        VoiceServicePermissionState originalState = permissionState(original);
        VoiceServicePermissionState.Decision pending = originalState.request(
                VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT, false);
        assertEquals(VoiceServicePermissionState.Action.LAUNCH, pending.action);
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putInt(VoiceTranslationActivity.PREF_FRAGMENT,
                        VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT)
                .commit();

        final AtomicReference<VoiceTranslationActivity> recreated = new AtomicReference<>();
        final CountDownLatch resumed = new CountDownLatch(1);
        Application application = (Application) context.getApplicationContext();
        Application.ActivityLifecycleCallbacks callbacks =
                new EmptyActivityLifecycleCallbacks() {
                    @Override public void onActivityResumed(Activity activity) {
                        if (activity instanceof VoiceTranslationActivity && activity != original) {
                            recreated.set((VoiceTranslationActivity) activity);
                            resumed.countDown();
                        }
                    }
                };
        application.registerActivityLifecycleCallbacks(callbacks);
        try {
            instrumentation.runOnMainSync(new Runnable() {
                @Override public void run() { original.recreate(); }
            });
            assertTrue("recreated activity did not resume", resumed.await(10, TimeUnit.SECONDS));
            final VoiceTranslationActivity current = recreated.get();
            assertNotNull(current);
            SystemClock.sleep(600L);
            instrumentation.waitForIdleSync();

            VoiceServicePermissionState restored = permissionState(current);
            assertEquals(VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT,
                    restored.getPendingMode());
            assertEquals(pending.token, restored.getPendingToken());

            final Method result = VoiceTranslationActivity.class.getDeclaredMethod(
                    "onVoicePermissionResult", java.util.Map.class);
            result.setAccessible(true);
            instrumentation.runOnMainSync(new Runnable() {
                @Override public void run() {
                    try {
                        result.invoke(current, Collections.emptyMap());
                    } catch (Exception error) {
                        throw new AssertionError(error);
                    }
                }
            });
            SystemClock.sleep(1500L);
            instrumentation.waitForIdleSync();

            assertEquals(VoiceServicePermissionState.MODE_NONE, restored.getPendingMode());
            assertEquals(VoiceServicePermissionState.MODE_NONE, restored.getGrantedMode());
            assertEquals(VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT,
                    current.getCurrentFragment());
            assertNotNull(findService(context, WalkieTalkieService.class));

            context.stopService(new Intent(context, WalkieTalkieService.class));
            instrumentation.runOnMainSync(new Runnable() {
                @Override public void run() { current.finish(); }
            });
            instrumentation.waitForIdleSync();
        } finally {
            application.unregisterActivityLifecycleCallbacks(callbacks);
            VoiceTranslationActivity current = recreated.get();
            if (current != null && !current.isFinishing()) {
                instrumentation.runOnMainSync(new Runnable() {
                    @Override public void run() { recreated.get().finish(); }
                });
            }
            context.stopService(new Intent(context, WalkieTalkieService.class));
        }
    }

    @Test
    public void walkieSurvivesForegroundDeadlineAndCanRestartCleanly() throws Exception {
        Context context = InstrumentationRegistry.getTargetContext();
        final android.app.Instrumentation instrumentation =
                InstrumentationRegistry.getInstrumentation();
        instrumentation.getUiAutomation().grantRuntimePermission(
                context.getPackageName(), Manifest.permission.RECORD_AUDIO);
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putInt(VoiceTranslationActivity.PREF_FRAGMENT,
                        VoiceTranslationActivity.PAIRING_FRAGMENT)
                .commit();
        final VoiceTranslationActivity activity = (VoiceTranslationActivity)
                instrumentation.startActivitySync(new Intent(context, VoiceTranslationActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();

        Intent start = new Intent(context, WalkieTalkieService.class)
                .putExtra("notification", buildNotification(context))
                .putExtra("firstLanguage", new CustomLocale("en", "US"))
                .putExtra("secondLanguage", new CustomLocale("it", "IT"))
                .putExtra(VoiceTranslationService.EXTRA_TEST_INITIALIZATION_DELAY_MILLIS, 6000L);
        Binding first = null;
        Binding second = null;
        try {
            ContextCompat.startForegroundService(context, start);
            first = bind(context, WalkieTalkieService.class);
            assertNotNull(first.binder);

            // Android's foreground deadline is five seconds; remaining alive proves promotion
            // did not wait for TTS/engine initialization.
            SystemClock.sleep(6500L);
            ActivityManager.RunningServiceInfo info = findService(context, WalkieTalkieService.class);
            assertNotNull(info);
            assertTrue(info.foreground);
            assertTrue(VoiceTranslationService.wasLastObservedServiceReady());
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                        VoiceTranslationService.getLastObservedForegroundServiceTypes()
                                & ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            }

            context.unbindService(first.connection);
            first = null;
            assertTrue(context.stopService(new Intent(context, WalkieTalkieService.class)));
            SystemClock.sleep(500L);

            ContextCompat.startForegroundService(context, start);
            second = bind(context, WalkieTalkieService.class);
            assertNotNull(second.binder);
        } finally {
            if (first != null) { context.unbindService(first.connection); }
            if (second != null) { context.unbindService(second.connection); }
            context.stopService(new Intent(context, WalkieTalkieService.class));
            instrumentation.runOnMainSync(new Runnable() {
                @Override public void run() { activity.finish(); }
            });
            instrumentation.waitForIdleSync();
        }
    }

    @Test
    public void conversationSurvivesSlowInitializationWithItsExactForegroundTypes()
            throws Exception {
        Context context = InstrumentationRegistry.getTargetContext();
        final android.app.Instrumentation instrumentation =
                InstrumentationRegistry.getInstrumentation();
        instrumentation.getUiAutomation().grantRuntimePermission(
                context.getPackageName(), Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            instrumentation.getUiAutomation().grantRuntimePermission(
                    context.getPackageName(), Manifest.permission.BLUETOOTH_CONNECT);
        }
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putInt(VoiceTranslationActivity.PREF_FRAGMENT,
                        VoiceTranslationActivity.PAIRING_FRAGMENT)
                .commit();
        final VoiceTranslationActivity activity = (VoiceTranslationActivity)
                instrumentation.startActivitySync(new Intent(context, VoiceTranslationActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();

        Intent start = new Intent(context, ConversationService.class)
                .putExtra("notification", buildNotification(context))
                .putExtra(VoiceTranslationService.EXTRA_TEST_INITIALIZATION_DELAY_MILLIS, 6000L);
        Binding binding = null;
        try {
            ContextCompat.startForegroundService(context, start);
            binding = bind(context, ConversationService.class);
            assertNotNull(binding.binder);
            SystemClock.sleep(6500L);

            ActivityManager.RunningServiceInfo info = findService(context, ConversationService.class);
            assertNotNull(info);
            assertTrue(info.foreground);
            assertTrue(VoiceTranslationService.wasLastObservedServiceReady());
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                int expected = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                        | ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE;
                assertEquals(expected,
                        VoiceTranslationService.getLastObservedForegroundServiceTypes() & expected);
            }
        } finally {
            if (binding != null) { context.unbindService(binding.connection); }
            context.stopService(new Intent(context, ConversationService.class));
            instrumentation.runOnMainSync(new Runnable() {
                @Override public void run() { activity.finish(); }
            });
            instrumentation.waitForIdleSync();
        }
    }

    @Test
    public void initializationFailureRollsBackWithoutCrashLoop() throws Exception {
        Context context = InstrumentationRegistry.getTargetContext();
        final android.app.Instrumentation instrumentation =
                InstrumentationRegistry.getInstrumentation();
        instrumentation.getUiAutomation().grantRuntimePermission(
                context.getPackageName(), Manifest.permission.RECORD_AUDIO);
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putInt(VoiceTranslationActivity.PREF_FRAGMENT,
                        VoiceTranslationActivity.PAIRING_FRAGMENT)
                .commit();
        final VoiceTranslationActivity activity = (VoiceTranslationActivity)
                instrumentation.startActivitySync(new Intent(context, VoiceTranslationActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putInt(VoiceTranslationActivity.PREF_FRAGMENT,
                        VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT)
                .commit();

        Intent start = new Intent(context, WalkieTalkieService.class)
                .putExtra("notification", buildNotification(context))
                .putExtra(VoiceTranslationService.EXTRA_TEST_FAIL_INITIALIZATION, true);
        try {
            ContextCompat.startForegroundService(context, start);
            SystemClock.sleep(1000L);
            assertTrue(findService(context, WalkieTalkieService.class) == null);
            assertTrue(!VoiceTranslationService.wasLastObservedServiceReady());
            assertEquals(VoiceTranslationActivity.PAIRING_FRAGMENT,
                    PreferenceManager.getDefaultSharedPreferences(context).getInt(
                            VoiceTranslationActivity.PREF_FRAGMENT, -1));
        } finally {
            context.stopService(new Intent(context, WalkieTalkieService.class));
            instrumentation.runOnMainSync(new Runnable() {
                @Override public void run() { activity.finish(); }
            });
            instrumentation.waitForIdleSync();
        }
    }

    private static Binding bind(Context context, Class<?> serviceClass) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        Binding binding = new Binding(latch);
        assertTrue(context.bindService(new Intent(context, serviceClass),
                binding.connection, Context.BIND_AUTO_CREATE));
        assertTrue("service did not bind after promotion", latch.await(10, TimeUnit.SECONDS));
        return binding;
    }

    private static Notification buildNotification(Context context) {
        String channelId = "voice_service_lifecycle_test";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = (NotificationManager)
                    context.getSystemService(Context.NOTIFICATION_SERVICE);
            manager.createNotificationChannel(new NotificationChannel(
                    channelId, channelId, NotificationManager.IMPORTANCE_LOW));
        }
        return new NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Voice service lifecycle test")
                .setOngoing(true)
                .build();
    }

    private static ActivityManager.RunningServiceInfo findService(Context context,
                                                                   Class<?> serviceClass) {
        ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        List<ActivityManager.RunningServiceInfo> services = manager.getRunningServices(100);
        for (ActivityManager.RunningServiceInfo info : services) {
            if (serviceClass.getName().equals(info.service.getClassName())) {
                return info;
            }
        }
        return null;
    }

    private static VoiceServicePermissionState permissionState(VoiceTranslationActivity activity)
            throws Exception {
        Field field = VoiceTranslationActivity.class.getDeclaredField("voicePermissionState");
        field.setAccessible(true);
        return (VoiceServicePermissionState) field.get(activity);
    }

    private abstract static class EmptyActivityLifecycleCallbacks
            implements Application.ActivityLifecycleCallbacks {
        @Override public void onActivityCreated(Activity activity, Bundle state) { }
        @Override public void onActivityStarted(Activity activity) { }
        @Override public void onActivityResumed(Activity activity) { }
        @Override public void onActivityPaused(Activity activity) { }
        @Override public void onActivityStopped(Activity activity) { }
        @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) { }
        @Override public void onActivityDestroyed(Activity activity) { }
    }

    private static final class Binding {
        final CountDownLatch latch;
        volatile IBinder binder;
        final ServiceConnection connection = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder service) {
                binder = service;
                latch.countDown();
            }

            @Override public void onServiceDisconnected(ComponentName name) {
            }

            @Override public void onNullBinding(ComponentName name) {
                latch.countDown();
            }

            @Override public void onBindingDied(ComponentName name) {
                latch.countDown();
            }
        };

        Binding(CountDownLatch latch) {
            this.latch = latch;
        }
    }
}
