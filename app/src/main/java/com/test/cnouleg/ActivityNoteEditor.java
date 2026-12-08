package com.test.cnouleg;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.PopupMenu;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.bumptech.glide.request.RequestOptions;
import com.bumptech.glide.request.target.Target;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.appbar.CollapsingToolbarLayout;
import com.test.cnouleg.utils.AccessTokenUtils;
import com.test.cnouleg.utils.IconArrayAdapter;
import com.test.cnouleg.utils.InputStreamRequestBody;
import com.test.cnouleg.utils.SharedUtils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Timer;
import java.util.TimerTask;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.noties.markwon.Markwon;
import io.noties.markwon.editor.MarkwonEditor;
import io.noties.markwon.ext.latex.JLatexMathPlugin;
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin;
import io.noties.markwon.ext.tables.TablePlugin;
import io.noties.markwon.html.HtmlPlugin;
import io.noties.markwon.image.AsyncDrawable;
import io.noties.markwon.image.glide.GlideImagesPlugin;
import io.noties.markwon.inlineparser.MarkwonInlineParserPlugin;
import io.noties.markwon.syntax.Prism4jTheme;
import io.noties.markwon.syntax.Prism4jThemeDarkula;
import io.noties.markwon.syntax.Prism4jThemeDefault;
import io.noties.markwon.syntax.SyntaxHighlightPlugin;
import io.noties.prism4j.GrammarLocator;
import io.noties.prism4j.Prism4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MultipartBody;
import okhttp3.Request;
import okhttp3.Response;
import ru.noties.jlatexmath.JLatexMathDrawable;


public class ActivityNoteEditor extends AppCompatActivity {

    private FloatingActionButton sendFab;
    private EditText markdownEditText;
    private TextView markdownPreview;
    private View editorToolbarContainer;
    private CircularProgressIndicator progressBar;
    private MaterialButton formatHeaderButton, formatBoldButton, formatItalicButton,
            formatStrikethroughButton, formatUListButton, formatOListButton,
            formatImageButton, formatLinkButton, formatQuotationButton,
            formatMonospaceButton, formatCodeButton, formatTableButton,
            formatHorizontalRuleButton, formatEquationButton, toolbarDoneButton, formatMermaidButton;

    private TextInputLayout titleLayout, descriptionLayout, schoolLayout, subjectLayout, markdownLayout;
    private AutoCompleteTextView schoolEditText, subjectEditText;
    private String subject, school;
    private EditText title, description, insertTags;
    private ChipGroup tags;
    private RecyclerView addedImages, addedVideos, addedDocuments;
    private ContentUploadAdapter addedImagesAdapter, addedVideosAdapter, addedDocumentsAdapter;

    private final ActivityResultLauncher<PickVisualMediaRequest> pickImages =
            registerForActivityResult(new ActivityResultContracts.PickMultipleVisualMedia(), o ->
                    addedImagesAdapter.AddData(o));
    private final ActivityResultLauncher<String> pickImagesLegacy =
            registerForActivityResult(new ActivityResultContracts.GetMultipleContents(), o ->
                    addedImagesAdapter.AddData(o));
    private final ActivityResultLauncher<PickVisualMediaRequest> pickVideos =
            registerForActivityResult(new ActivityResultContracts.PickMultipleVisualMedia(), o ->
                    addedVideosAdapter.AddData(o));
    private final ActivityResultLauncher<String> pickVideosLegacy =
            registerForActivityResult(new ActivityResultContracts.GetMultipleContents(), o ->
                    addedVideosAdapter.AddData(o));
    private final ActivityResultLauncher<String> pickDocuments =
            registerForActivityResult(new ActivityResultContracts.GetMultipleContents(), o ->
                    addedDocumentsAdapter.AddData(o));

    private long lastUpdate;
    private boolean shouldUpdate;
    private String id;

    private final android.os.Handler previewHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable fastPreviewRunnable;
    private Runnable mermaidRenderRunnable;
    private int previewGeneration = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this, SystemBarStyle.auto(0, 0), SystemBarStyle.auto(0, 0));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_note_editor);

        AppBarLayout appBarLayout = findViewById(R.id.appBarLayout);
        CollapsingToolbarLayout collapsingToolbar = findViewById(R.id.collapsingToolbar);
        MaterialToolbar topAppBar = findViewById(R.id.topAppBar);
        NestedScrollView mainScrollView = findViewById(R.id.main);
        View bottomOverlayContainer = findViewById(R.id.bottomOverlayContainer);

        setSupportActionBar(topAppBar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        editorToolbarContainer = findViewById(R.id.format_toolbar);
        editorToolbarContainer.setVisibility(View.GONE);

        float density = getResources().getDisplayMetrics().density;
        int baseToolbarVerticalPad = (int) (4 * density);
        int baseFabMargin = (int) (16 * density);

        ViewCompat.setOnApplyWindowInsetsListener(mainScrollView, (v, insets) -> {
            Insets systemBars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            int bottomInset = Math.max(systemBars.bottom, ime.bottom);
            int remainingNavBarBottom = Math.max(0, systemBars.bottom - ime.bottom);

            appBarLayout.setPadding(systemBars.left, 0, systemBars.right, 0);
            v.setPadding(systemBars.left, 0, systemBars.right, bottomInset);

            // Il contenitore si alza solo con la tastiera (ime.bottom), lasciando lo sfondo della toolbar dietro la nav bar
            bottomOverlayContainer.setPadding(0, 0, 0, ime.bottom);

            editorToolbarContainer.setPadding(
                    systemBars.left,
                    baseToolbarVerticalPad,
                    systemBars.right,
                    baseToolbarVerticalPad + remainingNavBarBottom
            );

            ConstraintLayout.LayoutParams fabParams = (ConstraintLayout.LayoutParams) sendFab.getLayoutParams();
            fabParams.goneBottomMargin = baseFabMargin + remainingNavBarBottom;
            fabParams.setMarginEnd(baseFabMargin + systemBars.right);
            sendFab.setLayoutParams(fabParams);

            return insets;
        });

        progressBar = findViewById(R.id.progressBar);

        sendFab = findViewById(R.id.send_fab);
        sendFab.setOnClickListener(v -> {
            if (Validate()) {
                SendNote();
            }
        });

        titleLayout = findViewById(R.id.title_text_field);
        title = titleLayout.getEditText();
        assert title != null;
        title.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                titleLayout.setErrorEnabled(false);
            }
        });

        descriptionLayout = findViewById(R.id.description_text_field);
        description = descriptionLayout.getEditText();
        assert description != null;
        description.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                descriptionLayout.setErrorEnabled(false);
            }
        });

        schoolLayout = findViewById(R.id.school_text_field);
        schoolEditText = findViewById(R.id.schoolEditText);
        schoolEditText.setAdapter(new ArrayAdapter<>(this, R.layout.dropdown_item,
                getResources().getStringArray(R.array.class_level_strings)));
        schoolEditText.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) HideKeyboard(v);
        });
        schoolEditText.setOnItemClickListener((parent, view, position, rowId) -> {
            school = getResources().getStringArray(R.array.class_level_values)[position];
            schoolLayout.setErrorEnabled(false);
        });

        subjectLayout = findViewById(R.id.subject_text_field);
        subjectEditText = findViewById(R.id.subjectEditText);
        subjectEditText.setAdapter(IconArrayAdapter.createFromRes(this, R.array.subject_values, R.array.subject_strings, R.array.subjects_icons));
        subjectEditText.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) HideKeyboard(v);
        });
        subjectEditText.setOnItemClickListener((parent, view, position, rowId) -> {
            subject = getResources().getStringArray(R.array.subject_values)[position];
            subjectLayout.setErrorEnabled(false);
        });

        tags = findViewById(R.id.tagsContainer);

        insertTags = findViewById(R.id.tagEditText);
        insertTags.addTextChangedListener(new TextWatcher() {
            boolean tagsInserted = false;

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s.chars().anyMatch(value -> value == '\n' || value == '\t' || value == ',')) {
                    tagsInserted = true;
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (tagsInserted) {
                    tagsInserted = false;
                    String[] tagParts = s.toString().split("[\n\t,]+");
                    for (String rawTag : tagParts) {
                        String tag = rawTag.trim();
                        if (tag.isEmpty()) continue;
                        if (tags.getChildCount() >= 5) break;

                        addTagChip(tag);
                    }
                    s.clear();
                }
            }
        });

        addedImages = findViewById(R.id.imagesRecyclerView);
        addedImages.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        addedImagesAdapter = new ContentUploadAdapter(this, () -> {
            if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(this)) {
                pickImages.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build());
            } else {
                pickImagesLegacy.launch("image/*");
            }
        }, "image", 10);
        addedImages.setAdapter(addedImagesAdapter);

        addedVideos = findViewById(R.id.videosRecyclerView);
        addedVideos.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        addedVideosAdapter = new ContentUploadAdapter(this, () -> {
            if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(this)) {
                pickVideos.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.VideoOnly.INSTANCE)
                        .build());
            } else {
                pickVideosLegacy.launch("video/*");
            }
        }, "video", 5);
        addedVideos.setAdapter(addedVideosAdapter);

        addedDocuments = findViewById(R.id.documentsRecyclerView);
        addedDocuments.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        addedDocumentsAdapter = new ContentUploadAdapter(this, () ->
                pickDocuments.launch("*/*"), "document", 5);
        addedDocuments.setAdapter(addedDocumentsAdapter);

        markdownLayout = findViewById(R.id.markdown_text_field);
        markdownEditText = markdownLayout.getEditText();
        assert markdownEditText != null;

        markdownEditText.setOnFocusChangeListener((v, hasFocus) -> {
            editorToolbarContainer.setVisibility(hasFocus ? View.VISIBLE : View.GONE);
            if (hasFocus) {
                appBarLayout.setExpanded(false, true);
            }
        });

        markdownPreview = findViewById(R.id.markdown);

        boolean isNightMode = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES;

        Prism4jTheme codeBlockTheme = isNightMode
                        ? Prism4jThemeDarkula.create()
                        : Prism4jThemeDefault.create();

        final GrammarLocator locator = new GrammarLocatorBundle();
        final Markwon markwon = Markwon.builder(this)
                .usePlugin(StrikethroughPlugin.create())
                .usePlugin(TablePlugin.create(this))
                .usePlugin(GlideImagesPlugin.create(new GlideImagesPlugin.GlideStore() {
                    @NonNull
                    @Override
                    public RequestBuilder<Drawable> load(@NonNull AsyncDrawable drawable) {
                        RequestOptions requestOptions = new RequestOptions()
                                .transform(new RoundedCorners((int) (16.0f * getResources().getDisplayMetrics().density)));

                        return Glide
                                .with(ActivityNoteEditor.this)
                                .load(drawable.getDestination())
                                .apply(requestOptions);
                    }

                    @Override
                    public void cancel(@NonNull Target<?> target) {
                        Glide.with(ActivityNoteEditor.this).clear(target);
                    }
                }))
                .usePlugin(SyntaxHighlightPlugin.create(new Prism4j(locator), codeBlockTheme))
                .usePlugin(CalloutPlugin.create(this))
                .usePlugin(MarkwonInlineParserPlugin.create())
                .usePlugin(EmojiPlugin.create())
                .usePlugin(InlineLatexPlugin.create())
                .usePlugin(JLatexMathPlugin.create(markdownPreview.getTextSize(), builder -> {
                    builder.inlinesEnabled(true);
                    builder.blocksEnabled(true);
                    builder.errorHandler((latex, error) -> {
                        Log.e("LATEX", "render fallito: " + latex, error);
                        return null;
                    });
                    builder.theme().blockHorizontalAlignment(JLatexMathDrawable.ALIGN_CENTER);
                }))
                .usePlugin(HtmlPlugin.create())
                .build();

        fastPreviewRunnable = () -> updateMarkdownPreview(markwon, isNightMode);

        markdownEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                previewHandler.removeCallbacks(fastPreviewRunnable);
                previewHandler.postDelayed(fastPreviewRunnable, 250);
            }
        });

        final MarkwonEditor editor = MarkwonEditor.create(markwon);

        // Auto-prosecuzione liste puntate
        markdownEditText.addTextChangedListener(new TextWatcher() {
            boolean newlineInserted = false;
            boolean newlineRemove = false;
            int where = -1;

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s.length() < 3) return;
                if (count == 1 && s.charAt(start) == '\n') {
                    int pos = FindPrevCharIndex('\n', s, start) + 1;
                    if (start - pos < 2) return;
                    if ("- ".contentEquals(s.subSequence(pos, pos + 2))) {
                        if (Character.isWhitespace(s.charAt(pos + 2))) {
                            newlineRemove = true;
                            where = pos;
                        } else {
                            newlineInserted = true;
                            where = start + 1;
                        }
                    }
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (newlineInserted) {
                    newlineInserted = false;
                    s.insert(where, "- ");
                } else if (newlineRemove) {
                    newlineRemove = false;
                    s.replace(where, where + 2, "");
                }
            }
        });

        // Auto-prosecuzione liste numerate
        markdownEditText.addTextChangedListener(new TextWatcher() {
            boolean newlineInserted = false;
            boolean newlineRemove = false;
            int where = -1;
            int whereEnd = -1;
            int prevNo = 0;

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s.length() < 3) return;
                if (count == 1 && s.charAt(start) == '\n') {
                    int pos = FindPrevCharIndex('\n', s, start) + 1;
                    if (start - pos < 2) return;

                    Matcher m = OLIST_PATTERN.matcher(s.subSequence(pos, start));
                    if (m.find() && m.start() == 0) {
                        String num = m.group();
                        prevNo = Integer.parseInt(num.substring(0, num.length() - 2));

                        if (Character.isWhitespace(s.charAt(pos + num.length()))) {
                            newlineRemove = true;
                            where = pos;
                            whereEnd = pos + num.length();
                        } else {
                            newlineInserted = true;
                            where = start + 1;
                            whereEnd = where;
                        }
                    }
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (newlineInserted) {
                    newlineInserted = false;
                    s.insert(where, (prevNo + 1) + ". ");
                } else if (newlineRemove) {
                    newlineRemove = false;
                    s.replace(where, whereEnd, "");
                }
            }
        });

        // Syntax highlighting nell'editor
        markdownEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                markdownLayout.setErrorEnabled(false);
                editor.preRender(markdownEditText.getText(), result ->
                        result.dispatchTo(markdownEditText.getText()));
            }
        });

        lastUpdate = System.currentTimeMillis();

        markdownEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                lastUpdate = System.currentTimeMillis();
                shouldUpdate = true;
            }
        });

        formatHeaderButton = findViewById(R.id.format_header);
        formatBoldButton = findViewById(R.id.format_bold);
        formatItalicButton = findViewById(R.id.format_italic);
        formatStrikethroughButton = findViewById(R.id.format_strikethrough);
        formatUListButton = findViewById(R.id.format_ulist);
        formatOListButton = findViewById(R.id.format_olist);
        formatImageButton = findViewById(R.id.format_image);
        formatLinkButton = findViewById(R.id.format_link);
        formatQuotationButton = findViewById(R.id.format_quotation);
        formatMonospaceButton = findViewById(R.id.format_monospace);
        formatCodeButton = findViewById(R.id.format_code);
        formatTableButton = findViewById(R.id.format_table);
        formatHorizontalRuleButton = findViewById(R.id.format_horizontalrule);
        formatEquationButton = findViewById(R.id.format_function);
        formatMermaidButton = findViewById(R.id.format_mermaid);
        toolbarDoneButton = findViewById(R.id.editor_done);

        formatHeaderButton.setOnClickListener(v -> {
            PopupMenu popupMenu = new PopupMenu(this, formatHeaderButton);
            popupMenu.getMenuInflater().inflate(R.menu.insert_header_menu, popupMenu.getMenu());
            popupMenu.setForceShowIcon(true);
            popupMenu.setOnMenuItemClickListener(menuItem -> {
                int itemId = menuItem.getItemId();
                if (itemId == R.id.header1) InsertHeader(1);
                else if (itemId == R.id.header2) InsertHeader(2);
                else if (itemId == R.id.header3) InsertHeader(3);
                else if (itemId == R.id.header4) InsertHeader(4);
                else if (itemId == R.id.header5) InsertHeader(5);
                else if (itemId == R.id.header6) InsertHeader(6);
                return true;
            });
            popupMenu.show();
        });
        formatBoldButton.setOnClickListener(v -> Decorate("**"));
        formatItalicButton.setOnClickListener(v -> Decorate("*"));
        formatStrikethroughButton.setOnClickListener(v -> Decorate("~~"));
        formatUListButton.setOnClickListener(this::InsertUList);
        formatOListButton.setOnClickListener(this::InsertOList);
        formatImageButton.setOnClickListener(this::InsertImage);
        formatLinkButton.setOnClickListener(this::InsertLink);
        formatQuotationButton.setOnClickListener(this::InsertQuotationBlock);
        formatMonospaceButton.setOnClickListener(v -> Decorate("`"));
        formatCodeButton.setOnClickListener(this::InsertCodeBlock);
        formatTableButton.setOnClickListener(this::InsertTable);
        formatHorizontalRuleButton.setOnClickListener(this::InsertHorizontalRule);
        formatEquationButton.setOnClickListener(this::InsertLatex);
        formatMermaidButton.setOnClickListener(this::InsertMermaid);

        toolbarDoneButton.setOnClickListener(v -> {
            markdownEditText.clearFocus();
            HideKeyboard(v);
        });

        Bundle state = savedInstanceState != null ? savedInstanceState : getIntent().getExtras();
        if (state == null) return;

        id = state.getString("id", null);
        if (id != null) {
            collapsingToolbar.setTitle(getString(R.string.activity_note_editor));
        }

        title.setText(state.getString("title", ""));
        description.setText(state.getString("description", ""));
        subject = state.getString("subject");
        subjectEditText.setText(SharedUtils.GetMatchingString(this, R.array.subject_values, R.array.subject_strings, subject), false);
        school = state.getString("classLevel");
        schoolEditText.setText(SharedUtils.GetMatchingString(this, R.array.class_level_values, R.array.class_level_strings, school), false);

        String[] tagsArr = state.getStringArray("tags");
        if (tagsArr != null) {
            for (String tag : tagsArr) {
                if (tag == null || tag.trim().isEmpty()) continue;
                if (tags.getChildCount() >= 5) break;
                addTagChip(tag.trim());
            }
        }

        markdownEditText.setText(state.getString("markdown", ""));

        if (id == null) {
            ArrayList<Uri> savedImages = SharedUtils.GetParcelableArrayList(state, "images", Uri.class);
            if (savedImages != null) addedImagesAdapter.AddData(savedImages);
            ArrayList<Uri> savedVideos = SharedUtils.GetParcelableArrayList(state, "videos", Uri.class);
            if (savedVideos != null) addedVideosAdapter.AddData(savedVideos);
            ArrayList<Uri> savedDocuments = SharedUtils.GetParcelableArrayList(state, "documents", Uri.class);
            if (savedDocuments != null) addedDocumentsAdapter.AddData(savedDocuments);
        } else {
            findViewById(R.id.imagesContainer).setVisibility(View.GONE);
            findViewById(R.id.videosContainer).setVisibility(View.GONE);
            findViewById(R.id.documentsContainer).setVisibility(View.GONE);
            findViewById(R.id.editNoteInfo).setVisibility(View.VISIBLE);
        }
    }

    private void addTagChip(@NonNull String tagText) {
        Chip tagView = (Chip) getLayoutInflater().inflate(R.layout.tag_chip, tags, false);
        tagView.setText(tagText);
        tagView.setChipIcon(AppCompatResources.getDrawable(this, R.drawable.cancel_24px));
        tagView.setOnClickListener(v -> tags.removeView(tagView));
        tags.addView(tagView);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        previewHandler.removeCallbacksAndMessages(null);
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("id", id);
        outState.putString("title", title.getText().toString());
        outState.putString("description", description.getText().toString());
        outState.putString("subject", subject);
        outState.putString("classLevel", school);

        String[] tagStrings = new String[tags.getChildCount()];
        for (int i = 0; i < tags.getChildCount(); i++) {
            tagStrings[i] = ((Chip) tags.getChildAt(i)).getText().toString();
        }
        outState.putStringArray("tags", tagStrings);

        outState.putString("markdown", markdownEditText.getText().toString());
        outState.putParcelableArrayList("images", addedImagesAdapter.contents);
        outState.putParcelableArrayList("videos", addedVideosAdapter.contents);
        outState.putParcelableArrayList("documents", addedDocumentsAdapter.contents);
    }

    private void HideKeyboard(View v) {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        }
    }

    private int FindPrevCharIndex(Predicate<Character> p, CharSequence s, int start) {
        int pos = Math.min(start, s.length());
        if (s.length() == 0) return -1;
        if (pos != 0) pos--;

        while (pos >= 0) {
            if (p.test(s.charAt(pos))) {
                return pos;
            }
            pos--;
        }
        return -1;
    }

    @SuppressWarnings("SameParameterValue")
    private int FindPrevCharIndex(char toFind, CharSequence s, int start) {
        return FindPrevCharIndex(character -> character == toFind, s, start);
    }

    private int FindNextCharIndex(Predicate<Character> p, CharSequence s, int start) {
        int pos = start;
        if (s.length() == 0) return -1;
        if (pos != 0) pos--;

        while (pos < s.length()) {
            if (p.test(s.charAt(pos))) {
                return pos;
            }
            pos++;
        }
        return -1;
    }

    private void InsertHeader(int count) {
        Editable editable = markdownEditText.getText();
        int headerStartPos = FindPrevCharIndex('\n', editable, markdownEditText.getSelectionStart()) + 1;
        int existingHeaderEnd = headerStartPos;
        boolean headerStartFound = false;

        while (existingHeaderEnd < editable.length()) {
            if (editable.charAt(existingHeaderEnd) == ' ') {
                existingHeaderEnd++;
                if (headerStartFound) break;
            } else if (editable.charAt(existingHeaderEnd) == '#') {
                headerStartFound = true;
                existingHeaderEnd++;
            } else {
                existingHeaderEnd = headerStartPos;
                break;
            }
        }

        StringBuilder toInsert = new StringBuilder(count + 1);
        for (int i = 0; i < count; i++) toInsert.append('#');
        toInsert.append(' ');

        editable.replace(headerStartPos, existingHeaderEnd, toInsert.toString(), 0, toInsert.length());
    }

    private void Decorate(String chars) {
        Editable editable = markdownEditText.getText();
        int selStart = markdownEditText.getSelectionStart();
        int selEnd = markdownEditText.getSelectionEnd();

        if (selEnd != selStart) {
            int boundStart = Math.min(selStart, selEnd);
            int boundEnd = Math.max(selStart, selEnd);
            editable.insert(boundEnd, chars);
            editable.insert(boundStart, chars);
        } else {
            int len = editable.length();
            int boundStart;
            if (len == 0) {
                boundStart = 0;
            } else if (selStart >= len) {
                boundStart = FindPrevCharIndex(Character::isWhitespace, editable, len) + 1;
            } else {
                int searchFrom = Character.isWhitespace(editable.charAt(selStart)) ? Math.min(selStart + 1, len) : selStart;
                boundStart = FindPrevCharIndex(Character::isWhitespace, editable, searchFrom) + 1;
            }

            int boundEnd = FindNextCharIndex(Character::isWhitespace, editable, selStart);
            if (boundEnd == -1) boundEnd = len;

            editable.insert(boundEnd, chars);
            editable.insert(boundStart, chars);
        }
    }

    private void InsertUList(View v) {
        Editable editable = markdownEditText.getText();
        int headerStartPos = FindPrevCharIndex('\n', editable, markdownEditText.getSelectionStart()) + 1;
        editable.insert(headerStartPos, "- ");
    }

    private static final Pattern OLIST_PATTERN = Pattern.compile("[0-9]+\\. ");

    private void InsertOList(View v) {
        Editable editable = markdownEditText.getText();
        int headerStartPos = FindPrevCharIndex('\n', editable, markdownEditText.getSelectionStart()) + 1;
        int prevLineStartPos = FindPrevCharIndex('\n', editable, headerStartPos - 1) + 1;
        int num = 1;

        if (headerStartPos - prevLineStartPos >= 3) {
            String prevLine = editable.toString().substring(prevLineStartPos, headerStartPos - 1);
            Matcher m = OLIST_PATTERN.matcher(prevLine);
            if (m.find() && m.start() == 0) {
                String s = m.group();
                num = Integer.parseInt(s.substring(0, s.length() - 2)) + 1;
            }
        }

        editable.insert(headerStartPos, num + ". ");
    }

    private void InsertImage(View v) {
        HideKeyboard(v);
        View layout = LayoutInflater.from(this).inflate(R.layout.dialog_insert_image, null);

        EditText altEditText = layout.findViewById(R.id.alt_text_edittext);
        EditText urlEditText = layout.findViewById(R.id.url_edittext);

        new MaterialAlertDialogBuilder(this)
                .setView(layout)
                .setTitle(R.string.action_insert_image)
                .setIcon(R.drawable.format_image_24px)
                .setPositiveButton(R.string.action_insert, (dialogInterface, which) -> {
                    String toInsert = String.format("![%1$s](%2$s)", altEditText.getText(), urlEditText.getText());
                    markdownEditText.getText().replace(
                            markdownEditText.getSelectionStart(),
                            markdownEditText.getSelectionEnd(),
                            toInsert,
                            0,
                            toInsert.length()
                    );
                })
                .setNegativeButton(R.string.action_cancel, (dialogInterface, which) -> dialogInterface.cancel())
                .show();
    }

    private void InsertLink(View v) {
        HideKeyboard(v);
        View layout = LayoutInflater.from(this).inflate(R.layout.dialog_insert_link, null);

        EditText showedTextEditText = layout.findViewById(R.id.showed_text_edittext);
        EditText urlEditText = layout.findViewById(R.id.url_edittext);

        new MaterialAlertDialogBuilder(this)
                .setView(layout)
                .setTitle(R.string.action_insert_link)
                .setIcon(R.drawable.format_link_24px)
                .setPositiveButton(R.string.action_insert, (dialogInterface, which) -> {
                    String toInsert = String.format("[%1$s](%2$s)", showedTextEditText.getText(), urlEditText.getText());
                    markdownEditText.getText().replace(
                            markdownEditText.getSelectionStart(),
                            markdownEditText.getSelectionEnd(),
                            toInsert,
                            0,
                            toInsert.length()
                    );
                })
                .setNegativeButton(R.string.action_cancel, (dialogInterface, which) -> dialogInterface.cancel())
                .show();
    }

    private void InsertQuotationBlock(View v) {
        Editable editable = markdownEditText.getText();
        int headerStartPos = FindPrevCharIndex('\n', editable, markdownEditText.getSelectionStart()) + 1;
        editable.insert(headerStartPos, "> ");
    }

    private int selected = 0;

    private void InsertCodeBlock(View v) {
        HideKeyboard(v);
        selected = 0;
        View layout = LayoutInflater.from(this).inflate(R.layout.dialog_insert_code_block, null);

        AutoCompleteTextView languageEditText = layout.findViewById(R.id.language_edittext);
        IconArrayAdapter adapter = IconArrayAdapter.createFromRes(this, R.array.programming_languages_values, R.array.programming_languages, R.array.programming_languages_drawables, false);
        languageEditText.setAdapter(adapter);
        languageEditText.setText((String) adapter.getItem(0), false);
        languageEditText.setOnItemClickListener((parent, view, position, rowId) -> selected = position);

        new MaterialAlertDialogBuilder(this)
                .setView(layout)
                .setTitle(R.string.action_insert_code_block)
                .setIcon(R.drawable.format_code_24px)
                .setPositiveButton(R.string.action_insert, (dialogInterface, which) -> {
                    String toInsert = String.format("\n```%1$s\n\n```\n", adapter.getItemValue(selected));
                    markdownEditText.getText().replace(
                            markdownEditText.getSelectionStart(),
                            markdownEditText.getSelectionEnd(),
                            toInsert,
                            0,
                            toInsert.length()
                    );
                })
                .setNegativeButton(R.string.action_cancel, (dialogInterface, which) -> dialogInterface.cancel())
                .show();
    }

    private void InsertTable(View v) {
        HideKeyboard(v);
        View layout = LayoutInflater.from(this).inflate(R.layout.dialog_insert_table, null);

        AutoCompleteTextView rowsEditText = layout.findViewById(R.id.rows_edittext);
        AutoCompleteTextView columnsEditText = layout.findViewById(R.id.columns_edittext);

        final Integer[] elements = {1, 2, 3, 4, 5, 6, 7, 8};
        ArrayAdapter<Integer> adapter = new ArrayAdapter<>(this, R.layout.dropdown_item, elements);

        rowsEditText.setAdapter(adapter);
        columnsEditText.setAdapter(adapter);

        rowsEditText.setText("2", false);
        columnsEditText.setText("2", false);

        new MaterialAlertDialogBuilder(this)
                .setView(layout)
                .setTitle(R.string.action_insert_table)
                .setIcon(R.drawable.format_table_24px)
                .setPositiveButton(R.string.action_insert, (dialogInterface, which) -> {
                    int rows = Integer.parseInt(rowsEditText.getText().toString());
                    int columns = Integer.parseInt(columnsEditText.getText().toString());

                    StringBuilder toInsert = new StringBuilder("\n|");
                    for (int i = 0; i < columns; i++) {
                        toInsert.append(getString(R.string.table_header, i + 1)).append("|");
                    }

                    toInsert.append("\n|");
                    for (int i = 0; i < columns; i++) {
                        toInsert.append("----|");
                    }

                    for (int i = 0; i < rows; i++) {
                        toInsert.append("\n|");
                        for (int j = 0; j < columns; j++) {
                            toInsert.append(getString(R.string.table_content)).append("|");
                        }
                    }
                    toInsert.append("\n");

                    markdownEditText.getText().replace(
                            markdownEditText.getSelectionStart(),
                            markdownEditText.getSelectionEnd(),
                            toInsert.toString(),
                            0,
                            toInsert.length()
                    );
                })
                .setNegativeButton(R.string.action_cancel, (dialogInterface, which) -> dialogInterface.cancel())
                .show();
    }

    private void InsertHorizontalRule(View v) {
        String toInsert = "\n---\n";
        markdownEditText.getText().replace(
                markdownEditText.getSelectionStart(),
                markdownEditText.getSelectionEnd(),
                toInsert,
                0,
                toInsert.length()
        );
    }

    private void InsertLatex(View v) {
        String toInsert = "\n$$\n\n$$\n";
        markdownEditText.getText().replace(
                markdownEditText.getSelectionStart(),
                markdownEditText.getSelectionEnd(),
                toInsert,
                0,
                toInsert.length()
        );
    }

    private boolean Validate() {
        boolean validate = true;

        if (title.getText().toString().trim().isEmpty()) {
            validate = false;
            titleLayout.setErrorEnabled(true);
            titleLayout.setError(getString(R.string.error_empty_title));
        }
        if (description.getText().toString().trim().isEmpty()) {
            validate = false;
            descriptionLayout.setErrorEnabled(true);
            descriptionLayout.setError(getString(R.string.error_empty_desc));
        }
        if (subject == null || subjectEditText.getText().toString().trim().isEmpty()) {
            validate = false;
            subjectLayout.setErrorEnabled(true);
            subjectLayout.setError(getString(R.string.error_empty_subject));
        }
        if (school == null || schoolEditText.getText().toString().trim().isEmpty()) {
            validate = false;
            schoolLayout.setErrorEnabled(true);
            schoolLayout.setError(getString(R.string.error_empty_class_level));
        }
        String mdText = markdownEditText.getText().toString().trim();
        if (mdText.isEmpty()) {
            validate = false;
            markdownLayout.setErrorEnabled(true);
            markdownLayout.setError(getString(R.string.error_empty_markdown));
        } else if (mdText.length() < 100) {
            validate = false;
            markdownLayout.setErrorEnabled(true);
            markdownLayout.setError(getString(R.string.error_markdown_too_short));
        }

        return validate;
    }

    private void SendNote() {
        MultipartBody.Builder requestBodyBuilder = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("title", title.getText().toString().trim())
                .addFormDataPart("description", description.getText().toString().trim())
                .addFormDataPart("subject", subject)
                .addFormDataPart("school", school)
                .addFormDataPart("markdown", markdownEditText.getText().toString());

        for (int i = 0; i < tags.getChildCount(); i++) {
            requestBodyBuilder.addFormDataPart("tags", ((Chip) tags.getChildAt(i)).getText().toString());
        }

        if (id == null) {
            for (Uri uri : addedImagesAdapter.contents) {
                requestBodyBuilder.addFormDataPart("images", SharedUtils.GetFilenameFromURI(this, uri),
                        new InputStreamRequestBody(getContentResolver(), uri));
            }
            for (Uri uri : addedVideosAdapter.contents) {
                requestBodyBuilder.addFormDataPart("videos", SharedUtils.GetFilenameFromURI(this, uri),
                        new InputStreamRequestBody(getContentResolver(), uri));
            }
            for (Uri uri : addedDocumentsAdapter.contents) {
                requestBodyBuilder.addFormDataPart("documents", SharedUtils.GetFilenameFromURI(this, uri),
                        new InputStreamRequestBody(getContentResolver(), uri));
            }
        } else {
            requestBodyBuilder.addFormDataPart("note_id", id);
        }

        String token = AccessTokenUtils.GetAccessToken(this);
        Request.Builder builder = new Request.Builder()
                .url(SharedUtils.GetServer(this) + "/api/notes/")
                .header("authorization", "Bearer " + token);

        if (id == null) {
            builder.post(requestBodyBuilder.build());
        } else {
            builder.put(requestBodyBuilder.build());
        }

        progressBar.setVisibility(View.VISIBLE);
        sendFab.setEnabled(false);

        StaticData.getClient().newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    Snackbar.make(sendFab, R.string.error_generic_server, Snackbar.LENGTH_SHORT).show();
                    progressBar.setVisibility(View.GONE);
                    sendFab.setEnabled(true);
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                int status = response.code();
                boolean success = response.isSuccessful();
                String resolvedNoteId = id;

                if (success && resolvedNoteId == null) {
                    String bodyStr = response.body().string();
                    try {
                        com.fasterxml.jackson.databind.JsonNode root = StaticData.getMapper().readTree(bodyStr);
                        if (root.hasNonNull("insertedId")) {
                            resolvedNoteId = root.get("insertedId").asText();
                        } else if (root.hasNonNull("id")) {
                            resolvedNoteId = root.get("id").asText();
                        } else if (root.hasNonNull("_id")) {
                            resolvedNoteId = root.get("_id").asText();
                        }
                    } catch (Exception ignored) {
                    }
                } else {
                    response.body().close();
                }

                final String finalNoteId = resolvedNoteId;

                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    progressBar.setVisibility(View.GONE);
                    sendFab.setEnabled(true);

                    if (success) {
                        setResult(RESULT_OK);

                        if (finalNoteId != null && finalNoteId.length() == 24) {
                            Intent readerIntent = new Intent(ActivityNoteEditor.this, ActivityReader.class);
                            readerIntent.setData(Uri.parse(
                                    SharedUtils.GetServer(ActivityNoteEditor.this) + "/note/" + finalNoteId
                            ));
                            readerIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                            startActivity(readerIntent);
                        }

                        finish();
                    } else if (status == 401) {
                        Snackbar.make(sendFab, R.string.error_authentication_error, Snackbar.LENGTH_SHORT).show();
                    } else {
                        Snackbar.make(sendFab, R.string.error_generic_server, Snackbar.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void updateMarkdownPreview(@NonNull Markwon markwon, boolean isNightMode) {
        if (isFinishing() || isDestroyed()) return;

        final int generation = ++previewGeneration;
        String rawMarkdown = markdownEditText.getText().toString();
        String normalizedMarkdown = LatexPreprocessor.normalizeInlineMath(rawMarkdown);
        String preprocessedMarkdown = LatexPreprocessor.preprocess(normalizedMarkdown);

        // 1. Subito: testo, LaTeX e diagrammi Mermaid già presenti su disco (0 WebView)
        String fastMarkdown = MermaidRenderer.applyCachedDiagrams(this, preprocessedMarkdown, isNightMode);
        markwon.setMarkdown(markdownPreview, fastMarkdown);

        // 2. Solo se ci sono blocchi Mermaid nuovi/modificati: avvia la WebView dopo 1.2s di pausa
        if (mermaidRenderRunnable != null) {
            previewHandler.removeCallbacks(mermaidRenderRunnable);
        }

        if (MermaidRenderer.hasUncachedDiagrams(this, preprocessedMarkdown, isNightMode)) {
            mermaidRenderRunnable = () -> {
                if (isFinishing() || isDestroyed() || generation != previewGeneration) return;

                MermaidRenderer.renderDiagrams(this, preprocessedMarkdown, isNightMode, processedMarkdown -> {
                    if (!isFinishing() && !isDestroyed() && generation == previewGeneration) {
                        markwon.setMarkdown(markdownPreview, processedMarkdown);
                    }
                });
            };
            previewHandler.postDelayed(mermaidRenderRunnable, 1200);
        }
    }

    private void InsertMermaid(View v) {
        HideKeyboard(v);
        final int[] selected = {0};
        View layout = LayoutInflater.from(this).inflate(R.layout.dialog_insert_mermaid, null);

        AutoCompleteTextView diagramTypeEditText = layout.findViewById(R.id.mermaid_type_edittext);
        IconArrayAdapter adapter = IconArrayAdapter.createFromRes(
                this,
                R.array.mermaid_diagram_values,
                R.array.mermaid_diagrams,
                R.array.mermaid_diagrams_drawables
        );
        diagramTypeEditText.setAdapter(adapter);
        diagramTypeEditText.setText((String) adapter.getItem(0), false);
        diagramTypeEditText.setOnItemClickListener((parent, view, position, rowId) -> selected[0] = position);

        new MaterialAlertDialogBuilder(this)
                .setView(layout)
                .setTitle(R.string.action_insert_mermaid)
                .setIcon(R.drawable.account_tree)
                .setPositiveButton(R.string.action_insert, (dialogInterface, which) -> {
                    String type = adapter.getItemValue(selected[0]);
                    String toInsert = "\n```mermaid\n" + getMermaidTemplate(type) + "\n```\n";

                    int start = Math.min(markdownEditText.getSelectionStart(), markdownEditText.getSelectionEnd());
                    int end = Math.max(markdownEditText.getSelectionStart(), markdownEditText.getSelectionEnd());
                    markdownEditText.getText().replace(start, end, toInsert, 0, toInsert.length());
                })
                .setNegativeButton(R.string.action_cancel, (dialogInterface, which) -> dialogInterface.cancel())
                .show();
    }

    @NonNull
    private String getMermaidTemplate(@NonNull String type) {
        switch (type) {
            case "sequence":
                return "sequenceDiagram\n" +
                        "    A->>B: 1\n" +
                        "    B-->>A: 2";
            case "class":
                return "classDiagram\n" +
                        "    class A {\n" +
                        "        +x\n" +
                        "        +f()\n" +
                        "    }\n" +
                        "    A <|-- B";
            case "state":
                return "stateDiagram-v2\n" +
                        "    [*] --> S1\n" +
                        "    S1 --> S2\n" +
                        "    S2 --> [*]";
            case "er":
                return "erDiagram\n" +
                        "    A ||--o{ B : \"1..*\"";
            case "mindmap":
                return "mindmap\n" +
                        "  root((O))\n" +
                        "    A\n" +
                        "      A1\n" +
                        "      A2\n" +
                        "    B";
            case "gantt":
                return "gantt\n" +
                        "    dateFormat YYYY-MM-DD\n" +
                        "    A :a1, 2026-01-01, 5d\n" +
                        "    B :after a1, 5d";
            case "pie":
                return "pie\n" +
                        "    \"A\" : 60\n" +
                        "    \"B\" : 40";
            case "flowchart":
            default:
                return "flowchart TD\n" +
                        "    A[A] --> B{?}\n" +
                        "    B -->|+| C[C]\n" +
                        "    B -->|-| D[D]";
        }
    }
}