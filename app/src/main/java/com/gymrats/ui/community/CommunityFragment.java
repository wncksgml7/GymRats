package com.gymrats.ui.community;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.gymrats.R;
import java.util.ArrayList;
import java.util.List;

public class CommunityFragment extends Fragment {
    private static final String TAG = "CommunityFragment";
    private PostAdapter adapter;
    private ProgressBar progressBar;
    private TextView messageView, summaryView;
    private ListenerRegistration postsListener;
    private PostSearchCriteria applied = new PostSearchCriteria();
    private int requestGeneration;

    public CommunityFragment() { super(R.layout.fragment_community); }

    @Override public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        if (state != null) {
            applied.title = state.getString("searchTitle", "");
            applied.reportedOnly = state.getBoolean("reportedOnly");
            restore(state, "searchBodies", applied.bodies);
            restore(state, "searchDetails", applied.details);
            restore(state, "searchEquipment", applied.equipment);
        }
    }

    private void restore(Bundle state, String key, java.util.Set<String> destination) {
        ArrayList<String> values = state.getStringArrayList(key);
        if (values != null) destination.addAll(values);
    }

    @Override public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("searchTitle", applied.title);
        state.putBoolean("reportedOnly", applied.reportedOnly);
        state.putStringArrayList("searchBodies", new ArrayList<>(applied.bodies));
        state.putStringArrayList("searchDetails", new ArrayList<>(applied.details));
        state.putStringArrayList("searchEquipment", new ArrayList<>(applied.equipment));
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        progressBar = view.findViewById(R.id.progressPosts);
        messageView = view.findViewById(R.id.textPostsMessage);
        summaryView = view.findViewById(R.id.appliedSearchSummary);
        RecyclerView recyclerView = view.findViewById(R.id.recyclerPosts);
        adapter = new PostAdapter(postId -> {
            Bundle arguments = new Bundle();
            arguments.putString(PostDetailFragment.ARG_POST_ID, postId);
            NavHostFragment.findNavController(this).navigate(R.id.postDetailFragment, arguments);
        });
        recyclerView.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        recyclerView.setAdapter(adapter);
        view.findViewById(R.id.btnCreatePost).setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.postCreateFragment));
        view.findViewById(R.id.openPostSearch).setOnClickListener(v ->
                PostSearchSheet.create(applied, criteria -> {
                    applied = criteria; renderSummary(); loadPosts();
                }).show(getChildFragmentManager(), "postSearch"));
        renderSummary();
    }

    private void renderSummary() {
        if (summaryView == null) return;
        if (applied.isEmpty()) { summaryView.setVisibility(View.GONE); return; }
        ArrayList<String> labels = new ArrayList<>();
        if (!applied.title.trim().isEmpty()) labels.add("검색어: " + applied.title.trim());
        if (applied.reportedOnly) labels.add("신고된 게시글 · 최근 신고순");
        for (String id : applied.bodies) labels.add(ExerciseFilters.label(id));
        for (String id : applied.details) labels.add(ExerciseFilters.label(id));
        for (String id : applied.equipment) labels.add(ExerciseFilters.label(id));
        summaryView.setText(android.text.TextUtils.join("  ·  ", labels));
        summaryView.setVisibility(View.VISIBLE);
    }

    @Override public void onStart() { super.onStart(); loadPosts(); }

    private Query published() {
        return FirebaseFirestore.getInstance().collection("posts")
                .whereEqualTo("status", "published")
                .orderBy("createdAt", Query.Direction.DESCENDING);
    }

    private void loadPosts() {
        if (adapter == null) return;
        int generation = ++requestGeneration;
        if (postsListener != null) { postsListener.remove(); postsListener = null; }
        progressBar.setVisibility(View.VISIBLE); messageView.setVisibility(View.GONE);
        if (applied.isEmpty()) {
            postsListener = published().limit(50).addSnapshotListener((snapshot, error) -> {
                if (generation != requestGeneration || adapter == null) return;
                if (error != null || snapshot == null) { failure(error); return; }
                showPosts(snapshot.getDocuments());
            });
        } else readPage(published(), new ArrayList<>(), generation, applied.copy());
    }

    // Firestore cannot perform arbitrary substring matching. Search every published page.
    private void readPage(Query query, ArrayList<DocumentSnapshot> matches,
            int generation, PostSearchCriteria criteria) {
        query.limit(100).get().addOnCompleteListener(task -> {
            if (generation != requestGeneration || adapter == null) return;
            if (!task.isSuccessful() || task.getResult() == null) {
                failure(task.getException()); return;
            }
            List<DocumentSnapshot> page = task.getResult().getDocuments();
            for (DocumentSnapshot post : page) if (criteria.matches(post)) matches.add(post);
            if (page.size() == 100)
                readPage(query.startAfter(page.get(page.size() - 1)), matches, generation, criteria);
            else {
                if (criteria.reportedOnly) matches.sort((a, b) -> {
                    com.google.firebase.Timestamp left = a.getTimestamp("lastReportedAt");
                    com.google.firebase.Timestamp right = b.getTimestamp("lastReportedAt");
                    return right == null ? -1 : left == null ? 1 : right.compareTo(left);
                });
                showPosts(matches);
            }
        });
    }

    private void showPosts(List<DocumentSnapshot> posts) {
        progressBar.setVisibility(View.GONE); adapter.submitPosts(posts);
        messageView.setText(applied.isEmpty() ? "아직 등록된 운동법이 없습니다."
                : "검색 결과가 없어요.\n검색어나 필터 조건을 변경해보세요.");
        messageView.setVisibility(posts.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void failure(Exception error) {
        Log.e(TAG, "게시글 검색 실패", error);
        progressBar.setVisibility(View.GONE);
        messageView.setText("게시글을 불러오지 못했습니다.");
        messageView.setVisibility(View.VISIBLE);
    }

    @Override public void onStop() {
        requestGeneration++;
        if (postsListener != null) { postsListener.remove(); postsListener = null; }
        super.onStop();
    }
    @Override public void onDestroyView() {
        super.onDestroyView();
        adapter = null; progressBar = null; messageView = null; summaryView = null;
    }
}
