package com.gymrats.ui.profile;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.DocumentSnapshot;
import com.gymrats.R;

import java.util.ArrayList;
import java.util.List;

// 컬렉션 안의 저장한 글 카드 (북마크 문서에 복사해 둔 제목·썸네일로 표시)
class BookmarkPostAdapter extends RecyclerView.Adapter<BookmarkPostAdapter.Holder> {

    interface OnPostClickListener {
        void onPostClick(String postId);
    }

    interface OnRemoveListener {
        void onRemove(DocumentSnapshot bookmark);
    }

    private final List<DocumentSnapshot> bookmarks = new ArrayList<>();
    private final OnPostClickListener clickListener;
    private final OnRemoveListener removeListener;
    private boolean removable;

    BookmarkPostAdapter(OnPostClickListener clickListener, OnRemoveListener removeListener) {
        this.clickListener = clickListener;
        this.removeListener = removeListener;
    }

    // removable: 컬렉션 안이면 true (길게 눌러 빼기), "전체 저장"이면 false
    @SuppressLint("NotifyDataSetChanged")
    void submit(List<DocumentSnapshot> list, boolean removable) {
        bookmarks.clear();
        bookmarks.addAll(list);
        this.removable = removable;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_bookmark_post, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        DocumentSnapshot bookmark = bookmarks.get(position);
        String title = bookmark.getString("postTitle");
        h.title.setText(title == null ? "" : title);
        BookmarkCollectionAdapter.loadThumbnail(h.thumbnail, bookmark.getString("thumbnailPath"));

        // 북마크 문서 ID = 게시글 ID
        h.itemView.setOnClickListener(v -> clickListener.onPostClick(bookmark.getId()));
        if (removable) {
            h.itemView.setOnLongClickListener(v -> {
                removeListener.onRemove(bookmark);
                return true;
            });
        } else {
            h.itemView.setOnLongClickListener(null);
        }
    }

    @Override
    public int getItemCount() {
        return bookmarks.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ImageView thumbnail;
        final TextView title;

        Holder(@NonNull View itemView) {
            super(itemView);
            thumbnail = itemView.findViewById(R.id.imageBookmarkThumbnail);
            title = itemView.findViewById(R.id.textBookmarkTitle);
        }
    }
}