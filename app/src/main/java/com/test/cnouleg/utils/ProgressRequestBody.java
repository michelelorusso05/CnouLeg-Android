package com.test.cnouleg.utils;

import android.content.ContentResolver;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.IOException;
import java.io.InputStream;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import okio.Buffer;
import okio.BufferedSink;
import okio.ForwardingSink;
import okio.Okio;
import okio.Source;

public class ProgressRequestBody extends RequestBody {

    public interface ProgressListener {
        void onProgress(long bytesWritten, long contentLength);
    }

    private final RequestBody delegate;
    private final ProgressListener listener;

    public ProgressRequestBody(@NonNull RequestBody delegate, @NonNull ProgressListener listener) {
        this.delegate = delegate;
        this.listener = listener;
    }

    @Nullable
    @Override
    public MediaType contentType() {
        return delegate.contentType();
    }

    @Override
    public long contentLength() throws IOException {
        return delegate.contentLength();
    }

    @Override
    public void writeTo(@NonNull BufferedSink sink) throws IOException {
        long total;
        try {
            total = contentLength();
        } catch (IOException e) {
            total = -1L;
        }
        final long contentLength = total;

        ForwardingSink countingSink = new ForwardingSink(sink) {
            private long written = 0L;

            @Override
            public void write(@NonNull Buffer source, long byteCount) throws IOException {
                super.write(source, byteCount);
                written += byteCount;
                listener.onProgress(written, contentLength);
            }
        };

        BufferedSink buffered = Okio.buffer(countingSink);
        delegate.writeTo(buffered);
        buffered.flush();
    }

    @NonNull
    public static RequestBody fromUri(@NonNull ContentResolver resolver,
                                      @NonNull Uri uri,
                                      @Nullable String mimeType) {
        final MediaType mediaType = mimeType != null && !mimeType.isEmpty()
                ? MediaType.parse(mimeType)
                : MediaType.parse("application/octet-stream");
        final long knownLength = queryLength(resolver, uri);

        return new RequestBody() {
            @Nullable
            @Override
            public MediaType contentType() {
                return mediaType;
            }

            @Override
            public long contentLength() {
                return knownLength;
            }

            @Override
            public void writeTo(@NonNull BufferedSink sink) throws IOException {
                try (InputStream in = resolver.openInputStream(uri)) {
                    if (in == null) {
                        throw new IOException("Impossibile aprire lo stream per " + uri);
                    }
                    try (Source source = Okio.source(in)) {
                        sink.writeAll(source);
                    }
                }
            }
        };
    }

    private static long queryLength(@NonNull ContentResolver resolver, @NonNull Uri uri) {
        try (AssetFileDescriptor afd = resolver.openAssetFileDescriptor(uri, "r")) {
            if (afd != null && afd.getLength() >= 0) {
                return afd.getLength();
            }
        } catch (Exception ignored) {
        }
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (idx >= 0 && !cursor.isNull(idx)) {
                    long size = cursor.getLong(idx);
                    if (size >= 0) return size;
                }
            }
        } catch (Exception ignored) {
        }
        return -1L;
    }
}
