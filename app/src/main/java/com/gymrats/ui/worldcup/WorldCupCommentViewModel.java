package com.gymrats.ui.worldcup;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;
import java.util.UUID;

public class WorldCupCommentViewModel extends ViewModel {
    final SavedStateHandle state;
    final MutableLiveData<Boolean> sending = new MutableLiveData<>(false);
    final MutableLiveData<Boolean> sent = new MutableLiveData<>(false);
    final MutableLiveData<String> error = new MutableLiveData<>();
    public WorldCupCommentViewModel(SavedStateHandle state) { this.state = state; }
    void send(String cupId, String winnerId, String content) {
        if (Boolean.TRUE.equals(sending.getValue())) return;
        String pendingContent = state.get("pendingContent");
        String pendingWinner = state.get("pendingWinner");
        if (!content.equals(pendingContent) || !winnerId.equals(pendingWinner) || !state.contains("requestId")) {
            state.set("requestId", UUID.randomUUID().toString());
            state.set("pendingContent", content); state.set("pendingWinner", winnerId);
        }
        sending.setValue(true); error.setValue(null);
        WorldCupCommentRepository.add(cupId, state.get("requestId"), winnerId, content).addOnCompleteListener(task -> {
            sending.setValue(false);
            if (task.isSuccessful()) {
                state.set("draft", ""); state.remove("requestId"); state.remove("pendingContent"); state.remove("pendingWinner");
                sent.setValue(true);
            } else {
                android.util.Log.w("WorldCupComments", "Comment submission failed", task.getException());
                error.setValue(WorldCupCommentRepository.error(task.getException()));
            }
        });
    }
}
