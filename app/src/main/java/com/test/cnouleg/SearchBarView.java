package com.test.cnouleg;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.badge.BadgeUtils;
import com.google.android.material.badge.ExperimentalBadgeUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;
import com.google.common.collect.Lists;
import com.test.cnouleg.api.NoteSort;
import com.test.cnouleg.utils.IconArrayAdapter;
import com.test.cnouleg.utils.SharedUtils;

import java.util.ArrayList;
import java.util.List;

public class SearchBarView extends LinearLayout {

    public static class SearchParams {
        public final String text;
        public final int rating;
        public final String[] tags;
        public final String subject;
        public final String classLevel;
        @NonNull
        public final NoteSort sort;

        public SearchParams(String text, int rating, String[] tags, String subject, String classLevel) {
            this(text, rating, tags, subject, classLevel, NoteSort.DEFAULT);
        }

        public SearchParams(String text, int rating, String[] tags,
                            String subject, String classLevel, @Nullable NoteSort sort) {
            this.text = text;
            this.rating = rating;
            this.tags = tags;
            this.subject = subject;
            this.classLevel = classLevel;
            this.sort = sort != null ? sort : NoteSort.DEFAULT;
        }
    }

    public interface OnSearchListener {
        void onSearch(@NonNull SearchParams params);
    }

    private static final long DEBOUNCE_DELAY_MS = 350L;

    private final EditText searchBar;
    private final MaterialButton clearButton;
    private final MaterialButton filterButton;
    private final MaterialButton sortButton;
    private final ColorStateList defaultSortIconTint;
    private final Handler debounceHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearchRunnable;

    private OnSearchListener listener;
    private boolean ignoreTextChanges = false;

    // Stato persistente dei filtri e dell'ordinamento (l'ordine non conta nei filtri)
    private String school = "any";
    private String subject = "any";
    private String tempSchool = "any";
    private String tempSubject = "any";
    private String[] tags = new String[0];
    private int rating = 0;
    @NonNull
    private NoteSort sort = NoteSort.DEFAULT;

    private BadgeDrawable filterBadge;

    public SearchBarView(Context context) {
        this(context, null);
    }

    public SearchBarView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(HORIZONTAL);
        LayoutInflater.from(context).inflate(R.layout.view_search_bar, this, true);

        searchBar = findViewById(R.id.searchBar);
        clearButton = findViewById(R.id.clearButton);
        filterButton = findViewById(R.id.filterButton);
        sortButton = findViewById(R.id.sortButton);
        defaultSortIconTint = sortButton.getIconTint();

        setupSearchInput();
        setupFilterDialog();
        setupSortDialog();
        updateSortButton();
    }

    public void setOnSearchListener(@Nullable OnSearchListener listener) {
        this.listener = listener;
    }

    public void setSort(@Nullable NoteSort sort) {
        this.sort = sort != null ? sort : NoteSort.DEFAULT;
        updateSortButton();
    }

    private void setupSearchInput() {
        searchBar.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                clearButton.setVisibility(s.length() > 0 ? VISIBLE : GONE);
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (ignoreTextChanges) return;
                scheduleDebouncedSearch();
            }
        });

        clearButton.setOnClickListener(v -> {
            ignoreTextChanges = true;
            searchBar.setText("");
            ignoreTextChanges = false;
            clearButton.setVisibility(GONE);
            triggerSearchImmediately();
        });

        searchBar.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                triggerSearchImmediately();
                hideKeyboard(v);
                return true;
            }
            return false;
        });
    }

    private void scheduleDebouncedSearch() {
        if (pendingSearchRunnable != null) {
            debounceHandler.removeCallbacks(pendingSearchRunnable);
        }
        pendingSearchRunnable = this::dispatchSearch;
        debounceHandler.postDelayed(pendingSearchRunnable, DEBOUNCE_DELAY_MS);
    }

    private void triggerSearchImmediately() {
        if (pendingSearchRunnable != null) {
            debounceHandler.removeCallbacks(pendingSearchRunnable);
        }
        dispatchSearch();
    }

    private void dispatchSearch() {
        if (listener == null) return;
        String query = searchBar.getText() != null ? searchBar.getText().toString().trim() : "";
        listener.onSearch(new SearchParams(query, rating, tags, subject, school, sort));
    }

    private void setupSortDialog() {
        sortButton.setOnClickListener(v -> {
            NoteSort[] options = NoteSort.values();
            CharSequence[] labels = new CharSequence[options.length];
            for (int i = 0; i < options.length; i++) {
                labels[i] = getContext().getString(options[i].getLabelRes());
            }

            new MaterialAlertDialogBuilder(getContext())
                    .setTitle(R.string.sort_by)
                    .setIcon(R.drawable.swap_vert)
                    .setSingleChoiceItems(labels, sort.ordinal(), (dialogInterface, which) -> {
                        NoteSort selected = options[which];
                        if (selected != sort) {
                            sort = selected;
                            updateSortButton();
                            triggerSearchImmediately();
                        }
                        dialogInterface.dismiss();
                    })
                    .setNegativeButton(R.string.action_cancel, (dialogInterface, which) -> dialogInterface.cancel())
                    .show();
        });
    }

    private void updateSortButton() {
        boolean isCustomSort = sort != NoteSort.DEFAULT;
        ColorStateList tint = isCustomSort
                ? ColorStateList.valueOf(MaterialColors.getColor(
                sortButton, androidx.appcompat.R.attr.colorPrimary))
                : defaultSortIconTint;
        sortButton.setIconTint(tint);

        String description = getContext().getString(
                R.string.sort_by_current,
                getContext().getString(sort.getLabelRes())
        );
        sortButton.setContentDescription(description);
        TooltipCompat.setTooltipText(sortButton, description);
    }

    private void setupFilterDialog() {
        filterButton.setOnClickListener(v -> {
            Context context = getContext();
            LayoutInflater inflater = LayoutInflater.from(context);
            View layout = inflater.inflate(R.layout.dialog_search_filters, null);

            tempSchool = school;
            tempSubject = subject;

            Slider minStarsSlider = layout.findViewById(R.id.minRatingsSlider);
            minStarsSlider.setValue(rating);
            minStarsSlider.setLabelFormatter(value -> {
                int stars = (int) value;
                if (stars == 0) return context.getString(R.string.ratings_any);
                return context.getResources().getQuantityString(R.plurals.stars, stars, stars);
            });

            AutoCompleteTextView schoolEditText = layout.findViewById(R.id.school_edittext);
            schoolEditText.setAdapter(new ArrayAdapter<>(context, R.layout.dropdown_item,
                    Lists.asList(context.getString(R.string.ratings_any),
                            context.getResources().getStringArray(R.array.class_level_strings))));
            schoolEditText.setOnFocusChangeListener((v1, hasFocus) -> {
                if (hasFocus) hideKeyboard(v1);
            });

            String t = SharedUtils.GetMatchingString(context, R.array.class_level_values, R.array.class_level_strings, school);
            schoolEditText.setText(t.isEmpty() ? context.getString(R.string.ratings_any) : t, false);
            schoolEditText.setOnItemClickListener((parent, v1, position, id) ->
                    tempSchool = position == 0 ? "any" : context.getResources().getStringArray(R.array.class_level_values)[position - 1]);

            List<String> subjectIDs = Lists.asList("any", context.getResources().getStringArray(R.array.subject_values));
            List<String> subjectVals = Lists.asList(context.getString(R.string.ratings_any), context.getResources().getStringArray(R.array.subject_strings));

            TypedArray iconsArray = context.getResources().obtainTypedArray(R.array.subjects_icons);
            List<Drawable> iconsTemp = new ArrayList<>(subjectIDs.size());
            for (int i = 0; i < iconsArray.length(); i++) {
                iconsTemp.add(iconsArray.getDrawable(i));
            }
            iconsArray.recycle();
            iconsTemp.add(0, null);

            AutoCompleteTextView subjectEditText = layout.findViewById(R.id.subject_edittext);
            subjectEditText.setAdapter(new IconArrayAdapter(context, subjectIDs, subjectVals, iconsTemp));
            subjectEditText.setOnFocusChangeListener((v1, hasFocus) -> {
                if (hasFocus) hideKeyboard(v1);
            });

            t = SharedUtils.GetMatchingString(context, R.array.subject_values, R.array.subject_strings, subject);
            subjectEditText.setText(t.isEmpty() ? context.getString(R.string.ratings_any) : t, false);
            subjectEditText.setOnItemClickListener((parent, v1, position, id) ->
                    tempSubject = position == 0 ? "any" : context.getResources().getStringArray(R.array.subject_values)[position - 1]);

            EditText insertTags = layout.findViewById(R.id.tagEditText);
            ChipGroup tagsContainer = layout.findViewById(R.id.tagsContainer);

            if (tags != null) {
                for (String tag : tags) {
                    if (tagsContainer.getChildCount() >= 5) break;
                    addTagChip(inflater, tagsContainer, tag);
                }
            }

            insertTags.addTextChangedListener(new TextWatcher() {
                boolean tagsInserted = false;

                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    if (s.chars().anyMatch(c -> c == '\n' || c == '\t' || c == ',')) {
                        tagsInserted = true;
                    }
                }

                @Override
                public void afterTextChanged(Editable s) {
                    if (tagsInserted) {
                        tagsInserted = false;
                        String[] tagParts = s.toString().split("[\n\t,]+");
                        for (String rawTag : tagParts) {
                            String cleanTag = rawTag.trim();
                            if (cleanTag.isEmpty()) continue;
                            if (tagsContainer.getChildCount() >= 5) break;
                            addTagChip(inflater, tagsContainer, cleanTag);
                        }
                        s.clear();
                    }
                }
            });

            new MaterialAlertDialogBuilder(context)
                    .setView(layout)
                    .setTitle(R.string.dialog_search_filters)
                    .setIcon(R.drawable.tune_24px)
                    .setPositiveButton(R.string.dialog_apply, (dialogInterface, which) -> {
                        rating = (int) minStarsSlider.getValue();
                        subject = tempSubject;
                        school = tempSchool;

                        tags = new String[tagsContainer.getChildCount()];
                        for (int i = 0; i < tags.length; i++) {
                            tags[i] = ((Chip) tagsContainer.getChildAt(i)).getText().toString();
                        }

                        updateFilterBadge();
                        triggerSearchImmediately();
                    })
                    .setNegativeButton(R.string.action_cancel, (dialogInterface, which) -> dialogInterface.cancel())
                    .show();
        });
    }

    private void addTagChip(LayoutInflater inflater, ChipGroup container, String text) {
        Chip tagView = (Chip) inflater.inflate(R.layout.alt_tag_chip, container, false);
        tagView.setText(text);
        tagView.setChipIcon(AppCompatResources.getDrawable(getContext(), R.drawable.cancel_24px));
        tagView.setOnClickListener(v -> container.removeView(tagView));
        container.addView(tagView);
    }

    @OptIn(markerClass = ExperimentalBadgeUtils.class)
    private void updateFilterBadge() {
        int activeCount = 0;
        if (rating > 0) activeCount++;
        if (!"any".equals(subject)) activeCount++;
        if (!"any".equals(school)) activeCount++;
        if (tags != null && tags.length > 0) activeCount++;

        final int count = activeCount;

        filterButton.post(() -> {
            if (count > 0) {
                if (filterBadge == null) {
                    filterBadge = BadgeDrawable.create(getContext());
                    int offsetPx = (int) (16 * getResources().getDisplayMetrics().density);
                    filterBadge.setHorizontalOffset(offsetPx);
                    filterBadge.setVerticalOffset(offsetPx);
                    BadgeUtils.attachBadgeDrawable(filterBadge, filterButton);
                }
                filterBadge.setNumber(count);
                filterBadge.setVisible(true);
            } else if (filterBadge != null) {
                filterBadge.setVisible(false);
            }
        });
    }

    private void hideKeyboard(View v) {
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (pendingSearchRunnable != null) {
            debounceHandler.removeCallbacks(pendingSearchRunnable);
        }
    }
}