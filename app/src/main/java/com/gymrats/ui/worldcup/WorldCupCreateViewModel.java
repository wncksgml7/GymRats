package com.gymrats.ui.worldcup;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

public class WorldCupCreateViewModel extends ViewModel {
    static final int PAGE_SIZE = 10;
    final String newId = FirebaseFirestore.getInstance().collection(WorldCupRepository.COLLECTION).document().getId();
    final List<DocumentSnapshot> posts = new ArrayList<>();
    final ArrayList<String> selected = new ArrayList<>();
    final MutableLiveData<Integer> changed = new MutableLiveData<>(0);
    final MutableLiveData<Boolean> completed = new MutableLiveData<>(false);
    final MutableLiveData<String> saveError = new MutableLiveData<>();
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable slowSave = () -> {
        if (this.busy) {
            message = "서버 응답을 기다리고 있습니다. 아직 저장 완료가 확인되지 않았습니다. 네트워크 연결을 확인해주세요.";
            notifyChanged();
        }
    };
    String title = "", message = "", editId;
    int page;
    Date start = new Date(), end;
    boolean busy, loadingPosts, exhausted, initialized, publish = true;
    DocumentSnapshot cursor;
    public WorldCupCreateViewModel() {
        Calendar calendar = Calendar.getInstance(); calendar.add(Calendar.DAY_OF_YEAR, 7); end = calendar.getTime();
    }
    void notifyChanged() { changed.setValue(changed.getValue() + 1); }
    void loadMore() { loadMore(false); }
    void loadMore(boolean advancePage) {
        if (loadingPosts || exhausted) return;
        loadingPosts = true; message = "게시물 불러오는 중…"; notifyChanged();
        Query query = FirebaseFirestore.getInstance().collection("posts")
                .whereEqualTo("status", "published").orderBy(FieldPath.documentId()).limit(30);
        if (editId != null) query = query.whereEqualTo("worldCupApplicationId", editId)
                .whereEqualTo("worldCupApplicationStatus", "pending");
        if (cursor != null) query = query.startAfter(cursor);
        query.get(Source.SERVER).addOnSuccessListener(snapshot -> {
            posts.addAll(snapshot.getDocuments());
            if (advancePage && !snapshot.isEmpty()) page++;
            if (!snapshot.isEmpty()) cursor = snapshot.getDocuments().get(snapshot.size() - 1);
            exhausted = snapshot.size() < 30; loadingPosts = false;
            if (!busy) message = posts.isEmpty()
                    ? (editId == null ? "공개된 게시물이 없습니다." : "이 월드컵에 신청한 후보가 없습니다.") : ""; notifyChanged();
        }).addOnFailureListener(error -> {
            loadingPosts = false;
            android.util.Log.e("WorldCupCandidates", "Candidate query failed", error);
            if (!busy) message = "게시물을 불러오지 못했습니다. 더 불러오기로 재시도해주세요.";
            notifyChanged();
        });
    }
    void save() {
        if (busy) return;
        busy = true; message = "저장 중…"; notifyChanged();
        saveError.setValue(null);
        handler.postDelayed(slowSave, 15000);
        android.util.Log.i("WorldCupSave", "Save requested: " + (publish ? "published" : "recruiting") + ", candidates=" + selected.size());
        WorldCupRepository.save(editId == null ? newId : editId, editId != null,
                title, start, end, publish, new ArrayList<>(selected))
                .addOnSuccessListener(unused -> {
                    handler.removeCallbacks(slowSave);
                    busy = false;
                    android.util.Log.i("WorldCupSave", "Server confirmed save");
                    completed.setValue(true);
                })
                .addOnFailureListener(error -> {
                    handler.removeCallbacks(slowSave);
                    android.util.Log.e("WorldCupSave", "Save failed", error);
                    busy = false; message = describeError(error); notifyChanged();
                    saveError.setValue(message);
                });
    }
    private String describeError(Exception error) {
        Throwable cause = error;
        while (cause != null) {
            if (cause instanceof com.google.firebase.firestore.FirebaseFirestoreException) {
                com.google.firebase.firestore.FirebaseFirestoreException firestore =
                        (com.google.firebase.firestore.FirebaseFirestoreException) cause;
                switch (firestore.getCode()) {
                    case PERMISSION_DENIED:
                        return "Firebase에서 저장을 거부했습니다 (PERMISSION_DENIED). 운영자 등록 외에 worldCups 생성 규칙과 후보 게시글 읽기 권한도 필요합니다. Firebase에 게시된 규칙을 확인해주세요.";
                    case UNAUTHENTICATED:
                        return "로그인 인증이 만료되었습니다. 다시 로그인한 뒤 저장해주세요.";
                    case UNAVAILABLE:
                    case DEADLINE_EXCEEDED:
                        return "Firebase 서버에 연결하지 못했습니다. 인터넷 연결을 확인한 뒤 다시 저장해주세요.";
                    default: break;
                }
            }
            cause = cause.getCause();
        }
        return "저장하지 못했습니다. " + (error.getMessage() == null ? "다시 시도해주세요." : error.getMessage());
    }
    @Override protected void onCleared() { handler.removeCallbacks(slowSave); }
}
