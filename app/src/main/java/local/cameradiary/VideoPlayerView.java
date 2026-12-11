package local.cameradiary;

import android.content.Context;
import android.text.format.DateUtils;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.File;

final class VideoPlayerView extends LinearLayout {
    private final VideoView video;
    private final TextView time;
    private final SeekBar seek;
    private final Button toggle;
    private int duration;
    private boolean ready;
    private boolean ended;
    private boolean autoplay;
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (!ready) return;
            showPosition(video.getCurrentPosition());
            if (video.isPlaying()) postDelayed(this, 400);
        }
    };

    VideoPlayerView(Context context, File file, int height, boolean autoplay) {
        super(context);
        this.autoplay = autoplay;
        setOrientation(VERTICAL);
        video = new VideoView(context);
        addView(video, -1, height);
        time = new TextView(context);
        time.setText("正在加载视频");
        addView(time);
        seek = new SeekBar(context);
        seek.setContentDescription("视频播放进度");
        seek.setEnabled(false);
        addView(seek);
        toggle = new Button(context);
        toggle.setText("播放");
        toggle.setEnabled(false);
        addView(toggle);

        toggle.setOnClickListener(view -> {
            if (!ready) return;
            if (video.isPlaying()) pause();
            else play();
        });
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) { removeCallbacks(refresh); }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                if (ready && video.isPlaying()) postDelayed(refresh, 400);
            }
            @Override public void onProgressChanged(SeekBar bar, int position, boolean fromUser) {
                if (!ready || !fromUser) return;
                ended = false;
                if (!video.isPlaying()) toggle.setText("播放");
                video.seekTo(position);
                showTime(position);
            }
        });
        video.setOnPreparedListener(media -> {
            ready = true;
            duration = Math.max(0, video.getDuration());
            seek.setMax(duration);
            seek.setEnabled(duration > 0 && video.canSeekForward() && video.canSeekBackward());
            toggle.setEnabled(true);
            showPosition(video.getCurrentPosition());
            if (this.autoplay) play();
        });
        video.setOnCompletionListener(media -> {
            removeCallbacks(refresh);
            ended = true;
            showPosition(duration);
            toggle.setText("重播");
        });
        video.setOnErrorListener((media, error, extra) -> {
            ready = false;
            removeCallbacks(refresh);
            seek.setEnabled(false);
            toggle.setEnabled(false);
            time.setText("无法播放这个视频");
            return true;
        });
        video.setVideoPath(file.getAbsolutePath());
    }

    private void play() {
        if (ended) {
            video.seekTo(0);
            ended = false;
        }
        video.start();
        toggle.setText("暂停");
        removeCallbacks(refresh);
        postDelayed(refresh, 200);
    }

    void pause() {
        autoplay = false;
        removeCallbacks(refresh);
        if (!ready || ended) return;
        video.pause();
        showPosition(video.getCurrentPosition());
        toggle.setText("播放");
    }

    private void showPosition(int position) {
        seek.setProgress(position);
        showTime(position);
    }

    private void showTime(int position) {
        time.setText(DateUtils.formatElapsedTime(position / 1000) + " / " +
            DateUtils.formatElapsedTime(duration / 1000));
    }

    void close() {
        ready = false;
        removeCallbacks(refresh);
        video.stopPlayback();
    }

    @Override protected void onDetachedFromWindow() {
        close();
        super.onDetachedFromWindow();
    }
}
