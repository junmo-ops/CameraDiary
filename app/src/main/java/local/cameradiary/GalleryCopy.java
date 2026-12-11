package local.cameradiary;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;

final class GalleryCopy {
    private GalleryCopy() {}

    static Uri publish(ContentResolver resolver, File source) throws IOException {
        boolean photo = source.getName().endsWith(".jpg");
        if (!photo && !source.getName().endsWith(".mp4")) throw new IOException("Unsupported media");
        String volume = MediaStore.VOLUME_EXTERNAL_PRIMARY;
        Uri collection = photo ? MediaStore.Images.Media.getContentUri(volume)
            : MediaStore.Video.Media.getContentUri(volume);
        ContentValues entry = new ContentValues();
        entry.put(MediaStore.MediaColumns.DISPLAY_NAME, source.getName());
        entry.put(MediaStore.MediaColumns.MIME_TYPE, photo ? "image/jpeg" : "video/mp4");
        entry.put(MediaStore.MediaColumns.RELATIVE_PATH,
            (photo ? Environment.DIRECTORY_PICTURES : Environment.DIRECTORY_MOVIES) + "/CameraDiary");
        entry.put(MediaStore.MediaColumns.IS_PENDING, 1);

        Uri created = resolver.insert(collection, entry);
        if (created == null) throw new IOException("Cannot create gallery item");
        boolean finished = false;
        try {
            try (FileInputStream input = new FileInputStream(source);
                 OutputStream output = resolver.openOutputStream(created, "w")) {
                if (output == null) throw new IOException("Cannot open gallery item");
                byte[] buffer = new byte[65536];
                long total = 0;
                for (int count; (count = input.read(buffer)) != -1;) {
                    output.write(buffer, 0, count);
                    total += count;
                }
                if (total == 0) throw new IOException("Empty item");
            }
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
            if (resolver.update(created, ready, null, null) != 1) throw new IOException("Cannot publish item");
            finished = true;
            return created;
        } finally {
            if (!finished) {
                try {
                    resolver.delete(created, null, null);
                } catch (RuntimeException ignored) {
                    // Do not mask the original copy error.
                }
            }
        }
    }
}
