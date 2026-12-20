package com.test.cnouleg.utils;

import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.test.cnouleg.api.Content;

import java.io.File;

public class AttachmentItem {

    public final String type; // "image" | "video" | "document"
    public final boolean isServerItem;
    public final String originalName;

    public String fileName;
    public boolean removed;
    public boolean ready;

    @Nullable
    public Uri sourceUri;
    @Nullable
    public File cacheFile;
    @Nullable
    public String mimeType;
    public long sizeBytes;

    @Nullable
    public String placeholderText;
    @Nullable
    public String customAltText;
    public volatile boolean cancelled;

    private AttachmentItem(@NonNull String type, boolean isServerItem, @NonNull String originalName) {
        this.type = type;
        this.isServerItem = isServerItem;
        this.originalName = originalName;
        this.fileName = originalName;
    }

    @NonNull
    public static AttachmentItem forServer(@NonNull Content content, boolean removed) {
        AttachmentItem item = new AttachmentItem(content.getType(), true, content.getPath());
        item.removed = removed;
        item.ready = true;
        return item;
    }

    @NonNull
    public static AttachmentItem forPendingImage(@NonNull Uri uri,
                                                 @NonNull String originalName,
                                                 @Nullable String placeholderText,
                                                 @Nullable String customAltText) {
        AttachmentItem item = new AttachmentItem("image", false, originalName);
        item.sourceUri = uri;
        item.ready = false;
        item.placeholderText = placeholderText;
        item.customAltText = customAltText;
        return item;
    }

    @NonNull
    public static AttachmentItem forReadyNew(@NonNull String type,
                                             @NonNull Uri sourceUri,
                                             @Nullable File cacheFile,
                                             @NonNull String originalName,
                                             @NonNull String fileName,
                                             @Nullable String mimeType,
                                             long sizeBytes) {
        AttachmentItem item = new AttachmentItem(type, false, originalName);
        item.sourceUri = sourceUri;
        item.cacheFile = cacheFile;
        item.fileName = fileName;
        item.mimeType = mimeType;
        item.sizeBytes = sizeBytes;
        item.ready = true;
        return item;
    }

    public boolean canInsertIntoText() {
        return ready && !removed && !cancelled && fileName != null && !fileName.isEmpty();
    }
}
