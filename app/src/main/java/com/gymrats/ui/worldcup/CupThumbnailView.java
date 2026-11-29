package com.gymrats.ui.worldcup;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import androidx.appcompat.widget.AppCompatImageView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import com.google.firebase.storage.FirebaseStorage;
import com.gymrats.R;

/** Shimmer runs only while a thumbnail request is pending and this view is attached. */
public class CupThumbnailView extends AppCompatImageView {
    private final Paint paint = new Paint();
    private ValueAnimator shimmer;
    private boolean loading;
    private int generation;
    private float phase;
    private CustomTarget<Drawable> target;
    public CupThumbnailView(Context context) { this(context, null); }
    public CupThumbnailView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setScaleType(ScaleType.CENTER_CROP);
        setImageResource(R.drawable.cup_preview);
    }
    public void pending() { loading = true; startShimmer(); invalidate(); }
    public void load(String path) {
        final int request = ++generation;
        if (target != null) { Glide.with(getContext()).clear(target); target = null; }
        setImageResource(R.drawable.cup_preview);
        if (path == null || path.isEmpty()) { finish(); return; }
        pending();
        try {
            FirebaseStorage.getInstance().getReference().child(path).getDownloadUrl()
                    .addOnSuccessListener(uri -> {
                        if (request != generation) return;
                        target = new CustomTarget<Drawable>() {
                            @Override public void onResourceReady(Drawable resource, Transition<? super Drawable> transition) {
                                if (request == generation) { setImageDrawable(resource); finish(); }
                            }
                            @Override public void onLoadFailed(Drawable error) { if (request == generation) finish(); }
                            @Override public void onLoadCleared(Drawable placeholder) {}
                        };
                        Glide.with(getContext()).load(uri).into(target);
                    }).addOnFailureListener(error -> { if (request == generation) finish(); });
        } catch (IllegalArgumentException error) { finish(); }
    }
    private void finish() { loading = false; stopShimmer(); invalidate(); }
    private void startShimmer() {
        if (!isAttachedToWindow() || !loading || shimmer != null) return;
        shimmer = ValueAnimator.ofFloat(-1f, 2f);
        shimmer.setDuration(1200);
        shimmer.setRepeatCount(ValueAnimator.INFINITE);
        shimmer.addUpdateListener(a -> { phase = (float) a.getAnimatedValue(); invalidate(); });
        shimmer.start();
    }
    private void stopShimmer() { if (shimmer != null) { shimmer.cancel(); shimmer = null; } }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); startShimmer(); }
    @Override protected void onDetachedFromWindow() {
        generation++; finish();
        if (target != null) { Glide.with(getContext()).clear(target); target = null; }
        super.onDetachedFromWindow();
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!loading) return;
        float x = phase * getWidth();
        paint.setShader(new LinearGradient(x, 0, x + Math.max(1, getWidth()), getHeight(),
                new int[]{0xFFE4E7F1, 0xFFF8FAFF, 0xFFE4E7F1}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
    }
}
