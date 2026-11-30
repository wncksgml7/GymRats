package com.gymrats.ui.community;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import com.gymrats.R;
import java.util.Locale;

/** Five vector stars with continuous clipping for fractional averages. */
public final class PostStarsView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float rating;
    public PostStarsView(Context context) { super(context); }
    public PostStarsView(Context context, AttributeSet attrs) { super(context, attrs); }
    public void setRating(float value) {
        rating = Math.max(0, Math.min(5, value));
        setContentDescription(String.format(Locale.KOREA, "별점 %.1f / 5", rating));
        invalidate();
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cell = getWidth() / 5f, size = Math.min(cell, getHeight());
        for (int star = 0; star < 5; star++) {
            float cx = cell * (star + .5f), cy = getHeight() / 2f;
            Path path = new Path();
            for (int point = 0; point < 10; point++) {
                double angle = Math.PI * point / 5 - Math.PI / 2;
                float radius = size * (point % 2 == 0 ? .48f : .215f);
                float x = cx + (float) Math.cos(angle) * radius;
                float y = cy + (float) Math.sin(angle) * radius;
                if (point == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            paint.setColor(getContext().getColor(R.color.detail_star_empty));
            canvas.drawPath(path, paint);
            canvas.save();
            float fraction = Math.max(0, Math.min(1, rating - star));
            canvas.clipRect(cx - size / 2, 0, cx - size / 2 + size * fraction, getHeight());
            paint.setColor(getContext().getColor(R.color.detail_star));
            canvas.drawPath(path, paint);
            canvas.restore();
        }
    }
}
