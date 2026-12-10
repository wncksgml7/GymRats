package com.gymrats.ui.shop;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;
import com.google.firebase.firestore.WriteBatch;

// 상점 구매: 포인트 차감과 보유 아이템 추가를 한 트랜잭션으로 처리
final class ShopRepository {

    private ShopRepository() { }

    static Task<Void> purchase(ShopItem item) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference user = db.collection("users").document(uid);
        DocumentReference owned = user.collection("items").document(item.id);

        return db.runTransaction(tx -> {
            // 트랜잭션에서는 읽기를 모두 먼저 하고 쓰기를 나중에 함
            DocumentSnapshot userDoc = tx.get(user);
            DocumentSnapshot ownedDoc = tx.get(owned);

            if (ownedDoc.exists()) throw new IllegalStateException("이미 가지고 있는 아이템입니다.");
            Long points = userDoc.getLong("points");
            if (points == null || points < item.price) throw new IllegalStateException("포인트가 부족합니다.");

            Map<String, Object> data = new HashMap<>();
            data.put("itemId", item.id);
            data.put("category", item.category);
            data.put("price", item.price);
            data.put("purchasedAt", FieldValue.serverTimestamp());

            // 둘 다 되거나 둘 다 안 됨
            tx.set(owned, data);
            tx.update(user, "points", FieldValue.increment(-item.price));
            return null;
        });
    }


    // 착용: 종류마다 하나만 착용 (같은 종류의 다른 아이템은 자동으로 바뀜)
    static Task<Void> equip(ShopItem item) {
        return setApplied(item.category, item.id);
    }

    // 해제: 그 종류의 착용 기록을 지움
    static Task<Void> unequip(ShopItem item) {
        return setApplied(item.category, FieldValue.delete());
    }

    // users와 publicProfiles의 appliedItems.{종류}를 함께 바꿈 (다른 사람도 보이도록)
    private static Task<Void> setApplied(String category, Object value) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        WriteBatch batch = db.batch();
        batch.update(db.collection("users").document(uid), "appliedItems." + category, value);
        batch.update(db.collection("publicProfiles").document(uid), "appliedItems." + category, value);
        return batch.commit();
    }
}