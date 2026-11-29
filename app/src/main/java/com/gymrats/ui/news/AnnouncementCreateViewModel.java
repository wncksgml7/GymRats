package com.gymrats.ui.news;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

public class AnnouncementCreateViewModel extends ViewModel {
    final SavedStateHandle state;
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    final MutableLiveData<Boolean> completed = new MutableLiveData<>(false);
    final MutableLiveData<String> error = new MutableLiveData<>();
    final MutableLiveData<String> status = new MutableLiveData<>("");
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable slow = () -> status.setValue("서버 응답을 기다리고 있습니다. 아직 등록 완료가 확인되지 않았습니다.");
    public AnnouncementCreateViewModel(SavedStateHandle state) {
        this.state = state;
        if (!state.contains("id")) state.set("id", AnnouncementRepository.collection().document().getId());
    }
    void publish(String title, String body, int category) {
        if (Boolean.TRUE.equals(busy.getValue())) return;
        state.set("title", title); state.set("body", body); state.set("category", category);
        error.setValue(null); busy.setValue(true); status.setValue("공지를 등록하는 중…"); handler.postDelayed(slow, 15000);
        AnnouncementRepository.publish(state.get("id"), title, body, AnnouncementRepository.CATEGORIES[category])
                .addOnCompleteListener(task -> {
                    handler.removeCallbacks(slow); busy.setValue(false);
                    if (task.isSuccessful()) { completed.setValue(true); return; }
                    android.util.Log.e("AnnouncementPublish", "Publish failed", task.getException());
                    String text = AnnouncementRepository.error(task.getException()); status.setValue(text); error.setValue(text);
                });
    }
    @Override protected void onCleared() { handler.removeCallbacks(slow); }
}
