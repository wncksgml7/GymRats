package com.gymrats.ui.news;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;
import com.gymrats.R;
import com.gymrats.ui.worldcup.WorldCupRepository;

public class AnnouncementListFragment extends Fragment {
    private DocumentSnapshot cursor;
    private boolean loading;
    public AnnouncementListFragment() { super(R.layout.fragment_announcements); }
    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        cursor = null; loading = false;
        view.findViewById(R.id.newsBack).setOnClickListener(v -> NavHostFragment.findNavController(this).popBackStack());
        view.findViewById(R.id.newsWrite).setOnClickListener(v -> NavHostFragment.findNavController(this).navigate(R.id.announcementCreateFragment));
        WorldCupRepository.isOperator().addOnSuccessListener(operator -> {
            if (getView() == view) view.findViewById(R.id.newsWrite).setVisibility(operator ? View.VISIBLE : View.GONE);
        });
        view.findViewById(R.id.newsMore).setOnClickListener(v -> load(view));
        load(view);
    }
    private void load(View view) {
        if (loading) return; loading = true;
        TextView status = view.findViewById(R.id.newsStatus); Button more = view.findViewById(R.id.newsMore);
        status.setVisibility(View.VISIBLE);
        status.setText("소식을 불러오는 중…"); more.setEnabled(false);
        Query query = AnnouncementRepository.latest().limit(20);
        if (cursor != null) query = query.startAfter(cursor);
        query.get(Source.SERVER).addOnCompleteListener(task -> {
            if (getView() != view) return;
            loading = false; more.setEnabled(true);
            if (!task.isSuccessful()) {
                status.setText(AnnouncementRepository.error(task.getException()));
                more.setText("다시 불러오기"); more.setVisibility(View.VISIBLE); return;
            }
            LinearLayout rows = view.findViewById(R.id.newsItems);
            for (DocumentSnapshot post : task.getResult()) NewsViews.row(this, rows, post, false);
            if (!task.getResult().isEmpty()) cursor = task.getResult().getDocuments().get(task.getResult().size() - 1);
            status.setText(rows.getChildCount() == 0 ? "아직 등록된 공지가 없습니다." : "");
            status.setVisibility(rows.getChildCount() == 0 ? View.VISIBLE : View.GONE);
            more.setText("이전 소식 더 보기"); more.setVisibility(task.getResult().size() == 20 ? View.VISIBLE : View.GONE);
        });
    }
}
