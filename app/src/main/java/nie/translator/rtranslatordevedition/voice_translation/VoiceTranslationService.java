/*
 * Copyright 2016 Luca Martino.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copyFile of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package nie.translator.rtranslatordevedition.voice_translation;

import android.Manifest;
import android.app.Notification;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import androidx.annotation.Nullable;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import nie.translator.rtranslatordevedition.GeneralService;
import nie.translator.rtranslatordevedition.Global;
import nie.translator.rtranslatordevedition.diagnostics.AppDiagnostics;
import nie.translator.rtranslatordevedition.diagnostics.DiagnosticEvent;
import nie.translator.rtranslatordevedition.tools.CustomLocale;
import nie.translator.rtranslatordevedition.tools.ErrorCodes;
import nie.translator.rtranslatordevedition.tools.TTS;
import nie.translator.rtranslatordevedition.tools.Tools;
import nie.translator.rtranslatordevedition.tools.gui.messages.GuiMessage;
import nie.translator.rtranslatordevedition.tools.services_communication.ServiceCallback;
import nie.translator.rtranslatordevedition.tools.services_communication.ServiceCommunicator;
import nie.translator.rtranslatordevedition.voice_translation.engines.SpeechOutputEngine;
import nie.translator.rtranslatordevedition.voice_translation.engines.legacy.AndroidSpeechOutputEngine;
import nie.translator.rtranslatordevedition.voice_translation.cloud_apis.voice.RecognizerListener;


public abstract class VoiceTranslationService extends GeneralService {
    static final String EXTRA_TEST_INITIALIZATION_DELAY_MILLIS =
            "vp.test.voiceInitializationDelayMillis";
    static final String EXTRA_TEST_FAIL_INITIALIZATION =
            "vp.test.voiceInitializationFailure";
    private static final int MAX_PENDING_CLIENT_MESSAGES = 32;
    private static final int MAX_ATTRIBUTE_MESSAGES = 200;
    private static volatile int lastObservedForegroundServiceTypes;
    private static volatile boolean lastObservedServiceReady;
    // commands
    public static final int GET_ATTRIBUTES = 6;
    public static final int START_MIC = 0;
    public static final int STOP_MIC = 1;
    public static final int START_SOUND = 2;
    public static final int STOP_SOUND = 3;
    public static final int SET_EDIT_TEXT_OPEN = 7;
    public static final int RECEIVE_TEXT = 4;
    // callbacks
    public static final int ON_ATTRIBUTES = 5;
    public static final int ON_VOICE_STARTED = 0;
    public static final int ON_VOICE_ENDED = 1;
    public static final int ON_MESSAGE = 2;
    public static final int ON_CONNECTED_BLUETOOTH_HEADSET = 15;
    public static final int ON_DISCONNECTED_BLUETOOTH_HEADSET = 16;
    public static final int ON_STOPPED = 6;

    // permissions
    public static final int REQUEST_CODE_REQUIRED_PERMISSIONS = 3;
    public static final String[] REQUIRED_PERMISSIONS = new String[]{
            Manifest.permission.RECORD_AUDIO,
    };

    // errors
    public static final int MISSING_MIC_PERMISSION = 400;
    public static final int MISSING_NEARBY_PERMISSION = 401;

    // objects
    Notification notification;
    protected Handler clientHandler;
    private Handler transportHandler;
    private Handler bootstrapHandler;
    private UtteranceProgressListener ttsListener;
    protected TTS tts;
    private SpeechOutputEngine speechOutput;

    // variables
    private ArrayList<GuiMessage> messages = new ArrayList<>(); // messages exchanged since the beginning of the service
    private final Object messageLock = new Object();
    private long messageRevision;
    // A mode starts idle. Only START_MIC is allowed to arm a bounded capture turn.
    private boolean isMicMute = true;
    private boolean micTurnActive;
    private boolean isAudioMute = false;
    private boolean isEditTextOpen = false;
    private int utterancesCurrentlySpeaking = 0;
    private final Object mLock = new Object();
    private final VoiceServiceBootstrapState bootstrapState = new VoiceServiceBootstrapState();
    private boolean foregroundStarted;
    private boolean resourcesCleaned;
    private Thread bootstrapWorker;
    private final ArrayDeque<Message> pendingClientMessages = new ArrayDeque<>();


    @Override
    public void onCreate() {
        super.onCreate();
    }

    /** Runs only after the foreground contract is active. */
    protected abstract void initializeAfterPromotion(Intent intent);

    /** Handles a later start intent without repeating expensive initialization. */
    protected void onReadyStartCommand(Intent intent) {
    }

    /** Reverse-order, null-safe cleanup for resources owned by a concrete mode. */
    protected abstract void cleanupAfterPromotion();

    private void initializeBaseResources() {
        ttsListener = new UtteranceProgressListener() {
            @Override
            public void onStart(String s) {
            }

            @Override
            public void onDone(String s) {
                synchronized (mLock) {
                    if (utterancesCurrentlySpeaking > 0) {
                        utterancesCurrentlySpeaking--;
                    }
                }
            }

            @Override
            public void onError(String s) {
            }
        };

        initializeTTS();
        speechOutput = new AndroidSpeechOutputEngine(tts, this);
    }

    private void initializeTTS() {
        tts = new TTS(this, new TTS.InitListener() {  // tts initialization (to be improved, automatic package installation)
            @Override
            public void onInit() {
                TTS current = tts;
                if (current != null && !bootstrapState.isStoppingOrClosed()) {
                    current.setOnUtteranceProgressListener(ttsListener);
                }
            }

            @Override
            public void onError(int reason) {
                if (bootstrapState.isStoppingOrClosed()) {
                    return;
                }
                notifyError(new int[]{reason}, -1);
                isAudioMute = true;
            }
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            AppDiagnostics.recordEvent(getDiagnosticMode(),
                    DiagnosticEvent.Stage.SERVICE_START_REQUESTED,
                    DiagnosticEvent.Operation.PROMOTE_SERVICE,
                    DiagnosticEvent.ErrorCategory.INVALID_STATE);
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        if (bootstrapState.isStoppingOrClosed()) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        if (notification == null) {
            notification = intent.getParcelableExtra("notification");
        }
        if (!foregroundStarted) {
            if (!promoteToForeground() || !bootstrapState.markPromoted()) {
                failBootstrap(startId, null);
                return START_NOT_STICKY;
            }
        }
        if (bootstrapState.beginInitialization()) {
            lastObservedServiceReady = false;
            try {
                prepareBootstrapTransport();
                scheduleInitialization(intent, startId);
            } catch (RuntimeException error) {
                failBootstrap(startId, error);
            }
        } else if (bootstrapState.isReady()) {
            try {
                onReadyStartCommand(intent);
            } catch (RuntimeException error) {
                failBootstrap(startId, error);
            }
        }
        return START_NOT_STICKY;
    }

    private void prepareBootstrapTransport() {
        bootstrapHandler = new Handler(Looper.getMainLooper());
        transportHandler = new Handler(Looper.getMainLooper(), new Handler.Callback() {
            @Override public boolean handleMessage(Message message) {
                Handler target;
                synchronized (mLock) {
                    if (bootstrapState.isStoppingOrClosed()) { return true; }
                    target = bootstrapState.isReady() ? clientHandler : null;
                    if (target == null) {
                        if (pendingClientMessages.size() >= MAX_PENDING_CLIENT_MESSAGES) {
                            pendingClientMessages.removeFirst();
                        }
                        pendingClientMessages.addLast(Message.obtain(message));
                        return true;
                    }
                }
                target.sendMessage(Message.obtain(message));
                return true;
            }
        });
    }

    private void scheduleInitialization(final Intent intent, final int startId) {
        final long delayMillis = getDebugInitializationDelay(intent);
        final boolean failForTest = isDebuggable()
                && intent.getBooleanExtra(EXTRA_TEST_FAIL_INITIALIZATION, false);
        bootstrapWorker = new Thread(new Runnable() {
            @Override public void run() {
                if (delayMillis > 0L) {
                    try {
                        Thread.sleep(delayMillis);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                Handler handler = bootstrapHandler;
                if (handler != null) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            completeInitialization(intent, startId, failForTest);
                        }
                    });
                }
            }
        }, "voice-service-bootstrap");
        bootstrapWorker.start();
    }

    private void completeInitialization(Intent intent, int startId, boolean failForTest) {
        if (bootstrapState.get() != VoiceServiceBootstrapState.State.INITIALIZING) {
            return;
        }
        try {
            if (failForTest) {
                throw new IllegalStateException("debug bootstrap failure");
            }
            initializeBaseResources();
            initializeAfterPromotion(intent);
            if (!bootstrapState.markReady()) {
                failBootstrap(startId, null);
                return;
            }
            lastObservedServiceReady = true;
            drainPendingClientMessages();
        } catch (RuntimeException error) {
            failBootstrap(startId, error);
        }
    }

    private void drainPendingClientMessages() {
        while (true) {
            Message message;
            Handler target;
            synchronized (mLock) {
                if (!bootstrapState.isReady() || clientHandler == null
                        || pendingClientMessages.isEmpty()) {
                    return;
                }
                target = clientHandler;
                message = pendingClientMessages.removeFirst();
            }
            target.sendMessage(message);
        }
    }

    private long getDebugInitializationDelay(Intent intent) {
        if (!isDebuggable()) { return 0L; }
        return Math.max(0L, Math.min(7000L,
                intent.getLongExtra(EXTRA_TEST_INITIALIZATION_DELAY_MILLIS, 0L)));
    }

    private boolean isDebuggable() {
        return (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }

    private void failBootstrap(int startId, @Nullable RuntimeException error) {
        if (error != null) {
            AppDiagnostics.recordFailure(getDiagnosticMode(),
                    DiagnosticEvent.Stage.SERVICE_START_REQUESTED,
                    DiagnosticEvent.Operation.PROMOTE_SERVICE, error);
        }
        VoiceTranslationActivity.persistFragmentPreference(
                this, VoiceTranslationActivity.PAIRING_FRAGMENT);
        cleanupResources();
        stopSelf(startId);
    }

    protected boolean isAudioMute() {
        return isAudioMute;
    }

    // voice recorder

    public void startVoiceRecorder() {
        if (!Tools.hasPermissions(this, REQUIRED_PERMISSIONS)) {
            notifyError(new int[]{MISSING_MIC_PERMISSION}, -1);
        } else if (!isMicMute) {
            synchronized (mLock) { micTurnActive = true; }
            startOnDeviceTurn();
        }
    }

    public void stopVoiceRecorder() {
        cancelOnDeviceTurn();
        finishOnDeviceTurn();
    }

    protected abstract void startOnDeviceTurn();
    protected abstract void cancelOnDeviceTurn();

    /** Completes one bounded turn exactly once and exposes the idle state to a reattached UI. */
    protected final void finishOnDeviceTurn() {
        boolean notify;
        synchronized (mLock) {
            notify = micTurnActive;
            micTurnActive = false;
            isMicMute = true;
        }
        if (notify) { notifyVoiceEnd(); }
    }

    // tts

    public synchronized void speak(String result, CustomLocale language) {
        synchronized (mLock) {
            if (bootstrapState.isReady() && tts != null && speechOutput != null
                    && tts.isActive() && !isAudioMute) {
                if (shouldStopMicDuringTTS()) {
                    stopVoiceRecorder();
                }
                speechOutput.setLanguage(language, new SpeechOutputEngine.ResultCallback() {
                    @Override public void onSuccess() { queueSpeech(result); }
                    @Override public void onFailure(nie.translator.rtranslatordevedition.voice_translation.engines.EngineError error) { notifyEngineError(error); }
                });
            }
        }
    }

    protected boolean shouldStopMicDuringTTS() {
        return true;
    }

    protected boolean isBluetoothHeadsetConnected() {
        return false;
    }

    private void queueSpeech(String result) {
        speechOutput.speak(result, SpeechOutputEngine.QueueMode.ADD, new SpeechOutputEngine.ResultCallback() {
            @Override public void onSuccess() { synchronized (mLock) { utterancesCurrentlySpeaking++; } }
            @Override public void onFailure(nie.translator.rtranslatordevedition.voice_translation.engines.EngineError error) { notifyEngineError(error); }
        });
    }

    protected void notifyEngineError(nie.translator.rtranslatordevedition.voice_translation.engines.EngineError error) {
        notifyEngineError(error, nie.translator.rtranslatordevedition.voice_translation.engines.EngineServiceErrorMapper.OperationKind.SPEECH_RECOGNITION);
    }

    protected void notifyEngineError(nie.translator.rtranslatordevedition.voice_translation.engines.EngineError error,
                                     nie.translator.rtranslatordevedition.voice_translation.engines.EngineServiceErrorMapper.OperationKind kind) {
        if (!nie.translator.rtranslatordevedition.voice_translation.engines.EngineServiceErrorMapper.isSilent(error)) {
            int code = nie.translator.rtranslatordevedition.voice_translation.engines.EngineServiceErrorMapper.map(error, kind);
            if (kind == nie.translator.rtranslatordevedition.voice_translation.engines.EngineServiceErrorMapper.OperationKind.TRANSLATION
                    || kind == nie.translator.rtranslatordevedition.voice_translation.engines.EngineServiceErrorMapper.OperationKind.LANGUAGE_DETECTION) {
                notifyRecoverableEngineError(code);
            } else {
                notifyError(new int[] { code }, -1L);
            }
        }
    }

    /** Delivers a lane-local recoverable failure without cancelling an unrelated microphone turn. */
    protected final void notifyRecoverableEngineError(int code) {
        super.notifyError(new int[] { code }, -1L);
    }

    protected SpeechOutputEngine getSpeechOutputEngine() { return speechOutput; }

    // other

    @Override
    public final synchronized void onDestroy() {
        cleanupResources();
        bootstrapState.markClosed();
        super.onDestroy();
    }

    private void cleanupResources() {
        synchronized (mLock) {
            if (resourcesCleaned) {
                return;
            }
            resourcesCleaned = true;
        }
        bootstrapState.beginStopping();
        lastObservedServiceReady = false;
        Thread worker = bootstrapWorker;
        bootstrapWorker = null;
        if (worker != null) { worker.interrupt(); }
        Handler handler = bootstrapHandler;
        if (handler != null) { handler.removeCallbacksAndMessages(null); }
        bootstrapHandler = null;
        synchronized (mLock) { pendingClientMessages.clear(); }
        try {
            stopVoiceRecorder();
        } catch (RuntimeException ignored) {
            // Continue reverse cleanup; diagnostics never include exception text.
        }
        try {
            cleanupAfterPromotion();
        } catch (RuntimeException ignored) {
            // A mode cleanup failure must not strand the foreground notification.
        }
        if (speechOutput != null) {
            try {
                speechOutput.close();
            } catch (RuntimeException ignored) {
                // Continue teardown.
            }
            speechOutput = null;
        }
        try {
            removeForegroundNotification();
        } catch (RuntimeException ignored) {
            foregroundStarted = false;
        }
        bootstrapState.markClosed();
    }

    // communication

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        if (bootstrapState.isStoppingOrClosed() || transportHandler == null) {
            return null;
        }
        return new Messenger(transportHandler).getBinder();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        return true;
    }

    protected int getForegroundServiceTypes() {
        return ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
    }

    protected boolean requiresBluetoothConnectForForeground() {
        return false;
    }

    private boolean promoteToForeground() {
        if (foregroundStarted) {
            return true;
        }
        if (notification == null) {
            AppDiagnostics.recordEvent(getDiagnosticMode(),
                    DiagnosticEvent.Stage.FOREGROUND_PROMOTION,
                    DiagnosticEvent.Operation.PROMOTE_SERVICE,
                    DiagnosticEvent.ErrorCategory.INVALID_STATE);
            return false;
        }
        if (!Tools.hasPermissions(this, Manifest.permission.RECORD_AUDIO)) {
            AppDiagnostics.recordEvent(getDiagnosticMode(),
                    DiagnosticEvent.Stage.FOREGROUND_PROMOTION,
                    DiagnosticEvent.Operation.PROMOTE_SERVICE,
                    DiagnosticEvent.ErrorCategory.PERMISSION);
            notifyError(new int[]{MISSING_MIC_PERMISSION}, -1);
            return false;
        }
        if (requiresBluetoothConnectForForeground()
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && !Tools.hasPermissions(this, Manifest.permission.BLUETOOTH_CONNECT)) {
            AppDiagnostics.recordEvent(getDiagnosticMode(),
                    DiagnosticEvent.Stage.FOREGROUND_PROMOTION,
                    DiagnosticEvent.Operation.PROMOTE_SERVICE,
                    DiagnosticEvent.ErrorCategory.PERMISSION);
            notifyError(new int[]{MISSING_NEARBY_PERMISSION}, -1);
            return false;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(11, notification, getForegroundServiceTypes());
                lastObservedForegroundServiceTypes = getForegroundServiceType();
            } else {
                startForeground(11, notification);
                lastObservedForegroundServiceTypes = 0;
            }
            foregroundStarted = true;
            AppDiagnostics.recordEvent(getDiagnosticMode(),
                    DiagnosticEvent.Stage.FOREGROUND_ACTIVE,
                    DiagnosticEvent.Operation.PROMOTE_SERVICE,
                    DiagnosticEvent.ErrorCategory.NONE);
            return true;
        } catch (RuntimeException error) {
            AppDiagnostics.recordFailure(getDiagnosticMode(),
                    DiagnosticEvent.Stage.FOREGROUND_PROMOTION,
                    DiagnosticEvent.Operation.PROMOTE_SERVICE, error);
            notifyError(new int[]{ErrorCodes.ERROR}, -1);
            return false;
        }
    }

    private DiagnosticEvent.Mode getDiagnosticMode() {
        return requiresBluetoothConnectForForeground()
                ? DiagnosticEvent.Mode.CONVERSATION
                : DiagnosticEvent.Mode.WALKIE_TALKIE;
    }

    static int getLastObservedForegroundServiceTypes() {
        return lastObservedForegroundServiceTypes;
    }

    static boolean wasLastObservedServiceReady() {
        return lastObservedServiceReady;
    }

    private void removeForegroundNotification() {
        if (!foregroundStarted) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(Service.STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
        foregroundStarted = false;
    }

    @Override
    public void onRebind(Intent intent) {
        super.onRebind(intent);
    }

    protected boolean executeCommand(int command, Bundle data) {
        if (!bootstrapState.isReady()) {
            return false;
        }
        if (!super.executeCommand(command, data)) {
            switch (command) {
                case START_MIC:
                    isMicMute = false;
                    startVoiceRecorder();
                    return true;
                case STOP_MIC:
                    if (data.getBoolean("permanent")) {
                        isMicMute = true;
                    }
                    stopVoiceRecorder();
                    return true;
                case START_SOUND:
                    isAudioMute = false;
                    return true;
                case STOP_SOUND:
                    isAudioMute = true;
                    if (utterancesCurrentlySpeaking > 0) {
                        utterancesCurrentlySpeaking = 0;
                        if (speechOutput != null) {
                            speechOutput.stop();
                        }
                        if (ttsListener != null) {
                            ttsListener.onDone("");
                        }
                    }
                    return true;
                case SET_EDIT_TEXT_OPEN:
                    isEditTextOpen = data.getBoolean("value");
                    return true;
                case GET_ATTRIBUTES:
                    Bundle bundle = new Bundle();
                    bundle.putInt("callback", ON_ATTRIBUTES);
                    bundle.putInt("requestId", data.getInt("requestId"));
                    synchronized (messageLock) {
                        int first = Math.max(0, messages.size() - MAX_ATTRIBUTE_MESSAGES);
                        bundle.putParcelableArrayList("messages", new ArrayList<>(
                                messages.subList(first, messages.size())));
                        bundle.putLong("messageRevision", messageRevision);
                    }
                    bundle.putBoolean("isMicMute", isMicMute);
                    bundle.putBoolean("isAudioMute", isAudioMute);
                    bundle.putBoolean("isEditTextOpen", isEditTextOpen);
                    bundle.putBoolean("isBluetoothHeadsetConnected", isBluetoothHeadsetConnected());
                    super.notifyToClient(bundle);
                    return true;
            }
            return false;
        }
        return true;
    }

    public void notifyMessage(GuiMessage message) {
        if (message == null) {
            return;
        }
        synchronized (messageLock) {
            if (message.isFinal()) {
                messages.add(message);
            }
            long revision = ++messageRevision;
            Bundle bundle = new Bundle();
            bundle.putInt("callback", ON_MESSAGE);
            bundle.putParcelable("message", message);
            bundle.putLong("messageRevision", revision);
            super.notifyToClient(bundle);
        }
    }

    protected void notifyVoiceStart() {
        Bundle bundle = new Bundle();
        bundle.clear();
        bundle.putInt("callback", ON_VOICE_STARTED);
        super.notifyToClient(bundle);
    }

    protected void notifyVoiceEnd() {
        Bundle bundle = new Bundle();
        bundle.clear();
        bundle.putInt("callback", ON_VOICE_ENDED);
        super.notifyToClient(bundle);
    }

    public void notifyError(int[] reasons, long value) {
        super.notifyError(reasons, value);
        stopVoiceRecorder();
    }

    // connection with clients
    public static abstract class VoiceTranslationServiceCommunicator extends ServiceCommunicator {
        private ArrayList<VoiceTranslationServiceCallback> clientCallbacks = new ArrayList<>();
        private final LinkedHashMap<Integer, AttributesListener> attributesListeners =
                new LinkedHashMap<>();
        private int nextAttributesRequestId;

        protected VoiceTranslationServiceCommunicator(int id) {
            super(id);
        }

        protected boolean executeCallback(int callback, Bundle data) {
            if (callback != -1) {
                switch (callback) {
                    case ON_ATTRIBUTES: {
                        AttributesListener listener = attributesListeners.remove(data.getInt("requestId"));
                        if (listener == null) {
                            return true;
                        }
                        ArrayList<GuiMessage> messages = data.getParcelableArrayList("messages");
                        long revision = data.getLong("messageRevision");
                        boolean isMicMute = data.getBoolean("isMicMute");
                        boolean isAudioMute = data.getBoolean("isAudioMute");
                        boolean isEditTextOpen = data.getBoolean("isEditTextOpen");
                        boolean isBluetoothHeadsetConnected = data.getBoolean("isBluetoothHeadsetConnected");
                        listener.onSuccess(messages, revision, isMicMute, isAudioMute,
                                isEditTextOpen, isBluetoothHeadsetConnected);
                        return true;
                    }
                    case ON_VOICE_STARTED: {
                        for (int i = 0; i < clientCallbacks.size(); i++) {
                            clientCallbacks.get(i).onVoiceStarted();
                        }
                        return true;
                    }
                    case ON_VOICE_ENDED: {
                        for (int i = 0; i < clientCallbacks.size(); i++) {
                            clientCallbacks.get(i).onVoiceEnded();
                        }
                        return true;
                    }
                    case ON_MESSAGE: {
                        GuiMessage message = data.getParcelable("message");
                        long revision = data.getLong("messageRevision");
                        for (int i = 0; i < clientCallbacks.size(); i++) {
                            clientCallbacks.get(i).onMessage(message, revision);
                        }
                        return true;
                    }
                    case ON_CONNECTED_BLUETOOTH_HEADSET: {
                        for (int i = 0; i < clientCallbacks.size(); i++) {
                            clientCallbacks.get(i).onBluetoothHeadsetConnected();
                        }
                        return true;
                    }
                    case ON_DISCONNECTED_BLUETOOTH_HEADSET: {
                        for (int i = 0; i < clientCallbacks.size(); i++) {
                            clientCallbacks.get(i).onBluetoothHeadsetDisconnected();
                        }
                        return true;
                    }
                    case ON_ERROR: {
                        int[] reasons = data.getIntArray("reasons");
                        long value = data.getLong("value");
                        for (int i = 0; i < clientCallbacks.size(); i++) {
                            clientCallbacks.get(i).onError(reasons, value);
                        }
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        public void initializeCommunication(Messenger serviceMessenger) {
            super.initializeCommunication(serviceMessenger);
            // we send our serviceMessenger which the service will use to communicate with us
            Bundle bundle = new Bundle();
            bundle.putInt("command", INITIALIZE_COMMUNICATION);
            bundle.putParcelable("messenger", new Messenger(serviceHandler));
            super.sendToService(bundle);
        }

        @Override
        public void stopCommunication() {
            attributesListeners.clear();
            clientCallbacks.clear();
            if (serviceHandler != null) {
                serviceHandler.removeCallbacksAndMessages(null);
            }
            super.stopCommunication();
        }

        // commands

        public AttributesRequest getAttributes(AttributesListener responseListener) {
            final int requestId = ++nextAttributesRequestId;
            attributesListeners.put(requestId, responseListener);
            Bundle bundle = new Bundle();
            bundle.putInt("command", GET_ATTRIBUTES);
            bundle.putInt("requestId", requestId);
            super.sendToService(bundle);
            return new AttributesRequest() {
                @Override public void cancel() {
                    attributesListeners.remove(requestId);
                }
            };
        }

        public void startMic() {
            Bundle bundle = new Bundle();
            bundle.putInt("command", START_MIC);
            super.sendToService(bundle);
        }

        public void stopMic(boolean permanent) {  //permanent=true se l' ha settato l' utente anzichè essere un automatismo
            Bundle bundle = new Bundle();
            bundle.putInt("command", STOP_MIC);
            bundle.putBoolean("permanent", permanent);
            super.sendToService(bundle);
        }

        public void startSound() {
            Bundle bundle = new Bundle();
            bundle.putInt("command", START_SOUND);
            super.sendToService(bundle);
        }

        public void stopSound() {
            Bundle bundle = new Bundle();
            bundle.putInt("command", STOP_SOUND);
            super.sendToService(bundle);
        }

        public void setEditTextOpen(boolean editTextOpen) {
            Bundle bundle = new Bundle();
            bundle.putInt("command", SET_EDIT_TEXT_OPEN);
            bundle.putBoolean("value", editTextOpen);
            super.sendToService(bundle);
        }

        public void receiveText(String text) {
            Bundle bundle = new Bundle();
            bundle.putInt("command", RECEIVE_TEXT);
            bundle.putString("text", text);
            super.sendToService(bundle);
        }

        public void addCallback(ServiceCallback callback) {
            clientCallbacks.add((VoiceTranslationServiceCallback) callback);
        }

        public int removeCallback(ServiceCallback callback) {
            clientCallbacks.remove(callback);
            return clientCallbacks.size();
        }
    }

    public static abstract class VoiceTranslationServiceCallback extends ServiceCallback {
        public void onVoiceStarted() {
        }

        public void onVoiceEnded() {
        }

        public void onMessage(GuiMessage message) {
        }

        public void onMessage(GuiMessage message, long revision) {
            onMessage(message);
        }

        public void onBluetoothHeadsetConnected() {
        }

        public void onBluetoothHeadsetDisconnected() {
        }
    }

    public interface AttributesListener {
        void onSuccess(ArrayList<GuiMessage> messages, long revision, boolean isMicMute,
                       boolean isAudioMute, boolean isEditTextOpen,
                       boolean isBluetoothHeadsetConnected);
    }

    public interface AttributesRequest {
        void cancel();
    }

    protected abstract class VoiceTranslationServiceRecognizerListener implements RecognizerListener {
        @Override
        public void onError(int[] reasons, long value) {
            notifyError(reasons, value);
        }
    }
}
