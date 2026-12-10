package com.gymrats.ui.community;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.widget.AppCompatButton;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.appcompat.widget.PopupMenu;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.TextViewCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.gymrats.R;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import com.gymrats.ui.shop.ShopCatalog;

/** Shared comments/reviews presentation; all writes still use PostInteractions. */
final class PostDiscussion {
    private final Fragment fragment;
    private final View root;
    private final String postId;
    private final PostInteractions repository;
    private final DiscussionState state;
    private final List<ListenerRegistration> listeners = new ArrayList<>();
    private final List<ListenerRegistration> replyListeners = new ArrayList<>();
    private final Map<String, ListenerRegistration> reactionListeners = new HashMap<>();
    private final Map<String, DocumentSnapshot> profiles = new HashMap<>();
    private final LinearLayout list;
    private final Button reviews, comments, bookmark;
    private ListenerRegistration entries;
    private boolean alive, liked, bookmarked, likeBusy, bookmarkBusy;
    private int limit = 20;
    private long reviewCount, commentCount;
    private String title = "운동법", postAuthorId;

    PostDiscussion(Fragment fragment, View root, String postId) {
        this(fragment, root, postId, new PostInteractions());
    }
    PostDiscussion(Fragment fragment, View root, String postId, PostInteractions repository) {
        this.fragment = fragment;
        this.root = root;
        this.postId = postId;
        this.repository = repository;
        state = new ViewModelProvider(fragment).get(DiscussionState.class);
        list = root.findViewById(R.id.discussionList);
        reviews = root.findViewById(R.id.btnReviewsTab);
        comments = root.findViewById(R.id.btnCommentsTab);
        bookmark = root.findViewById(R.id.btnBookmark);
        reviews.setOnClickListener(v -> select("reviews"));
        comments.setOnClickListener(v -> select("comments"));
        root.findViewById(R.id.btnWriteReview).setOnClickListener(v -> {
            Bundle args = new Bundle();
            args.putString("postId", postId);
            args.putString("postTitle", title);
            NavHostFragment.findNavController(fragment).navigate(R.id.reviewCreateFragment, args);
        });
        root.findViewById(R.id.textDetailLikes).setOnClickListener(v -> {
            if (likeBusy || !repository.signedIn()) return;
            likeBusy = true;
            v.setEnabled(false);
            repository.setLiked(postId, !liked).addOnCompleteListener(task -> {
                likeBusy = false;
                if (!alive) return;
                v.setEnabled(true);
                if (!task.isSuccessful()) failure("좋아요를 저장하지 못했습니다.");
            });
        });
        bookmark.setOnClickListener(v -> {
            if (bookmarkBusy || !repository.signedIn()) return;
            bookmarkBusy = true;
            bookmark.setEnabled(false);
            repository.setBookmarked(postId, !bookmarked).addOnCompleteListener(task -> {
                bookmarkBusy = false;
                if (!alive) return;
                bookmark.setEnabled(true);
                if (!task.isSuccessful()) failure("북마크를 저장하지 못했습니다.");
            });
        });
        state.completed.observe(fragment.getViewLifecycleOwner(), version -> {
            if (!alive) return;
            resetComposer();
            listenEntries();
        });
        root.findViewById(R.id.btnDiscussionRetry).setOnClickListener(v -> { stop(); start(); });
    }
    void start() {
        if (alive) return;
        alive = true;
        resetComposer();
        root.findViewById(R.id.textDetailLikes).setEnabled(false);
        bookmark.setEnabled(false);
        root.findViewById(R.id.textDiscussionError).setVisibility(View.GONE);
        root.findViewById(R.id.btnDiscussionRetry).setVisibility(View.GONE);
        listeners.add(repository.post(postId).addSnapshotListener((post, error) -> {
            if (!alive) return;
            if (error != null) { failure("반응 정보를 불러오지 못했습니다."); return; }
            if (post == null || !post.exists()) return;
            title = post.getString("title");
            postAuthorId = post.getString("authorId");
            reviewCount = PostInteractions.count(post, "reviewCount");
            commentCount = PostInteractions.count(post, "commentCount");
            ((TextView) root.findViewById(R.id.textDetailLikes)).setText("좋아요 " + PostInteractions.count(post, "likeCount"));
            Number average = (Number) post.get("ratingAverage");
            float rating = average == null ? 0 : average.floatValue();
            ((TextView) root.findViewById(R.id.textDetailRating)).setText(String.format(Locale.KOREA, "%.1f", rating));
            ((PostStarsView) root.findViewById(R.id.detailAverageStars)).setRating(rating);
            ((TextView) root.findViewById(R.id.textDetailReviewCount)).setText(reviewCount + "개의 운동 후기");
            tabs();
        }));
        if (repository.signedIn()) {
            listeners.add(repository.like(postId).addSnapshotListener((doc, error) -> {
                if (!alive) return;
                if (error != null) { failure("좋아요 상태를 불러오지 못했습니다."); return; }
                liked = doc != null && doc.exists();
                TextView heart = root.findViewById(R.id.textDetailLikes);
                heart.setContentDescription(liked ? "좋아요 취소" : "좋아요 누르기");
                heart.setEnabled(!likeBusy);
                heart.setSelected(liked);
            }));
            listeners.add(repository.bookmark(postId).addSnapshotListener((doc, error) -> {
                if (!alive) return;
                if (error != null) { failure("북마크 상태를 불러오지 못했습니다."); return; }
                bookmarked = doc != null && doc.exists();
                bookmark.setText(bookmarked ? "저장됨" : "저장");
                bookmark.setSelected(bookmarked);
                bookmark.setEnabled(!bookmarkBusy);
            }));
        }
        select(state.kind());
    }
    void stop() {
        alive = false;
        for (ListenerRegistration listener : listeners) listener.remove();
        listeners.clear();
        clearEntries();
    }
    private void resetComposer() {
        LinearLayout composer = root.findViewById(R.id.commentComposer);
        composer.removeAllViews();
        composer(composer, "comment", null);
    }
    private void clearEntries() {
        if (entries != null) entries.remove();
        entries = null;
        for (ListenerRegistration listener : replyListeners) listener.remove();
        replyListeners.clear();
        clearReactions();
    }
    private void clearReactions() {
        for (ListenerRegistration listener : reactionListeners.values()) listener.remove();
        reactionListeners.clear();
    }
    private void clearReplyReactions(String parentPath) {
        String prefix = parentPath + "/replies/";
        for (String path : new ArrayList<>(reactionListeners.keySet())) {
            if (path.startsWith(prefix)) reactionListeners.remove(path).remove();
        }
    }
    private void tabs() {
        boolean review = "reviews".equals(state.kind());
        reviews.setText("후기 " + reviewCount);
        comments.setText("댓글 " + commentCount);
        for (Button tab : new Button[]{reviews, comments}) {
            boolean selected = (tab == reviews) == review;
            tab.setSelected(selected);
            tab.setTextColor(color(selected ? R.color.detail_primary : R.color.detail_secondary));
            PostDetailUi.font(tab, selected ? R.font.pretendard_semibold : R.font.pretendard_medium);
        }
        root.findViewById(R.id.reviewSummary).setVisibility(review ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.btnWriteReview).setVisibility(review ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.commentComposerSection).setVisibility(review ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.commentComposer).setVisibility(review ? View.GONE : View.VISIBLE);
    }
    private void select(String kind) {
        if (!kind.equals(state.kind())) limit = 20;
        state.kind(kind);
        tabs();
        listenEntries();
    }
    private void listenEntries() {
        clearEntries();
        if (!alive) return;
        list.removeAllViews();
        list.addView(message("불러오는 중…"));
        entries = repository.post(postId).collection(state.kind()).orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit + 1L).addSnapshotListener((snapshot, error) -> {
                    if (!alive) return;
                    if (error != null) {
                        list.removeAllViews();
                        list.addView(message("목록을 불러오지 못했습니다."));
                        failure("네트워크와 Firestore 접근 권한을 확인해 주세요.");
                        return;
                    }
                    for (ListenerRegistration listener : replyListeners) listener.remove();
                    replyListeners.clear();
                    clearReactions();
                    list.removeAllViews();
                    if (snapshot == null || snapshot.isEmpty()) {
                        list.addView(message("reviews".equals(state.kind()) ? "첫 운동 후기를 남겨 보세요." : "궁금한 점이나 자유로운 이야기를 남겨 보세요."));
                        return;
                    }
                    List<DocumentSnapshot> docs = snapshot.getDocuments();
                    for (int i = 0; i < Math.min(limit, docs.size()); i++) {
                        if (i > 0) list.addView(divider());
                        entry(docs.get(i));
                    }
                    if (docs.size() > limit) {
                        Button more = button("더 보기", true);
                        more.setOnClickListener(v -> { limit += 20; listenEntries(); });
                        list.addView(more);
                    }
                });
    }
    private void entry(DocumentSnapshot doc) {
        LinearLayout row = row();
        row.setGravity(Gravity.TOP);
        row.setPadding(0, dp(16), 0, dp(16));
        ImageView avatar = avatar(34);
        row.addView(avatar, new LinearLayout.LayoutParams(dp(34), dp(34)));
        LinearLayout content = column();
        LinearLayout.LayoutParams contentParams = new LinearLayout.LayoutParams(0, -2, 1);
        contentParams.leftMargin = dp(12);
        row.addView(content, contentParams);
        list.addView(row);
        author(content, avatar, doc, false);
        if (doc.contains("rating")) {
            float rating = (float) PostInteractions.count(doc, "rating");
            LinearLayout starsRow = row();
            PostStarsView stars = new PostStarsView(root.getContext());
            stars.setRating(rating);
            starsRow.addView(stars, new LinearLayout.LayoutParams(dp(75), dp(15)));
            TextView score = text(String.format(Locale.KOREA, "%.1f", rating), 12, R.color.detail_icon, false);
            score.setPadding(dp(4), 0, 0, 0);
            starsRow.addView(score);
            content.addView(starsRow);
        }
        TextView body = text(doc.getString("content"), 14, R.color.detail_body, false);
        body.setPadding(0, dp(8), 0, dp(4));
        body.setLineSpacing(dp(5), 1);
        body.setTextIsSelectable(true);
        content.addView(body);
        String key = doc.getReference().getPath();
        LinearLayout actions = row();
        actions.addView(likes(doc));
        Button reply = button("답글 달기", false);
        LinearLayout.LayoutParams replyParams = new LinearLayout.LayoutParams(-2, dp(36));
        replyParams.leftMargin = dp(12);
        actions.addView(reply, replyParams);
        content.addView(actions);
        long count = PostInteractions.count(doc, "replyCount");
        Button toggle = button("", true);
        toggle.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
        content.addView(toggle, new LinearLayout.LayoutParams(-2, dp(36)));
        LinearLayout rows = column();
        content.addView(rows);
        LinearLayout compose = column();
        content.addView(compose);
        Runnable toggleLabel = () -> toggle.setText("답글 " + count + "개 " + (state.expanded.contains(key) ? "접기 ⌃" : "보기 ⌄"));
        toggleLabel.run();
        if (state.expanded.contains(key)) replyPage(doc.getReference(), rows, 20);
        else rows.setVisibility(View.GONE);
        if (state.composing.contains(key)) composer(compose, key, doc.getReference());
        toggle.setOnClickListener(v -> {
            if (state.expanded.remove(key)) rows.setVisibility(View.GONE);
            else {
                state.expanded.add(key);
                rows.setVisibility(View.VISIBLE);
                if (rows.getChildCount() == 0) replyPage(doc.getReference(), rows, 20);
            }
            toggleLabel.run();
        });
        reply.setOnClickListener(v -> {
            state.composing.add(key);
            if (compose.getChildCount() == 0) composer(compose, key, doc.getReference());
            compose.setVisibility(View.VISIBLE);
            compose.requestFocus();
        });
    }
    private void replyPage(DocumentReference parent, LinearLayout rows, int size) {
        final ListenerRegistration[] registration = new ListenerRegistration[1];
        registration[0] = parent.collection("replies").orderBy("createdAt").limit(size + 1L)
                .addSnapshotListener((snapshot, error) -> {
                    if (!alive) return;
                    clearReplyReactions(parent.getPath());
                    rows.removeAllViews();
                    if (error != null) {
                        rows.addView(message("답글을 불러오지 못했습니다."));
                        Button retry = button("답글 다시 불러오기", true);
                        retry.setOnClickListener(v -> {
                            registration[0].remove(); replyListeners.remove(registration[0]);
                            replyPage(parent, rows, size);
                        });
                        rows.addView(retry);
                        return;
                    }
                    if (snapshot == null) return;
                    List<DocumentSnapshot> docs = snapshot.getDocuments();
                    for (int i = 0; i < Math.min(size, docs.size()); i++) {
                        DocumentSnapshot doc = docs.get(i);
                        LinearLayout row = row();
                        row.setGravity(Gravity.TOP);
                        row.setPadding(0, dp(8), 0, dp(8));
                        ImageView arrow = new ImageView(root.getContext());
                        arrow.setImageResource(R.drawable.detail_ic_reply);
                        arrow.setImageTintList(ColorStateList.valueOf(0xFFB8C0CD));
                        row.addView(arrow, new LinearLayout.LayoutParams(dp(16), dp(16)));
                        ImageView avatar = avatar(27);
                        LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(dp(27), dp(27));
                        avatarParams.leftMargin = dp(6);
                        row.addView(avatar, avatarParams);
                        LinearLayout body = column();
                        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(0, -2, 1);
                        bodyParams.leftMargin = dp(8);
                        row.addView(body, bodyParams);
                        author(body, avatar, doc, true);
                        TextView replyText = text(doc.getString("content"), 14, R.color.detail_body, false);
                        replyText.setLineSpacing(dp(5), 1);
                        replyText.setPadding(0, dp(4), 0, dp(8));
                        replyText.setTextIsSelectable(true);
                        body.addView(replyText);
                        LinearLayout replyActions = row();
                        replyActions.addView(likes(doc));
                        if (repository.userId() != null && repository.userId().equals(doc.getString("authorId"))) {
                            Button manage = button("수정 · 삭제", false);
                            replyActions.addView(manage);
                            manage.setOnClickListener(v -> entryMenu(manage, doc));
                        }
                        body.addView(replyActions);
                        rows.addView(row);
                    }
                    if (docs.size() > size) {
                        Button more = button("답글 더 보기", true);
                        more.setOnClickListener(v -> {
                            registration[0].remove(); replyListeners.remove(registration[0]);
                            replyPage(parent, rows, size + 20);
                        });
                        rows.addView(more);
                    }
                });
        replyListeners.add(registration[0]);
    }
    private void composer(LinearLayout container, String key, DocumentReference parent) {
        boolean isReply = parent != null;
        LinearLayout panel = column();
        container.addView(panel);
        if (isReply) {
            panel.setBackgroundResource(R.drawable.detail_reply_input);
            panel.setPadding(dp(12), dp(12), dp(12), dp(8));
        }
        LinearLayout row = row();
        panel.addView(row);
        if (!isReply) {
            ImageView profile = avatar(32);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(32), dp(32));
            p.rightMargin = dp(8);
            row.addView(profile, p);
            String uid = repository.userId();
            if (uid != null) repository.profile(uid).get().addOnSuccessListener(doc -> {
                if (!alive) return;
                PostDetailUi.avatar(profile, doc.getString("profileImagePath"));
                ShopCatalog.showFrameOver(profile, doc);
            });
        }
        EditText input = new EditText(root.getContext());
        input.setTag(isReply ? "replyInput" : "commentInput");
        input.setHint(isReply ? "답글을 입력해주세요." : "댓글을 입력해주세요.");
        input.setTextSize(14);
        PostDetailUi.font(input, R.font.pretendard_regular);
        input.setTextColor(color(R.color.detail_body));
        input.setHintTextColor(color(R.color.detail_secondary));
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1000)});
        input.setMaxLines(5);
        input.setMinHeight(dp(44));
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        input.setBackgroundResource(R.drawable.detail_input);
        input.setText(state.draft(key));
        input.setEnabled(!state.sending.contains(key));
        input.setSaveEnabled(false);
        row.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        Button send = button("등록", true);
        send.setTextSize(14);
        send.setTag(isReply ? "replySend" : "commentSend");
        send.setContentDescription(isReply ? "답글 등록" : "댓글 등록");
        send.setTextColor(androidx.core.content.ContextCompat.getColorStateList(root.getContext(), R.color.detail_action));
        send.setEnabled(!state.sending.contains(key) && !input.getText().toString().trim().isEmpty());
        if (isReply) {
            LinearLayout buttons = row(); buttons.setGravity(Gravity.END);
            Button cancel = button("취소", false);
            cancel.setOnClickListener(v -> { state.composing.remove(key); container.removeAllViews(); });
            buttons.addView(cancel, new LinearLayout.LayoutParams(dp(48), dp(40)));
            buttons.addView(send, new LinearLayout.LayoutParams(dp(48), dp(40)));
            panel.addView(buttons);
        } else row.addView(send, new LinearLayout.LayoutParams(dp(48), dp(44)));
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                state.draft(key, s.toString());
                send.setEnabled(!state.sending.contains(key) && !s.toString().trim().isEmpty());
            }
            public void afterTextChanged(Editable s) { }
        });
        send.setOnClickListener(v -> {
            String body = input.getText().toString().trim();
            if (body.isEmpty() || !state.sending.add(key)) return;
            send.setEnabled(false); input.setEnabled(false);
            String requestId = state.draft(key + ":request");
            if (requestId.isEmpty()) { requestId = UUID.randomUUID().toString(); state.draft(key + ":request", requestId); }
            Task<Void> task = parent == null ? repository.addEntry(postId, "comments", requestId, body, 0)
                    : repository.addReply(parent, requestId, body);
            task.addOnCompleteListener(result -> {
                state.sending.remove(key);
                if (result.isSuccessful()) {
                    state.draft(key, ""); state.draft(key + ":request", ""); state.composing.remove(key);
                    if (parent != null) state.expanded.add(key);
                }
                state.completed();
                if (!alive) return;
                if (!result.isSuccessful()) failure("등록하지 못했습니다. 입력한 내용은 유지됩니다. 다시 시도해 주세요.");
            });
        });
    }
    private void author(LinearLayout container, ImageView avatar, DocumentSnapshot doc, boolean reply) {
        String uid = doc.getString("authorId");
        LinearLayout header = row();
        TextView name = text("회원", reply ? 12 : 14, R.color.detail_title, true);
        name.setMaxLines(1); name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(name, new LinearLayout.LayoutParams(-2, -2));
        if (reply && uid != null && uid.equals(postAuthorId)) {
            TextView badge = text("작성자", 11, R.color.detail_primary, false);
            badge.setPadding(dp(4), 0, 0, 0); header.addView(badge);
        }
        TextView time = text(relativeTime(doc), 11, R.color.detail_time, false);
        time.setPadding(dp(4), 0, 0, 0);
        header.addView(time, new LinearLayout.LayoutParams(0, -2, 1));
        if (!reply) {
            AppCompatImageButton more = new AppCompatImageButton(root.getContext());
            more.setImageResource(R.drawable.detail_ic_more);
            more.setImageTintList(ColorStateList.valueOf(color(R.color.detail_time)));
            more.setBackgroundResource(android.R.color.transparent);
            more.setPadding(dp(8), dp(2), 0, dp(2));
            more.setContentDescription("댓글 또는 후기 더보기");
            more.setOnClickListener(v -> entryMenu(v, doc));
            header.addView(more, new LinearLayout.LayoutParams(dp(24), dp(24)));
        }
        container.addView(header);
        if (uid == null) return;
        java.util.function.Consumer<DocumentSnapshot> bind = profile -> {
            String nickname = profile.getString("nickname");
            name.setText(nickname == null || nickname.trim().isEmpty() ? "닉네임 미설정" : nickname);
            PostDetailUi.avatar(avatar, profile.getString("profileImagePath"));
            ShopCatalog.showFrameOver(avatar, profile);
        };
        if (profiles.containsKey(uid)) bind.accept(profiles.get(uid));
        else repository.profile(uid).get().addOnSuccessListener(profile -> {
            if (!alive) return;
            profiles.put(uid, profile); bind.accept(profile);
        });
    }
    private void entryMenu(View anchor, DocumentSnapshot doc) {
        PopupMenu menu = new PopupMenu(new androidx.appcompat.view.ContextThemeWrapper(anchor.getContext(), R.style.GymRatsPostPopupTheme), anchor);
        menu.getMenu().add("내용 복사").setOnMenuItemClickListener(item -> {
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                    anchor.getContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("GymRats", doc.getString("content")));
            return true;
        });
        if (repository.userId() != null && repository.userId().equals(doc.getString("authorId"))) {
            menu.getMenu().add("수정").setOnMenuItemClickListener(item -> { editEntry(doc); return true; });
            menu.getMenu().add("삭제").setOnMenuItemClickListener(item -> {
                new AlertDialog.Builder(fragment.requireContext()).setMessage("이 글을 삭제할까요?")
                        .setNegativeButton("취소", null).setPositiveButton("삭제", (dialog, which) ->
                                repository.deleteEntry(doc.getReference()).addOnCompleteListener(result -> {
                                    if (alive && !result.isSuccessful()) {
                                        android.util.Log.e("PostDiscussion", "Entry deletion failed", result.getException());
                                        failure(deleteError(result.getException()));
                                    }
                                })).show();
                return true;
            });
        }
        menu.show();
    }
    private String deleteError(Exception error) {
        if (error instanceof com.google.firebase.firestore.FirebaseFirestoreException
                && ((com.google.firebase.firestore.FirebaseFirestoreException) error).getCode()
                == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED)
            return "Firebase 규칙이 삭제를 거부했습니다. 글과 집계값 수정 권한을 확인해 주세요.";
        return error == null ? "삭제하지 못했습니다." : "삭제 실패: " + error.getMessage();
    }
    private void editEntry(DocumentSnapshot doc) {
        boolean review = "reviews".equals(doc.getReference().getParent().getId());
        LinearLayout panel = column();
        panel.setPadding(dp(20), dp(8), dp(20), 0);
        com.gymrats.ui.common.EditFieldLabel.add(panel, "내용");
        EditText input = new EditText(fragment.requireContext());
        input.setText(doc.getString("content"));
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(review ? 500 : 1000)});
        panel.addView(input);
        android.widget.RatingBar stars = null;
        if (review) {
            com.gymrats.ui.common.EditFieldLabel.add(panel, "별점");
            stars = new android.widget.RatingBar(fragment.requireContext());
            stars.setNumStars(5); stars.setStepSize(1); stars.setRating(PostInteractions.count(doc, "rating"));
            panel.addView(stars, new LinearLayout.LayoutParams(-2, -2));
        }
        android.widget.RatingBar rating = stars;
        AlertDialog dialog = new AlertDialog.Builder(fragment.requireContext()).setTitle(review ? "후기 수정" : "댓글 수정")
                .setView(panel).setNegativeButton("취소", null).setPositiveButton("저장", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            repository.editEntry(doc.getReference(), input.getText().toString(), rating == null ? null : (int) rating.getRating())
                    .addOnCompleteListener(result -> {
                        if (!alive) return;
                        if (result.isSuccessful()) dialog.dismiss(); else failure("수정하지 못했습니다. 내용을 확인해 주세요.");
                    });
        }));
        dialog.show();
    }
    private String relativeTime(DocumentSnapshot doc) {
        if (doc.getTimestamp("createdAt") == null) return "전송 중";
        long minutes = Math.max(0, (System.currentTimeMillis() - doc.getTimestamp("createdAt").toDate().getTime()) / 60000);
        if (minutes < 1) return "방금 전";
        if (minutes < 60) return minutes + "분 전";
        if (minutes < 1440) return minutes / 60 + "시간 전";
        return minutes / 1440 + "일 전";
    }
    private TextView likes(DocumentSnapshot doc) {
        TextView likes = text(String.valueOf(PostInteractions.count(doc, "likeCount")), 12, R.color.detail_icon, false);
        android.graphics.drawable.Drawable icon = androidx.appcompat.content.res.AppCompatResources.getDrawable(root.getContext(), R.drawable.detail_thumb).mutate();
        icon.setBounds(0, 0, dp(12), dp(12));
        likes.setCompoundDrawables(icon, null, null, null);
        likes.setCompoundDrawablePadding(dp(4));
        ColorStateList tint = androidx.core.content.ContextCompat.getColorStateList(root.getContext(), R.color.detail_thumb_reaction);
        likes.setTextColor(tint);
        TextViewCompat.setCompoundDrawableTintList(likes, tint);
        likes.setMinHeight(dp(36));
        likes.setGravity(Gravity.CENTER_VERTICAL);
        likes.setPadding(dp(4), 0, dp(8), 0);
        android.util.TypedValue ripple = new android.util.TypedValue();
        root.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        likes.setBackgroundResource(ripple.resourceId);
        likes.setClickable(true);
        likes.setFocusable(true);
        long count = PostInteractions.count(doc, "likeCount");
        likes.setContentDescription("좋아요 누르기, " + count + "개");
        likes.setEnabled(false);
        if (!repository.signedIn()) {
            likes.setContentDescription("로그인 후 좋아요를 누를 수 있습니다. " + count + "개");
            return likes;
        }
        DocumentReference entry = doc.getReference();
        likes.setTag("entryLike:" + entry.getPath());
        boolean[] busy = {false};
        likes.setOnClickListener(v -> {
            if (busy[0]) return;
            busy[0] = true;
            likes.setEnabled(false);
            repository.setEntryLiked(entry, !likes.isSelected()).addOnCompleteListener(task -> {
                busy[0] = false;
                if (!alive || !likes.isAttachedToWindow()) return;
                likes.setEnabled(true);
                if (!task.isSuccessful()) {
                    android.util.Log.w("PostDiscussion", "Entry like failed: " + entry.getPath(), task.getException());
                    Toast.makeText(fragment.requireContext(), "좋아요를 저장하지 못했습니다.", Toast.LENGTH_SHORT).show();
                }
            });
        });
        ListenerRegistration previous = reactionListeners.remove(entry.getPath());
        if (previous != null) previous.remove();
        reactionListeners.put(entry.getPath(), repository.entryLike(entry).addSnapshotListener((vote, error) -> {
            if (!alive || !likes.isAttachedToWindow()) return;
            if (error != null) {
                android.util.Log.w("PostDiscussion", "Entry like state failed: " + entry.getPath(), error);
                likes.setEnabled(false);
                return;
            }
            boolean selected = vote != null && vote.exists();
            likes.setSelected(selected);
            likes.setEnabled(!busy[0]);
            likes.setContentDescription((selected ? "좋아요 취소, " : "좋아요 누르기, ") + count + "개");
        }));
        return likes;
    }
    private void failure(String message) {
        TextView error = root.findViewById(R.id.textDiscussionError);
        error.setText(message); error.setVisibility(View.VISIBLE);
        root.findViewById(R.id.btnDiscussionRetry).setVisibility(View.VISIBLE);
        Toast.makeText(fragment.requireContext(), message, Toast.LENGTH_SHORT).show();
    }
    private int color(int id) { return root.getContext().getColor(id); }
    private int dp(int value) { return PostDetailUi.dp(root.getContext(), value); }
    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(root.getContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return layout;
    }
    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(root.getContext());
        layout.setGravity(Gravity.CENTER_VERTICAL);
        layout.setBaselineAligned(false);
        layout.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return layout;
    }
    private ImageView avatar(int size) {
        ImageView avatar = new ImageView(root.getContext());
        PostDetailUi.avatar(avatar, null);
        avatar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return avatar;
    }
    private View divider() {
        View line = new View(root.getContext());
        line.setBackgroundColor(color(R.color.detail_line));
        line.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(1)));
        return line;
    }
    private TextView message(String value) {
        TextView text = text(value, 14, R.color.detail_secondary, false);
        text.setPadding(0, dp(24), 0, dp(24)); return text;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(root.getContext());
        view.setText(value); view.setTextSize(size); view.setTextColor(color(color));
        view.setIncludeFontPadding(false);
        PostDetailUi.font(view, bold ? R.font.pretendard_semibold : R.font.pretendard_regular);
        return view;
    }
    private Button button(String title, boolean primary) {
        Button button = new AppCompatButton(root.getContext(), null, 0);
        button.setText(title); button.setGravity(Gravity.CENTER); button.setMinHeight(0); button.setMinimumHeight(0);
        button.setMinWidth(0); button.setMinimumWidth(0); button.setPadding(0, 0, 0, 0);
        button.setTextSize(12); button.setAllCaps(false); button.setIncludeFontPadding(false);
        button.setTextColor(color(primary ? R.color.detail_primary : R.color.detail_icon));
        PostDetailUi.font(button, R.font.pretendard_regular);
        android.util.TypedValue ripple = new android.util.TypedValue();
        root.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        button.setBackgroundResource(ripple.resourceId);
        return button;
    }
}
