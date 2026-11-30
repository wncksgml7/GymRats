package com.gymrats.ui.profile;

import android.annotation.SuppressLint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.storage.FirebaseStorage;
import com.gymrats.R;

import java.util.ArrayList;
import java.util.List;

// 컬렉션 카드 목록: 첫 칸은 "전체 저장", 그 뒤로 내가 만든 컬렉션
class BookmarkCollectionAdapter extends RecyclerView.Adapter<BookmarkCollectionAdapter.Holder> {

    // 카드 한 장에 필요한 값만 모아 둔 것 (collectionId가 null이면 "전체 저장")
    static final class Card {
        final String collectionId;
        final String name;
        final int count;
        final boolean isPrivate;
        final List<String> previewPaths;

        Card(String collectionId, String name, List<DocumentSnapshot> bookmarks, boolean isPrivate) {
            this.collectionId = collectionId;
            this.name = name;
            this.count = bookmarks.size();
            this.isPrivate = isPrivate;
            this.previewPaths = new ArrayList<>();
            for (DocumentSnapshot bookmark : bookmarks) {
                String path = bookmark.getString("thumbnailPath");
                if (path != null && !path.isEmpty()) previewPaths.add(path);
                if (previewPaths.size() == 3) break;
            }
        }
    }

    // 컬렉션 화면과 내 정보 카드가 같이 씀: 첫 칸은 저장한 글 전체, 그 뒤로 만든 순서대로 컬렉션
    static List<Card> cardsFrom(BookmarkCollections.Snapshot snapshot) {
        List<Card> cards = new ArrayList<>();
        cards.add(new Card(null, "전체 저장", snapshot.bookmarks, false));
        for (DocumentSnapshot collection : snapshot.collections) {
            cards.add(new Card(
                    collection.getId(),
                    collection.getString("name"),
                    snapshot.bookmarksIn(collection.getId()),
                    Boolean.TRUE.equals(collection.getBoolean("isPrivate"))));
        }
        return cards;
    }

    interface OnCardClickListener {
        void onCardClick(Card card);
    }

    private final List<Card> cards = new ArrayList<>();
    private final OnCardClickListener clickListener;

    BookmarkCollectionAdapter(OnCardClickListener clickListener) {
        this.clickListener = clickListener;
    }

    @SuppressLint("NotifyDataSetChanged")
    void submitCards(List<Card> list) {
        cards.clear();
        cards.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_bookmark_collection, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Card card = cards.get(position);
        h.name.setText(card.name);
        h.count.setText("글 " + card.count + "개");
        h.privateBadge.setVisibility(card.isPrivate ? View.VISIBLE : View.GONE);
        for (int i = 0; i < h.previews.length; i++) {
            loadThumbnail(h.previews[i], i < card.previewPaths.size() ? card.previewPaths.get(i) : null);
        }
        h.itemView.setOnClickListener(v -> clickListener.onCardClick(card));
    }

    @Override
    public int getItemCount() {
        return cards.size();
    }

    // Storage 경로 → 다운로드 주소 → Glide. 재사용된 칸이 다른 이미지를 보여 주지 않게 경로를 확인
    static void loadThumbnail(ImageView image, String path) {
        image.setTag(path);
        Glide.with(image).clear(image);
        image.setImageDrawable(null);
        if (path == null) return;
        FirebaseStorage.getInstance().getReference().child(path).getDownloadUrl()
                .addOnSuccessListener(uri -> {
                    if (!path.equals(image.getTag())) return;
                    Glide.with(image.getContext().getApplicationContext()).load(uri).centerCrop().into(image);
                });
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView name, count, privateBadge;
        final ImageView[] previews;

        Holder(@NonNull View itemView) {
            super(itemView);
            name = itemView.findViewById(R.id.textCollectionName);
            count = itemView.findViewById(R.id.textCollectionCount);
            privateBadge = itemView.findViewById(R.id.textCollectionPrivate);
            previews = new ImageView[]{
                    itemView.findViewById(R.id.imagePreview1),
                    itemView.findViewById(R.id.imagePreview2),
                    itemView.findViewById(R.id.imagePreview3)
            };
        }
    }
}