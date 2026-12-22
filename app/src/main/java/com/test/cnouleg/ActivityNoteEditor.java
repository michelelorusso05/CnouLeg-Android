package com.test.cnouleg;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.util.Pair;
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
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.PopupMenu;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.graphics.Insets;
import androidx.core.view.ContentInfoCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.bumptech.glide.request.RequestOptions;
import com.bumptech.glide.request.target.Target;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.CollapsingToolbarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputLayout;
import com.test.cnouleg.api.Content;
import com.test.cnouleg.utils.AccessTokenUtils;
import com.test.cnouleg.utils.AttachmentItem;
import com.test.cnouleg.utils.IconArrayAdapter;
import com.test.cnouleg.utils.ImageCompressor;
import com.test.cnouleg.utils.MarkdownAttachments;
import com.test.cnouleg.utils.ProgressRequestBody;
import com.test.cnouleg.utils.SharedUtils;

import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Image;
import org.commonmark.node.Link;
import org.commonmark.node.Node;
import org.commonmark.node.Text;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.LinkResolverDef;
import io.noties.markwon.MarkwonConfiguration;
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
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import ru.noties.jlatexmath.JLatexMathDrawable;


public class ActivityNoteEditor extends AppCompatActivity {

    public static final String EXTRA_VIEW_MODE = "viewMode";
    public static final int VIEW_MODE_EDITOR = 0;
    public static final int VIEW_MODE_PREVIEW = 1;
    public static final int VIEW_MODE_SPLIT = 2;

    private static final int MAX_IMAGES = 10;
    private static final int MAX_VIDEOS = 5;
    private static final int MAX_DOCUMENTS = 5;

    private static final String TYPE_IMAGE = "image";
    private static final String TYPE_VIDEO = "video";
    private static final String TYPE_DOCUMENT = "document";

    private FloatingActionButton sendFab;
    private EditText markdownEditText;
    private TextView markdownPreview;
    private View editorToolbarContainer;
    private CircularProgressIndicator progressBar;
    private Snackbar statusSnackbar;

    private MaterialButton formatHeaderButton, formatBoldButton, formatItalicButton,
            formatStrikethroughButton, formatUListButton, formatOListButton,
            formatImageButton, formatLinkButton, formatQuotationButton,
            formatMonospaceButton, formatCodeButton, formatTableButton,
            formatHorizontalRuleButton, formatEquationButton, toolbarDoneButton, formatMermaidButton;

    private MaterialButtonToggleGroup editorViewModeToggle;
    private View previewCard;
    private int currentViewMode = VIEW_MODE_SPLIT;

    private TextInputLayout titleLayout, descriptionLayout, schoolLayout, subjectLayout, markdownLayout;
    private AutoCompleteTextView schoolEditText, subjectEditText;
    private String subject, school;
    private EditText title, description, insertTags;
    private ChipGroup tags;
    private RecyclerView addedImages, addedVideos, addedDocuments;
    private ContentUploadAdapter addedImagesAdapter, addedVideosAdapter, addedDocumentsAdapter;

    // Stato allegati (fonte di verita unica)
    private final ArrayList<Content> serverContents = new ArrayList<>();
    private final HashSet<String> removedContents = new HashSet<>();
    private final ArrayList<AttachmentItem> newImages = new ArrayList<>();
    private final ArrayList<AttachmentItem> newVideos = new ArrayList<>();
    private final ArrayList<AttachmentItem> newDocuments = new ArrayList<>();

    private boolean isNoteContentsLoaded = true;
    private boolean isUploading = false;
    private boolean waitingToSend = false;
    private int pendingCompressions = 0;
    private int invalidImagesInBatch = 0;
    private int uploadPlaceholderCounter = 0;

    // Dati per l'inserimento inline dopo il ritorno dal selettore immagini
    @Nullable
    private String pendingInlineAltText = null;
    private int pendingInlineStart = -1;
    private int pendingInlineEnd = -1;

    private final ExecutorService compressionExecutor = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<PickVisualMediaRequest> pickImages =
            registerForActivityResult(new ActivityResultContracts.PickMultipleVisualMedia(), this::addImagesFromList);
    private final ActivityResultLauncher<String> pickImagesLegacy =
            registerForActivityResult(new ActivityResultContracts.GetMultipleContents(), this::addImagesFromList);
    private final ActivityResultLauncher<PickVisualMediaRequest> pickInlineImages =
            registerForActivityResult(new ActivityResultContracts.PickMultipleVisualMedia(), this::onInlineImagesPicked);
    private final ActivityResultLauncher<String> pickInlineImagesLegacy =
            registerForActivityResult(new ActivityResultContracts.GetMultipleContents(), this::onInlineImagesPicked);
    private final ActivityResultLauncher<PickVisualMediaRequest> pickVideos =
            registerForActivityResult(new ActivityResultContracts.PickMultipleVisualMedia(), uris ->
                    addSimpleAttachments(uris, TYPE_VIDEO, MAX_VIDEOS));
    private final ActivityResultLauncher<String> pickVideosLegacy =
            registerForActivityResult(new ActivityResultContracts.GetMultipleContents(), uris ->
                    addSimpleAttachments(uris, TYPE_VIDEO, MAX_VIDEOS));
    private final ActivityResultLauncher<String> pickDocuments =
            registerForActivityResult(new ActivityResultContracts.GetMultipleContents(), uris ->
                    addSimpleAttachments(uris, TYPE_DOCUMENT, MAX_DOCUMENTS));

    private long lastUpdate;
    private boolean shouldUpdate;
    private String id;

    private Markwon markwon;
    private boolean isNightMode;

    private final Handler previewHandler = new Handler(Looper.getMainLooper());
    private Runnable fastPreviewRunnable;
    private Runnable mermaidRenderRunnable;
    private Runnable cancelMermaidRender;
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
        sendFab.setOnClickListener(v -> handleSendClick());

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

        setupAttachmentAdapters();

        editorViewModeToggle = findViewById(R.id.editorViewModeToggle);
        previewCard = findViewById(R.id.previewCard);

        markdownLayout = findViewById(R.id.markdown_text_field);
        markdownEditText = markdownLayout.getEditText();
        assert markdownEditText != null;

        markdownEditText.setOnFocusChangeListener((v, hasFocus) -> {
            editorToolbarContainer.setVisibility(
                    hasFocus && currentViewMode != VIEW_MODE_PREVIEW ? View.VISIBLE : View.GONE
            );
            if (hasFocus) {
                appBarLayout.setExpanded(false, true);
            }
        });

        setupImagePasteListener();

        editorViewModeToggle.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            int selectedMode;
            if (checkedId == R.id.btnModeEditor) {
                selectedMode = VIEW_MODE_EDITOR;
            } else if (checkedId == R.id.btnModePreview) {
                selectedMode = VIEW_MODE_PREVIEW;
            } else {
                selectedMode = VIEW_MODE_SPLIT;
            }
            if (selectedMode != currentViewMode) {
                applyEditorViewMode(selectedMode, true);
            }
        });

        markdownPreview = findViewById(R.id.markdown);

        isNightMode = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES;

        Prism4jTheme codeBlockTheme = isNightMode
                ? Prism4jThemeDarkula.create()
                : Prism4jThemeDefault.create();

        final GrammarLocator locator = new GrammarLocatorBundle();
        markwon = Markwon.builder(this)
                .usePlugin(StrikethroughPlugin.create())
                .usePlugin(TablePlugin.create(this))
                .usePlugin(new AbstractMarkwonPlugin() {
                    @Override
                    public void beforeRender(@NonNull Node node) {
                        transformAttachmentNodes(node);
                    }
                })
                .usePlugin(new AbstractMarkwonPlugin() {
                    @Override
                    public void configureConfiguration(@NonNull MarkwonConfiguration.Builder builder) {
                        LinkResolverDef fallback = new LinkResolverDef();
                        builder.linkResolver((view, link) -> {
                            if (link.startsWith("mermaid:")) {
                                MermaidViewer.show(ActivityNoteEditor.this, link.substring("mermaid:".length()), isNightMode);
                            } else {
                                fallback.resolve(view, link);
                            }
                        });
                    }
                })
                .usePlugin(GlideImagesPlugin.create(new GlideImagesPlugin.GlideStore() {
                    @NonNull
                    @Override
                    public RequestBuilder<Drawable> load(@NonNull AsyncDrawable drawable) {
                        String destination = drawable.getDestination();
                        if (destination.startsWith("file:") && destination.contains("/mermaid/")) {
                            // Niente RoundedCorners: creerebbe una seconda bitmap
                            return Glide.with(ActivityNoteEditor.this)
                                    .load(destination)
                                    .diskCacheStrategy(DiskCacheStrategy.NONE);
                        }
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

        // Gli allegati sono visibili e modificabili anche in modifica
        findViewById(R.id.imagesContainer).setVisibility(View.VISIBLE);
        findViewById(R.id.videosContainer).setVisibility(View.VISIBLE);
        findViewById(R.id.documentsContainer).setVisibility(View.VISIBLE);
        View editInfo = findViewById(R.id.editNoteInfo);
        if (editInfo != null) {
            editInfo.setVisibility(View.GONE);
        }

        Bundle state = savedInstanceState != null ? savedInstanceState : getIntent().getExtras();
        if (state == null) {
            applyEditorViewMode(VIEW_MODE_SPLIT, false);
            refreshAttachmentAdapters();
            updateMarkdownPreview(markwon, isNightMode);
            return;
        }

        int initialMode = state.getInt(EXTRA_VIEW_MODE, VIEW_MODE_SPLIT);
        if (initialMode != VIEW_MODE_EDITOR && initialMode != VIEW_MODE_PREVIEW && initialMode != VIEW_MODE_SPLIT) {
            initialMode = VIEW_MODE_SPLIT;
        }
        applyEditorViewMode(initialMode, false);

        id = state.getString("id", null);
        if (id != null) {
            collapsingToolbar.setTitle(getString(R.string.activity_note_editor));
        }

        title.setText(state.getString("title", ""));
        description.setText(state.getString("description", ""));
        subject = state.getString("subject");
        subjectEditText.setText(SharedUtils.GetMatchingString(this, R.array.subject_values, R.array.subject_strings, subject), false);
        school = state.getString("classLevel");
        if (school == null) {
            school = state.getString("school");
        }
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

        if (savedInstanceState != null) {
            restoreAttachmentState(savedInstanceState);
        } else {
            if (id == null) {
                ArrayList<Uri> savedImages = SharedUtils.GetParcelableArrayList(state, "images", Uri.class);
                if (savedImages != null) addImagesFromList(savedImages);
                ArrayList<Uri> savedVideos = SharedUtils.GetParcelableArrayList(state, "videos", Uri.class);
                if (savedVideos != null) addSimpleAttachments(savedVideos, TYPE_VIDEO, MAX_VIDEOS);
                ArrayList<Uri> savedDocuments = SharedUtils.GetParcelableArrayList(state, "documents", Uri.class);
                if (savedDocuments != null) addSimpleAttachments(savedDocuments, TYPE_DOCUMENT, MAX_DOCUMENTS);
            } else {
                isNoteContentsLoaded = false;
                loadExistingNoteContents(false);
            }
        }

        if (id != null && !isNoteContentsLoaded && savedInstanceState != null) {
            loadExistingNoteContents(false);
        }

        refreshAttachmentAdapters();
        previewHandler.removeCallbacks(fastPreviewRunnable);
        updateMarkdownPreview(markwon, isNightMode);
    }

    private void setupAttachmentAdapters() {
        ContentUploadAdapter.Listener listener = new ContentUploadAdapter.Listener() {
            @Override
            public void onRemoveClicked(@NonNull AttachmentItem item) {
                handleRemoveAttachment(item);
            }

            @Override
            public void onRestoreClicked(@NonNull AttachmentItem item) {
                handleRestoreAttachment(item);
            }

            @Override
            public void onInsertClicked(@NonNull AttachmentItem item) {
                insertExistingAttachmentIntoMarkdown(item, null, -1, -1);
            }
        };

        addedImages = findViewById(R.id.imagesRecyclerView);
        addedImages.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        addedImagesAdapter = new ContentUploadAdapter(this, () -> {
            if (!canInsertAttachments()) return;
            if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(this)) {
                pickImages.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build());
            } else {
                pickImagesLegacy.launch("image/*");
            }
        }, TYPE_IMAGE, MAX_IMAGES, listener);
        addedImages.setAdapter(addedImagesAdapter);

        addedVideos = findViewById(R.id.videosRecyclerView);
        addedVideos.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        addedVideosAdapter = new ContentUploadAdapter(this, () -> {
            if (!canInsertAttachments()) return;
            if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(this)) {
                pickVideos.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.VideoOnly.INSTANCE)
                        .build());
            } else {
                pickVideosLegacy.launch("video/*");
            }
        }, TYPE_VIDEO, MAX_VIDEOS, listener);
        addedVideos.setAdapter(addedVideosAdapter);

        addedDocuments = findViewById(R.id.documentsRecyclerView);
        addedDocuments.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        addedDocumentsAdapter = new ContentUploadAdapter(this, () -> {
            if (!canInsertAttachments()) return;
            pickDocuments.launch("*/*");
        }, TYPE_DOCUMENT, MAX_DOCUMENTS, listener);
        addedDocuments.setAdapter(addedDocumentsAdapter);
    }

    private void setupImagePasteListener() {
        ViewCompat.setOnReceiveContentListener(markdownEditText, new String[]{"image/*"}, (view, payload) -> {
            Pair<ContentInfoCompat, ContentInfoCompat> split =
                    payload.partition(item -> item.getUri() != null);
            ContentInfoCompat uriContent = split.first;
            ContentInfoCompat remaining = split.second;

            // Se negli appunti c'e anche testo, vince il testo e le immagini vengono ignorate
            if (remaining != null && clipHasText(remaining.getClip())) {
                return payload;
            }
            if (uriContent == null) {
                return remaining;
            }

            List<Uri> uris = new ArrayList<>();
            ClipData clip = uriContent.getClip();
            for (int i = 0; i < clip.getItemCount(); i++) {
                Uri uri = clip.getItemAt(i).getUri();
                if (uri != null) uris.add(uri);
            }

            if (!uris.isEmpty()) {
                insertImageFiles(uris, null, -1, -1);
            }
            return remaining;
        });
    }

    private boolean clipHasText(@NonNull ClipData clip) {
        for (int i = 0; i < clip.getItemCount(); i++) {
            CharSequence text = clip.getItemAt(i).getText();
            if (text != null && text.length() > 0) {
                return true;
            }
        }
        return false;
    }

    private boolean canInsertAttachments() {
        if (id != null && !isNoteContentsLoaded) {
            Snackbar.make(sendFab, R.string.error_note_not_loaded, Snackbar.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }

    // --- Caricamento allegati esistenti in modifica ---

    private void loadExistingNoteContents(boolean overwriteAllFields) {
        if (id == null || id.isEmpty()) return;

        isNoteContentsLoaded = false;
        refreshAttachmentAdapters();
        progressBar.setVisibility(View.VISIBLE);
        sendFab.setEnabled(false);
        // showStatusMessage(getString(R.string.note_loading_contents));

        String url = SharedUtils.GetServer(this) + "/api/notes/?id=" + MarkdownAttachments.encodeUriComponent(id);
        Request.Builder builder = new Request.Builder().url(url).get();
        String token = AccessTokenUtils.GetAccessToken(this);
        if (token != null && !token.isEmpty()) {
            builder.header("authorization", "Bearer " + token);
        }

        StaticData.getClient().newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    progressBar.setVisibility(View.GONE);
                    dismissStatusMessage();
                    Snackbar.make(sendFab, R.string.error_generic_server, Snackbar.LENGTH_INDEFINITE)
                            .setAction(R.string.action_retry, v -> loadExistingNoteContents(overwriteAllFields))
                            .show();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                boolean ok = response.isSuccessful();
                String bodyStr = "";
                try (ResponseBody body = response.body()) {
                    if (body != null) bodyStr = body.string();
                }

                JsonNode root = null;
                if (ok && !bodyStr.isEmpty()) {
                    try {
                        root = StaticData.getMapper().readTree(bodyStr);
                    } catch (Exception ignored) {
                    }
                }

                final JsonNode finalRoot = root;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    progressBar.setVisibility(View.GONE);
                    dismissStatusMessage();

                    if (!ok || finalRoot == null || (finalRoot.has("status") && finalRoot.get("status").asInt() >= 400)) {
                        Snackbar.make(sendFab, R.string.error_generic_server, Snackbar.LENGTH_INDEFINITE)
                                .setAction(R.string.action_retry, v -> loadExistingNoteContents(overwriteAllFields))
                                .show();
                        return;
                    }

                    serverContents.clear();
                    JsonNode contentsNode = finalRoot.get("contents");
                    if (contentsNode != null && contentsNode.isArray()) {
                        for (JsonNode entry : contentsNode) {
                            String type = entry.hasNonNull("type") ? entry.get("type").asText() : null;
                            String path = entry.hasNonNull("path") ? entry.get("path").asText() : null;
                            if (type != null && path != null && !path.isEmpty()) {
                                Content c = new Content();
                                c.setType(type);
                                c.setPath(path);
                                serverContents.add(c);
                            }
                        }
                    }

                    if (overwriteAllFields) {
                        removedContents.clear();
                        applyNoteFieldsFromJson(finalRoot, true);
                    } else {
                        applyNoteFieldsFromJson(finalRoot, false);
                    }

                    isNoteContentsLoaded = true;
                    sendFab.setEnabled(!isUploading && !waitingToSend);
                    refreshAttachmentAdapters();
                    scheduleImmediatePreview();
                });
            }
        });
    }

    private void applyNoteFieldsFromJson(@NonNull JsonNode root, boolean overwrite) {
        if (overwrite || title.getText().toString().trim().isEmpty()) {
            if (root.hasNonNull("title")) title.setText(root.get("title").asText());
        }
        if (overwrite || description.getText().toString().trim().isEmpty()) {
            if (root.hasNonNull("description")) description.setText(root.get("description").asText());
        }
        if (overwrite || subject == null || subject.isEmpty()) {
            if (root.hasNonNull("subject")) {
                subject = root.get("subject").asText();
                subjectEditText.setText(
                        SharedUtils.GetMatchingString(this, R.array.subject_values, R.array.subject_strings, subject),
                        false
                );
            }
        }
        if (overwrite || school == null || school.isEmpty()) {
            String schoolVal = root.hasNonNull("school") ? root.get("school").asText()
                    : (root.hasNonNull("classLevel") ? root.get("classLevel").asText() : null);
            if (schoolVal != null) {
                school = schoolVal;
                schoolEditText.setText(
                        SharedUtils.GetMatchingString(this, R.array.class_level_values, R.array.class_level_strings, school),
                        false
                );
            }
        }
        if (overwrite || tags.getChildCount() == 0) {
            if (root.has("tags") && root.get("tags").isArray()) {
                tags.removeAllViews();
                for (JsonNode tagNode : root.get("tags")) {
                    String tag = tagNode.asText("").trim();
                    if (!tag.isEmpty() && tags.getChildCount() < 5) {
                        addTagChip(tag);
                    }
                }
            }
        }
        if (overwrite || markdownEditText.getText().toString().isEmpty()) {
            if (root.hasNonNull("markdown")) {
                markdownEditText.setText(root.get("markdown").asText());
            }
        }
    }

    // --- Aggiunta, compressione e rimozione allegati ---

    private void addImagesFromList(@Nullable List<Uri> uris) {
        if (uris == null || uris.isEmpty() || !canInsertAttachments()) return;

        int available = MAX_IMAGES - countActiveOfType(TYPE_IMAGE);
        if (available <= 0) {
            Snackbar.make(sendFab, getString(R.string.error_attachment_limit_reached, MAX_IMAGES), Snackbar.LENGTH_SHORT).show();
            return;
        }

        boolean skippedForLimit = uris.size() > available;
        int limit = Math.min(uris.size(), available);
        for (int i = 0; i < limit; i++) {
            Uri uri = uris.get(i);
            String originalName = safeFilenameFromUri(uri, "image.jpg");
            AttachmentItem item = AttachmentItem.forPendingImage(uri, originalName, null, null);
            newImages.add(item);
            enqueueImageCompression(item);
        }

        refreshAttachmentAdapters();
        if (skippedForLimit) {
            Snackbar.make(sendFab, getString(R.string.error_some_attachments_skipped, MAX_IMAGES), Snackbar.LENGTH_SHORT).show();
        }
    }

    private void onInlineImagesPicked(@Nullable List<Uri> uris) {
        String alt = pendingInlineAltText;
        int start = pendingInlineStart;
        int end = pendingInlineEnd;
        pendingInlineAltText = null;
        pendingInlineStart = -1;
        pendingInlineEnd = -1;

        if (uris != null && !uris.isEmpty()) {
            insertImageFiles(uris, alt, start, end);
        }
    }

    private void insertImageFiles(@NonNull List<Uri> uris,
                                  @Nullable String customAlt,
                                  int insertStart,
                                  int insertEnd) {
        if (!canInsertAttachments()) return;

        List<Uri> validUris = new ArrayList<>();
        boolean rejectedNonImageOrSvg = false;
        for (Uri uri : uris) {
            String name = safeFilenameFromUri(uri, "image");
            String mime = ImageCompressor.resolveMimeType(getContentResolver(), uri, name);
            if (!ImageCompressor.isImage(mime, name) || ImageCompressor.isSvg(mime, name)) {
                rejectedNonImageOrSvg = true;
            } else {
                validUris.add(uri);
            }
        }

        if (rejectedNonImageOrSvg) {
            Snackbar.make(sendFab, R.string.error_inline_images_only, Snackbar.LENGTH_LONG).show();
        }
        if (validUris.isEmpty()) return;

        int available = MAX_IMAGES - countActiveOfType(TYPE_IMAGE);
        if (available <= 0) {
            Snackbar.make(sendFab, getString(R.string.error_attachment_limit_reached, MAX_IMAGES), Snackbar.LENGTH_SHORT).show();
            return;
        }

        boolean skippedForLimit = validUris.size() > available;
        int limit = Math.min(validUris.size(), available);

        Editable editable = markdownEditText.getText();
        int selStart = insertStart >= 0 ? Math.min(insertStart, editable.length())
                : Math.max(0, markdownEditText.getSelectionStart());
        int selEnd = insertEnd >= 0 ? Math.min(insertEnd, editable.length())
                : Math.max(selStart, markdownEditText.getSelectionEnd());
        if (selStart > selEnd) {
            int tmp = selStart;
            selStart = selEnd;
            selEnd = tmp;
        }

        String cleanedCustomAlt = customAlt != null ? MarkdownAttachments.altText(customAlt) : "";
        int cursor = selStart;
        boolean replacedSelection = false;

        for (int i = 0; i < limit; i++) {
            Uri uri = validUris.get(i);
            String originalName = safeFilenameFromUri(uri, "image.jpg");
            String altForPlaceholder = !cleanedCustomAlt.isEmpty()
                    ? cleanedCustomAlt
                    : MarkdownAttachments.altText(MarkdownAttachments.fileBaseName(originalName));
            if (altForPlaceholder.isEmpty()) {
                altForPlaceholder = MarkdownAttachments.altText(getString(R.string.uploading_image_placeholder));
            }

            int placeholderId = ++uploadPlaceholderCounter;
            String placeholder = "![" + altForPlaceholder + "](#uploading-" + placeholderId + ")";

            int replaceEnd = replacedSelection ? cursor : selEnd;
            cursor = insertBlockAtRange(editable, cursor, replaceEnd, placeholder);
            replacedSelection = true;

            AttachmentItem item = AttachmentItem.forPendingImage(
                    uri, originalName, placeholder, !cleanedCustomAlt.isEmpty() ? cleanedCustomAlt : null
            );
            newImages.add(item);
            enqueueImageCompression(item);
        }

        markdownEditText.setSelection(Math.min(cursor, editable.length()));
        refreshAttachmentAdapters();
        scheduleImmediatePreview();

        if (skippedForLimit) {
            Snackbar.make(sendFab, getString(R.string.error_some_attachments_skipped, MAX_IMAGES), Snackbar.LENGTH_SHORT).show();
        }
    }

    private void enqueueImageCompression(@NonNull AttachmentItem item) {
        pendingCompressions++;
        final String mime = item.sourceUri != null
                ? ImageCompressor.resolveMimeType(getContentResolver(), item.sourceUri, item.originalName)
                : null;

        compressionExecutor.execute(() -> {
            ImageCompressor.Result result = null;
            if (!item.cancelled && item.sourceUri != null) {
                result = ImageCompressor.prepare(
                        getApplicationContext(),
                        item.sourceUri,
                        item.originalName,
                        mime,
                        () -> item.cancelled || isFinishing() || isDestroyed()
                );
            }

            final ImageCompressor.Result finalResult = result;
            runOnUiThread(() -> {
                pendingCompressions = Math.max(0, pendingCompressions - 1);

                if (isFinishing() || isDestroyed()) {
                    if (finalResult != null) ImageCompressor.deleteQuietly(finalResult.file);
                    checkPendingCompressionsComplete();
                    return;
                }

                if (item.cancelled || !newImages.contains(item)) {
                    if (finalResult != null) ImageCompressor.deleteQuietly(finalResult.file);
                    checkPendingCompressionsComplete();
                    return;
                }

                if (finalResult == null) {
                    newImages.remove(item);
                    if (item.placeholderText != null) {
                        removeExactPlaceholderBlock(markdownEditText.getText(), item.placeholderText);
                    }
                    invalidImagesInBatch++;
                    refreshAttachmentAdapters();
                    scheduleImmediatePreview();
                    checkPendingCompressionsComplete();
                    return;
                }

                // Assegnazione del nome definitivo sul main thread (evita race condition)
                Set<String> used = collectUsedNames(item);
                String uniqueFinalName = MarkdownAttachments.uniqueName(finalResult.fileName, used);

                item.cacheFile = finalResult.file;
                item.sourceUri = Uri.fromFile(finalResult.file);
                item.fileName = uniqueFinalName;
                item.mimeType = finalResult.mimeType;
                item.sizeBytes = finalResult.sizeBytes;
                item.ready = true;

                if (item.placeholderText != null) {
                    String alt = item.customAltText != null && !item.customAltText.isEmpty()
                            ? MarkdownAttachments.altText(item.customAltText)
                            : MarkdownAttachments.altText(MarkdownAttachments.fileBaseName(item.originalName));
                    String replacement = "![" + alt + "](" + MarkdownAttachments.attachmentReference(uniqueFinalName) + ")";
                    replaceExactPlaceholder(markdownEditText.getText(), item.placeholderText, replacement);
                    item.placeholderText = null;
                }

                refreshAttachmentAdapters();
                scheduleImmediatePreview();
                checkPendingCompressionsComplete();
            });
        });
    }

    private void checkPendingCompressionsComplete() {
        if (pendingCompressions > 0) return;

        if (invalidImagesInBatch > 0) {
            invalidImagesInBatch = 0;
            Snackbar.make(sendFab, R.string.error_invalid_images_skipped, Snackbar.LENGTH_LONG).show();
        }

        if (waitingToSend) {
            waitingToSend = false;
            if (Validate()) {
                sendNoteInternal();
            } else {
                progressBar.setVisibility(View.GONE);
                sendFab.setEnabled(true);
                dismissStatusMessage();
            }
        }
    }

    private void addSimpleAttachments(@Nullable List<Uri> uris, @NonNull String type, int maxCount) {
        if (uris == null || uris.isEmpty() || !canInsertAttachments()) return;

        List<AttachmentItem> targetList = getNewListForType(type);
        int available = maxCount - countActiveOfType(type);
        if (available <= 0) {
            Snackbar.make(sendFab, getString(R.string.error_attachment_limit_reached, maxCount), Snackbar.LENGTH_SHORT).show();
            return;
        }

        boolean skippedForLimit = uris.size() > available;
        int limit = Math.min(uris.size(), available);
        for (int i = 0; i < limit; i++) {
            Uri uri = uris.get(i);
            String fallback = TYPE_VIDEO.equals(type) ? "video.mp4" : "documento";
            String originalName = safeFilenameFromUri(uri, fallback);
            String mime = ImageCompressor.resolveMimeType(getContentResolver(), uri, originalName);
            String unique = MarkdownAttachments.uniqueName(originalName, collectUsedNames(null));
            targetList.add(AttachmentItem.forReadyNew(type, uri, null, originalName, unique, mime, -1L));
        }

        refreshAttachmentAdapters();
        if (skippedForLimit) {
            Snackbar.make(sendFab, getString(R.string.error_some_attachments_skipped, maxCount), Snackbar.LENGTH_SHORT).show();
        }
    }

    private void handleRemoveAttachment(@NonNull AttachmentItem item) {
        if (item.isServerItem) {
            String md = markdownEditText.getText().toString();
            if (MarkdownAttachments.isAttachmentReferenced(md, item.fileName)) {
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.dialog_remove_attachment_title)
                        .setMessage(getString(R.string.dialog_remove_attachment_message, item.fileName))
                        .setIcon(R.drawable.delete_24px)
                        .setPositiveButton(R.string.action_remove, (d, w) -> {
                            removedContents.add(item.fileName);
                            refreshAttachmentAdapters();
                            scheduleImmediatePreview();
                        })
                        .setNegativeButton(R.string.action_cancel, (d, w) -> d.dismiss())
                        .show();
            } else {
                removedContents.add(item.fileName);
                refreshAttachmentAdapters();
                scheduleImmediatePreview();
            }
            return;
        }

        item.cancelled = true;
        if (item.placeholderText != null) {
            removeExactPlaceholderBlock(markdownEditText.getText(), item.placeholderText);
        }
        ImageCompressor.deleteQuietly(item.cacheFile);
        getNewListForType(item.type).remove(item);
        refreshAttachmentAdapters();
        if (TYPE_IMAGE.equals(item.type)) {
            scheduleImmediatePreview();
        }
    }

    private void handleRestoreAttachment(@NonNull AttachmentItem item) {
        if (!item.isServerItem || !removedContents.contains(item.fileName)) return;

        int max = getMaxForType(item.type);
        if (countActiveOfType(item.type) >= max) {
            Snackbar.make(sendFab, getString(R.string.error_attachment_limit_reached, max), Snackbar.LENGTH_SHORT).show();
            return;
        }

        removedContents.remove(item.fileName);
        refreshAttachmentAdapters();
        scheduleImmediatePreview();
    }

    private void insertExistingAttachmentIntoMarkdown(@NonNull AttachmentItem item,
                                                      @Nullable String customAlt,
                                                      int insertStart,
                                                      int insertEnd) {
        if (!item.canInsertIntoText()) return;

        Editable editable = markdownEditText.getText();
        int start = insertStart >= 0 ? Math.min(insertStart, editable.length())
                : Math.max(0, markdownEditText.getSelectionStart());
        int end = insertEnd >= 0 ? Math.min(insertEnd, editable.length())
                : Math.max(start, markdownEditText.getSelectionEnd());
        if (start > end) {
            int tmp = start;
            start = end;
            end = tmp;
        }

        String alt = customAlt != null && !customAlt.trim().isEmpty()
                ? MarkdownAttachments.altText(customAlt)
                : MarkdownAttachments.altText(MarkdownAttachments.fileBaseName(item.fileName));
        String ref = MarkdownAttachments.attachmentReference(item.fileName);
        String block = TYPE_IMAGE.equals(item.type)
                ? "![" + alt + "](" + ref + ")"
                : "[" + alt + "](" + ref + ")";

        int cursor = insertBlockAtRange(editable, start, end, block);
        markdownEditText.setSelection(Math.min(cursor, editable.length()));
        scheduleImmediatePreview();
    }

    private int insertBlockAtRange(@NonNull Editable editable, int start, int end, @NonNull String block) {
        String prefix = "";
        if (start > 0) {
            if (start >= 2 && editable.charAt(start - 1) == '\n' && editable.charAt(start - 2) == '\n') {
                prefix = "";
            } else if (editable.charAt(start - 1) == '\n') {
                prefix = "\n";
            } else {
                prefix = "\n\n";
            }
        }

        String suffix = "";
        if (end < editable.length()) {
            if (end + 1 < editable.length() && editable.charAt(end) == '\n' && editable.charAt(end + 1) == '\n') {
                suffix = "";
            } else if (editable.charAt(end) == '\n') {
                suffix = "\n";
            } else {
                suffix = "\n\n";
            }
        }

        String full = prefix + block + suffix;
        editable.replace(start, end, full);
        return start + prefix.length() + block.length();
    }

    private void replaceExactPlaceholder(@NonNull Editable editable,
                                         @NonNull String placeholder,
                                         @NonNull String replacement) {
        int idx = editable.toString().indexOf(placeholder);
        if (idx >= 0) {
            editable.replace(idx, idx + placeholder.length(), replacement);
        }
    }

    private void removeExactPlaceholderBlock(@NonNull Editable editable, @NonNull String placeholder) {
        Matcher m = Pattern.compile("(?:\\n\\n)?" + Pattern.quote(placeholder)).matcher(editable.toString());
        if (m.find()) {
            editable.replace(m.start(), m.end(), "");
        }
    }

    private int countActiveOfType(@NonNull String type) {
        int count = getNewListForType(type).size();
        for (Content c : serverContents) {
            if (type.equals(c.getType()) && !removedContents.contains(c.getPath())) {
                count++;
            }
        }
        return count;
    }

    private int getMaxForType(@NonNull String type) {
        if (TYPE_IMAGE.equals(type)) return MAX_IMAGES;
        if (TYPE_VIDEO.equals(type)) return MAX_VIDEOS;
        return MAX_DOCUMENTS;
    }

    @NonNull
    private List<AttachmentItem> getNewListForType(@NonNull String type) {
        if (TYPE_IMAGE.equals(type)) return newImages;
        if (TYPE_VIDEO.equals(type)) return newVideos;
        return newDocuments;
    }

    @NonNull
    private Set<String> collectUsedNames(@Nullable AttachmentItem exclude) {
        Set<String> used = new HashSet<>();
        for (Content c : serverContents) {
            if (c.getPath() != null) {
                used.add(c.getPath().toLowerCase(Locale.ROOT));
            }
        }
        for (AttachmentItem img : newImages) {
            if (img != exclude && img.ready && img.fileName != null) {
                used.add(img.fileName.toLowerCase(Locale.ROOT));
            }
        }
        for (AttachmentItem vid : newVideos) {
            if (vid != exclude && vid.fileName != null) {
                used.add(vid.fileName.toLowerCase(Locale.ROOT));
            }
        }
        for (AttachmentItem doc : newDocuments) {
            if (doc != exclude && doc.fileName != null) {
                used.add(doc.fileName.toLowerCase(Locale.ROOT));
            }
        }
        return used;
    }

    private void refreshAttachmentAdapters() {
        boolean enabled = (id == null) || isNoteContentsLoaded;
        refreshSingleAdapter(addedImagesAdapter, TYPE_IMAGE, enabled);
        refreshSingleAdapter(addedVideosAdapter, TYPE_VIDEO, enabled);
        refreshSingleAdapter(addedDocumentsAdapter, TYPE_DOCUMENT, enabled);
    }

    private void refreshSingleAdapter(@NonNull ContentUploadAdapter adapter,
                                      @NonNull String type,
                                      boolean addEnabled) {
        List<AttachmentItem> combined = new ArrayList<>();
        for (Content c : serverContents) {
            if (type.equals(c.getType())) {
                combined.add(AttachmentItem.forServer(c, removedContents.contains(c.getPath())));
            }
        }
        combined.addAll(getNewListForType(type));
        adapter.setNoteId(id);
        adapter.setAddEnabled(addEnabled);
        adapter.setItems(combined);
    }

    @NonNull
    private String safeFilenameFromUri(@NonNull Uri uri, @NonNull String fallback) {
        String name = SharedUtils.GetFilenameFromURI(this, uri);
        return (name != null && !name.trim().isEmpty()) ? name.trim() : fallback;
    }

    // --- Anteprima Markdown: risoluzione allegati e segnaposto ---

    private void transformAttachmentNodes(@NonNull Node root) {
        List<Image> uploadPlaceholders = new ArrayList<>();
        root.accept(new AbstractVisitor() {
            @Override
            public void visit(@NonNull Image image) {
                String dest = image.getDestination();
                if (MarkdownAttachments.isUploadPlaceholderDestination(dest)) {
                    uploadPlaceholders.add(image);
                    return;
                }
                String resolved = resolvePreviewAttachment(dest);
                if (resolved != null) {
                    image.setDestination(resolved);
                }
            }

            @Override
            public void visit(@NonNull Link link) {
                String resolved = resolvePreviewAttachment(link.getDestination());
                if (resolved != null) {
                    link.setDestination(resolved);
                }
                visitChildren(link);
            }
        });

        for (Image placeholder : uploadPlaceholders) {
            String alt = extractPlainText(placeholder);
            String display = alt.isEmpty() ? getString(R.string.uploading_image_placeholder) : alt;
            placeholder.insertBefore(new Text(display));
            placeholder.unlink();
        }
    }

    @Nullable
    private String resolvePreviewAttachment(@Nullable String href) {
        String name = MarkdownAttachments.attachmentName(href);
        if (name == null) return null;

        for (AttachmentItem img : newImages) {
            if (img.ready && !img.cancelled && name.equals(img.fileName) && img.sourceUri != null) {
                return img.sourceUri.toString();
            }
        }

        if (id != null && !removedContents.contains(name)) {
            for (Content c : serverContents) {
                if (name.equals(c.getPath())) {
                    return MarkdownAttachments.contentUrl(SharedUtils.GetServer(this), id, c.getPath());
                }
            }
        }

        return null;
    }

    @NonNull
    private String extractPlainText(@NonNull Node parent) {
        StringBuilder sb = new StringBuilder();
        parent.accept(new AbstractVisitor() {
            @Override
            public void visit(@NonNull Text text) {
                sb.append(text.getLiteral());
            }
        });
        return sb.toString().trim();
    }

    private void scheduleImmediatePreview() {
        if (markwon == null) return;
        previewHandler.removeCallbacks(fastPreviewRunnable);
        updateMarkdownPreview(markwon, isNightMode);
    }

    // --- Modalita vista / Chip / Lifecycle ---

    private void applyEditorViewMode(int mode, boolean fromToggle) {
        currentViewMode = mode;

        if (!fromToggle) {
            int buttonId;
            if (mode == VIEW_MODE_EDITOR) {
                buttonId = R.id.btnModeEditor;
            } else if (mode == VIEW_MODE_PREVIEW) {
                buttonId = R.id.btnModePreview;
            } else {
                buttonId = R.id.btnModeSplit;
            }
            if (editorViewModeToggle.getCheckedButtonId() != buttonId) {
                editorViewModeToggle.check(buttonId);
            }
        }

        if (mode == VIEW_MODE_EDITOR) {
            markdownLayout.setVisibility(View.VISIBLE);
            previewCard.setVisibility(View.GONE);
            editorToolbarContainer.setVisibility(markdownEditText.hasFocus() ? View.VISIBLE : View.GONE);
        } else if (mode == VIEW_MODE_PREVIEW) {
            if (markdownEditText.hasFocus()) {
                markdownEditText.clearFocus();
                HideKeyboard(markdownEditText);
            }
            editorToolbarContainer.setVisibility(View.GONE);
            markdownLayout.setVisibility(View.GONE);
            previewCard.setVisibility(View.VISIBLE);
        } else {
            markdownLayout.setVisibility(View.VISIBLE);
            previewCard.setVisibility(View.VISIBLE);
            editorToolbarContainer.setVisibility(markdownEditText.hasFocus() ? View.VISIBLE : View.GONE);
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
        if (cancelMermaidRender != null) cancelMermaidRender.run();
        compressionExecutor.shutdownNow();
        if (isFinishing() && !isChangingConfigurations()) {
            cleanupAllCacheFiles();
        }
    }

    private void cleanupAllCacheFiles() {
        for (AttachmentItem item : newImages) ImageCompressor.deleteQuietly(item.cacheFile);
        for (AttachmentItem item : newVideos) ImageCompressor.deleteQuietly(item.cacheFile);
        for (AttachmentItem item : newDocuments) ImageCompressor.deleteQuietly(item.cacheFile);
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(EXTRA_VIEW_MODE, currentViewMode);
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

        outState.putString("markdown", MarkdownAttachments.withoutUploadPlaceholders(markdownEditText.getText().toString()));
        outState.putBoolean("isNoteContentsLoaded", isNoteContentsLoaded);

        ArrayList<String> serverTypes = new ArrayList<>(serverContents.size());
        ArrayList<String> serverPaths = new ArrayList<>(serverContents.size());
        for (Content c : serverContents) {
            serverTypes.add(c.getType());
            serverPaths.add(c.getPath());
        }
        outState.putStringArrayList("serverContentTypes", serverTypes);
        outState.putStringArrayList("serverContentPaths", serverPaths);

        outState.putStringArrayList("removedContents", new ArrayList<>(removedContents));
        outState.putInt("uploadPlaceholderCounter", uploadPlaceholderCounter);
        outState.putString("pendingInlineAltText", pendingInlineAltText);
        outState.putInt("pendingInlineStart", pendingInlineStart);
        outState.putInt("pendingInlineEnd", pendingInlineEnd);

        saveReadyItems(outState, "saved_new_images", newImages);
        saveReadyItems(outState, "saved_new_videos", newVideos);
        saveReadyItems(outState, "saved_new_documents", newDocuments);
    }

    private void saveReadyItems(@NonNull Bundle outState, @NonNull String keyPrefix, @NonNull List<AttachmentItem> list) {
        ArrayList<String> uris = new ArrayList<>();
        ArrayList<String> cachePaths = new ArrayList<>();
        ArrayList<String> originalNames = new ArrayList<>();
        ArrayList<String> finalNames = new ArrayList<>();
        ArrayList<String> mimes = new ArrayList<>();
        long[] sizes = new long[list.size()];
        int count = 0;

        for (AttachmentItem item : list) {
            if (!item.ready || item.cancelled || item.sourceUri == null) continue;
            uris.add(item.sourceUri.toString());
            cachePaths.add(item.cacheFile != null ? item.cacheFile.getAbsolutePath() : "");
            originalNames.add(item.originalName);
            finalNames.add(item.fileName);
            mimes.add(item.mimeType != null ? item.mimeType : "");
            sizes[count++] = item.sizeBytes;
        }

        long[] trimmedSizes = new long[count];
        System.arraycopy(sizes, 0, trimmedSizes, 0, count);

        outState.putStringArrayList(keyPrefix + "_uris", uris);
        outState.putStringArrayList(keyPrefix + "_cache", cachePaths);
        outState.putStringArrayList(keyPrefix + "_orig", originalNames);
        outState.putStringArrayList(keyPrefix + "_names", finalNames);
        outState.putStringArrayList(keyPrefix + "_mimes", mimes);
        outState.putLongArray(keyPrefix + "_sizes", trimmedSizes);
    }

    private void restoreAttachmentState(@NonNull Bundle savedInstanceState) {
        isNoteContentsLoaded = savedInstanceState.getBoolean("isNoteContentsLoaded", id == null);
        uploadPlaceholderCounter = savedInstanceState.getInt("uploadPlaceholderCounter", 0);
        pendingInlineAltText = savedInstanceState.getString("pendingInlineAltText", null);
        pendingInlineStart = savedInstanceState.getInt("pendingInlineStart", -1);
        pendingInlineEnd = savedInstanceState.getInt("pendingInlineEnd", -1);

        ArrayList<String> serverTypes = savedInstanceState.getStringArrayList("serverContentTypes");
        ArrayList<String> serverPaths = savedInstanceState.getStringArrayList("serverContentPaths");
        if (serverTypes != null && serverPaths != null && serverTypes.size() == serverPaths.size()) {
            serverContents.clear();
            for (int i = 0; i < serverTypes.size(); i++) {
                Content c = new Content();
                c.setType(serverTypes.get(i));
                c.setPath(serverPaths.get(i));
                serverContents.add(c);
            }
        }

        ArrayList<String> restoredRemoved = savedInstanceState.getStringArrayList("removedContents");
        if (restoredRemoved != null) {
            removedContents.clear();
            removedContents.addAll(restoredRemoved);
        }

        restoreReadyItems(savedInstanceState, "saved_new_images", TYPE_IMAGE, newImages);
        restoreReadyItems(savedInstanceState, "saved_new_videos", TYPE_VIDEO, newVideos);
        restoreReadyItems(savedInstanceState, "saved_new_documents", TYPE_DOCUMENT, newDocuments);
    }

    private void restoreReadyItems(@NonNull Bundle state,
                                   @NonNull String keyPrefix,
                                   @NonNull String type,
                                   @NonNull List<AttachmentItem> target) {
        ArrayList<String> uris = state.getStringArrayList(keyPrefix + "_uris");
        ArrayList<String> cachePaths = state.getStringArrayList(keyPrefix + "_cache");
        ArrayList<String> originalNames = state.getStringArrayList(keyPrefix + "_orig");
        ArrayList<String> finalNames = state.getStringArrayList(keyPrefix + "_names");
        ArrayList<String> mimes = state.getStringArrayList(keyPrefix + "_mimes");
        long[] sizes = state.getLongArray(keyPrefix + "_sizes");

        if (uris == null || cachePaths == null || originalNames == null || finalNames == null || mimes == null || sizes == null) {
            return;
        }
        for (int i = 0; i < uris.size(); i++) {
            String cp = cachePaths.get(i);
            File cacheFile = (cp != null && !cp.isEmpty()) ? new File(cp) : null;
            if (cacheFile != null && !cacheFile.exists()) continue;
            Uri uri = Uri.parse(uris.get(i));
            String mime = mimes.get(i).isEmpty() ? null : mimes.get(i);
            target.add(AttachmentItem.forReadyNew(type, uri, cacheFile, originalNames.get(i), finalNames.get(i), mime, sizes[i]));
        }
    }

    // --- Helper editor Markdown ---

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
        int headerStartPos = FindPrevCharIndex('\n', editable, Math.max(0, markdownEditText.getSelectionStart())) + 1;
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
        int selStart = Math.max(0, markdownEditText.getSelectionStart());
        int selEnd = Math.max(0, markdownEditText.getSelectionEnd());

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
        int headerStartPos = FindPrevCharIndex('\n', editable, Math.max(0, markdownEditText.getSelectionStart())) + 1;
        editable.insert(headerStartPos, "- ");
    }

    private static final Pattern OLIST_PATTERN = Pattern.compile("[0-9]+\\. ");

    private void InsertOList(View v) {
        Editable editable = markdownEditText.getText();
        int headerStartPos = FindPrevCharIndex('\n', editable, Math.max(0, markdownEditText.getSelectionStart())) + 1;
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
        final int savedStart = Math.max(0, markdownEditText.getSelectionStart());
        final int savedEnd = Math.max(savedStart, markdownEditText.getSelectionEnd());
        HideKeyboard(v);

        View layout = LayoutInflater.from(this).inflate(R.layout.dialog_insert_image, null);
        EditText altEditText = layout.findViewById(R.id.alt_text_edittext);
        EditText urlEditText = layout.findViewById(R.id.url_edittext);
        MaterialButton pickFileBtn = layout.findViewById(R.id.btn_pick_image_file);
        MaterialButton pickExistingBtn = layout.findViewById(R.id.btn_pick_existing_attachment);

        boolean canInsert = (id == null) || isNoteContentsLoaded;
        List<AttachmentItem> availableImages = getInsertableImages();

        pickFileBtn.setEnabled(canInsert);
        pickExistingBtn.setEnabled(canInsert && !availableImages.isEmpty());

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setView(layout)
                .setTitle(R.string.action_insert_image)
                .setIcon(R.drawable.format_image_24px)
                .setPositiveButton(R.string.action_insert, (dialogInterface, which) -> {
                    String url = urlEditText.getText().toString().trim();
                    if (url.isEmpty()) return;
                    String alt = MarkdownAttachments.altText(altEditText.getText().toString());
                    String toInsert = String.format("![%1$s](%2$s)", alt, url);
                    Editable editable = markdownEditText.getText();
                    int s = Math.min(savedStart, editable.length());
                    int e = Math.min(savedEnd, editable.length());
                    editable.replace(s, e, toInsert, 0, toInsert.length());
                })
                .setNegativeButton(R.string.action_cancel, (dialogInterface, which) -> dialogInterface.cancel())
                .create();

        pickFileBtn.setOnClickListener(btn -> {
            if (!canInsertAttachments()) return;
            pendingInlineAltText = altEditText.getText().toString();
            pendingInlineStart = savedStart;
            pendingInlineEnd = savedEnd;
            dialog.dismiss();

            if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(this)) {
                pickInlineImages.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build());
            } else {
                pickInlineImagesLegacy.launch("image/*");
            }
        });

        pickExistingBtn.setOnClickListener(btn -> {
            if (!canInsertAttachments() || availableImages.isEmpty()) return;
            String customAlt = altEditText.getText().toString();
            dialog.dismiss();

            String[] labels = new String[availableImages.size()];
            for (int i = 0; i < availableImages.size(); i++) {
                labels[i] = availableImages.get(i).fileName;
            }
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.dialog_pick_existing_image_title)
                    .setItems(labels, (d, which) ->
                            insertExistingAttachmentIntoMarkdown(availableImages.get(which), customAlt, savedStart, savedEnd))
                    .setNegativeButton(R.string.action_cancel, (d, w) -> d.dismiss())
                    .show();
        });

        dialog.show();
    }

    @NonNull
    private List<AttachmentItem> getInsertableImages() {
        List<AttachmentItem> result = new ArrayList<>();
        for (Content c : serverContents) {
            if (TYPE_IMAGE.equals(c.getType()) && !removedContents.contains(c.getPath())) {
                result.add(AttachmentItem.forServer(c, false));
            }
        }
        for (AttachmentItem img : newImages) {
            if (img.canInsertIntoText()) {
                result.add(img);
            }
        }
        return result;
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
                    int s = Math.max(0, markdownEditText.getSelectionStart());
                    int e = Math.max(s, markdownEditText.getSelectionEnd());
                    markdownEditText.getText().replace(s, e, toInsert, 0, toInsert.length());
                })
                .setNegativeButton(R.string.action_cancel, (dialogInterface, which) -> dialogInterface.cancel())
                .show();
    }

    private void InsertQuotationBlock(View v) {
        Editable editable = markdownEditText.getText();
        int headerStartPos = FindPrevCharIndex('\n', editable, Math.max(0, markdownEditText.getSelectionStart())) + 1;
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
                    int s = Math.max(0, markdownEditText.getSelectionStart());
                    int e = Math.max(s, markdownEditText.getSelectionEnd());
                    markdownEditText.getText().replace(s, e, toInsert, 0, toInsert.length());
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

                    int s = Math.max(0, markdownEditText.getSelectionStart());
                    int e = Math.max(s, markdownEditText.getSelectionEnd());
                    markdownEditText.getText().replace(s, e, toInsert.toString(), 0, toInsert.length());
                })
                .setNegativeButton(R.string.action_cancel, (dialogInterface, which) -> dialogInterface.cancel())
                .show();
    }

    private void InsertHorizontalRule(View v) {
        String toInsert = "\n---\n";
        int s = Math.max(0, markdownEditText.getSelectionStart());
        int e = Math.max(s, markdownEditText.getSelectionEnd());
        markdownEditText.getText().replace(s, e, toInsert, 0, toInsert.length());
    }

    private void InsertLatex(View v) {
        String toInsert = "\n$$\n\n$$\n";
        int s = Math.max(0, markdownEditText.getSelectionStart());
        int e = Math.max(s, markdownEditText.getSelectionEnd());
        markdownEditText.getText().replace(s, e, toInsert, 0, toInsert.length());
    }

    // --- Validazione e Invio ---

    private void handleSendClick() {
        if (isUploading || waitingToSend) return;
        if (!canInsertAttachments()) return;

        if (!validateMetadata()) return;

        if (pendingCompressions > 0) {
            waitingToSend = true;
            sendFab.setEnabled(false);
            progressBar.setVisibility(View.VISIBLE);
            // showStatusMessage(getString(R.string.attachments_preparing));
            return;
        }

        if (Validate()) {
            sendNoteInternal();
        }
    }

    private boolean validateMetadata() {
        boolean valid = true;

        if (title.getText().toString().trim().isEmpty()) {
            valid = false;
            titleLayout.setErrorEnabled(true);
            titleLayout.setError(getString(R.string.error_empty_title));
        }
        if (description.getText().toString().trim().isEmpty()) {
            valid = false;
            descriptionLayout.setErrorEnabled(true);
            descriptionLayout.setError(getString(R.string.error_empty_desc));
        }
        if (subject == null || subjectEditText.getText().toString().trim().isEmpty()) {
            valid = false;
            subjectLayout.setErrorEnabled(true);
            subjectLayout.setError(getString(R.string.error_empty_subject));
        }
        if (school == null || schoolEditText.getText().toString().trim().isEmpty()) {
            valid = false;
            schoolLayout.setErrorEnabled(true);
            schoolLayout.setError(getString(R.string.error_empty_class_level));
        }
        return valid;
    }

    private boolean Validate() {
        boolean valid = validateMetadata();
        String mdText = MarkdownAttachments.withoutUploadPlaceholders(
                markdownEditText.getText().toString()
        ).trim();

        if (mdText.isEmpty()) {
            valid = false;
            markdownLayout.setErrorEnabled(true);
            markdownLayout.setError(getString(R.string.error_empty_markdown));
        } else if (mdText.length() < 100) {
            valid = false;
            markdownLayout.setErrorEnabled(true);
            markdownLayout.setError(getString(R.string.error_markdown_too_short));
        }
        return valid;
    }

    private void sendNoteInternal() {
        isUploading = true;
        progressBar.setVisibility(View.VISIBLE);
        sendFab.setEnabled(false);
        // showStatusMessage(getString(R.string.upload_sending));

        String cleanMarkdown = MarkdownAttachments.withoutUploadPlaceholders(
                markdownEditText.getText().toString()
        ).trim();

        MultipartBody.Builder requestBodyBuilder = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("title", title.getText().toString().trim())
                .addFormDataPart("description", description.getText().toString().trim())
                .addFormDataPart("subject", subject)
                .addFormDataPart("school", school)
                .addFormDataPart("markdown", cleanMarkdown);

        for (int i = 0; i < tags.getChildCount(); i++) {
            requestBodyBuilder.addFormDataPart("tags", ((Chip) tags.getChildAt(i)).getText().toString());
        }

        // Passaggio di sicurezza sui nomi unici (compresi allegati del server segnati da rimuovere)
        Set<String> usedLowercase = new HashSet<>();
        for (Content c : serverContents) {
            if (c.getPath() != null) {
                usedLowercase.add(c.getPath().toLowerCase(Locale.ROOT));
            }
        }

        addAttachmentParts(requestBodyBuilder, "images", newImages, usedLowercase);
        addAttachmentParts(requestBodyBuilder, "videos", newVideos, usedLowercase);
        addAttachmentParts(requestBodyBuilder, "documents", newDocuments, usedLowercase);

        if (id != null) {
            requestBodyBuilder.addFormDataPart("note_id", id);
            for (String removedPath : removedContents) {
                requestBodyBuilder.addFormDataPart("removed", removedPath);
            }
        }

        final int[] lastReportedPercent = {-1};
        final boolean[] savingShown = {false};

        RequestBody bodyWithProgress = new ProgressRequestBody(
                requestBodyBuilder.build(),
                (bytesWritten, contentLength) -> {
                    if (contentLength > 0) {
                        int percent = (int) Math.min(100, (bytesWritten * 100L) / contentLength);
                        if (percent >= 100) {
                            if (!savingShown[0]) {
                                savingShown[0] = true;
                                runOnUiThread(() -> {
                                    if (!isFinishing() && !isDestroyed() && isUploading) {
                                        // showStatusMessage(getString(R.string.upload_saving));
                                    }
                                });
                            }
                        } else if (percent != lastReportedPercent[0]) {
                            lastReportedPercent[0] = percent;
                            runOnUiThread(() -> {
                                if (!isFinishing() && !isDestroyed() && isUploading) {
                                    // showStatusMessage(getString(R.string.upload_progress_percent, percent));
                                }
                            });
                        }
                    }
                }
        );

        String token = AccessTokenUtils.GetAccessToken(this);
        Request.Builder builder = new Request.Builder()
                .url(SharedUtils.GetServer(this) + "/api/notes/")
                .header("authorization", "Bearer " + token);

        if (id == null) {
            builder.post(bodyWithProgress);
        } else {
            builder.put(bodyWithProgress);
        }

        StaticData.getClient().newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    isUploading = false;
                    progressBar.setVisibility(View.GONE);
                    sendFab.setEnabled(true);
                    dismissStatusMessage();
                    Snackbar.make(sendFab, R.string.error_generic_server, Snackbar.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                int httpStatus = response.code();
                boolean httpOk = response.isSuccessful();
                String bodyStr = "";
                try (ResponseBody responseBody = response.body()) {
                    if (responseBody != null) bodyStr = responseBody.string();
                }

                JsonNode root = null;
                if (!bodyStr.isEmpty()) {
                    try {
                        root = StaticData.getMapper().readTree(bodyStr);
                    } catch (Exception ignored) {
                    }
                }

                final boolean hasJson = root != null && root.isObject();
                final int jsonStatus = hasJson && root.has("status") && root.get("status").isInt()
                        ? root.get("status").asInt()
                        : -1;
                final boolean isLogicalError = !httpOk || jsonStatus >= 400;
                final int effectiveStatus = jsonStatus >= 400 ? jsonStatus : httpStatus;
                final String serverError = hasJson && root.hasNonNull("error")
                        ? root.get("error").asText()
                        : null;

                String resolvedNoteId = id;
                if (!isLogicalError && resolvedNoteId == null && hasJson) {
                    if (root.hasNonNull("id")) {
                        resolvedNoteId = root.get("id").asText();
                    } else if (root.hasNonNull("insertedId")) {
                        resolvedNoteId = root.get("insertedId").asText();
                    } else if (root.hasNonNull("_id")) {
                        resolvedNoteId = root.get("_id").asText();
                    }
                }

                final String finalNoteId = resolvedNoteId;

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    isUploading = false;
                    progressBar.setVisibility(View.GONE);
                    sendFab.setEnabled(true);
                    dismissStatusMessage();

                    if (!isLogicalError) {
                        cleanupAllCacheFiles();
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
                        return;
                    }

                    if (effectiveStatus == 409 && id != null) {
                        String msg = serverError != null && !serverError.isEmpty()
                                ? serverError
                                : getString(R.string.error_note_conflict);
                        Snackbar.make(sendFab, msg, Snackbar.LENGTH_INDEFINITE)
                                .setAction(R.string.action_reload, v -> loadExistingNoteContents(true))
                                .show();
                    } else if (effectiveStatus == 401 || (effectiveStatus == 403 && !hasJson)) {
                        Snackbar.make(sendFab, R.string.error_session_expired, Snackbar.LENGTH_LONG).show();
                    } else if (effectiveStatus == 403) {
                        String msg = serverError != null && !serverError.isEmpty()
                                ? serverError
                                : getString(R.string.error_note_forbidden);
                        Snackbar.make(sendFab, msg, Snackbar.LENGTH_LONG).show();
                    } else if (effectiveStatus == 400 && serverError != null && !serverError.isEmpty()) {
                        Snackbar.make(sendFab, serverError, Snackbar.LENGTH_LONG).show();
                    } else {
                        String msg = serverError != null && !serverError.isEmpty()
                                ? serverError
                                : getString(R.string.error_generic_server);
                        Snackbar.make(sendFab, msg, Snackbar.LENGTH_LONG).show();
                    }
                });
            }
        });
    }

    private void addAttachmentParts(@NonNull MultipartBody.Builder builder,
                                    @NonNull String fieldName,
                                    @NonNull List<AttachmentItem> items,
                                    @NonNull Set<String> usedLowercase) {
        for (AttachmentItem item : items) {
            if (!item.ready || item.cancelled) continue;
            String finalName = MarkdownAttachments.uniqueName(item.fileName, usedLowercase);
            usedLowercase.add(finalName.toLowerCase(Locale.ROOT));

            RequestBody partBody;
            if (item.cacheFile != null && item.cacheFile.exists()) {
                MediaType mediaType = MediaType.parse(
                        item.mimeType != null ? item.mimeType : "application/octet-stream"
                );
                partBody = RequestBody.create(item.cacheFile, mediaType);
            } else if (item.sourceUri != null) {
                partBody = ProgressRequestBody.fromUri(getContentResolver(), item.sourceUri, item.mimeType);
            } else {
                continue;
            }
            builder.addFormDataPart(fieldName, finalName, partBody);
        }
    }

    private void showStatusMessage(@NonNull String message) {
        if (statusSnackbar == null) {
            statusSnackbar = Snackbar.make(sendFab, message, Snackbar.LENGTH_INDEFINITE);
        } else {
            statusSnackbar.setText(message);
        }
        if (!statusSnackbar.isShown()) {
            statusSnackbar.show();
        }
    }

    private void dismissStatusMessage() {
        if (statusSnackbar != null && statusSnackbar.isShown()) {
            statusSnackbar.dismiss();
        }
    }

    // --- Anteprima Markdown & Mermaid ---

    private void updateMarkdownPreview(@NonNull Markwon markwon, boolean isNightMode) {
        if (isFinishing() || isDestroyed()) return;

        final int generation = ++previewGeneration;
        String rawMarkdown = markdownEditText.getText().toString();
        String normalizedMarkdown = LatexPreprocessor.normalizeInlineMath(rawMarkdown);
        String preprocessedMarkdown = LatexPreprocessor.preprocess(normalizedMarkdown);

        String fastMarkdown = MermaidRenderer.applyCachedDiagrams(this, preprocessedMarkdown, isNightMode);
        markwon.setMarkdown(markdownPreview, fastMarkdown);

        if (mermaidRenderRunnable != null) {
            previewHandler.removeCallbacks(mermaidRenderRunnable);
        }

        if (MermaidRenderer.hasUncachedDiagrams(this, preprocessedMarkdown, isNightMode)) {
            mermaidRenderRunnable = () -> {
                if (isFinishing() || isDestroyed() || generation != previewGeneration) return;

                if (cancelMermaidRender != null) cancelMermaidRender.run();
                cancelMermaidRender = MermaidRenderer.renderDiagrams(this, preprocessedMarkdown, isNightMode, (processedMarkdown, complete) -> {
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

                    int start = Math.max(0, Math.min(markdownEditText.getSelectionStart(), markdownEditText.getSelectionEnd()));
                    int end = Math.max(start, Math.max(markdownEditText.getSelectionStart(), markdownEditText.getSelectionEnd()));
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
