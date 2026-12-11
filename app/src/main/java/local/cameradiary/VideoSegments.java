package local.cameradiary;

import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.media.MediaCodec.BufferInfo;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Splits a completed recording without decoding or re-encoding it. */
final class VideoSegments {
    static int save(File source, File album, int minutes) throws IOException {
        if (minutes == 0) return 1;
        long intervalUs = minutes * 60_000_000L;
        List<Long> boundaries = boundaries(source, intervalUs);
        if (boundaries.size() < 2) return 1;
        List<File> staged = new ArrayList<>();
        List<File> published = new ArrayList<>();
        boolean complete = false;
        try {
            int orientation = orientation(source);
            for (int i = 0; i < boundaries.size(); i++) {
                File segment = new File(source.getParentFile(), UUID.randomUUID() + ".mp4");
                staged.add(segment);
                long end = i + 1 == boundaries.size() ? Long.MAX_VALUE : boundaries.get(i + 1);
                mux(source, segment, boundaries.get(i), end, orientation);
            }
            for (File segment : staged) {
                File target = new File(album, segment.getName());
                if (!segment.renameTo(target)) throw new IOException("Cannot move segment");
                published.add(target);
            }
            complete = true;
            source.delete();
            return published.size();
        } finally {
            if (!complete) {
                for (File segment : staged) segment.delete();
                for (File segment : published) segment.delete();
            }
        }
    }

    private static List<Long> boundaries(File source, long intervalUs) throws IOException {
        MediaExtractor data = new MediaExtractor();
        try {
            data.setDataSource(source.getPath());
            for (int i = 0; i < data.getTrackCount(); i++) {
                String mime = data.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
                if (mime == null || !mime.startsWith("video/")) continue;
                data.selectTrack(i);
                List<Long> starts = new ArrayList<>();
                long next = 0;
                while (data.getSampleTime() >= 0) {
                    long now = data.getSampleTime();
                    if (now >= next && (data.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        starts.add(now);
                        next = now + intervalUs;
                    }
                    if (!data.advance()) break;
                }
                return starts;
            }
            throw new IOException("Recording has no video track");
        } finally {
            data.release();
        }
    }

    private static int orientation(File source) throws IOException {
        MediaMetadataRetriever metadata = new MediaMetadataRetriever();
        try {
            metadata.setDataSource(source.getPath());
            String value = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            return value == null ? 0 : Integer.parseInt(value);
        } finally {
            metadata.release();
        }
    }

    private static void mux(File source, File target, long start, long end, int orientation) throws IOException {
        MediaExtractor data = new MediaExtractor();
        MediaMuxer muxer = null;
        try {
            data.setDataSource(source.getPath());
            muxer = new MediaMuxer(target.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            muxer.setOrientationHint(orientation);
            int[] tracks = new int[data.getTrackCount()];
            java.util.Arrays.fill(tracks, -1);
            for (int i = 0; i < tracks.length; i++) {
                MediaFormat format = data.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime == null || (!mime.startsWith("video/") && !mime.startsWith("audio/"))) continue;
                tracks[i] = muxer.addTrack(format);
                data.selectTrack(i);
            }
            muxer.start();
            data.seekTo(start, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            boolean sampleSizeAvailable = android.os.Build.VERSION.SDK_INT >= 28;
            ByteBuffer bytes = ByteBuffer.allocateDirect(sampleSizeAvailable ? 256 * 1024 : 8 * 1024 * 1024);
            BufferInfo info = new BufferInfo();
            long time;
            while ((time = data.getSampleTime()) >= 0) {
                int track = data.getSampleTrackIndex();
                if (time >= start && time < end) {
                    long size = sampleSizeAvailable ? data.getSampleSize() : -1;
                    if (sampleSizeAvailable && (size <= 0 || size > 32 * 1024 * 1024)) {
                        throw new IOException("Unsupported sample size");
                    }
                    if (size > bytes.capacity()) bytes = ByteBuffer.allocateDirect((int) size);
                    bytes.clear();
                    int read = data.readSampleData(bytes, 0);
                    if (read <= 0 || (sampleSizeAvailable ? read != size : read >= bytes.capacity())) {
                        throw new IOException("Incomplete media sample");
                    }
                    info.set(0, read, time - start,
                        (data.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                            ? android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
                    muxer.writeSampleData(tracks[track], bytes, info);
                }
                if (!data.advance()) break;
            }
            muxer.stop();
        } finally {
            data.release();
            if (muxer != null) muxer.release();
        }
    }
}
