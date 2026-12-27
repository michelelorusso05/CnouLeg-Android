package com.test.cnouleg;

import static android.content.Context.DOWNLOAD_SERVICE;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.MimeTypeMap;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.bumptech.glide.request.RequestOptions;
import com.bumptech.glide.request.target.Target;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.imageview.ShapeableImageView;
import com.test.cnouleg.api.Content;
import com.test.cnouleg.api.Note;
import com.test.cnouleg.api.Profile;
import com.test.cnouleg.api.Rating;
import com.test.cnouleg.api.RatingUpdateResult;
import com.test.cnouleg.api.ValuesTranslator;
import com.test.cnouleg.utils.AccessTokenUtils;
import com.test.cnouleg.utils.MarkdownAttachments;
import com.test.cnouleg.utils.SharedUtils;

import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Image;
import org.commonmark.node.Link;
import org.commonmark.node.Node;

import java.io.File;
import java.io.IOException;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;

import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.LinkResolverDef;
import io.noties.markwon.MarkwonConfiguration;
import io.noties.markwon.Markwon;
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
import io.noties.prism4j.annotations.PrismBundle;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import ru.noties.jlatexmath.JLatexMathDrawable;

@SuppressLint("ViewConstructor")
@PrismBundle(includeAll = true, grammarLocatorClassName = ".GrammarLocatorBundle")
public class NoteReaderView extends LinearLayout {

    public static final int STATUS_DOWNLOAD_SUCCEDED = 0;
    public static final int STATUS_DOWNLOAD_FAILED = 1;
    public static final int STATUS_DOWNLOAD_CANCELLED = 2;
    public static final int STATUS_DOWNLOAD_RUNNING = 3;
    public static final int STATUS_DOWNLOAD_NO_OP = -1;

    private final Activity activity;
    private final Note loadedNote;
    private final Profile author;
    private final RatingBar ratingBar;
    private final TextView ratingsView, ratingsCountView, ratingsSubtext;
    private final View ratingsContainer, ratingAltButton;
    private final HashMap<Long, ContentAdapter.OnDownloadFinishedCallback> callbackMap = new HashMap<>();

    @Nullable
    private BiConsumer<String, ContentAdapter.OnDownloadFinishedCallback> legacyPermissionRequester;
    private boolean isReceiverRegistered = false;

    public NoteReaderView(@NonNull Activity activity,
                          @NonNull Note note,
                          @Nullable Profile author,
                          @Nullable Runnable onMarkdownReady) {
        super(activity);
        this.activity = activity;
        this.loadedNote = note;
        this.author = author;

        setOrientation(VERTICAL);
        LayoutInflater.from(activity).inflate(R.layout.view_note_reader, this, true);

        TextView markdownView = findViewById(R.id.markdown);
        TextView authorView = findViewById(R.id.authorView);
        TextView dateView = findViewById(R.id.postDate);
        ratingsView = findViewById(R.id.rating_text_view);
        ratingsCountView = findViewById(R.id.rating_count_text_view);
        ratingsSubtext = findViewById(R.id.ratingSubtext);
        Chip subjectChip = findViewById(R.id.subject_chip);
        Chip classChip = findViewById(R.id.class_chip);
        ChipGroup tagsContainer = findViewById(R.id.tagsContainer);
        ShapeableImageView authorProfilePic = findViewById(R.id.author_profile_pic);
        ratingsContainer = findViewById(R.id.ratingButtonsContainer);
        ratingAltButton = findViewById(R.id.rateLoginButton);
        ratingBar = new RatingBar((ViewGroup) ratingsContainer);

        RecyclerView imagesRecyclerView = findViewById(R.id.imagesRecyclerView);
        RecyclerView videosRecyclerView = findViewById(R.id.videosRecyclerView);
        RecyclerView documentsRecyclerView = findViewById(R.id.documentsRecyclerView);

        View imagesContainer = findViewById(R.id.imagesContainer);
        View videosContainer = findViewById(R.id.videosContainer);
        View documentsContainer = findViewById(R.id.documentsContainer);

        FrameLayout markdownContainer = findViewById(R.id.markdownContainer);
        View markdownRenderingProgressView = findViewById(R.id.noteProgressIndicator);

        imagesRecyclerView.setLayoutManager(new LinearLayoutManager(activity, LinearLayoutManager.HORIZONTAL, false));
        videosRecyclerView.setLayoutManager(new LinearLayoutManager(activity, LinearLayoutManager.HORIZONTAL, false));
        documentsRecyclerView.setLayoutManager(new LinearLayoutManager(activity, LinearLayoutManager.HORIZONTAL, false));

        View authorClickableLayout = findViewById(R.id.authorInfoButton);
        if (author != null) {
            authorView.setText(author.getUsername());
            authorClickableLayout.setOnClickListener(v -> {
                Intent i = new Intent(activity, ActivityViewProfileDetails.class);
                i.putExtra("profile", author);
                activity.startActivity(i);
            });

            if (author.getProfilePicURL() != null && !author.getProfilePicURL().isEmpty()) {
                SharedUtils.loadProfilePic(activity, authorProfilePic, author.getProfilePicURL());
            }
        }

        Date date = null;
        try {
            date = SharedUtils.dateFormat.parse(loadedNote.getUploadDate());
        } catch (ParseException ignored) {}

        java.text.DateFormat format = DateFormat.getDateFormat(activity);
        dateView.setText(activity.getString(R.string.posted_on, date == null ? "" : format.format(date)));

        if (loadedNote.getAverageRating() == 0) {
            ratingsView.setText("--");
        } else {
            ratingsView.setText(String.format(Locale.getDefault(), "%.1f", loadedNote.getAverageRating()));
        }
        ratingsCountView.setText(String.valueOf(loadedNote.getNumberOfRatings()));

        subjectChip.setText(ValuesTranslator.getTranslatedSubject(activity, loadedNote.getSubject()));
        subjectChip.setChipIcon(ValuesTranslator.getDrawableForSubject(activity, loadedNote.getSubject()));
        classChip.setText(ValuesTranslator.getTranslatedClassLevel(activity, loadedNote.getClassLevel()));

        if (loadedNote.getTags() != null) {
            LayoutInflater inflater = LayoutInflater.from(activity);
            for (String tagText : loadedNote.getTags()) {
                if (tagText == null || tagText.trim().isEmpty()) continue;

                Chip tagChip = (Chip) inflater.inflate(R.layout.item_tag_chip, tagsContainer, false);
                tagChip.setText(tagText);
                tagsContainer.addView(tagChip);
            }
        }

        ratingAltButton.setOnClickListener(v -> {
            Intent i = new Intent(activity, ActivityRegistration.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY);
            activity.startActivity(i);
        });

        final Set<String> availableAttachmentPaths = new HashSet<>();
        if (loadedNote.getContents() != null) {
            for (Content c : loadedNote.getContents()) {
                if (c != null && c.getPath() != null && !c.getPath().isEmpty()) {
                    availableAttachmentPaths.add(c.getPath());
                }
            }
        }
        final String apiUrl = SharedUtils.GetServer(activity);
        final String noteId = loadedNote.getId();

        boolean isNightMode = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;

        Prism4jTheme codeBlockTheme = isNightMode
                ? Prism4jThemeDarkula.create()
                : Prism4jThemeDefault.create();

        final GrammarLocator locator = new GrammarLocatorBundle();
        final Markwon markwon = Markwon.builder(activity)
                .usePlugin(StrikethroughPlugin.create())
                .usePlugin(TablePlugin.create(activity))
                .usePlugin(new AbstractMarkwonPlugin() {
                    @Override
                    public void beforeRender(@NonNull Node node) {
                        if (noteId == null || noteId.isEmpty() || availableAttachmentPaths.isEmpty()) {
                            return;
                        }
                        node.accept(new AbstractVisitor() {
                            @Override
                            public void visit(@NonNull Image image) {
                                String resolved = resolveNoteAttachment(image.getDestination(), apiUrl, noteId, availableAttachmentPaths);
                                if (resolved != null) {
                                    image.setDestination(resolved);
                                }
                            }

                            @Override
                            public void visit(@NonNull Link link) {
                                String resolved = resolveNoteAttachment(link.getDestination(), apiUrl, noteId, availableAttachmentPaths);
                                if (resolved != null) {
                                    link.setDestination(resolved);
                                }
                                visitChildren(link);
                            }
                        });
                    }
                })
                .usePlugin(new AbstractMarkwonPlugin() {
                    @Override
                    public void configureConfiguration(@NonNull MarkwonConfiguration.Builder builder) {
                        LinkResolverDef fallback = new LinkResolverDef();
                        builder.linkResolver((view, link) -> {
                            if (link.startsWith("mermaid:")) {
                                MermaidViewer.show(activity, link.substring("mermaid:".length()), isNightMode);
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
                            return Glide.with(activity)
                                    .load(destination)
                                    .diskCacheStrategy(DiskCacheStrategy.NONE);
                        }
                        RequestOptions requestOptions = new RequestOptions()
                                .transform(new RoundedCorners((int) (16.0f * getResources().getDisplayMetrics().density)));
                        return Glide.with(activity)
                                .load(drawable.getDestination())
                                .apply(requestOptions);
                    }

                    @Override
                    public void cancel(@NonNull Target<?> target) {
                        try {
                            Glide.with(activity).clear(target);
                        } catch (Exception ignored) {}
                    }
                }))
                .usePlugin(SyntaxHighlightPlugin.create(new Prism4j(locator), codeBlockTheme))
                .usePlugin(CalloutPlugin.create(activity)) // context in ViewReader
                .usePlugin(MarkwonInlineParserPlugin.create())
                .usePlugin(InlineLatexPlugin.create())
                .usePlugin(EmojiPlugin.create())
                .usePlugin(JLatexMathPlugin.create(markdownView.getTextSize(), builder -> {
                    builder.inlinesEnabled(false);
                    builder.blocksEnabled(true);
                    builder.errorHandler((latex, error) -> {
                        Log.e("LATEX", "render fallito: " + latex, error);
                        return null;
                    });
                    builder.theme().blockHorizontalAlignment(JLatexMathDrawable.ALIGN_CENTER);
                }))
                .usePlugin(HtmlPlugin.create())
                .build();

        String normalizedMarkdown = LatexPreprocessor.normalizeInlineMath(loadedNote.getMarkdown());
        String greekFix = LatexPreprocessor.preprocess(normalizedMarkdown);
        MermaidRenderer.renderDiagrams(activity, greekFix, isNightMode, (processedMarkdown, complete) -> {
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                markdownContainer.setMinimumHeight(0);
                markdownRenderingProgressView.setVisibility(View.GONE);
                markdownView.setVisibility(View.VISIBLE);
                markwon.setMarkdown(markdownView, processedMarkdown);
                // Come prima: eseguito quando la nota è completa
                if (complete && onMarkdownReady != null) {
                    onMarkdownReady.run();
                }
            }
        });

        markdownView.setTextIsSelectable(true);
        markdownView.setMovementMethod(SelectableLinkMovementMethod.getInstance());

        ArrayList<Content> images = new ArrayList<>();
        ArrayList<Content> videos = new ArrayList<>();
        ArrayList<Content> documents = new ArrayList<>();

        if (loadedNote.getContents() != null) {
            for (Content c : loadedNote.getContents()) {
                switch (c.getType()) {
                    case "image":
                        images.add(c);
                        break;
                    case "video":
                        videos.add(c);
                        break;
                    case "document":
                        documents.add(c);
                        break;
                }
            }
        }

        if (images.isEmpty()) imagesContainer.setVisibility(View.GONE);
        if (videos.isEmpty()) videosContainer.setVisibility(View.GONE);
        if (documents.isEmpty()) documentsContainer.setVisibility(View.GONE);

        imagesRecyclerView.setAdapter(new ContentAdapter(activity, loadedNote.getId(), images, this::downloadFile));
        videosRecyclerView.setAdapter(new ContentAdapter(activity, loadedNote.getId(), videos, this::downloadFile));
        documentsRecyclerView.setAdapter(new ContentAdapter(activity, loadedNote.getId(), documents, this::downloadFile));

        refreshRatingState();
    }

    @Nullable
    private static String resolveNoteAttachment(@Nullable String href,
                                                @NonNull String apiUrl,
                                                @NonNull String noteId,
                                                @NonNull Set<String> availablePaths) {
        String name = MarkdownAttachments.attachmentName(href);
        if (name == null || !availablePaths.contains(name)) {
            return null;
        }
        return MarkdownAttachments.contentUrl(apiUrl, noteId, name);
    }

    public void setLegacyPermissionRequester(@Nullable BiConsumer<String, ContentAdapter.OnDownloadFinishedCallback> requester) {
        this.legacyPermissionRequester = requester;
    }

    public void refreshRatingState() {
        String token = AccessTokenUtils.GetAccessToken(activity);
        if (token == null || token.isEmpty()) {
            ratingsSubtext.setText(R.string.label_login_to_rate);
            ratingAltButton.setVisibility(View.VISIBLE);
            ratingsContainer.setVisibility(View.GONE);
        } else {
            ratingsSubtext.setText(R.string.rate_note_hint);
            ratingAltButton.setVisibility(View.GONE);
            ratingsContainer.setVisibility(View.VISIBLE);
            retrieveRating();
            ratingBar.setOnRateChangedListener(this::rateNote);
        }
    }

    private void retrieveRating() {
        ratingBar.setEnabled(false);
        String token = AccessTokenUtils.GetAccessToken(activity);
        Request.Builder builder = new Request.Builder()
                .url(SharedUtils.GetServer(activity) + "/api/rate/?note_id=" + loadedNote.getId())
                .header("authorization", "Bearer " + token)
                .get();

        StaticData.getClient().newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {}

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                int code = response.code();
                if (code == 404) {
                    if (response.body() != null) response.body().close();
                    activity.runOnUiThread(() -> {
                        if (!activity.isDestroyed()) {
                            ratingBar.setEnabled(true);
                            ratingBar.setRateAmount(0);
                        }
                    });
                    return;
                }
                if (code != 200 || response.body() == null) {
                    if (response.body() != null) response.body().close();
                    return;
                }

                Rating rating = StaticData.getMapper().readValue(response.body().bytes(), Rating.class);
                response.body().close();

                activity.runOnUiThread(() -> {
                    if (!activity.isDestroyed()) {
                        ratingBar.setEnabled(true);
                        ratingBar.setRateAmount((int) rating.getRating());
                    }
                });
            }
        });
    }

    private void rateNote(int stars) {
        ratingBar.setEnabled(false);

        HashMap<String, Object> requestBodyMap = new HashMap<>();
        requestBodyMap.put("note_id", loadedNote.getId());
        requestBodyMap.put("rating", stars);

        String json;
        try {
            json = StaticData.getMapper().writeValueAsString(requestBodyMap);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }

        RequestBody requestBody = RequestBody.create(json, MediaType.parse("application/json"));
        String token = AccessTokenUtils.GetAccessToken(activity);
        Request.Builder builder = new Request.Builder()
                .url(SharedUtils.GetServer(activity) + "/api/rate/?note_id=" + loadedNote.getId())
                .header("authorization", "Bearer " + token)
                .post(requestBody);

        StaticData.getClient().newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                activity.runOnUiThread(() -> {
                    if (!activity.isDestroyed()) ratingBar.setEnabled(true);
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (response.code() != 200) {
                    response.body().close();
                    activity.runOnUiThread(() -> {
                        if (!activity.isDestroyed()) ratingBar.setEnabled(true);
                    });
                    return;
                }

                RatingUpdateResult rating = StaticData.getMapper().readValue(response.body().bytes(), RatingUpdateResult.class);
                response.body().close();

                activity.runOnUiThread(() -> {
                    if (activity.isDestroyed()) return;
                    loadedNote.setAverageRating(rating.getRating());
                    loadedNote.setNumberOfRatings(rating.getNumberOfRatings());

                    ratingsView.setText(String.format(Locale.getDefault(), "%.1f", loadedNote.getAverageRating()));
                    ratingsCountView.setText(String.valueOf(loadedNote.getNumberOfRatings()));
                    ratingBar.setEnabled(true);
                });
            }
        });
    }

    public void downloadFile(String filename, ContentAdapter.OnDownloadFinishedCallback onDownloadEnd) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(activity, android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                if (legacyPermissionRequester != null) {
                    legacyPermissionRequester.accept(filename, onDownloadEnd);
                } else {
                    onDownloadEnd.execute(STATUS_DOWNLOAD_CANCELLED, null, null);
                }
                return;
            }
        }

        ensureReceiverRegistered();

        String url = MarkdownAttachments.contentUrl(SharedUtils.GetServer(activity), loadedNote.getId(), filename);
        DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url))
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)
                .setTitle(filename);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            int dot = filename.lastIndexOf('.');
            if (dot >= 0 && dot < filename.length() - 1) {
                String ext = filename.substring(dot + 1);
                String mimetype = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                if (mimetype != null) {
                    request.setMimeType(mimetype);
                }
            }
            request.allowScanningByMediaScanner();
        }

        DownloadManager dm = (DownloadManager) activity.getSystemService(DOWNLOAD_SERVICE);
        long downloadId = dm.enqueue(request);
        callbackMap.put(downloadId, onDownloadEnd);
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void ensureReceiverRegistered() {
        if (isReceiverRegistered) return;
        IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.registerReceiver(onDownloadComplete, filter, Context.RECEIVER_EXPORTED);
        } else {
            activity.registerReceiver(onDownloadComplete, filter);
        }
        isReceiverRegistered = true;
    }

    public void release() {
        if (isReceiverRegistered) {
            try {
                activity.unregisterReceiver(onDownloadComplete);
            } catch (IllegalArgumentException ignored) {}
            isReceiverRegistered = false;
        }
    }

    private final BroadcastReceiver onDownloadComplete = new BroadcastReceiver() {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
            if (!callbackMap.containsKey(id)) return;

            DownloadManager dm = (DownloadManager) ctx.getSystemService(DOWNLOAD_SERVICE);
            DownloadManager.Query query = new DownloadManager.Query().setFilterById(id);

            try (Cursor c = dm.query(query)) {
                if (c != null && c.moveToFirst()) {
                    int colIndex = c.getColumnIndex(DownloadManager.COLUMN_STATUS);
                    ContentAdapter.OnDownloadFinishedCallback callback = callbackMap.remove(id);
                    if (callback == null) return;

                    if (DownloadManager.STATUS_SUCCESSFUL == c.getInt(colIndex)) {
                        String uriString = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIAPROVIDER_URI));
                        String mimeType = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE));

                        Uri uri;
                        if (uriString == null) {
                            uriString = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI));
                            String temp = Uri.parse(uriString).getPath();
                            assert temp != null;
                            uri = FileProvider.getUriForFile(ctx, "cocolorussococo.cnouleg.fileprovider", new File(temp));
                        } else {
                            uri = Uri.parse(uriString);
                        }

                        Intent openFileIntent = new Intent(Intent.ACTION_VIEW);
                        openFileIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_GRANT_READ_URI_PERMISSION
                                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                        openFileIntent.setDataAndType(uri, mimeType);

                        callback.execute(STATUS_DOWNLOAD_SUCCEDED, uri, mimeType);
                        ctx.startActivity(openFileIntent);
                    } else {
                        callback.execute(STATUS_DOWNLOAD_FAILED, null, null);
                    }
                }
            }
        }
    };
}
