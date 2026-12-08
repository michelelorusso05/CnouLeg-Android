package com.test.cnouleg;

import android.annotation.SuppressLint;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.CollapsingToolbarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputLayout;
import com.test.cnouleg.api.Comment;
import com.test.cnouleg.api.CommentResults;
import com.test.cnouleg.api.InsertionResult;
import com.test.cnouleg.api.Note;
import com.test.cnouleg.api.Profile;
import com.test.cnouleg.api.ProfileResults;
import com.test.cnouleg.utils.AccessTokenUtils;
import com.test.cnouleg.utils.SharedUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class ActivityReader extends AppCompatActivity {

    private AppBarLayout appBarLayout;
    private MaterialToolbar toolbar;
    private CollapsingToolbarLayout collapsingToolbar;

    private Note loadedNote;
    private Profile author;
    private Profile currentUserProfile;

    private NoteReaderView noteReaderView;
    private String queuedDownloadFilename;
    private ContentAdapter.OnDownloadFinishedCallback queuedDownloadCallback;

    private final ActivityResultLauncher<String> requestStoragePermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (noteReaderView != null && queuedDownloadCallback != null) {
                    if (isGranted) {
                        noteReaderView.downloadFile(queuedDownloadFilename, queuedDownloadCallback);
                    } else {
                        queuedDownloadCallback.execute(NoteReaderView.STATUS_DOWNLOAD_CANCELLED, null, null);
                    }
                }
            });
    private RecyclerView recyclerView;
    private MaterialCardView bottomBar;
    private TextInputLayout comment;
    private EditText commentField;
    private ShapeableImageView commentProfilePic;
    private View notLoggedInLayout;
    private View loggedInLayout;

    private boolean isCommentbarUp = false;
    private boolean isWritingComment = false;
    private String parentReplyingTo;
    private OnBackPressedCallback commentBackCallback;
    private CommentAdapter commentAdapter;

    private static final int MENU_SHARE_ID = 1001;
    private static final int MENU_DOWNLOAD_MD_ID = 1002;

    private final ActivityResultLauncher<String> exportMdPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    exportNoteAsMarkdown();
                } else {
                    Snackbar.make(findViewById(R.id.main), R.string.allow_storage_desc, Snackbar.LENGTH_SHORT).show();
                }
            });


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this, SystemBarStyle.auto(0, 0), SystemBarStyle.auto(0, 0));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reader);

        View rootView = findViewById(R.id.main);
        appBarLayout = findViewById(R.id.appBarLayout);
        loggedInLayout = findViewById(R.id.comment_bar_layout);
        notLoggedInLayout = findViewById(R.id.not_logged_in_bar);
        comment = findViewById(R.id.comment_text_field);
        recyclerView = findViewById(R.id.recyclerView);
        bottomBar = findViewById(R.id.bottomCommentBar);
        commentProfilePic = findViewById(R.id.comment_profile_pic);

        collapsingToolbar = findViewById(R.id.collapsingToolbar);
        toolbar = findViewById(R.id.topAppBar);

        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowTitleEnabled(false);
        }

        // Gestione unificata di System Bars, Display Cutout (landscape) e Tastiera (IME)
        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets systemBars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());

            int bottomInset = Math.max(systemBars.bottom, ime.bottom);

            appBarLayout.setPadding(systemBars.left, 0, systemBars.right, 0);

            // MaterialCardView richiede setContentPadding invece di setPadding
            bottomBar.setContentPadding(systemBars.left, 0, systemBars.right, bottomInset);

            int extraPadding = (int) (16 * getResources().getDisplayMetrics().density);
            int barHeight = bottomBar.getHeight() > 0
                    ? bottomBar.getHeight()
                    : (int) (72 * getResources().getDisplayMetrics().density) + bottomInset;

            recyclerView.setPadding(systemBars.left, 0, systemBars.right, barHeight + extraPadding);

            return windowInsets;
        });

        bottomBar.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if ((bottom - top) != (oldBottom - oldTop)) {
                ViewCompat.requestApplyInsets(rootView);
            }
        });

        Bundle source = savedInstanceState != null ? savedInstanceState : getIntent().getExtras();
        if (source != null && source.containsKey("note")) {
            loadedNote = SharedUtils.GetParcelable(source, "note", Note.class);
            author = SharedUtils.GetParcelable(source, "author", Profile.class);
            init(loadedNote, author);
            return;
        }

        Uri data = getIntent().getData();
        if (data == null) {
            throw new IllegalArgumentException("Must provide either a Note through extras or an ID through data.");
        }

        List<String> linkParts = data.getPathSegments();
        String id = linkParts.isEmpty() ? "" : linkParts.get(linkParts.size() - 1);

        if (id.length() != 24) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.error_invalid_url)
                    .setMessage(R.string.error_invalid_note)
                    .setIcon(R.drawable.format_link_24px)
                    .setPositiveButton(android.R.string.ok, (d, w) -> d.dismiss())
                    .setOnDismissListener(d -> finish())
                    .show();
            return;
        }

        collapsingToolbar.setTitle(" ");
        retrieveInfo(id);
    }

    private void retrieveInfo(String noteID) {
        new Thread(() -> {
            try {
                String srv = SharedUtils.GetServer(ActivityReader.this);

                String notesQuery = srv + "/api/notes/?id=" + noteID;
                Note fetchedNote = StaticData.getMapper().readValue(new URL(notesQuery), Note.class);

                String usersQuery = srv + "/api/users/?include_id[]=" + fetchedNote.getAuthorID();
                ProfileResults authorResults = StaticData.getMapper().readValue(new URL(usersQuery), ProfileResults.class);
                Profile fetchedAuthor = authorResults.getUsers().length > 0 ? authorResults.getUsers()[0] : null;

                runOnUiThread(() -> {
                    loadedNote = fetchedNote;
                    author = fetchedAuthor;
                    init(loadedNote, author);
                });
            } catch (IOException e) {
                runOnUiThread(() -> {
                    new MaterialAlertDialogBuilder(this)
                            .setTitle("Errore")
                            .setMessage("Impossibile caricare l'appunto.")
                            .setPositiveButton(android.R.string.ok, (d, w) -> d.dismiss())
                            .setOnDismissListener(d -> finish())
                            .show();
                });
            }
        }).start();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void init(Note note, Profile profile) {
        View progressBar = findViewById(R.id.progressBar);
        if (progressBar != null) {
            progressBar.setVisibility(View.GONE);
        }

        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        recyclerView.setLayoutManager(layoutManager);

        Drawable endIcon = comment.getEndIconDrawable();
        commentField = comment.getEditText();
        assert endIcon != null;
        assert commentField != null;

        parentReplyingTo = null;
        isCommentbarUp = false;

        bottomBar.setVisibility(View.INVISIBLE);
        bottomBar.post(() -> {
            if (!isCommentbarUp && !isWritingComment) {
                bottomBar.setTranslationY(bottomBar.getHeight());
            }
        });

        RecyclerView.OnScrollListener onScrollListener = new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                super.onScrolled(rv, dx, dy);

                int firstVisiblePos = layoutManager.findFirstVisibleItemPosition();
                boolean shouldShow;

                if (firstVisiblePos == RecyclerView.NO_POSITION) {
                    shouldShow = false;
                } else if (firstVisiblePos >= 1) {
                    shouldShow = true;
                } else {
                    View noteView = layoutManager.getChildAt(0);
                    if (noteView == null || noteView.getHeight() == 0) {
                        shouldShow = false;
                    } else {
                        int thresholdPx = (int) (24 * getResources().getDisplayMetrics().density);
                        shouldShow = noteView.getBottom() <= (rv.getHeight() - thresholdPx);
                    }
                }

                if (shouldShow && !isCommentbarUp) {
                    isCommentbarUp = true;
                    bottomBar.animate().cancel();
                    bottomBar.setVisibility(View.VISIBLE);
                    bottomBar.animate()
                            .translationY(0f)
                            .setDuration(200)
                            .start();
                } else if (!shouldShow && isCommentbarUp && !isWritingComment) {
                    isCommentbarUp = false;
                    bottomBar.animate().cancel();
                    bottomBar.animate()
                            .translationY(bottomBar.getHeight())
                            .setDuration(200)
                            .withEndAction(() -> {
                                if (!isCommentbarUp && !isWritingComment) {
                                    bottomBar.setVisibility(View.INVISIBLE);
                                }
                            })
                            .start();
                }
            }
        };

        recyclerView.addOnScrollListener(onScrollListener);

        Runnable clearReplyTargetIfEmpty = () -> {
            boolean isEmpty = commentField.getText() == null || commentField.getText().toString().trim().isEmpty();
            if (isEmpty) {
                parentReplyingTo = null;
                comment.setHelperTextEnabled(false);
            }
        };

        commentBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                clearReplyTargetIfEmpty.run();
                commentField.clearFocus();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, commentBackCallback);

        View touchBlock = findViewById(R.id.touchIntercept);
        touchBlock.setOnTouchListener((view, m) -> {
            if (m.getAction() == MotionEvent.ACTION_UP) {
                clearReplyTargetIfEmpty.run();
                commentField.clearFocus();
            }
            return true;
        });
        bottomBar.setOnTouchListener((v, m) -> true);

        commentField.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && !isWritingComment) {
                isWritingComment = true;
                commentBackCallback.setEnabled(true);
                touchBlock.setVisibility(View.VISIBLE);
            } else if (!hasFocus && isWritingComment) {
                isWritingComment = false;
                commentBackCallback.setEnabled(false);
                touchBlock.setVisibility(View.GONE);

                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.hideSoftInputFromWindow(commentField.getWindowToken(), 0);
                }

                onScrollListener.onScrolled(recyclerView, 0, 0);
            }
        });

        final View.OnClickListener[] sendListenerHolder = new View.OnClickListener[1];
        sendListenerHolder[0] = v -> {
            String text = commentField.getText() != null ? commentField.getText().toString().trim() : "";
            if (text.isEmpty()) return;

            commentField.setEnabled(false);
            comment.setEndIconOnClickListener(null);

            sendComment(text, parentReplyingTo, () -> {
                parentReplyingTo = null;
                comment.setHelperTextEnabled(false);
                commentField.setEnabled(true);
                commentField.setText("");
                commentField.clearFocus();
            }, () -> {
                commentField.setEnabled(true);
                comment.setEndIconOnClickListener(sendListenerHolder[0]);
            });
        };

        comment.setEndIconCheckable(false);
        endIcon.setAlpha(128);

        commentField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                boolean hasText = !s.toString().trim().isEmpty() && commentField.isEnabled();
                comment.setEndIconOnClickListener(hasText ? sendListenerHolder[0] : null);
                endIcon.setAlpha(hasText ? 255 : 128);
            }
        });

        noteReaderView = new NoteReaderView(this, note, profile, () ->
                recyclerView.post(() -> onScrollListener.onScrolled(recyclerView, 0, 0))
        );

        noteReaderView.setLegacyPermissionRequester((filename, callback) -> {
            queuedDownloadFilename = filename;
            queuedDownloadCallback = callback;
            new MaterialAlertDialogBuilder(this)
                    .setIcon(R.drawable.folder_24px)
                    .setTitle(R.string.allow_storage_title)
                    .setMessage(R.string.allow_storage_desc)
                    .setPositiveButton(android.R.string.ok, (d, w) ->
                            requestStoragePermissionLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE))
                    .show();
        });

        commentAdapter = new CommentAdapter(this, (authorName, parentID) -> {
            parentReplyingTo = parentID;

            // Assicura che la barra sia immediatamente visibile prima di chiedere il focus
            isCommentbarUp = true;
            bottomBar.animate().cancel();
            bottomBar.setVisibility(View.VISIBLE);
            bottomBar.setTranslationY(0f);

            comment.setHelperTextEnabled(true);
            comment.setHelperText(getString(R.string.replying_to, authorName));

            commentField.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(commentField, InputMethodManager.SHOW_IMPLICIT);
            }
        });

        recyclerView.setAdapter(new ConcatAdapter(new NoteHeaderAdapter(noteReaderView), commentAdapter));

        setupToolbarMenu();

        beginSearch();
        String noteTitle = note.getTitle() != null ? note.getTitle() : "";
        setTitle(noteTitle);
        collapsingToolbar.setTitle(noteTitle);
        collapsingToolbar.requestLayout();
        appBarLayout.requestLayout();
    }

    @Override
    protected void onStart() {
        super.onStart();

        String token = AccessTokenUtils.GetAccessToken(this);
        if (token == null || token.isEmpty()) {
            currentUserProfile = null;
            loggedInLayout.setVisibility(View.GONE);
            notLoggedInLayout.setVisibility(View.VISIBLE);

            notLoggedInLayout.setOnClickListener(v -> {
                Intent i = new Intent(this, ActivityRegistration.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY);
                startActivity(i);
            });
        } else {
            loggedInLayout.setVisibility(View.VISIBLE);
            notLoggedInLayout.setVisibility(View.GONE);

            String id = AccessTokenUtils.GetMongoDBIDFromToken(token);

            new Thread(() -> {
                try {
                    ProfileResults results = StaticData.getMapper().readValue(
                            new URL(SharedUtils.GetServer(ActivityReader.this) + "/api/users/?include_id[]=" + id),
                            ProfileResults.class
                    );
                    if (results.getUsers().length > 0 && results.getUsers()[0] != null) {
                        currentUserProfile = results.getUsers()[0];

                        runOnUiThread(() -> {
                            if (isDestroyed()) return;
                            if (currentUserProfile.getProfilePicURL() != null && !currentUserProfile.getProfilePicURL().isEmpty()) {
                                Glide.with(ActivityReader.this)
                                        .load(SharedUtils.GetServer(this) + "/profile_pics/" + currentUserProfile.getProfilePicURL())
                                        .placeholder(R.drawable.account_circle_24px)
                                        .into(commentProfilePic);
                            } else {
                                commentProfilePic.setImageResource(R.drawable.account_circle_24px);
                            }
                        });
                    }
                } catch (IllegalArgumentException | IOException ignored) {}
            }).start();
        }

        if (noteReaderView != null) {
            noteReaderView.refreshRatingState();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (noteReaderView != null) {
            noteReaderView.release();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (loadedNote != null) outState.putParcelable("note", loadedNote);
        if (author != null) outState.putParcelable("author", author);
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    private void beginSearch() {
        if (loadedNote == null) return;

        String token = AccessTokenUtils.GetAccessToken(this);
        String srv = SharedUtils.GetServer(this);

        Request.Builder builder = new Request.Builder()
                .url(srv + "/api/comments/?post_id=" + loadedNote.getId())
                .get();

        if (token != null) {
            builder.header("authorization", "Bearer " + token);
        }

        StaticData.getClient().newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {}

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (response.code() != 200) {
                    response.body().close();
                    return;
                }

                CommentResults commentResults = StaticData.getMapper().readValue(response.body().bytes(), CommentResults.class);
                response.body().close();

                StringBuilder b = new StringBuilder(srv + "/api/users/?");
                if (token != null && !token.isEmpty()) {
                    b.append("include_id[]=").append(AccessTokenUtils.GetMongoDBIDFromToken(token));
                }
                for (Comment c : commentResults.getComments()) {
                    b.append("&include_id[]=").append(c.getUserID());
                }

                ProfileResults authorResults = StaticData.getMapper().readValue(new URL(b.toString()), ProfileResults.class);
                HashMap<String, Profile> authorMapping = new HashMap<>(authorResults.getUsers().length);

                for (Profile p : authorResults.getUsers()) {
                    authorMapping.put(p.getId(), p);
                }

                runOnUiThread(() -> {
                    if (!isDestroyed()) {
                        commentAdapter.addComments(Arrays.asList(commentResults.getComments()), authorMapping);
                    }
                });
            }
        });
    }

    private void sendComment(String content, @Nullable String parent, Runnable onSuccess, Runnable onError) {
        HashMap<String, String> requestBodyMap = new HashMap<>();
        requestBodyMap.put("text", content);
        requestBodyMap.put("post_id", (parent == null) ? loadedNote.getId() : null);
        requestBodyMap.put("parent_id", parent);

        String json;
        try {
            json = StaticData.getMapper().writeValueAsString(requestBodyMap);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }

        RequestBody requestBody = RequestBody.create(json, MediaType.parse("application/json"));
        String token = AccessTokenUtils.GetAccessToken(this);

        Request.Builder builder = new Request.Builder()
                .url(SharedUtils.GetServer(ActivityReader.this) + "/api/comments/")
                .header("authorization", "Bearer " + token)
                .post(requestBody);

        StaticData.getClient().newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                runOnUiThread(() -> {
                    if (onError != null) onError.run();
                    Snackbar.make(findViewById(R.id.main), "Errore nell'invio del commento", Snackbar.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (response.code() != 200 || response.body() == null) {
                    if (response.body() != null) response.body().close();
                    runOnUiThread(() -> {
                        if (onError != null) onError.run();
                        Snackbar.make(findViewById(R.id.main), "Impossibile inviare il commento", Snackbar.LENGTH_SHORT).show();
                    });
                    return;
                }

                InsertionResult inserted = StaticData.getMapper().readValue(response.body().bytes(), InsertionResult.class);
                response.body().close();

                runOnUiThread(() -> {
                    if (isDestroyed()) return;

                    Comment c = new Comment();
                    c.setId(inserted.getInsertedId());
                    c.setUserID(AccessTokenUtils.GetMongoDBIDFromToken(token));
                    c.setText(content);
                    c.setDate(inserted.getUploadDate());

                    if (parent != null && !parent.isEmpty()) {
                        c.setParentID(parent);
                    }

                    // Usa currentUserProfile (l'utente loggato) invece di author (l'autore del post)
                    Profile commenterProfile = currentUserProfile != null ? currentUserProfile : author;
                    int insertedCommentPosition = commentAdapter.addComment(c, commenterProfile);
                    recyclerView.smoothScrollToPosition(insertedCommentPosition + 1);

                    if (onSuccess != null) onSuccess.run();
                });
            }
        });
    }

    private void setupToolbarMenu() {
        addMenuProvider(new androidx.core.view.MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull android.view.Menu menu, @NonNull android.view.MenuInflater menuInflater) {
                int iconColor = com.google.android.material.color.MaterialColors.getColor(
                        ActivityReader.this,
                        com.google.android.material.R.attr.colorOnSurface,
                        0
                );

                android.view.MenuItem downloadItem = menu.add(
                        android.view.Menu.NONE,
                        MENU_DOWNLOAD_MD_ID,
                        android.view.Menu.NONE,
                        R.string.action_export_markdown
                );
                downloadItem.setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS);
                Drawable downloadIcon = androidx.core.content.ContextCompat.getDrawable(
                        ActivityReader.this,
                        R.drawable.markdown_document
                );
                if (downloadIcon != null) {
                    downloadIcon = androidx.core.graphics.drawable.DrawableCompat.wrap(downloadIcon.mutate());
                    androidx.core.graphics.drawable.DrawableCompat.setTint(downloadIcon, iconColor);
                    downloadItem.setIcon(downloadIcon);
                }

                android.view.MenuItem shareItem = menu.add(
                        android.view.Menu.NONE,
                        MENU_SHARE_ID,
                        android.view.Menu.NONE,
                        R.string.action_share
                );
                shareItem.setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS);
                Drawable shareIcon = androidx.core.content.ContextCompat.getDrawable(
                        ActivityReader.this,
                        R.drawable.share
                );
                if (shareIcon != null) {
                    shareIcon = androidx.core.graphics.drawable.DrawableCompat.wrap(shareIcon.mutate());
                    androidx.core.graphics.drawable.DrawableCompat.setTint(shareIcon, iconColor);
                    shareItem.setIcon(shareIcon);
                }
            }

            @Override
            public boolean onMenuItemSelected(@NonNull android.view.MenuItem menuItem) {
                int id = menuItem.getItemId();
                if (id == MENU_SHARE_ID) {
                    shareNoteUrl();
                    return true;
                } else if (id == MENU_DOWNLOAD_MD_ID) {
                    exportNoteAsMarkdown();
                    return true;
                }
                return false;
            }
        });
    }

    private void shareNoteUrl() {
        if (loadedNote == null || loadedNote.getId() == null) return;

        String noteUrl = "https://cnouleg.web.app/note/" + loadedNote.getId();
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_TEXT, noteUrl);
        if (loadedNote.getTitle() != null && !loadedNote.getTitle().isEmpty()) {
            shareIntent.putExtra(Intent.EXTRA_SUBJECT, loadedNote.getTitle());
            shareIntent.putExtra(Intent.EXTRA_TITLE, loadedNote.getTitle());
        }

        startActivity(Intent.createChooser(shareIntent, getString(R.string.intent_share_note)));
    }

    private void exportNoteAsMarkdown() {
        if (loadedNote == null) return;

        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q
                && androidx.core.content.ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            exportMdPermissionLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE);
            return;
        }

        String rawTitle = loadedNote.getTitle() != null ? loadedNote.getTitle().trim() : "";
        String safeTitle = rawTitle.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (safeTitle.isEmpty()) {
            safeTitle = "note_" + loadedNote.getId();
        }
        String fileName = safeTitle + ".md";
        String markdownContent = loadedNote.getMarkdown() != null ? loadedNote.getMarkdown() : "";

        new Thread(() -> {
            try {
                byte[] data = markdownContent.getBytes(StandardCharsets.UTF_8);

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                    values.put(MediaStore.Downloads.MIME_TYPE, "text/markdown");
                    values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    values.put(MediaStore.Downloads.IS_PENDING, 1);

                    ContentResolver resolver = getContentResolver();
                    Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri == null) {
                        throw new IOException("Impossibile creare il file in Download");
                    }

                    try (OutputStream out = resolver.openOutputStream(uri)) {
                        if (out == null) throw new IOException("OutputStream nullo");
                        out.write(data);
                    }

                    values.clear();
                    values.put(MediaStore.Downloads.IS_PENDING, 0);
                    resolver.update(uri, values, null, null);
                } else {
                    File downloadsDir = Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_DOWNLOADS
                    );
                    if (!downloadsDir.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        downloadsDir.mkdirs();
                    }
                    File outFile = new File(downloadsDir, fileName);
                    try (FileOutputStream fos = new FileOutputStream(outFile)) {
                        fos.write(data);
                    }
                    MediaScannerConnection.scanFile(
                            this,
                            new String[]{outFile.getAbsolutePath()},
                            new String[]{"text/markdown"},
                            null
                    );
                }

                runOnUiThread(() -> {
                    if (!isDestroyed()) {
                        Snackbar.make(
                                findViewById(R.id.main),
                                R.string.note_markdown_export_success,
                                Snackbar.LENGTH_SHORT
                        ).show();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (!isDestroyed()) {
                        Snackbar.make(
                                findViewById(R.id.main),
                                R.string.error_markdown_export,
                                Snackbar.LENGTH_SHORT
                        ).show();
                    }
                });
            }
        }).start();
    }
}