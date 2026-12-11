package local.cameradiary;

import android.app.Activity;
import android.app.Instrumentation;
import android.media.MediaExtractor;
import android.media.MediaMetadataRetriever;
import android.os.Bundle;
import java.io.File;

public final class SegmentsCheck extends Instrumentation {
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    @Override public void onStart() {
        Bundle report = new Bundle();
        try {
            File cache = getTargetContext().getCacheDir();
            File source = new File(cache, "segment-fixture.mp4");
            File album = new File(cache, "qa-segments");
            if (!album.mkdir()) throw new AssertionError("Fresh output directory required");
            MediaMetadataRetriever original = new MediaMetadataRetriever();
            original.setDataSource(source.getPath());
            long sourceLength = Long.parseLong(original.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            original.release();
            int count = VideoSegments.save(source, album, 5);
            File[] clips = album.listFiles();
            if (count != 2 || clips == null || clips.length != 2) throw new AssertionError("count=" + count);
            long max = 0, sum = 0;
            for (File clip : clips) {
                MediaMetadataRetriever meta = new MediaMetadataRetriever();
                try {
                    meta.setDataSource(clip.getPath());
                    long length = Long.parseLong(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                    max = Math.max(max, length);
                    sum += length;
                    if (!"90".equals(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION))) throw new AssertionError("Rotation lost");
                    if (!"yes".equals(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))) throw new AssertionError("Audio lost");
                    if (meta.getFrameAtTime(0) == null) throw new AssertionError("Cannot decode start frame");
                } finally { meta.release(); }
                MediaExtractor data = new MediaExtractor();
                try {
                    data.setDataSource(clip.getPath());
                    for (int i=0; i<data.getTrackCount(); i++) {
                        if (!data.getTrackFormat(i).getString("mime").startsWith("video/")) continue;
                        data.selectTrack(i);
                        if ((data.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) == 0)
                            throw new AssertionError("Segment has no initial sync frame");
                    }
                } finally { data.release(); }
            }
            if (max < 300000 || Math.abs(sum - sourceLength) > 500) throw new AssertionError("source=" + sourceLength + " longest=" + max + " sum=" + sum);
            report.putString("stream","PASS: 2 clips, source duration " + sourceLength + " ms, total duration " + sum + " ms, longest " + max + " ms, both decode at start and preserve audio and 90-degree rotation.\n");
            finish(Activity.RESULT_OK,report);
        } catch(Throwable error) {
            report.putString("stream","FAIL: " + android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED,report);
        }
    }
}
