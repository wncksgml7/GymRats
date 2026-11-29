package com.gymrats.ui.news;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import com.google.firebase.firestore.Source;
import com.gymrats.R;

public class AnnouncementDetailFragment extends Fragment {
    public AnnouncementDetailFragment() { super(R.layout.fragment_announcements); }
    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        view.findViewById(R.id.newsBack).setOnClickListener(v -> NavHostFragment.findNavController(this).popBackStack());
        view.findViewById(R.id.newsMore).setOnClickListener(v -> load(view)); load(view);
    }
    private void load(View view) {
        TextView status = view.findViewById(R.id.newsStatus);
        String id = getArguments() == null ? "" : getArguments().getString("announcementId", "");
        if (id.isEmpty() || id.contains("/")) { status.setText("잘못된 공지 주소입니다."); return; }
        status.setText("소식을 불러오는 중…"); view.findViewById(R.id.newsMore).setVisibility(View.GONE);
        AnnouncementRepository.collection().document(id).get(Source.SERVER).addOnCompleteListener(task -> {
            if (getView() != view) return;
            if (!task.isSuccessful()) {
                status.setText(AnnouncementRepository.error(task.getException()));
                ((TextView) view.findViewById(R.id.newsMore)).setText("다시 불러오기");
                view.findViewById(R.id.newsMore).setVisibility(View.VISIBLE); return;
            }
            if (!task.getResult().exists()) { status.setText("삭제되었거나 존재하지 않는 공지입니다."); return; }
            com.google.firebase.firestore.DocumentSnapshot post = task.getResult();
            status.setText(post.getString("category") + " · " + NewsViews.date(post) + " · 운영팀");
            LinearLayout content = view.findViewById(R.id.newsItems); content.removeAllViews();
            NewsViews.text(content, post.getString("title"), 25, true);
            TextView body = NewsViews.text(content, post.getString("body"), 16, false);
            body.setLineSpacing(0, 1.4f); body.setTextIsSelectable(true);
        });
    }
}
