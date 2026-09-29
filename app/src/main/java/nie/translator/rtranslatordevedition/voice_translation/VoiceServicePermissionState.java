package nie.translator.rtranslatordevedition.voice_translation;

/**
 * Runtime-neutral owner for one microphone-permission continuation.
 * The Activity persists the primitive snapshot; Fragments never own request state.
 */
final class VoiceServicePermissionState {
    static final int MODE_NONE = -1;

    enum Action {
        PROCEED,
        LAUNCH,
        WAIT
    }

    static final class Decision {
        final Action action;
        final int token;

        Decision(Action action, int token) {
            this.action = action;
            this.token = token;
        }
    }

    static final class Result {
        final int mode;
        final int token;
        final boolean granted;

        Result(int mode, int token, boolean granted) {
            this.mode = mode;
            this.token = token;
            this.granted = granted;
        }
    }

    private int nextToken;
    private int pendingMode;
    private int pendingToken;
    private int grantedMode;
    private int grantedToken;

    VoiceServicePermissionState() {
        this(1, MODE_NONE, 0, MODE_NONE, 0);
    }

    VoiceServicePermissionState(int nextToken, int pendingMode, int pendingToken,
                                int grantedMode, int grantedToken) {
        this.nextToken = Math.max(1, nextToken);
        this.pendingMode = isVoiceMode(pendingMode) ? pendingMode : MODE_NONE;
        this.pendingToken = this.pendingMode == MODE_NONE ? 0 : Math.max(1, pendingToken);
        this.grantedMode = isVoiceMode(grantedMode) ? grantedMode : MODE_NONE;
        this.grantedToken = this.grantedMode == MODE_NONE ? 0 : Math.max(1, grantedToken);
    }

    synchronized Decision request(int mode, boolean permissionGranted) {
        requireVoiceMode(mode);
        if (grantedMode == mode) {
            int token = grantedToken;
            clearGranted();
            return new Decision(Action.PROCEED, token);
        }
        if (pendingMode != MODE_NONE) {
            return new Decision(Action.WAIT, pendingToken);
        }
        if (permissionGranted) {
            return new Decision(Action.PROCEED, 0);
        }
        pendingMode = mode;
        pendingToken = nextToken++;
        return new Decision(Action.LAUNCH, pendingToken);
    }

    synchronized Result complete(boolean granted) {
        if (pendingMode == MODE_NONE) {
            return null;
        }
        Result result = new Result(pendingMode, pendingToken, granted);
        pendingMode = MODE_NONE;
        pendingToken = 0;
        if (granted) {
            grantedMode = result.mode;
            grantedToken = result.token;
        } else {
            clearGranted();
        }
        return result;
    }

    synchronized boolean consumeGranted(int mode, int token) {
        if (grantedMode != mode || grantedToken != token) {
            return false;
        }
        clearGranted();
        return true;
    }

    synchronized void retainOnlyMode(int mode) {
        if (pendingMode != mode) {
            pendingMode = MODE_NONE;
            pendingToken = 0;
        }
        if (grantedMode != mode) {
            clearGranted();
        }
    }

    synchronized void clear() {
        pendingMode = MODE_NONE;
        pendingToken = 0;
        clearGranted();
    }

    synchronized int getNextToken() { return nextToken; }
    synchronized int getPendingMode() { return pendingMode; }
    synchronized int getPendingToken() { return pendingToken; }
    synchronized int getGrantedMode() { return grantedMode; }
    synchronized int getGrantedToken() { return grantedToken; }

    private void clearGranted() {
        grantedMode = MODE_NONE;
        grantedToken = 0;
    }

    private static boolean isVoiceMode(int mode) {
        return mode == VoiceTranslationActivity.CONVERSATION_FRAGMENT
                || mode == VoiceTranslationActivity.WALKIE_TALKIE_FRAGMENT;
    }

    private static void requireVoiceMode(int mode) {
        if (!isVoiceMode(mode)) {
            throw new IllegalArgumentException("Not a voice mode");
        }
    }
}
