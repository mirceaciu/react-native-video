package com.brentvatne.exoplayer;

import android.content.Context;
import android.os.Handler;

import com.google.android.exoplayer2.DefaultRenderersFactory;
import com.google.android.exoplayer2.Renderer;
import com.google.android.exoplayer2.mediacodec.MediaCodecSelector;
import com.google.android.exoplayer2.video.MediaCodecVideoRenderer;
import com.google.android.exoplayer2.video.VideoRendererEventListener;

import java.util.ArrayList;
import java.util.Locale;

/**
 * DefaultRenderersFactory whose video renderer never moves a running decoder to another surface on
 * decoders known to break when it does.
 *
 * When playback starts before the SurfaceView's surface exists, ExoPlayer starts the decoder on a
 * placeholder surface and later calls MediaCodec.setOutputSurface to move it to the real one. The
 * Goke hardware decoder (c2.goke.avc.decoder, RP6760 boxes) handles that badly: either the hardware
 * video plane drops frames from then on, or the decoder dies (DEAD_OBJECT) and playback freezes.
 * Flagging the decoder with codecNeedsSetOutputSurfaceWorkaround makes ExoPlayer skip the
 * placeholder, wait for the real surface, and recreate the decoder whenever the surface changes.
 */
public class SurfaceSwitchSafeRenderersFactory extends DefaultRenderersFactory {

    public SurfaceSwitchSafeRenderersFactory(Context context) {
        super(context);
    }

    @Override
    protected void buildVideoRenderers(
            Context context,
            int extensionRendererMode,
            MediaCodecSelector mediaCodecSelector,
            boolean enableDecoderFallback,
            Handler eventHandler,
            VideoRendererEventListener eventListener,
            long allowedVideoJoiningTimeMs,
            ArrayList<Renderer> out) {
        // Let the default build its renderers, then swap its MediaCodec one for ours.
        ArrayList<Renderer> defaults = new ArrayList<>();
        super.buildVideoRenderers(context, extensionRendererMode, mediaCodecSelector,
                enableDecoderFallback, eventHandler, eventListener, allowedVideoJoiningTimeMs, defaults);

        for (Renderer renderer : defaults) {
            if (renderer.getClass() == MediaCodecVideoRenderer.class) {
                out.add(new SurfaceSwitchSafeVideoRenderer(context, mediaCodecSelector,
                        allowedVideoJoiningTimeMs, enableDecoderFallback, eventHandler, eventListener,
                        MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY));
            } else {
                out.add(renderer);
            }
        }
    }

    static boolean breaksOnSurfaceSwitch(String codecName) {
        return codecName != null && codecName.toLowerCase(Locale.US).contains(".goke.");
    }

    private static class SurfaceSwitchSafeVideoRenderer extends MediaCodecVideoRenderer {

        SurfaceSwitchSafeVideoRenderer(Context context, MediaCodecSelector mediaCodecSelector,
                                       long allowedJoiningTimeMs, boolean enableDecoderFallback,
                                       Handler eventHandler, VideoRendererEventListener eventListener,
                                       int maxDroppedFramesToNotify) {
            super(context, mediaCodecSelector, allowedJoiningTimeMs, enableDecoderFallback,
                    eventHandler, eventListener, maxDroppedFramesToNotify);
        }

        @Override
        protected boolean codecNeedsSetOutputSurfaceWorkaround(String name) {
            return breaksOnSurfaceSwitch(name) || super.codecNeedsSetOutputSurfaceWorkaround(name);
        }
    }
}
