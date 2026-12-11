package local.cameradiary;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateUtils;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;

final class AudioPlayerView extends LinearLayout {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final TextView time;
    private final SeekBar progress;
    private final Button toggle;
    private MediaPlayer player;
    private int duration;
    private boolean ready;
    private boolean dragging;
    private boolean allowAutoplay;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!ready) return;
            if (!dragging) showPosition(player.getCurrentPosition());
            if (player.isPlaying()) handler.postDelayed(this, 250);
        }
    };

    AudioPlayerView(Context context, File file, boolean autoplay) {
        super(context);
        setOrientation(VERTICAL);
        allowAutoplay = autoplay;

        time = new TextView(context);
        time.setText("正在加载录音");
        addView(time);
        progress = new SeekBar(context);
        progress.setContentDescription("录音播放进度");
        progress.setEnabled(false);
        addView(progress);
        toggle = new Button(context);
        toggle.setText("播放");
        toggle.setEnabled(false);
        addView(toggle);
        toggle.setOnClickListener(v -> {
            if (!ready) return;
            if (player.isPlaying()) pause();
            else start();
        });
        progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar bar) { dragging = false; }
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (!ready || !fromUser) return;
                player.seekTo(value);
                showTime(value);
            }
        });

        try {
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            player.setOnErrorListener((source, what, extra) -> { fail(); return true; });
            player.setOnPreparedListener(source -> {
                if (source != player) return;
                ready = true;
                duration = Math.max(0, source.getDuration());
                progress.setMax(duration);
                progress.setEnabled(duration > 0);
                toggle.setEnabled(true);
                showPosition(0);
                if (allowAutoplay) start();
            });
            player.setOnCompletionListener(source -> {
                handler.removeCallbacks(tick);
                progress.setProgress(duration);
                showTime(duration);
                toggle.setText("重播");
            });
            player.setDataSource(file.getAbsolutePath());
            player.prepareAsync();
        } catch (IOException | RuntimeException error) {
            fail();
        }
    }

    private void start() {
        if (duration > 0 && progress.getProgress() >= duration) {
            player.seekTo(0);
            showPosition(0);
        }
        player.start();
        toggle.setText("暂停");
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    void pause() {
        allowAutoplay = false;
        handler.removeCallbacks(tick);
        if (!ready) return;
        if (player.isPlaying()) player.pause();
        showPosition(player.getCurrentPosition());
        toggle.setText("播放");
    }

    private void showPosition(int position) {
        progress.setProgress(position);
        showTime(position);
    }

    private void showTime(int position) {
        time.setText(DateUtils.formatElapsedTime(position / 1000) + " / " +
            DateUtils.formatElapsedTime(duration / 1000));
    }

    private void fail() {
        close();
        progress.setEnabled(false);
        toggle.setEnabled(false);
        time.setText("无法播放这段录音");
    }

    void close() {
        handler.removeCallbacks(tick);
        MediaPlayer current = player;
        player = null;
        ready = false;
        if (current != null) current.release();
    }

    @Override protected void onDetachedFromWindow() {
        close();
        super.onDetachedFromWindow();
    }
}
