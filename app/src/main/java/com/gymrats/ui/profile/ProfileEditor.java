package com.gymrats.ui.profile;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;

// 내 정보 프로필 편집: 닉네임·소개 (프로필 사진은 2단계에서 추가)
final class ProfileEditor {

    static final int NICKNAME_MIN = 2;
    static final int NICKNAME_MAX = 20;
    static final int BIO_MAX = 60;
    static final String PHOTO_FOLDER = "profileImages/";

    private final FirebaseFirestore db;
    private final String uid;

    ProfileEditor() {
        this(FirebaseFirestore.getInstance(), FirebaseAuth.getInstance().getUid());
    }

    ProfileEditor(FirebaseFirestore db, String uid) {
        this.db = db;
        this.uid = uid;
    }

    private DocumentReference userRef() {
        return db.collection("users").document(uid);
    }

    private DocumentReference publicRef() {
        return db.collection("publicProfiles").document(uid);
    }

    // 닉네임: 내 정보(users)를 먼저 저장한 뒤 공개 프로필에 같은 값을 복사
    // (공개 프로필 규칙이 "저장된 users 닉네임과 같은지"를 보기 때문에 순서대로 저장)
    Task<Void> updateNickname(String nickname) {
        if (uid == null) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));
        String trimmed = nickname.trim();
        if (trimmed.length() < NICKNAME_MIN || trimmed.length() > NICKNAME_MAX) {
            return Tasks.forException(new IllegalArgumentException(
                    "닉네임은 " + NICKNAME_MIN + "~" + NICKNAME_MAX + "자로 입력해 주세요."));
        }
        return userRef().update("nickname", trimmed).continueWithTask(saved -> {
            if (!saved.isSuccessful()) return saved;
            return publicRef().update("nickname", trimmed);
        });
    }

    // 한 줄 소개: 다른 사람에게 공개되지 않으므로 users에만 저장 (비워도 됨)
    Task<Void> updateBio(String bio) {
        if (uid == null) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));
        String trimmed = bio.trim();
        if (trimmed.length() > BIO_MAX) {
            return Tasks.forException(new IllegalArgumentException("소개는 " + BIO_MAX + "자까지 쓸 수 있습니다."));
        }
        return userRef().update("bio", trimmed);
    }

    // 사진: Storage에 새 파일 업로드 → users·publicProfiles 경로를 한 번에 변경 → 예전 사진 삭제
    // 성공하면 새 경로를 돌려줌
    Task<String> updatePhoto(byte[] jpeg, String oldPath) {
        if (uid == null) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));
        String newPath = PHOTO_FOLDER + uid + "/" + System.currentTimeMillis() + ".jpg";
        StorageReference file = FirebaseStorage.getInstance().getReference().child(newPath);
        StorageMetadata metadata = new StorageMetadata.Builder().setContentType("image/jpeg").build();

        return file.putBytes(jpeg, metadata).continueWithTask(uploaded -> {
            if (!uploaded.isSuccessful()) throw uploaded.getException();
            // 두 문서를 같이 바꿔야 공개 프로필 규칙(같은 사진인지 확인)을 통과함
            WriteBatch batch = db.batch();
            batch.update(userRef(), "profileImagePath", newPath);
            batch.update(publicRef(), "profileImagePath", newPath);
            return batch.commit();
        }).continueWithTask(saved -> {
            if (!saved.isSuccessful()) {
                file.delete(); // 저장에 실패하면 방금 올린 파일 정리
                throw saved.getException();
            }
            deleteOldPhoto(oldPath);
            return Tasks.forResult(newPath);
        });
    }

    // 내 폴더에 있던 예전 사진만 삭제 (실패해도 화면에는 영향 없음)
    private void deleteOldPhoto(String oldPath) {
        if (oldPath == null || !oldPath.startsWith(PHOTO_FOLDER + uid + "/")) return;
        FirebaseStorage.getInstance().getReference().child(oldPath).delete();
    }
}