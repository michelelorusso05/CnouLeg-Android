package com.test.cnouleg;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.IntentCompat;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.snackbar.Snackbar;
import com.test.cnouleg.utils.AccessTokenUtils;
import com.test.cnouleg.utils.InputStreamRequestBody;
import com.test.cnouleg.utils.SharedUtils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class ActivityNoteUploadSelection extends AppCompatActivity {

    private static final String TAG = "NoteUploadSelection";
    private static final int MAX_MARKDOWN_BYTES = 512 * 1024;
    private static final int MAX_SCAN_IMAGES = 4;

    private static final String[] MARKDOWN_MIMES = new String[]{
            "text/markdown",
            "text/x-markdown",
            "text/plain",
            "application/octet-stream"
    };

    private static final String[] SUPPORTED_DOCUMENT_MIMES = new String[]{
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.oasis.opendocument.text",
            "application/rtf",
            "text/rtf",
            "application/epub+zip",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "text/csv",
            "text/tab-separated-values",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    };

    private View rootView;
    @Nullable
    private AlertDialog activeLoadingDialog;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<Intent> editorLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    finish();
                }
            });

    private final ActivityResultLauncher<Intent> multiPageScannerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    ArrayList<Uri> uris = IntentCompat.getParcelableArrayListExtra(
                            result.getData(),
                            ActivityCamera.EXTRA_CAPTURED_URIS,
                            Uri.class
                    );
                    if (uris != null && !uris.isEmpty()) {
                        uploadScannedImages(uris);
                    }
                }
            });

    private final ActivityResultLauncher<String[]> markdownPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    handleSelectedMarkdownFile(uri);
                }
            });

    private final ActivityResultLauncher<String[]> importDocumentLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    uploadAndConvertDocument(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_note_upload_selection);

        rootView = findViewById(R.id.main);

        MaterialToolbar topAppBar = findViewById(R.id.topAppBar);
        setSupportActionBar(topAppBar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        topAppBar.setNavigationOnClickListener(v -> finish());

        MaterialCardView cardScan = findViewById(R.id.cardScan);
        MaterialCardView cardUploadMarkdown = findViewById(R.id.cardUploadMarkdown);
        MaterialCardView cardOpenEditor = findViewById(R.id.cardOpenEditor);
        MaterialCardView cardImportDocument = findViewById(R.id.cardImportDocuments);

        cardScan.setOnClickListener(v -> openMultiPageScanner());

        cardUploadMarkdown.setOnClickListener(v ->
                markdownPickerLauncher.launch(MARKDOWN_MIMES)
        );

        cardOpenEditor.setOnClickListener(v ->
                openEditor(null, null, ActivityNoteEditor.VIEW_MODE_SPLIT)
        );

        cardImportDocument.setOnClickListener(v ->
                importDocumentLauncher.launch(SUPPORTED_DOCUMENT_MIMES)
        );
    }

    private void openMultiPageScanner() {
        Intent intent = new Intent(this, ActivityCamera.class);
        intent.putExtra(ActivityCamera.EXTRA_MAX_PAGES, MAX_SCAN_IMAGES);
        multiPageScannerLauncher.launch(intent);
    }

    private void uploadScannedImages(@NonNull List<Uri> imagesToSend) {
        showLoadingDialog(R.string.dialog_scanning_images, R.string.dialog_scanning_images_desc);

        ioExecutor.execute(() -> {
            List<File> tempFiles = new ArrayList<>();
            try {
                MultipartBody.Builder multipartBuilder = new MultipartBody.Builder()
                        .setType(MultipartBody.FORM);

                int limit = Math.min(imagesToSend.size(), MAX_SCAN_IMAGES);
                for (int i = 0; i < limit; i++) {
                    Uri uri = imagesToSend.get(i);
                    String mimeType = getContentResolver().getType(uri);
                    if (mimeType == null || !mimeType.startsWith("image/")) {
                        mimeType = "image/jpeg";
                    }

                    String ext = mimeType.contains("png") ? ".png"
                            : (mimeType.contains("webp") ? ".webp" : ".jpg");
                    File tempFile = copyUriToTempFile(uri, "scan_page_" + i + ext);
                    tempFiles.add(tempFile);

                    multipartBuilder.addFormDataPart(
                            "images",
                            tempFile.getName(),
                            RequestBody.create(tempFile, MediaType.parse(mimeType))
                    );
                }

                sendMultipartAndOpenEditor(
                        "/api/gemini",
                        multipartBuilder.build(),
                        null,
                        R.string.error_image_processing,
                        () -> cleanupScanFiles(tempFiles, imagesToSend)
                );
            } catch (Exception e) {
                Log.e(TAG, "Errore preparazione immagini", e);
                cleanupScanFiles(tempFiles, imagesToSend);
                runOnUiThread(() -> {
                    dismissLoadingDialog();
                    showSnackbar(R.string.error_image_processing);
                });
            }
        });
    }

    private void uploadAndConvertDocument(@NonNull Uri fileUri) {
        String rawFilename = SharedUtils.GetFilenameFromURI(this, fileUri);
        if (rawFilename == null || rawFilename.trim().isEmpty()) {
            rawFilename = getDisplayName(fileUri);
        }
        String filename = !rawFilename.trim().isEmpty() ? rawFilename.trim() : "document";
        String suggestedTitle = filename.replaceFirst("[.][^.]+$", "");

        showLoadingDialog(R.string.dialog_converting_document, R.string.dialog_converting_document_desc);

        RequestBody requestBody = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                        "document",
                        filename,
                        new InputStreamRequestBody(getContentResolver(), fileUri)
                )
                .build();

        sendMultipartAndOpenEditor(
                "/api/convert",
                requestBody,
                suggestedTitle,
                R.string.error_generic_server,
                null
        );
    }

    private void sendMultipartAndOpenEditor(
            @NonNull String endpoint,
            @NonNull RequestBody requestBody,
            @Nullable String suggestedTitle,
            @StringRes int genericErrorMessage,
            @Nullable Runnable onComplete
    ) {
        Request.Builder requestBuilder = new Request.Builder()
                .url(SharedUtils.GetServer(this) + endpoint)
                .post(requestBody);

        String token = AccessTokenUtils.GetAccessToken(this);
        if (token != null && !token.isEmpty()) {
            requestBuilder.header("authorization", "Bearer " + token);
        }

        StaticData.getClient().newCall(requestBuilder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                Log.e(TAG, "Richiesta fallita verso " + endpoint, e);
                if (onComplete != null) onComplete.run();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    dismissLoadingDialog();
                    showSnackbar(genericErrorMessage);
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                int status = response.code();
                boolean success = response.isSuccessful();
                String extractedMarkdown = null;
                boolean parseError = false;

                try (Response res = response) {
                    if (success) {
                        String responseJson = res.body().string();
                        JsonNode root = StaticData.getMapper().readTree(responseJson);
                        extractedMarkdown = root.path("response").asText("");
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Errore parsing risposta da " + endpoint, e);
                    parseError = true;
                } finally {
                    if (onComplete != null) onComplete.run();
                }

                final String finalMarkdown = extractedMarkdown;
                final boolean hasParseError = parseError;

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    dismissLoadingDialog();

                    if (!success) {
                        if (status == 401) {
                            showSnackbar(R.string.error_authentication_error);
                        } else {
                            showSnackbar(genericErrorMessage);
                        }
                        return;
                    }

                    if (hasParseError || finalMarkdown == null) {
                        showSnackbar(genericErrorMessage);
                        return;
                    }

                    openEditor(suggestedTitle, finalMarkdown, ActivityNoteEditor.VIEW_MODE_PREVIEW);
                });
            }
        });
    }

    private void handleSelectedMarkdownFile(@NonNull Uri uri) {
        String fileName = getDisplayName(uri);
        String lowerName = fileName.toLowerCase(Locale.ROOT);

        if (!lowerName.endsWith(".md") && !lowerName.endsWith(".markdown")) {
            showSnackbar(R.string.error_file_not_md);
            return;
        }

        ioExecutor.execute(() -> {
            try (InputStream is = getContentResolver().openInputStream(uri)) {
                if (is == null) {
                    runOnUiThread(() -> showSnackbar(R.string.error_cant_open_file));
                    return;
                }

                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int bytesRead;
                int totalBytes = 0;

                while ((bytesRead = is.read(chunk)) != -1) {
                    totalBytes += bytesRead;
                    if (totalBytes > MAX_MARKDOWN_BYTES) {
                        runOnUiThread(() -> showSnackbar(R.string.error_markdown_over_limits));
                        return;
                    }
                    buffer.write(chunk, 0, bytesRead);
                }

                String markdownContent = buffer.toString(StandardCharsets.UTF_8.name());
                String suggestedTitle = fileName.replaceFirst("(?i)\\.(md|markdown)$", "");

                runOnUiThread(() -> openEditor(suggestedTitle, markdownContent, ActivityNoteEditor.VIEW_MODE_SPLIT));
            } catch (Exception e) {
                runOnUiThread(() -> showSnackbar(R.string.error_cant_open_file));
            }
        });
    }

    private void openEditor(@Nullable String title, @Nullable String markdown, int editorMode) {
        if (isFinishing() || isDestroyed()) return;
        Intent intent = new Intent(this, ActivityNoteEditor.class);
        if (title != null) {
            intent.putExtra("title", title);
        }
        if (markdown != null) {
            intent.putExtra("markdown", markdown);
        }
        intent.putExtra(ActivityNoteEditor.EXTRA_VIEW_MODE, editorMode);
        editorLauncher.launch(intent);
    }

    private void showLoadingDialog(@StringRes int title, @StringRes int message) {
        dismissLoadingDialog();

        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (24 * density);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.HORIZONTAL);
        container.setGravity(Gravity.CENTER_VERTICAL);
        container.setPadding(pad, (int) (16 * density), pad, pad);

        CircularProgressIndicator spinner = new CircularProgressIndicator(this);
        spinner.setIndeterminate(true);

        TextView label = new TextView(this);
        label.setText(message);
        label.setPadding((int) (16 * density), 0, 0, 0);

        container.addView(spinner);
        container.addView(label);

        activeLoadingDialog = new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setView(container)
                .setCancelable(false)
                .show();
    }

    private void dismissLoadingDialog() {
        if (activeLoadingDialog != null && activeLoadingDialog.isShowing()) {
            activeLoadingDialog.dismiss();
        }
        activeLoadingDialog = null;
    }

    private void showSnackbar(@StringRes int messageRes) {
        if (!isFinishing() && !isDestroyed()) {
            Snackbar.make(rootView, messageRes, Snackbar.LENGTH_SHORT).show();
        }
    }

    @NonNull
    private File copyUriToTempFile(@NonNull Uri uri, @NonNull String fileName) throws IOException {
        File scanDir = new File(getCacheDir(), "scan_temp");
        if (!scanDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            scanDir.mkdirs();
        }
        File outFile = new File(scanDir, fileName);
        try (InputStream is = getContentResolver().openInputStream(uri);
             FileOutputStream fos = new FileOutputStream(outFile)) {
            if (is == null) {
                throw new IOException("Stream nullo per " + uri);
            }
            byte[] buf = new byte[4096];
            int len;
            while ((len = is.read(buf)) != -1) {
                fos.write(buf, 0, len);
            }
        }
        return outFile;
    }

    private void cleanupScanFiles(@NonNull List<File> copiedFiles, @NonNull List<Uri> sourceUris) {
        for (File f : copiedFiles) {
            if (f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
        for (Uri uri : sourceUris) {
            if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
                File sourceFile = new File(uri.getPath());
                if (sourceFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    sourceFile.delete();
                }
            }
        }
    }

    @NonNull
    private String getDisplayName(@NonNull Uri uri) {
        String name = null;
        try (Cursor cursor = getContentResolver().query(
                uri,
                new String[]{OpenableColumns.DISPLAY_NAME},
                null,
                null,
                null
        )) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (nameIndex >= 0) {
                    name = cursor.getString(nameIndex);
                }
            }
        }
        if (name == null) {
            name = uri.getLastPathSegment();
        }
        return name != null ? name : "";
    }

    @Override
    protected void onDestroy() {
        dismissLoadingDialog();
        super.onDestroy();
        ioExecutor.shutdownNow();
    }
}