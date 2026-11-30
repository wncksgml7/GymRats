package com.gymrats.ui.profile;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 북마크 컬렉션: users/{uid}/collections 와 users/{uid}/bookmarks 의 collectionIds 를 함께 다룸
// 컬렉션의 글 수·미리보기는 저장하지 않고 북마크 목록에서 그때그때 계산 (북마크를 지워도 숫자가 어긋나지 않음)
final class BookmarkCollections {

    static final int NAME_MAX = 20;

    private final FirebaseFirestore db;
    private final String uid;

    BookmarkCollections() {
        this(FirebaseFirestore.getInstance(), FirebaseAuth.getInstance().getUid());
    }

    BookmarkCollections(FirebaseFirestore db, String uid) {
        this.db = db;
        this.uid = uid;
    }

    boolean signedIn() {
        return uid != null;
    }

    private CollectionReference collectionsRef() {
        return db.collection("users").document(uid).collection("collections");
    }

    private CollectionReference bookmarksRef() {
        return db.collection("users").document(uid).collection("bookmarks");
    }

    // 컬렉션 목록과 북마크 목록을 함께 읽어 옴 (둘 다 내 것이라 개수가 많지 않음)
    Task<Snapshot> load() {
        if (!signedIn()) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));
        Task<QuerySnapshot> collections = collectionsRef()
                .orderBy("createdAt", Query.Direction.ASCENDING).get();
        Task<QuerySnapshot> bookmarks = bookmarksRef()
                .orderBy("savedAt", Query.Direction.DESCENDING).get();
        return Tasks.whenAllSuccess(collections, bookmarks).continueWith(done -> new Snapshot(
                collections.getResult().getDocuments(),
                bookmarks.getResult().getDocuments()));
    }

    // 새 컬렉션 (이름은 앞뒤 공백을 지운 뒤 1~20자)
    Task<DocumentReference> create(String name, boolean isPrivate) {
        if (!signedIn()) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));
        String trimmed = name.trim();
        if (trimmed.isEmpty() || trimmed.length() > NAME_MAX) {
            return Tasks.forException(new IllegalArgumentException("컬렉션 이름은 1~" + NAME_MAX + "자로 입력해 주세요."));
        }
        Map<String, Object> data = new HashMap<>();
        data.put("name", trimmed);
        data.put("isPrivate", isPrivate);
        data.put("createdAt", FieldValue.serverTimestamp());
        return collectionsRef().add(data);
    }

    // 저장한 글 여러 개를 한 번에 컬렉션에 넣기 (arrayUnion: 이미 있으면 그대로)
    Task<Void> addPosts(String collectionId, List<String> postIds) {
        WriteBatch batch = db.batch();
        for (String postId : postIds) {
            batch.update(bookmarksRef().document(postId), "collectionIds", FieldValue.arrayUnion(collectionId));
        }
        return batch.commit();
    }

    // 컬렉션에서 글 빼기 (북마크 자체는 남음)
    Task<Void> removePost(String collectionId, String postId) {
        return bookmarksRef().document(postId)
                .update("collectionIds", FieldValue.arrayRemove(collectionId));
    }

    // 컬렉션 삭제: 안에 있던 글들에서 이 컬렉션 표시를 지운 뒤 컬렉션 문서 삭제 (한 번에 처리)
    Task<Void> delete(String collectionId, List<DocumentSnapshot> bookmarksInside) {
        WriteBatch batch = db.batch();
        for (DocumentSnapshot bookmark : bookmarksInside) {
            batch.update(bookmark.getReference(), "collectionIds", FieldValue.arrayRemove(collectionId));
        }
        batch.delete(collectionsRef().document(collectionId));
        return batch.commit();
    }

    @SuppressWarnings("unchecked")
    static List<String> collectionIds(DocumentSnapshot bookmark) {
        Object value = bookmark.get("collectionIds");
        return value instanceof List ? (List<String>) value : new ArrayList<>();
    }

    // 한 번 읽어 온 컬렉션·북마크 묶음. 컬렉션별 글 목록은 여기서 나눠서 씀
    static final class Snapshot {
        final List<DocumentSnapshot> collections;
        final List<DocumentSnapshot> bookmarks;

        Snapshot(List<DocumentSnapshot> collections, List<DocumentSnapshot> bookmarks) {
            this.collections = collections;
            this.bookmarks = bookmarks;
        }

        // 이 컬렉션에 들어 있는 북마크 (최근 저장순)
        List<DocumentSnapshot> bookmarksIn(String collectionId) {
            List<DocumentSnapshot> result = new ArrayList<>();
            for (DocumentSnapshot bookmark : bookmarks) {
                if (collectionIds(bookmark).contains(collectionId)) result.add(bookmark);
            }
            return result;
        }

        DocumentSnapshot collection(String collectionId) {
            for (DocumentSnapshot collection : collections) {
                if (collection.getId().equals(collectionId)) return collection;
            }
            return null;
        }
    }
}