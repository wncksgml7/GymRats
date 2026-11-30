package com.gymrats.ui.community;

import android.os.Bundle;
import android.widget.FrameLayout;
import androidx.appcompat.app.AppCompatActivity;
import com.gymrats.R;

/** Instrumentation host only. Not registered in release builds or exported. */
public final class PostDetailPreviewActivity extends AppCompatActivity {
    @Override public void onCreate(Bundle state) {
        setTheme(R.style.PostDetailTheme);
        super.onCreate(state);
        FrameLayout frame = new FrameLayout(this);
        frame.setId(R.id.fragmentContainer);
        setContentView(frame);
        androidx.core.view.WindowCompat.getInsetsController(getWindow(), frame)
                .setAppearanceLightStatusBars(true);
        androidx.core.view.WindowCompat.getInsetsController(getWindow(), frame)
                .setAppearanceLightNavigationBars(true);
    }
}
