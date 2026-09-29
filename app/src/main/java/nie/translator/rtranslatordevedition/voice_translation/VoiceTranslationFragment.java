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

import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSmoothScroller;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;
import nie.translator.rtranslatordevedition.Global;
import nie.translator.rtranslatordevedition.R;
import nie.translator.rtranslatordevedition.api_management.ApiManagementActivity;
import nie.translator.rtranslatordevedition.tools.ErrorCodes;
import nie.translator.rtranslatordevedition.tools.ServiceConnectionHandle;
import nie.translator.rtranslatordevedition.tools.gui.ButtonKeyboard;
import nie.translator.rtranslatordevedition.tools.gui.ButtonMic;
import nie.translator.rtranslatordevedition.tools.gui.ButtonSound;
import nie.translator.rtranslatordevedition.tools.gui.DeactivableButton;
import nie.translator.rtranslatordevedition.tools.gui.MicrophoneComunicable;
import nie.translator.rtranslatordevedition.tools.gui.messages.GuiMessage;
import nie.translator.rtranslatordevedition.tools.gui.messages.MessagesAdapter;

public abstract class VoiceTranslationFragment extends Fragment implements MicrophoneComunicable {
    //gui
    private boolean isEditTextOpen = false;
    private boolean isInputActive = true;
    protected VoiceTranslationActivity activity;
    protected Global global;
    private ButtonKeyboard keyboard;
    protected ButtonMic microphone;
    protected TextView description;
    private ButtonSound sound;
    private EditText editText;
    private MessagesAdapter mAdapter;
    private RecyclerView mRecyclerView;
    private RecyclerView.SmoothScroller smoothScroller;
    private View.OnClickListener micClickListener;
    //connection
    protected VoiceTranslationService.VoiceTranslationServiceCommunicator voiceTranslationServiceCommunicator;
    protected VoiceTranslationService.VoiceTranslationServiceCallback voiceTranslationServiceCallback;
    protected ServiceConnectionHandle serviceConnectionHandle;
    private VoiceTranslationService.AttributesRequest attributesRequest;
    private VoiceMessageSnapshotGate<GuiMessage> messageGate;
    private long connectionGeneration;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        mRecyclerView = view.findViewById(R.id.recycler_view);
        description = view.findViewById(R.id.description);
        keyboard = view.findViewById(R.id.buttonKeyboard);
        microphone = view.findViewById(R.id.buttonMic);
        sound = view.findViewById(R.id.buttonSound);
        editText = view.findViewById(R.id.editText);
        mAdapter = createMessagesAdapter(new ArrayList<GuiMessage>());
        mRecyclerView.setAdapter(mAdapter);
        microphone.setFragment(this);
        microphone.setEditText(editText);
        deactivateInputs(DeactivableButton.DEACTIVATED);
        editText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                if ((text == null || text.length() == 0) && microphone.getState() == ButtonMic.STATE_SEND) {
                    microphone.setState(ButtonMic.STATE_RETURN);
                } else if (microphone.getState() == ButtonMic.STATE_RETURN) {
                    microphone.setState(ButtonMic.STATE_SEND);
                }
            }
        });
    }

    @Override
    public void onActivityCreated(@Nullable Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);
        activity = (VoiceTranslationActivity) requireActivity();
        global = (Global) activity.getApplication();
        LinearLayoutManager layoutManager = new LinearLayoutManager(activity);
        layoutManager.setStackFromEnd(true);
        mRecyclerView.setLayoutManager(layoutManager);
        smoothScroller = new LinearSmoothScroller(activity) {
            @Override
            protected int calculateTimeForScrolling(int dx) {
                return 100;
            }
        };
        //smoothScroller = new LinearSmoothScroller(activity);
        final View.OnClickListener deactivatedClickListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Toast.makeText(activity, getResources().getString(R.string.error_wait_initialization), Toast.LENGTH_SHORT).show();
            }
        };


        sound.setOnClickListenerForDeactivated(deactivatedClickListener);
        sound.setOnClickListenerForActivated(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (sound.isMute()) {
                    startSound();
                } else {
                    stopSound();
                }
            }
        });

        keyboard.setOnClickListenerForActivated(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (!hasLiveCommunicator()) { return; }
                isEditTextOpen = true;
                keyboard.generateEditText(activity, VoiceTranslationFragment.this, microphone, editText, true);
                voiceTranslationServiceCommunicator.setEditTextOpen(true);
            }
        });

        microphone.setOnClickListenerForActivated(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                switch (microphone.getState()) {
                    case ButtonMic.STATE_NORMAL:
                        if (microphone.isMute()) {
                            startMicrophone(true);
                        } else {
                            stopMicrophone(true);
                        }
                        break;
                    case ButtonMic.STATE_RETURN:
                        isEditTextOpen = false;
                        sendEditTextState(false);
                        microphone.deleteEditText(activity, VoiceTranslationFragment.this, keyboard, editText);
                        break;
                    case ButtonMic.STATE_SEND:
                        // sending the message to be translated to the service
                        if (hasLiveCommunicator()) {
                            voiceTranslationServiceCommunicator.receiveText(editText.getText().toString());
                            editText.setText("");
                        }
                        break;
                }
            }
        });
        microphone.setOnClickListenerForDeactivatedForCreditExhausted(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (microphone.getState() == ButtonMic.STATE_RETURN) {
                    isEditTextOpen = false;
                    sendEditTextState(false);
                    microphone.deleteEditText(activity, VoiceTranslationFragment.this, keyboard, editText);
                }
            }
        });
        microphone.setOnClickListenerForDeactivatedForMissingMicPermission(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (microphone.getState() == ButtonMic.STATE_RETURN) {
                    isEditTextOpen = false;
                    sendEditTextState(false);
                    microphone.deleteEditText(activity, VoiceTranslationFragment.this, keyboard, editText);
                } else {
                    Toast.makeText(activity, R.string.error_missing_mic_permissions, Toast.LENGTH_SHORT).show();
                }
            }
        });
        microphone.setOnClickListenerForDeactivated(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (microphone.getState() == ButtonMic.STATE_RETURN) {
                    isEditTextOpen = false;
                    sendEditTextState(false);
                    microphone.deleteEditText(activity, VoiceTranslationFragment.this, keyboard, editText);
                } else {
                    deactivatedClickListener.onClick(v);
                }
            }
        });
        microphone.setOnClickListenerForDeactivatedForMissingOrWrongKeyfile(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (microphone.getState() == ButtonMic.STATE_RETURN) {
                    isEditTextOpen = false;
                    sendEditTextState(false);
                    microphone.deleteEditText(activity, VoiceTranslationFragment.this, keyboard, editText);
                } else {
                    Toast.makeText(activity, getResources().getString(R.string.error_invalid_key), Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    protected void connectToService() {
    }

    protected abstract int getVoiceServicePermissionMode();

    /** Prevents an impossible microphone foreground-service start; Activity owns retry state. */
    protected final boolean prepareVoiceServiceConnection() {
        return activity.prepareVoiceServicePermission(getVoiceServicePermissionMode());
    }

    final void onVoiceServicePermissionGranted(int mode, int token) {
        if (!isAdded() || activity == null || mode != getVoiceServicePermissionMode()) {
            return;
        }
        if (!getLifecycle().getCurrentState().isAtLeast(
                androidx.lifecycle.Lifecycle.State.STARTED)) {
            return;
        }
        if (activity.consumeVoiceServicePermissionGrant(mode, token)) {
            connectToService();
        }
    }

    @Override
    public void onStop() {
        closeVoiceConnectionGeneration();
        super.onStop();
        deactivateInputs(DeactivableButton.DEACTIVATED);
        if (activity.getCurrentFragment() != VoiceTranslationActivity.DEFAULT_FRAGMENT) {
            Toast.makeText(activity, getResources().getString(R.string.toast_working_background), Toast.LENGTH_SHORT).show();
        }
    }

    public void restoreAttributesFromService(final long generation) {
        if (!isCurrentVoiceConnection(generation) || !hasLiveCommunicator()) { return; }
        if (attributesRequest != null) {
            attributesRequest.cancel();
        }
        final VoiceTranslationService.VoiceTranslationServiceCommunicator communicator =
                voiceTranslationServiceCommunicator;
        attributesRequest = communicator.getAttributes(new VoiceTranslationService.AttributesListener() {
            @Override
            public void onSuccess(ArrayList<GuiMessage> messages, long revision,
                                  boolean messagesTruncated, boolean isMicMute,
                                  boolean isAudioMute, final boolean isEditTextOpen,
                                  boolean isBluetoothHeadsetConnected) {
                if (!isCurrentVoiceConnection(generation)
                        || communicator != voiceTranslationServiceCommunicator) {
                    return;
                }
                attributesRequest = null;
                if (serviceConnectionHandle != null) {
                    serviceConnectionHandle.markServiceReady();
                }
                if (messageGate != null) {
                    messageGate.onSnapshot(revision, messages);
                }
                // restore microphone and sound status
                microphone.setMute(isMicMute);
                sound.setMute(isAudioMute);
                // restore editText
                VoiceTranslationFragment.this.isEditTextOpen = isEditTextOpen;
                if (isEditTextOpen) {
                    keyboard.generateEditText(activity, VoiceTranslationFragment.this, microphone, editText, false);
                }
                if (isBluetoothHeadsetConnected) {
                    voiceTranslationServiceCallback.onBluetoothHeadsetConnected();
                } else {
                    voiceTranslationServiceCallback.onBluetoothHeadsetDisconnected();
                }

                if (!microphone.isMute() && !isEditTextOpen) {
                    activateInputs(true);
                } else {
                    activateInputs(false);
                }
            }
        });
    }

    @Override
    public void startMicrophone(boolean changeAspect) {
        if (!hasLiveCommunicator()) {
            microphone.setMute(true);
            deactivateInputs(DeactivableButton.DEACTIVATED);
            return;
        }
        if (changeAspect) {
            microphone.setMute(false);
        }
        voiceTranslationServiceCommunicator.startMic();
    }

    @Override
    public void stopMicrophone(boolean changeAspect) {
        if (changeAspect) {
            microphone.setMute(true);
        }
        if (voiceTranslationServiceCommunicator != null) {
            voiceTranslationServiceCommunicator.stopMic(changeAspect);
        }
    }

    protected void startSound() {
        if (!hasLiveCommunicator()) { return; }
        sound.setMute(false);
        voiceTranslationServiceCommunicator.startSound();
    }

    protected void stopSound() {
        sound.setMute(true);
        if (voiceTranslationServiceCommunicator != null) {
            voiceTranslationServiceCommunicator.stopSound();
        }
    }

    protected void deactivateInputs(int cause) {
        microphone.deactivate(cause);
        if (cause == DeactivableButton.DEACTIVATED) {
            sound.deactivate(DeactivableButton.DEACTIVATED);
        } else {
            sound.activate(false);  // to activate the button sound which otherwise remains deactivated and when clicked it shows the message "wait for initialisation"
        }
    }

    protected void activateInputs(boolean start) {
        microphone.activate(start);
        sound.activate(start);
    }

    public boolean isEditTextOpen() {
        return isEditTextOpen;
    }

    public void deleteEditText() {
        isEditTextOpen = false;
        sendEditTextState(false);
        microphone.deleteEditText(activity, VoiceTranslationFragment.this, keyboard, editText);
    }

    @Override
    public void onDestroyView() {
        closeVoiceConnectionGeneration();
        if (mRecyclerView != null) {
            mRecyclerView.setAdapter(null);
            mRecyclerView.setLayoutManager(null);
        }
        mAdapter = null;
        mRecyclerView = null;
        smoothScroller = null;
        description = null;
        keyboard = null;
        microphone = null;
        sound = null;
        editText = null;
        activity = null;
        voiceTranslationServiceCallback = null;
        super.onDestroyView();
    }

    protected final long beginVoiceConnectionGeneration() {
        closeVoiceConnectionGeneration();
        final long generation = connectionGeneration;
        messageGate = new VoiceMessageSnapshotGate<>(new VoiceMessageSnapshotGate.Sink<GuiMessage>() {
            @Override public void onSnapshot(List<GuiMessage> messages) {
                if (!isCurrentVoiceConnection(generation)) { return; }
                mAdapter = createMessagesAdapter(new ArrayList<>(messages));
                mRecyclerView.setAdapter(mAdapter);
                if (messages.isEmpty()) {
                    description.setVisibility(View.VISIBLE);
                    mRecyclerView.setVisibility(View.GONE);
                }
            }

            @Override public void onEvent(GuiMessage message) {
                if (isCurrentVoiceConnection(generation)) {
                    renderMessage(message);
                }
            }
        });
        return generation;
    }

    protected final boolean isCurrentVoiceConnection(long generation) {
        return generation == connectionGeneration && getView() != null
                && mRecyclerView != null && activity != null
                && getViewLifecycleOwner().getLifecycle().getCurrentState().isAtLeast(
                        androidx.lifecycle.Lifecycle.State.STARTED);
    }

    protected final long currentVoiceConnectionGeneration() {
        return connectionGeneration;
    }

    private void closeVoiceConnectionGeneration() {
        connectionGeneration++;
        if (attributesRequest != null) {
            attributesRequest.cancel();
            attributesRequest = null;
        }
        if (messageGate != null) {
            messageGate.close();
            messageGate = null;
        }
    }

    private MessagesAdapter createMessagesAdapter(ArrayList<GuiMessage> messages) {
        return new MessagesAdapter(messages, new MessagesAdapter.Callback() {
            @Override public void onFirstItemAdded() {
                if (description != null && mRecyclerView != null) {
                    description.setVisibility(View.GONE);
                    mRecyclerView.setVisibility(View.VISIBLE);
                }
            }
        });
    }

    private boolean hasLiveCommunicator() {
        return voiceTranslationServiceCommunicator != null;
    }

    private void sendEditTextState(boolean open) {
        if (voiceTranslationServiceCommunicator != null) {
            voiceTranslationServiceCommunicator.setEditTextOpen(open);
        }
    }

    public boolean isInputActive() {
        return isInputActive;
    }

    public void setInputActive(boolean inputActive) {
        isInputActive = inputActive;
    }

    private void renderMessage(GuiMessage message) {
        if (message == null || mAdapter == null) { return; }
        if (message.isFinal()) {
            if (message.isMine()) {
                int previewIndex = mAdapter.getPreviewIndex();
                if (previewIndex != -1) {
                    mAdapter.setMessage(previewIndex, message);
                } else {
                    mAdapter.addMessage(message);
                    scrollToMessage(mAdapter.getItemCount() - 1);
                }
            } else {
                mAdapter.addMessage(message);
                int previewIndex = mAdapter.getPreviewIndex();
                scrollToMessage(previewIndex == -1
                        ? mAdapter.getItemCount() - 1 : mAdapter.getItemCount() - 2);
            }
        } else if (mAdapter.getPreview() != null) {
            mAdapter.setPreviewText(message.getMessage().getText());
        } else {
            mAdapter.addMessage(message);
            scrollToMessage(mAdapter.getItemCount() - 1);
        }
    }

    private void scrollToMessage(int position) {
        if (position < 0 || smoothScroller == null || mRecyclerView == null
                || mRecyclerView.getLayoutManager() == null) {
            return;
        }
        smoothScroller.setTargetPosition(position);
        mRecyclerView.getLayoutManager().startSmoothScroll(smoothScroller);
    }

    public class VoiceTranslationServiceCallback extends VoiceTranslationService.VoiceTranslationServiceCallback {
        private final long generation;

        public VoiceTranslationServiceCallback(long generation) {
            this.generation = generation;
        }

        protected final boolean canRender() {
            return isCurrentVoiceConnection(generation);
        }

        @Override
        public void onVoiceStarted() {
            if (!canRender()) { return; }
            super.onVoiceStarted();
            microphone.onVoiceStarted();
        }

        @Override
        public void onVoiceEnded() {
            if (!canRender()) { return; }
            super.onVoiceEnded();
            microphone.onVoiceEnded();
            microphone.setMute(true);
        }

        @Override
        public void onMessage(GuiMessage message, long revision) {
            if (!canRender() || messageGate == null) { return; }
            if (messageGate.onEvent(revision, message)) {
                restoreAttributesFromService(generation);
            }
        }

        @Override
        public void onError(int[] reasons, long value) {
            if (!canRender()) { return; }
            for (int aReason : reasons) {
                switch (aReason) {
                    case ErrorCodes.SAFETY_NET_EXCEPTION:
                    case ErrorCodes.MISSED_CONNECTION:
                        activity.showInternetLackDialog(R.string.error_internet_lack_services, null);
                        break;
                    case ErrorCodes.MISSING_GOOGLE_TTS:
                        sound.setMute(true);
                        activity.showMissingGoogleTTSDialog();
                        break;
                    case ErrorCodes.GOOGLE_TTS_ERROR:
                        sound.setMute(true);
                        activity.showGoogleTTSErrorDialog();
                        break;
                    case VoiceTranslationService.MISSING_MIC_PERMISSION: {
                        if (prepareVoiceServiceConnection()) {
                            connectToService();
                        }
                        break;
                    }
                    case VoiceTranslationService.MISSING_NEARBY_PERMISSION: {
                        activity.requestNearbyPermissions();
                        break;
                    }
                    case ErrorCodes.ON_DEVICE_MODEL_MISSING:
                        Toast.makeText(activity, R.string.error_on_device_model_missing, Toast.LENGTH_LONG).show();
                        break;
                    case ErrorCodes.ON_DEVICE_UNSUPPORTED_LANGUAGE:
                        Toast.makeText(activity, R.string.error_on_device_language, Toast.LENGTH_LONG).show();
                        break;
                    case ErrorCodes.ON_DEVICE_BUSY:
                        Toast.makeText(activity, R.string.error_on_device_busy, Toast.LENGTH_SHORT).show();
                        break;
                    case ErrorCodes.ON_DEVICE_UNAVAILABLE:
                    case ErrorCodes.ON_DEVICE_NETWORK:
                        Toast.makeText(activity, R.string.error_on_device_unavailable, Toast.LENGTH_LONG).show();
                        break;
                    case ErrorCodes.ON_DEVICE_FAILURE:
                        Toast.makeText(activity, R.string.error_on_device_failure, Toast.LENGTH_LONG).show();
                        break;
                    default: {
                        activity.onError(aReason, value);
                        break;
                    }
                }
            }
        }
    }

    protected void onFailureConnectingWithService(int[] reasons, long value) {
        for (int aReason : reasons) {
            switch (aReason) {
                case ErrorCodes.MISSED_ARGUMENT:
                case ErrorCodes.SAFETY_NET_EXCEPTION:
                case ErrorCodes.MISSED_CONNECTION:
                    //creation of the dialog.
                    AlertDialog.Builder builder = new AlertDialog.Builder(activity);
                    builder.setMessage(R.string.error_internet_lack_accessing);
                    builder.setNegativeButton(R.string.exit, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            activity.exitFromVoiceTranslation();
                        }
                    });
                    builder.setPositiveButton(R.string.retry, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialogInterface, int i) {
                            connectToService();
                        }
                    });
                    AlertDialog dialog = builder.create();
                    dialog.setCanceledOnTouchOutside(false);
                    dialog.show();
                    break;
                case ErrorCodes.MISSING_GOOGLE_TTS:
                    activity.showMissingGoogleTTSDialog();
                    break;
                case ErrorCodes.GOOGLE_TTS_ERROR:
                    activity.showGoogleTTSErrorDialog(new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            connectToService();
                        }
                    });
                    break;
                case VoiceTranslationService.MISSING_MIC_PERMISSION:
                    if (prepareVoiceServiceConnection()) {
                        connectToService();
                    }
                    break;
                case ErrorCodes.MISSING_API_KEY: {
                    deactivateInputs(DeactivableButton.DEACTIVATED_FOR_MISSING_OR_WRONG_KEYFILE);
                    activity.showApiKeyFileErrorDialog(R.string.error_missing_api_key_file, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            Intent intent = new Intent(activity, ApiManagementActivity.class);
                            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(intent);
                        }
                    }, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            activity.exitFromVoiceTranslation();
                        }
                    });
                    break;
                }
                case ErrorCodes.WRONG_API_KEY: {
                    deactivateInputs(DeactivableButton.DEACTIVATED_FOR_MISSING_OR_WRONG_KEYFILE);
                    activity.showApiKeyFileErrorDialog(R.string.error_wrong_api_key_file, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            Intent intent = new Intent(activity, ApiManagementActivity.class);
                            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(intent);
                        }
                    }, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            activity.exitFromVoiceTranslation();
                        }
                    });
                    break;
                }
                default:
                    activity.onError(aReason, value);
                    break;
            }
        }
    }
}
