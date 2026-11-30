package com.gymrats.ui.profile;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.DocumentSnapshot;
import com.gymrats.R;

import java.util.ArrayList;
import java.util.List;

// 컬렉션 상세: 담긴 글 보기, 글 추가·빼기, 컬렉션 삭제 (collectionId가 비어 있으면 "전체 저장")
public class CollectionDetailFragment extends Fragment {

    static final String ARG_COLLECTION_ID = "collectionId";

    private final BookmarkCollections collections = new BookmarkCollections();
    private BookmarkPostAdapter adapter;
    private int loadRequest;
    private String collectionId = "";
    // 마지막으로 불러온 데이터. 글 추가 목록과 컬렉션 삭제에 씀
    private BookmarkCollections.Snapshot snapshot;

    public CollectionDetailFragment() {
        super(R.layout.fragment_collection_detail);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle args = getArguments();
        if (args != null && args.getString(ARG_COLLECTION_ID) != null) {
            collectionId = args.getString(ARG_COLLECTION_ID);
        }

        view.findViewById(R.id.btnBackCollectionDetail).setOnClickListener(v ->
                NavHostFragment.findNavController(this).popBackStack());
        view.findViewById(R.id.btnRetryCollectionDetail).setOnClickListener(v -> load());
        view.findViewById(R.id.btnAddToCollection).setOnClickListener(v -> showAddDialog());
        view.findViewById(R.id.btnDeleteCollection).setOnClickListener(v -> confirmDelete());

        adapter = new BookmarkPostAdapter(postId -> MyPostsHelper.openPost(this, postId), this::confirmRemove);
        RecyclerView recycler = view.findViewById(R.id.rvCollectionPosts);
        recycler.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        recycler.setAdapter(adapter);
    }

    @Override
    public void onResume() {
        super.onResume();
        load();
    }

    private boolean isAllSaved() {
        return collectionId.isEmpty();
    }

    private void load() {
        View view = getView();
        if (view == null) return;
        int request = ++loadRequest;
        if (adapter.getItemCount() == 0) showState(view, "불러오는 중…", true, false);

        collections.load().addOnCompleteListener(task -> {
            if (getView() != view || request != loadRequest) return;
            if (!task.isSuccessful()) {
                Log.w("Collections", "컬렉션을 불러오지 못했습니다", task.getException());
                showState(view, "불러오지 못했습니다.", false, true);
                return;
            }
            snapshot = task.getResult();

            List<DocumentSnapshot> bookmarks;
            String title;
            boolean isPrivate = false;
            if (isAllSaved()) {
                bookmarks = snapshot.bookmarks;
                title = "전체 저장";
            } else {
                DocumentSnapshot collection = snapshot.collection(collectionId);
                if (collection == null) {
                    showState(view, "컬렉션을 찾을 수 없습니다. 삭제되었을 수 있습니다.", false, false);
                    return;
                }
                bookmarks = snapshot.bookmarksIn(collectionId);
                title = collection.getString("name");
                isPrivate = Boolean.TRUE.equals(collection.getBoolean("isPrivate"));
            }

            ((TextView) view.findViewById(R.id.textCollectionTitle)).setText(title);
            ((TextView) view.findViewById(R.id.textCollectionInfo))
                    .setText("글 " + bookmarks.size() + "개" + (isPrivate ? " · 비공개" : ""));
            int editable = isAllSaved() ? View.GONE : View.VISIBLE;
            view.findViewById(R.id.btnAddToCollection).setVisibility(editable);
            view.findViewById(R.id.btnDeleteCollection).setVisibility(editable);

            adapter.submit(bookmarks, !isAllSaved());
            if (bookmarks.isEmpty()) {
                showState(view, isAllSaved()
                        ? "아직 저장한 글이 없습니다.\n게시글의 북마크 버튼으로 저장해 보세요."
                        : "아직 담긴 글이 없습니다.\n'+ 글 추가'로 저장한 글을 넣어 보세요.", false, false);
            } else {
                view.findViewById(R.id.collectionDetailState).setVisibility(View.GONE);
            }
        });
    }

    // 저장한 글 중 아직 이 컬렉션에 없는 것만 체크 목록으로 보여 줌
    private void showAddDialog() {
        if (snapshot == null) return;
        List<DocumentSnapshot> candidates = new ArrayList<>();
        for (DocumentSnapshot bookmark : snapshot.bookmarks) {
            if (!BookmarkCollections.collectionIds(bookmark).contains(collectionId)) candidates.add(bookmark);
        }
        if (candidates.isEmpty()) {
            Toast.makeText(requireContext(), "넣을 수 있는 저장한 글이 없습니다.", Toast.LENGTH_SHORT).show();
            return;
        }

        String[] titles = new String[candidates.size()];
        boolean[] checked = new boolean[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            String title = candidates.get(i).getString("postTitle");
            titles[i] = title == null ? "(제목 없음)" : title;
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("컬렉션에 글 추가")
                .setMultiChoiceItems(titles, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton("취소", null)
                .setPositiveButton("추가", (dialog, which) -> {
                    List<String> postIds = new ArrayList<>();
                    for (int i = 0; i < candidates.size(); i++) {
                        if (checked[i]) postIds.add(candidates.get(i).getId());
                    }
                    if (postIds.isEmpty()) return;
                    collections.addPosts(collectionId, postIds).addOnCompleteListener(task -> {
                        if (!isAdded()) return;
                        if (task.isSuccessful()) {
                            load();
                        } else {
                            Log.w("Collections", "글을 추가하지 못했습니다", task.getException());
                            Toast.makeText(requireContext(), "글을 추가하지 못했습니다.", Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .show();
    }

    // 길게 누른 글을 컬렉션에서 빼기 (저장한 글은 그대로)
    private void confirmRemove(DocumentSnapshot bookmark) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("이 컬렉션에서 뺄까요?")
                .setMessage("저장한 글은 '전체 저장'에 그대로 남습니다.")
                .setNegativeButton("취소", null)
                .setPositiveButton("빼기", (dialog, which) ->
                        collections.removePost(collectionId, bookmark.getId()).addOnCompleteListener(task -> {
                            if (!isAdded()) return;
                            if (task.isSuccessful()) {
                                load();
                            } else {
                                Log.w("Collections", "글을 빼지 못했습니다", task.getException());
                                Toast.makeText(requireContext(), "글을 빼지 못했습니다.", Toast.LENGTH_SHORT).show();
                            }
                        }))
                .show();
    }

    // 컬렉션 삭제: 컬렉션만 지우고 안에 있던 글은 남김
    private void confirmDelete() {
        if (snapshot == null) return;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("컬렉션을 삭제할까요?")
                .setMessage("컬렉션만 지워지고, 안에 있던 글은 '전체 저장'에 그대로 남습니다.")
                .setNegativeButton("취소", null)
                .setPositiveButton("삭제", (dialog, which) ->
                        collections.delete(collectionId, snapshot.bookmarksIn(collectionId)).addOnCompleteListener(task -> {
                            if (!isAdded()) return;
                            if (task.isSuccessful()) {
                                NavHostFragment.findNavController(this).popBackStack();
                            } else {
                                Log.w("Collections", "컬렉션을 삭제하지 못했습니다", task.getException());
                                Toast.makeText(requireContext(), "삭제하지 못했습니다.", Toast.LENGTH_SHORT).show();
                            }
                        }))
                .show();
    }

    private void showState(View view, String text, boolean loading, boolean retry) {
        view.findViewById(R.id.collectionDetailState).setVisibility(View.VISIBLE);
        view.findViewById(R.id.progressCollectionDetail).setVisibility(loading ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.btnRetryCollectionDetail).setVisibility(retry ? View.VISIBLE : View.GONE);
        ((TextView) view.findViewById(R.id.textCollectionDetailState)).setText(text);
    }

    @Override
    public void onDestroyView() {
        loadRequest++;
        ((RecyclerView) requireView().findViewById(R.id.rvCollectionPosts)).setAdapter(null);
        adapter = null;
        super.onDestroyView();
    }
}