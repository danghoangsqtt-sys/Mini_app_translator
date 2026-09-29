package nie.translator.rtranslatordevedition.voice_translation;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

public class PromotionFirstVoiceServiceSourceTest {
    @Test
    public void serviceOnCreateDoesNotConstructModeResources() throws Exception {
        String base = read("voice_translation/VoiceTranslationService.java");
        String conversation = read("voice_translation/_conversation_mode/_conversation/ConversationService.java");
        String walkie = read("voice_translation/_walkie_talkie_mode/_walkie_talkie/WalkieTalkieService.java");

        int onCreate = base.indexOf("public void onCreate()");
        int onCreateEnd = base.indexOf("}", onCreate);
        String body = base.substring(onCreate, onCreateEnd);
        assertFalse(body.contains("initializeTTS"));
        assertFalse(conversation.contains("public void onCreate()"));
        assertFalse(walkie.contains("public void onCreate()"));
        assertTrue(conversation.contains("protected void initializeAfterPromotion(Intent intent)"));
        assertTrue(walkie.contains("protected void initializeAfterPromotion(Intent intent)"));
    }

    @Test
    public void promotionPrecedesAsyncInitializationAndTransportIsBounded() throws Exception {
        String base = read("voice_translation/VoiceTranslationService.java");
        int start = base.indexOf("public int onStartCommand");
        int promote = base.indexOf("promoteToForeground()", start);
        int transport = base.indexOf("prepareBootstrapTransport()", promote);
        int schedule = base.indexOf("scheduleInitialization(intent, startId)", transport);

        assertTrue(promote > start);
        assertTrue(transport > promote);
        assertTrue(schedule > transport);
        assertTrue(base.contains("MAX_PENDING_CLIENT_MESSAGES = 32"));
        assertTrue(base.contains("worker.interrupt()"));
    }

    @Test
    public void activityOwnsPermissionResultAndFragmentOwnsNoTransientFlag() throws Exception {
        String activity = read("voice_translation/VoiceTranslationActivity.java");
        String fragment = read("voice_translation/VoiceTranslationFragment.java");

        assertTrue(activity.contains("registerForActivityResult("));
        assertTrue(activity.contains("restoreVoicePermissionState(savedInstanceState)"));
        assertTrue(activity.contains("STATE_PERMISSION_PENDING_TOKEN"));
        assertTrue(activity.contains("handleVoicePermissionDenied"));
        assertFalse(fragment.contains("waitingForServicePermission"));
        assertFalse(fragment.contains("onRequestPermissionsResult"));
        assertFalse(fragment.contains("requestPermissions("));
    }

    @Test
    public void cancellationBeforeReadyStopsTheStartedService() throws Exception {
        String activity = read("voice_translation/VoiceTranslationActivity.java");
        String fragment = read("voice_translation/VoiceTranslationFragment.java");

        assertTrue(activity.contains("!cancelled.wasServiceReady()"));
        assertTrue(fragment.contains("serviceConnectionHandle.markServiceReady()"));
    }

    private static String read(String relativePath) throws Exception {
        File file = new File("src/main/java/nie/translator/rtranslatordevedition/" + relativePath);
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }
}
