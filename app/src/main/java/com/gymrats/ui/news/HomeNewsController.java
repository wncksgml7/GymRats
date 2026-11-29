package com.gymrats.ui.news;

import android.view.View;
import android.widget.LinearLayout;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.annotation.NonNull;
import androidx.navigation.fragment.NavHostFragment;
import com.google.firebase.firestore.ListenerRegistration;
import com.gymrats.R;

/** Listener belongs to the home view lifecycle, never the long-lived home fragment. */
public final class HomeNewsController implements DefaultLifecycleObserver {
    private final Fragment fragment;
    private final LinearLayout rows;
    private ListenerRegistration listener;
    public HomeNewsController(Fragment fragment, View root) {
        this.fragment = fragment; rows = root.findViewById(R.id.homeNewsRows);
        root.findViewById(R.id.btnAllNews).setOnClickListener(v ->
                NavHostFragment.findNavController(fragment).navigate(R.id.announcementListFragment));
        fragment.getViewLifecycleOwner().getLifecycle().addObserver(this);
    }
    @Override public void onStart(@NonNull LifecycleOwner owner) {
        rows.removeAllViews(); NewsViews.text(rows, "소식을 불러오는 중…", 14, false);
        listener = AnnouncementRepository.latest().limit(3).addSnapshotListener((snapshot, error) -> {
            rows.removeAllViews();
            if (error != null) { NewsViews.text(rows, "소식을 불러오지 못했습니다. 전체 보기에서 다시 시도해주세요.", 14, false); return; }
            if (snapshot == null || snapshot.isEmpty()) {
                NewsViews.text(rows, "아직 등록된 소식이 없습니다.", 14, false); return;
            }
            for (com.google.firebase.firestore.DocumentSnapshot post : snapshot) NewsViews.row(fragment, rows, post, true);
        });
    }
    @Override public void onStop(@NonNull LifecycleOwner owner) {
        if (listener != null) { listener.remove(); listener = null; }
    }
}
