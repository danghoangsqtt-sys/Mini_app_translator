package nie.translator.rtranslatordevedition.voice_translation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.SystemClock;
import android.preference.PreferenceManager;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.test.InstrumentationRegistry;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import nie.translator.rtranslatordevedition.R;
import nie.translator.rtranslatordevedition.tools.ServiceConnectionHandle;
import nie.translator.rtranslatordevedition.tools.services_communication.ServiceCommunicator;
import nie.translator.rtranslatordevedition.tools.services_communication.ServiceCommunicatorListener;
import nie.translator.rtranslatordevedition.voice_translation._conversation_mode._conversation.ConversationService;
import nie.translator.rtranslatordevedition.voice_translation._walkie_talkie_mode._walkie_talkie.WalkieTalkieService;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

/** Real installed-APK lifecycle cases driven by the qualification orchestrator. */
public final class VoiceServiceQualificationInstrumentedTest {
    private static final long FOREGROUND_HOLD_MILLIS = 11_000L;

    @Before public void requireApkOrchestrator() {
        Assume.assumeTrue("APK install, permission, and persisted-mode setup required",
                "true".equals(InstrumentationRegistry.getArguments().getString(
                        "qualification_orchestrated")));
    }

    @Test public void freshPairingDenied() throws Exception {
        assertPermission(false);
        launchPersisted(VoiceTranslationActivity.PAIRING_FRAGMENT,
                VoiceTranslationActivity.PAIRING_FRAGMENT, false);
    }

    @Test public void freshWalkieDenied() throws Exception {
        assertPermission(false);
        launchPersisted(VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT,
                -1, false);
    }

    @Test public void freshConversationDenied() throws Exception {
        assertPermission(false);
        launchPersisted(VoiceTranslationActivity.CONVERSATION_FRAGMENT,
                VoiceTranslationActivity.PAIRING_FRAGMENT, false);
    }

    @Test public void freshConversationGranted() throws Exception {
        assertPermission(true);
        launchPersisted(VoiceTranslationActivity.CONVERSATION_FRAGMENT,
                VoiceTranslationActivity.PAIRING_FRAGMENT, false);
    }

    @Test public void freshWalkieGranted() throws Exception {
        assertPermission(true);
        launchPersisted(VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT,
                VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT, true);
    }

    @Test public void upgradeWalkieGranted() throws Exception {
        assertEquals(VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT,
                savedFragment());
        assertPermission(true);
        launchPersisted(null, VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT, true);
    }

    @Test public void upgradeWalkieDenied() throws Exception {
        assertEquals(VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT,
                savedFragment());
        assertPermission(false);
        launchPersisted(null, -1, false);
    }

    @Test public void upgradeConversationRecoversToPairing() throws Exception {
        assertEquals(VoiceTranslationActivity.CONVERSATION_FRAGMENT,
                savedFragment());
        launchPersisted(null, VoiceTranslationActivity.PAIRING_FRAGMENT, false);
    }

    @Test public void conversationServiceSurvivesForegroundDeadline() throws Exception {
        Context context = InstrumentationRegistry.getTargetContext();
        assertPermission(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            assertEquals(PackageManager.PERMISSION_GRANTED,
                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT));
        }
        assertTrue(PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putInt(VoiceTranslationActivity.PREF_FRAGMENT,
                        VoiceTranslationActivity.PAIRING_FRAGMENT).commit());
        VoiceTranslationActivity activity = startActivity(context);
        try {
            ContextCompat.startForegroundService(context,
                    new Intent(context, ConversationService.class)
                            .putExtra("notification", notification(context)));
            ActivityManager.RunningServiceInfo service = awaitService(context,
                    ConversationService.class, 10_000L);
            assertNotNull(service);
            SystemClock.sleep(FOREGROUND_HOLD_MILLIS);
            service = findService(context, ConversationService.class);
            assertNotNull(service);
            assertTrue(service.foreground);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                int expected = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                        | ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE;
                assertEquals(expected,
                        VoiceTranslationService.getLastObservedForegroundServiceTypes() & expected);
            }
        } finally {
            context.stopService(new Intent(context, ConversationService.class));
            finish(activity);
        }
        assertNoVoiceServices(context);
    }

    @Test public void cancelBeforeBindLeavesNoWalkieService() throws Exception {
        Context context = InstrumentationRegistry.getTargetContext();
        assertPermission(true);
        assertTrue(PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putInt(VoiceTranslationActivity.PREF_FRAGMENT,
                        VoiceTranslationActivity.PAIRING_FRAGMENT).commit());
        VoiceTranslationActivity activity = startActivity(context);
        AtomicReference<ServiceConnectionHandle> handle = new AtomicReference<>();
        AtomicInteger deliveries = new AtomicInteger();
        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                handle.set(activity.connectToWalkieTalkieService(
                        new VoiceTranslationService.VoiceTranslationServiceCallback() { },
                        new ServiceCommunicatorListener() {
                            @Override public void onServiceCommunicator(
                                    ServiceCommunicator communicator) {
                                deliveries.incrementAndGet();
                            }
                        }));
                handle.get().cancel();
                activity.setFragment(VoiceTranslationActivity.PAIRING_FRAGMENT);
            });
            assertNotNull(handle.get());
            SystemClock.sleep(FOREGROUND_HOLD_MILLIS);
            assertEquals(0, deliveries.get());
            assertNoVoiceServices(context);
        } finally {
            if (handle.get() != null) { handle.get().cancel(); }
            context.stopService(new Intent(context, WalkieTalkieService.class));
            finish(activity);
        }
        assertNoVoiceServices(context);
    }

    @Test public void walkieSurvivesBackgroundAndReturn() throws Exception {
        Context context = InstrumentationRegistry.getTargetContext();
        assertPermission(true);
        assertTrue(PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putInt(VoiceTranslationActivity.PREF_FRAGMENT,
                        VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT).commit());
        VoiceTranslationActivity activity = startActivity(context);
        try {
            assertNotNull(awaitService(context, WalkieTalkieService.class, 10_000L));
            InstrumentationRegistry.getInstrumentation().runOnMainSync(
                    () -> activity.moveTaskToBack(true));
            SystemClock.sleep(FOREGROUND_HOLD_MILLIS);
            ActivityManager.RunningServiceInfo info = findService(context,
                    WalkieTalkieService.class);
            assertNotNull(info);
            assertTrue(info.foreground);
            InstrumentationRegistry.getInstrumentation().getUiAutomation()
                    .executeShellCommand("am start -n " + context.getPackageName()
                            + "/" + VoiceTranslationActivity.class.getName()).close();
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            assertNotNull(findService(context, WalkieTalkieService.class));
        } finally {
            context.stopService(new Intent(context, WalkieTalkieService.class));
            finish(activity);
        }
        assertNoVoiceServices(context);
    }

    private static void launchPersisted(Integer seed, int expectedFragment,
                                        boolean expectWalkieService) throws Exception {
        Context context = InstrumentationRegistry.getTargetContext();
        if (seed != null) {
            assertTrue(PreferenceManager.getDefaultSharedPreferences(context).edit()
                    .putInt(VoiceTranslationActivity.PREF_FRAGMENT, seed).commit());
        }
        VoiceTranslationActivity activity = startActivity(context);
        try {
            if (expectedFragment >= 0) {
                assertEquals(expectedFragment, activity.getCurrentFragment());
            }
            if (expectWalkieService) {
                assertNotNull(awaitService(context, WalkieTalkieService.class, 10_000L));
            }
            SystemClock.sleep(FOREGROUND_HOLD_MILLIS);
            if (expectWalkieService) {
                ActivityManager.RunningServiceInfo info = findService(context,
                        WalkieTalkieService.class);
                assertNotNull(info);
                assertTrue(info.foreground);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                            VoiceTranslationService.getLastObservedForegroundServiceTypes()
                                    & ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
                }
            } else {
                assertNoVoiceServices(context);
            }
        } finally {
            context.stopService(new Intent(context, WalkieTalkieService.class));
            context.stopService(new Intent(context, ConversationService.class));
            finish(activity);
        }
        assertNoVoiceServices(context);
    }

    private static VoiceTranslationActivity startActivity(Context context) {
        android.app.Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        VoiceTranslationActivity activity = (VoiceTranslationActivity)
                instrumentation.startActivitySync(new Intent(context,
                        VoiceTranslationActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
        return activity;
    }

    private static void finish(VoiceTranslationActivity activity) {
        android.app.Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.runOnMainSync(activity::finish);
        instrumentation.waitForIdleSync();
        SystemClock.sleep(300L);
    }

    private static void assertPermission(boolean granted) {
        Context context = InstrumentationRegistry.getTargetContext();
        boolean actual = ContextCompat.checkSelfPermission(context,
                Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        assertEquals(granted, actual);
    }

    private static int savedFragment() {
        Context context = InstrumentationRegistry.getTargetContext();
        return PreferenceManager.getDefaultSharedPreferences(context).getInt(
                VoiceTranslationActivity.PREF_FRAGMENT, -1);
    }

    private static ActivityManager.RunningServiceInfo awaitService(Context context,
            Class<?> serviceClass, long timeoutMillis) {
        long end = SystemClock.elapsedRealtime() + timeoutMillis;
        ActivityManager.RunningServiceInfo info;
        while ((info = findService(context, serviceClass)) == null
                && SystemClock.elapsedRealtime() < end) {
            SystemClock.sleep(100L);
        }
        return info;
    }

    private static ActivityManager.RunningServiceInfo findService(Context context,
            Class<?> serviceClass) {
        ActivityManager manager = (ActivityManager)
                context.getSystemService(Context.ACTIVITY_SERVICE);
        List<ActivityManager.RunningServiceInfo> services = manager.getRunningServices(100);
        for (ActivityManager.RunningServiceInfo info : services) {
            if (serviceClass.getName().equals(info.service.getClassName())) {
                return info;
            }
        }
        return null;
    }

    private static void assertNoVoiceServices(Context context) {
        assertNull(findService(context, WalkieTalkieService.class));
        assertNull(findService(context, ConversationService.class));
    }

    private static Notification notification(Context context) {
        String channelId = "voice_qualification";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = (NotificationManager)
                    context.getSystemService(Context.NOTIFICATION_SERVICE);
            manager.createNotificationChannel(new NotificationChannel(channelId,
                    channelId, NotificationManager.IMPORTANCE_LOW));
        }
        return new NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Voice qualification")
                .setOngoing(true).build();
    }
}
