package com.example.livecamera;

import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Manages the Stage 3B multi-photo batch recognition queue (capped at {@link #MAX_BATCH_SIZE}),
 * tracking per-photo status, active selection, completion counts, and progress labels.
 */
public final class BatchIdentifyQueueHelper {

    public static final int MAX_BATCH_SIZE = 6;

    public enum ItemStatus {
        PENDING,
        RUNNING,
        DONE,
        FAILED
    }

    public static final class QueueItem {
        @NonNull
        public final String id;
        @Nullable
        public final Uri imageUri;
        @NonNull
        public final String uriKey;
        @NonNull
        public ItemStatus status;
        @NonNull
        public String summaryTitle;
        @NonNull
        public String summaryLocation;
        @NonNull
        public String errorMessage;

        public QueueItem(@NonNull String id, @Nullable Uri imageUri, @NonNull String uriKey) {
            this.id = id;
            this.imageUri = imageUri;
            this.uriKey = uriKey;
            this.status = ItemStatus.PENDING;
            this.summaryTitle = "";
            this.summaryLocation = "";
            this.errorMessage = "";
        }
    }

    private final List<QueueItem> items = new ArrayList<>();
    private int activeIndex = -1;
    private int idSequence = 0;

    public int setBatch(@Nullable List<Uri> uris) {
        clear();
        if (uris == null || uris.isEmpty()) {
            return 0;
        }
        Set<String> seenKeys = new HashSet<>();
        for (Uri uri : uris) {
            if (items.size() >= MAX_BATCH_SIZE) {
                break;
            }
            if (uri == null) {
                continue;
            }
            String key = uri.toString();
            if (key == null) {
                continue;
            }
            String trimmed = key.trim();
            if (trimmed.isEmpty() || !seenKeys.add(trimmed)) {
                continue;
            }
            idSequence++;
            items.add(new QueueItem("batch_" + idSequence, uri, trimmed));
        }
        if (!items.isEmpty()) {
            activeIndex = 0;
        }
        return items.size();
    }

    /**
     * Pure JVM-testable batch initializer backed by URI strings (parses {@link Uri} best-effort).
     */
    public int setBatchByKeys(@Nullable List<String> uriKeys) {
        clear();
        if (uriKeys == null || uriKeys.isEmpty()) {
            return 0;
        }
        Set<String> seenKeys = new HashSet<>();
        for (String rawKey : uriKeys) {
            if (items.size() >= MAX_BATCH_SIZE) {
                break;
            }
            if (rawKey == null) {
                continue;
            }
            String trimmed = rawKey.trim();
            if (trimmed.isEmpty() || !seenKeys.add(trimmed)) {
                continue;
            }
            Uri parsedUri = null;
            try {
                parsedUri = Uri.parse(trimmed);
            } catch (RuntimeException ignored) {
                parsedUri = null;
            }
            idSequence++;
            items.add(new QueueItem("batch_" + idSequence, parsedUri, trimmed));
        }
        if (!items.isEmpty()) {
            activeIndex = 0;
        }
        return items.size();
    }

    public boolean replaceItemUri(int index, @NonNull Uri newUri) {
        if (index < 0 || index >= items.size()) {
            return false;
        }
        String key = newUri.toString();
        String normalizedKey = key == null ? "" : key.trim();
        if (normalizedKey.isEmpty()) {
            return false;
        }
        QueueItem oldItem = items.get(index);
        items.set(index, new QueueItem(oldItem.id, newUri, normalizedKey));
        return true;
    }

    @NonNull
    public List<QueueItem> getItems() {
        return Collections.unmodifiableList(new ArrayList<>(items));
    }

    public int size() {
        return items.size();
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public int getActiveIndex() {
        return activeIndex;
    }

    @Nullable
    public QueueItem getActiveItem() {
        if (activeIndex < 0 || activeIndex >= items.size()) {
            return null;
        }
        return items.get(activeIndex);
    }

    public boolean selectIndex(int index) {
        if (index < 0 || index >= items.size()) {
            return false;
        }
        activeIndex = index;
        return true;
    }

    public int findIndexById(@Nullable String itemId) {
        if (itemId == null || itemId.isEmpty()) {
            return -1;
        }
        for (int i = 0; i < items.size(); i++) {
            if (itemId.equals(items.get(i).id)) {
                return i;
            }
        }
        return -1;
    }

    public boolean markRunning(int index) {
        if (index < 0 || index >= items.size()) {
            return false;
        }
        QueueItem item = items.get(index);
        item.status = ItemStatus.RUNNING;
        item.errorMessage = "";
        return true;
    }

    public boolean markDone(int index, @Nullable String title, @Nullable String location) {
        if (index < 0 || index >= items.size()) {
            return false;
        }
        QueueItem item = items.get(index);
        item.status = ItemStatus.DONE;
        item.summaryTitle = title == null ? "" : title.trim();
        item.summaryLocation = location == null ? "" : location.trim();
        item.errorMessage = "";
        return true;
    }

    public boolean markFailed(int index, @Nullable String error) {
        if (index < 0 || index >= items.size()) {
            return false;
        }
        QueueItem item = items.get(index);
        item.status = ItemStatus.FAILED;
        item.errorMessage = error == null ? "" : error.trim();
        return true;
    }

    public int findNextPendingIndex() {
        int count = items.size();
        if (count == 0) {
            return -1;
        }
        int start = activeIndex >= 0 ? (activeIndex + 1) % count : 0;
        for (int offset = 0; offset < count; offset++) {
            int candidate = (start + offset) % count;
            if (items.get(candidate).status == ItemStatus.PENDING) {
                return candidate;
            }
        }
        return -1;
    }

    public int countCompleted() {
        int count = 0;
        for (QueueItem item : items) {
            if (item.status == ItemStatus.DONE) {
                count++;
            }
        }
        return count;
    }

    public int countPending() {
        int count = 0;
        for (QueueItem item : items) {
            if (item.status == ItemStatus.PENDING) {
                count++;
            }
        }
        return count;
    }

    public boolean hasPending() {
        return findNextPendingIndex() >= 0;
    }

    @NonNull
    public String formatProgressLabel() {
        if (items.isEmpty()) {
            return "多图连识队列";
        }
        return "多图连识队列 · " + countCompleted() + "/" + items.size() + " 已完成";
    }

    public void clear() {
        items.clear();
        activeIndex = -1;
    }

    public void restoreSnapshot(@Nullable List<QueueItem> snapshotItems, int snapshotActiveIndex) {
        items.clear();
        activeIndex = -1;
        if (snapshotItems == null || snapshotItems.isEmpty()) {
            return;
        }
        for (QueueItem source : snapshotItems) {
            if (items.size() >= MAX_BATCH_SIZE) {
                break;
            }
            if (source == null) {
                continue;
            }
            QueueItem copy = new QueueItem(source.id, source.imageUri, source.uriKey);
            copy.status = source.status != null ? source.status : ItemStatus.PENDING;
            copy.summaryTitle = source.summaryTitle != null ? source.summaryTitle : "";
            copy.summaryLocation = source.summaryLocation != null ? source.summaryLocation : "";
            copy.errorMessage = source.errorMessage != null ? source.errorMessage : "";
            items.add(copy);
        }
        if (items.isEmpty()) {
            activeIndex = -1;
        } else {
            activeIndex = Math.max(0, Math.min(snapshotActiveIndex, items.size() - 1));
        }
    }
}
