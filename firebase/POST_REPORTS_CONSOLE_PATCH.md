# 현재 Firestore 규칙에 신고 기능 병합

Firebase Console → Firestore Database → 규칙에서 **현재 규칙을 복사해 백업한 뒤**, 아래 수정만 적용한다. 기존 `match /posts/{postId}`가 두 번 등장하는 것은 허용된다. `match /{document=**}`의 `allow read, write: if false`도 그대로 둔다. 일치하는 다른 `allow`가 참이면 접근이 허용된다.

## 1. 첫 번째 `match /posts/{postId}`의 게시글 생성 조건

`hasAll`과 `hasOnly`의 필드 목록 **둘 다** `equipmentIds` 다음에 `'detailBodyPartIds'`를 추가한다.

기존 `equipmentIds` 검사 부분을 다음으로 교체한다.

```rules
&& request.resource.data.equipmentIds is list
&& request.resource.data.equipmentIds.size() > 0
&& request.resource.data.equipmentIds.size() <= 9
&& request.resource.data.equipmentIds.hasOnly([
  'barbell', 'dumbbell', 'cable', 'machine',
  'bodyweight', 'band', 'kettlebell',
  'flat_bench', 'incline_bench'
])
&& request.resource.data.detailBodyPartIds is list
&& request.resource.data.detailBodyPartIds.size() <= 25
&& request.resource.data.detailBodyPartIds.hasOnly([
  'upper_chest', 'middle_chest', 'lower_chest',
  'latissimus_dorsi', 'upper_back', 'middle_back', 'lower_back', 'erector_spinae',
  'quadriceps', 'hamstrings', 'glutes', 'calves', 'adductors', 'abductors',
  'front_deltoid', 'side_deltoid', 'rear_deltoid',
  'biceps', 'triceps', 'brachialis', 'forearms',
  'upper_abs', 'lower_abs', 'obliques', 'transverse_abdominis'
])
```

## 2. 두 번째 `match /posts/{postId}`의 게시글 수정 조건

`likeChange()`와 `entryChange()`가 있는 두 번째 블록에서, 기존 `allow update`의 마지막 `|| (...)` 뒤에 아래 두 조건을 **같은 괄호 안에** 추가한다. 기존 조건은 제거하지 않는다.

```rules
|| reporterReportUpdate(postId)
|| postReportDecision()
```

아래 함수 둘을 그 두 번째 `match /posts/{postId}` 블록 안에 추가한다.

```rules
function reporterReportUpdate(postId) {
  let path = /databases/$(database)/documents/posts/$(postId)/reports/$(request.auth.uid);
  return resource.data.status == 'published'
    && resource.data.authorId != request.auth.uid
    && !exists(path) && existsAfter(path)
    && request.resource.data.diff(resource.data).affectedKeys()
      .hasOnly(['reportCount', 'reportStatus', 'lastReportedAt'])
    && request.resource.data.reportCount == resource.data.get('reportCount', 0) + 1
    && request.resource.data.reportStatus == 'open'
    && request.resource.data.lastReportedAt == request.time;
}

function postReportDecision() {
  return isWorldCupOperator()
    && resource.data.get('reportStatus', '') == 'open'
    && request.resource.data.reportStatus == 'resolved'
    && request.resource.data.reportDecision in ['deleted', 'dismissed']
    && request.resource.data.reportDecisionReason is string
    && request.resource.data.reportDecisionReason.size() > 0
    && request.resource.data.reportDecisionReason.size() <= 1000
    && request.resource.data.reportDecidedBy == request.auth.uid
    && request.resource.data.reportDecidedAt == request.time
    && request.resource.data.diff(resource.data).affectedKeys().hasOnly([
      'status', 'reportStatus', 'reportDecision', 'reportDecisionReason',
      'reportDecidedBy', 'reportDecidedAt'])
    && ((request.resource.data.reportDecision == 'deleted'
      && request.resource.data.status == 'deleted')
      || (request.resource.data.reportDecision == 'dismissed'
      && request.resource.data.status == resource.data.status));
}
```

## 3. 신고 문서 권한

`match /databases/{database}/documents` 안의 **최상위**에 다음 블록을 추가한다. 기존 `match /posts/{postId}/{kind}/{entryId}`와 경로가 겹쳐도 허용된다.

```rules
match /posts/{postId}/reports/{reporterId} {
  allow get: if request.auth != null
    && (request.auth.uid == reporterId || isWorldCupOperator());
  allow list: if isWorldCupOperator();
  allow create: if request.auth != null && request.auth.uid == reporterId
    && get(/databases/$(database)/documents/posts/$(postId)).data.status == 'published'
    && get(/databases/$(database)/documents/posts/$(postId)).data.authorId != reporterId
    && request.resource.data.keys().hasAll(['reporterId', 'reason', 'detail', 'createdAt'])
    && request.resource.data.keys().hasOnly(['reporterId', 'reason', 'detail', 'createdAt'])
    && request.resource.data.reporterId == reporterId
    && request.resource.data.reason is string
    && request.resource.data.reason.size() > 0
    && request.resource.data.reason.size() <= 100
    && request.resource.data.detail is string
    && request.resource.data.detail.size() > 0
    && request.resource.data.detail.size() <= 1000
    && request.resource.data.createdAt == request.time
    && getAfter(/databases/$(database)/documents/posts/$(postId)).data.reportCount
      == get(/databases/$(database)/documents/posts/$(postId)).data.get('reportCount', 0) + 1;
  allow update, delete: if false;
}
```

## 4. 기존 `match /users/{uid}/notifications/{notificationId}`

기존 `allow create, delete: if false;`를 아래로 교체한다. 읽음 처리 규칙은 그대로 둔다.

```rules
allow create: if isWorldCupOperator()
  && request.resource.data.keys().hasAll(['type', 'message', 'postId', 'isRead', 'createdAt'])
  && request.resource.data.keys().hasOnly(['type', 'message', 'postId', 'isRead', 'createdAt'])
  && request.resource.data.type == 'report'
  && request.resource.data.message is string
  && request.resource.data.message.size() > 0
  && request.resource.data.message.size() <= 2000
  && request.resource.data.postId is string
  && request.resource.data.isRead == false
  && request.resource.data.createdAt == request.time;
allow delete: if false;
```

## 5. 게시 전 확인

규칙 편집기에서 게시 전 문법 확인을 하고, 테스트 계정으로 (1) 새 게시글 생성, (2) 타인 게시글 신고, (3) 중복 신고 차단, (4) 운영자 신고 목록, (5) 기각·삭제 및 알림을 확인한다. 규칙은 아직 이 저장소에서 자동 배포되지 않는다.
