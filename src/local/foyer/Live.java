package local.foyer;

import android.content.Context;
import android.media.MediaPlayer;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import java.io.File;
import java.io.IOException;

/** A silent, looping video behind Home. It plays only while Home is showing, so apps get the video decoder back. */
final class Live implements SurfaceHolder.Callback {
    final SurfaceView view;
    private final Context context;
    private final Runnable shown, gone;
    private MediaPlayer player;
    private File file;
    private long stamp;
    private boolean surface;

    /** shown: the first frame is on screen; gone: the still picture must cover again. */
    Live(Context context, Runnable shown, Runnable gone) {
        this.context = context; this.shown = shown; this.gone = gone;
        view = new SurfaceView(context);
        view.getHolder().addCallback(this);
    }

    /** null stops it. A changed file starts again from the beginning. */
    void play(File wanted) {
        long now = wanted == null ? 0 : wanted.lastModified();
        if (wanted == null || !wanted.equals(file) || now != stamp) release();
        file = wanted; stamp = now;
        if (player != null || file == null || !surface || !file.exists()) return;
        MediaPlayer p = new MediaPlayer();
        player = p;
        try {
            p.setDataSource(file.getPath());
            p.setDisplay(view.getHolder());
            p.setLooping(true);
            p.setVolume(0, 0);
            p.setOnInfoListener((mp, what, extra) -> { if (mp == player && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) shown.run(); return false; });
            p.setOnErrorListener((mp, what, extra) -> { if (mp == player) { Foyer.problem(context, "The video wallpaper stopped (" + what + ")."); file = null; release(); } return true; });
            p.setOnPreparedListener(mp -> { if (mp == player) { mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING); mp.start(); } });
            p.prepareAsync();
        } catch (IOException | RuntimeException e) {
            Foyer.problem(context, "The video wallpaper could not start.");
            file = null; release();
        }
    }

    private void release() {
        if (player == null) return;
        MediaPlayer p = player;
        player = null;
        gone.run();
        p.release();
    }

    @Override public void surfaceCreated(SurfaceHolder holder) { surface = true; play(file); }
    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) { }
    @Override public void surfaceDestroyed(SurfaceHolder holder) { surface = false; release(); }
}
