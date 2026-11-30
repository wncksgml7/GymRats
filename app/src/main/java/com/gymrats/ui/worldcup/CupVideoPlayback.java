package com.gymrats.ui.worldcup;

import android.app.Application;
import android.net.Uri;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.ViewModelStore;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.storage.FirebaseStorage;
import com.gymrats.ui.community.VideoPlaybackCache;
import com.gymrats.ui.community.VideoPlayerFactory;

/** One decoder/audio source shared by both candidates; async results are scoped to a matchup. */
@androidx.media3.common.util.UnstableApi
final class CupVideoPlayback {
    private final Application application;
    private final PlayerView[] views;
    private final CupThumbnailView[] posters;
    private final Button[] buttons;
    private final TextView[] labels;
    private final ViewModelStore repairs = new ViewModelStore();
    private final Uri[] uris = new Uri[2];
    private final String[] paths = new String[2];
    private final long[] positions = new long[2];
    private final boolean[] resolving = new boolean[2], repaired = new boolean[2];
    private WorldCupCandidate[] candidates;
    private ExoPlayer player;
    private int active = -1, generation;
    private boolean started, wantsPlayback, demo;

    CupVideoPlayback(Application app, PlayerView top, PlayerView bottom,
                     CupThumbnailView topPoster, CupThumbnailView bottomPoster,
                     Button topButton, Button bottomButton, TextView topStatus, TextView bottomStatus) {
        this(app, new PlayerView[]{top, bottom}, new CupThumbnailView[]{topPoster, bottomPoster},
                new Button[]{topButton, bottomButton}, new TextView[]{topStatus, bottomStatus});
    }
    CupVideoPlayback(Application app, PlayerView view, CupThumbnailView poster, Button play, TextView status) {
        this(app, new PlayerView[]{view}, new CupThumbnailView[]{poster}, new Button[]{play}, new TextView[]{status});
    }
    private CupVideoPlayback(Application app, PlayerView[] views, CupThumbnailView[] posters, Button[] buttons, TextView[] labels) {
        application = app; this.views = views; this.posters = posters; this.buttons = buttons; this.labels = labels;
        for (int i = 0; i < views.length; i++) {
            final int side = i;
            buttons[i].setOnClickListener(v -> play(side));
            posters[i].setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            views[i].setShowNextButton(false); views[i].setShowPreviousButton(false);
        }
    }
    void bind(WorldCupCandidate top, WorldCupCandidate bottom, boolean demo) {
        generation++; releasePlayer(); repairs.clear(); active = -1; wantsPlayback = false; this.demo = demo;
        candidates = new WorldCupCandidate[]{top, bottom};
        for (int i = 0; i < views.length; i++) {
            uris[i] = null; paths[i] = candidates[i].videoPath; positions[i] = 0;
            resolving[i] = false; repaired[i] = false;
            posters[i].load(candidates[i].thumbnailPath); posters[i].setVisibility(View.VISIBLE);
            posters[i].setContentDescription((i == 0 ? "위 후보: " : "아래 후보: ") + candidates[i].title);
            views[i].setVisibility(View.INVISIBLE);
            idle(i, demo ? "예시 후보 · 영상 없음" : "");
            buttons[i].setVisibility(demo ? View.GONE : View.VISIBLE);
        }
    }
    void start() {
        started = true;
        if (active >= 0 && wantsPlayback) play(active);
    }
    void pause() {
        started = false;
        if (player != null) { wantsPlayback = player.getPlayWhenReady(); player.pause(); }
    }
    void stop() { if (started) pause(); releasePlayer(); }
    void dispose() { generation++; stop(); repairs.clear(); candidates = null; }
    private void play(int side) {
        if (!started || candidates == null || demo) return;
        if (active == side && player != null) { player.play(); return; }
        if (active != side) {
            releasePlayer();
            if (active >= 0) idle(active, "");
            active = side;
        }
        wantsPlayback = true;
        if (uris[side] != null) { initialize(side, generation); return; }
        busy(side, "영상 불러오는 중…");
        if (resolving[side]) return;
        resolving[side] = true;
        final int request = generation;
        if (paths[side] != null && !paths[side].isEmpty()) { resolveUrl(side, request); return; }
        // Published cups from before video support only contain a post ID.
        FirebaseFirestore.getInstance().collection("posts").document(candidates[side].postId).get()
                .addOnSuccessListener(post -> {
                    if (request != generation) return;
                    if (!"published".equals(post.getString("status"))) { fail(side, request, "공개 영상을 찾을 수 없습니다"); return; }
                    paths[side] = post.getString("videoPath");
                    if (paths[side] == null || paths[side].isEmpty()) { fail(side, request, "등록된 영상이 없습니다"); return; }
                    resolveUrl(side, request);
                }).addOnFailureListener(error -> {
                    android.util.Log.w("WorldCupVideo", "Candidate post lookup failed", error);
                    fail(side, request, "영상을 불러오지 못했습니다");
                });
    }
    private void resolveUrl(int side, int request) {
        try {
            FirebaseStorage.getInstance().getReference().child(paths[side]).getDownloadUrl()
                    .addOnSuccessListener(uri -> {
                        if (request != generation) return;
                        resolving[side] = false; uris[side] = uri;
                        if (active == side && started && wantsPlayback) initialize(side, request);
                        else idle(side, "");
                    }).addOnFailureListener(error -> {
                        android.util.Log.w("WorldCupVideo", "Video URL lookup failed", error);
                        fail(side, request, "영상 연결 실패 · 다시 시도해주세요");
                    });
        } catch (IllegalArgumentException error) {
            android.util.Log.w("WorldCupVideo", "Invalid video path", error);
            fail(side, request, "영상 주소를 확인할 수 없습니다");
        }
    }
    private void initialize(int side, int request) {
        if (!started || active != side || request != generation || player != null) return;
        ExoPlayer current = VideoPlayerFactory.create(application); player = current;
        current.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true);
        current.setHandleAudioBecomingNoisy(true); current.setRepeatMode(Player.REPEAT_MODE_ONE);
        views[side].setPlayer(current); views[side].setVisibility(View.VISIBLE);
        busy(side, "영상 준비 중…");
        current.addListener(new Player.Listener() {
            private boolean valid() { return player == current && generation == request && active == side; }
            @Override public void onRenderedFirstFrame() {
                if (!valid()) return;
                posters[side].setVisibility(View.INVISIBLE); labels[side].setVisibility(View.GONE);
                buttons[side].setVisibility(View.GONE);
            }
            @Override public void onPlaybackStateChanged(int state) {
                if (!valid()) return;
                if ((state == Player.STATE_READY || state == Player.STATE_ENDED) && current.getDuration() <= 0) {
                    if (!repaired[side]) repair(side, request);
                    else fail(side, request, "이 영상을 재생할 수 없습니다");
                }
            }
            @Override public void onIsPlayingChanged(boolean playing) { if (valid()) views[side].setKeepScreenOn(playing); }
            @Override public void onPlayerError(@NonNull PlaybackException error) {
                if (!valid()) return;
                android.util.Log.w("WorldCupVideo", "Playback failed", error);
                fail(side, request, "재생 실패 · 다시 시도해주세요");
            }
        });
        current.setMediaItem(MediaItem.fromUri(uris[side])); current.seekTo(positions[side]);
        current.prepare(); current.setPlayWhenReady(wantsPlayback); views[side].showController();
    }
    private void repair(int side, int request) {
        releasePlayer(); repaired[side] = true; resolving[side] = true; uris[side] = null;
        busy(side, "기존 영상 재생 준비 중…");
        VideoPlaybackCache cache = new ViewModelProvider(repairs,
                ViewModelProvider.AndroidViewModelFactory.getInstance(application)).get("candidate" + side, VideoPlaybackCache.class);
        cache.prepare(paths[side]).addOnCompleteListener(task -> {
            if (request != generation) return;
            resolving[side] = false;
            if (!task.isSuccessful()) { fail(side, request, "영상을 준비하지 못했습니다"); return; }
            uris[side] = task.getResult();
            if (active == side && started && wantsPlayback) initialize(side, request); else idle(side, "");
        });
    }
    private void releasePlayer() {
        if (player == null) return;
        if (active >= 0) {
            positions[active] = player.getCurrentPosition(); views[active].setPlayer(null);
            views[active].setKeepScreenOn(false); views[active].setVisibility(View.INVISIBLE);
            posters[active].setVisibility(View.VISIBLE);
            idle(active, "");
        }
        ExoPlayer previous = player; player = null; previous.release();
    }
    private void fail(int side, int request, String message) {
        if (request != generation) return;
        resolving[side] = false;
        if (active == side) { releasePlayer(); wantsPlayback = false; }
        uris[side] = null; repaired[side] = false; idle(side, message); buttons[side].setText("다시 재생");
    }
    private void idle(int side, String message) {
        buttons[side].setText("▶ 재생"); buttons[side].setEnabled(true); buttons[side].setVisibility(View.VISIBLE);
        labels[side].setText(message); labels[side].setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
    }
    private void busy(int side, String message) {
        buttons[side].setVisibility(View.GONE); labels[side].setText(message); labels[side].setVisibility(View.VISIBLE);
    }
}
