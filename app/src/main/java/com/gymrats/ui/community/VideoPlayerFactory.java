package com.gymrats.ui.community;

import android.content.Context;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil;
import java.util.ArrayList;
import java.util.List;

/** Uses the same decoder selection for post detail and World Cup playback. */
@UnstableApi
public final class VideoPlayerFactory {
    private VideoPlayerFactory() { }

    public static ExoPlayer create(Context context) {
        Context app = context.getApplicationContext();
        DefaultRenderersFactory renderers = new DefaultRenderersFactory(app);
        renderers.setEnableDecoderFallback(true);
        renderers.setMediaCodecSelector((mime, secure, tunneling) -> {
            List<MediaCodecInfo> codecs = new ArrayList<>(
                    MediaCodecUtil.getDecoderInfos(mime, secure, tunneling));
            // Goldfish's virtual codec can fail after initialization with a TextureView.
            // Keep normal device ordering and move only the emulator codec to the end.
            codecs.sort(java.util.Comparator.comparing(codec -> codec.name.startsWith("c2.goldfish.")));
            return codecs;
        });
        return new ExoPlayer.Builder(app, renderers).build();
    }
}
