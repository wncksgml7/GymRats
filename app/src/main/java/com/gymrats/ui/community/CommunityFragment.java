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
    private static final int PAGE_SIZE = 20;
    private int pageIndex;
    private final ArrayList<DocumentSnapshot> pageCursors = new ArrayList<>();
    private List<DocumentSnapshot> searchResults;
    private DocumentSnapshot nextCursor;
    private boolean hasNextPage, loading;
    private View previousPage, nextPage;
    private TextView pageNumber;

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
        RecyclerView.Adapter<RecyclerView.ViewHolder> pager = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull android.view.ViewGroup parent, int type) {
                View footer = android.view.LayoutInflater.from(parent.getContext())
                        .inflate(R.layout.item_post_pager, parent, false);
                return new RecyclerView.ViewHolder(footer) {};
            }
            @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                previousPage = holder.itemView.findViewById(R.id.btnPreviousPostPage);
                nextPage = holder.itemView.findViewById(R.id.btnNextPostPage);
                pageNumber = holder.itemView.findViewById(R.id.textPostPage);
                previousPage.setOnClickListener(v -> changePage(-1));
                nextPage.setOnClickListener(v -> changePage(1));
                updatePager();
            }
            @Override public int getItemCount() { return 1; }
        };
        GridLayoutManager grid = new GridLayoutManager(requireContext(), 2);
        grid.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override public int getSpanSize(int position) {
                return position < adapter.getItemCount() ? 1 : 2;
            }
        });
        recyclerView.setLayoutManager(grid);
        recyclerView.setAdapter(new androidx.recyclerview.widget.ConcatAdapter(adapter, pager));
        view.findViewById(R.id.btnCreatePost).setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.postCreateFragment));
        view.findViewById(R.id.openPostSearch).setOnClickListener(v ->
                PostSearchSheet.create(applied, criteria -> {
                    applied = criteria; pageIndex = 0; pageCursors.clear(); searchResults = null;
                    renderSummary(); loadPosts();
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
        loading = true; updatePager();
        if (applied.isEmpty()) {
            Query query = published();
            if (pageIndex > 0 && pageCursors.size() >= pageIndex)
                query = query.startAfter(pageCursors.get(pageIndex - 1));
            else pageIndex = 0;
            postsListener = query.limit(PAGE_SIZE + 1).addSnapshotListener((snapshot, error) -> {
                if (generation != requestGeneration || adapter == null) return;
                if (error != null || snapshot == null) { failure(error); return; }
                List<DocumentSnapshot> docs = snapshot.getDocuments();
                if (docs.isEmpty() && pageIndex > 0) { pageIndex--; loadPosts(); return; }
                hasNextPage = docs.size() > PAGE_SIZE;
                int size = Math.min(PAGE_SIZE, docs.size());
                nextCursor = size == 0 ? null : docs.get(size - 1);
                showPosts(docs.subList(0, size));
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
                searchResults = matches;
                showSearchPage();
            }
        });
    }

    private void showPosts(List<DocumentSnapshot> posts) {
        loading = false; updatePager();
        progressBar.setVisibility(View.GONE); adapter.submitPosts(posts);
        messageView.setText(applied.isEmpty() ? "아직 등록된 운동법이 없습니다."
                : "검색 결과가 없어요.\n검색어나 필터 조건을 변경해보세요.");
        messageView.setVisibility(posts.isEmpty() ? View.VISIBLE : View.GONE);
    }
    private void showSearchPage() {
        pageIndex = Math.min(pageIndex, Math.max(0, (searchResults.size() - 1) / PAGE_SIZE));
        int start = pageIndex * PAGE_SIZE;
        hasNextPage = start + PAGE_SIZE < searchResults.size();
        showPosts(searchResults.subList(start, Math.min(start + PAGE_SIZE, searchResults.size())));
    }
    private void changePage(int delta) {
        if (loading || (delta < 0 && pageIndex == 0) || (delta > 0 && !hasNextPage)) return;
        if (applied.isEmpty() && delta > 0) {
            while (pageCursors.size() > pageIndex) pageCursors.remove(pageCursors.size() - 1);
            pageCursors.add(nextCursor);
        }
        pageIndex += delta;
        if (!applied.isEmpty() && searchResults != null) showSearchPage(); else loadPosts();
        if (getView() != null) ((RecyclerView) requireView().findViewById(R.id.recyclerPosts)).scrollToPosition(0);
    }
    private void updatePager() {
        if (pageNumber == null) return;
        pageNumber.setText(String.valueOf(pageIndex + 1));
        previousPage.setEnabled(!loading && pageIndex > 0);
        nextPage.setEnabled(!loading && hasNextPage);
    }

    private void failure(Exception error) {
        loading = false; hasNextPage = false; updatePager();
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
        ((RecyclerView) requireView().findViewById(R.id.recyclerPosts)).setAdapter(null);
        super.onDestroyView();
        adapter = null; progressBar = null; messageView = null; summaryView = null;
        previousPage = null; nextPage = null; pageNumber = null;
    }
}
