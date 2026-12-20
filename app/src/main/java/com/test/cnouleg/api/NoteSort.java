package com.test.cnouleg.api;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.test.cnouleg.R;

public enum NoteSort {
    RECENT("recent", R.string.sort_recent),
    OLDEST("oldest", R.string.sort_oldest),
    RATING("rating", R.string.sort_rating),
    WORST("worst", R.string.sort_worst),
    POPULAR("popular", R.string.sort_popular),
    TITLE("title", R.string.sort_title);

    public static final NoteSort DEFAULT = RECENT;

    private final String apiValue;
    @StringRes
    private final int labelRes;

    NoteSort(@NonNull String apiValue, @StringRes int labelRes) {
        this.apiValue = apiValue;
        this.labelRes = labelRes;
    }

    @NonNull
    public String getApiValue() {
        return apiValue;
    }

    @StringRes
    public int getLabelRes() {
        return labelRes;
    }

    /** Valore da un link o da uno stato salvato: sconosciuto o assente -> predefinito */
    @NonNull
    public static NoteSort parse(@Nullable String value) {
        if (value == null) return DEFAULT;
        for (NoteSort sort : values()) {
            if (sort.apiValue.equals(value)) {
                return sort;
            }
        }
        return DEFAULT;
    }

    /** Parametro da aggiungere alla query: vuoto per l'ordine predefinito */
    @NonNull
    public static String sortParam(@Nullable NoteSort sort) {
        if (sort == null || sort == DEFAULT) return "";
        return "&sort=" + sort.apiValue;
    }
}