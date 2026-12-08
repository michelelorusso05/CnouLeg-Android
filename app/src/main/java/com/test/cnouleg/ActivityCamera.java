package com.test.cnouleg;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.os.BundleCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textview.MaterialTextView;
import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class ActivityCamera extends AppCompatActivity {

    public static final String EXTRA_MAX_PAGES = "max_pages";
    public static final String EXTRA_CAPTURED_URIS = "captured_uris";
    private static final int PICKER_HARD_LIMIT = 10;

    private PreviewView previewView;
    private LinearLayout permissionPlaceholder;
    private MaterialButton grantPermissionButton;
    private LinearLayout topControls;
    private ConstraintLayout bottomControls;
    private MaterialButton closeButton;
    private MaterialButton flashButton;
    private MaterialTextView pageCounterText;
    private MaterialButton galleryButton;
    private FrameLayout thumbnailContainer;
    private ShapeableImageView lastPageThumbnail;
    private MaterialButton removeLastButton;
    private MaterialButton captureButton;
    private MaterialButton confirmButton;

    @Nullable private ImageCapture imageCapture;
    @Nullable private Camera camera;
    private ExecutorService cameraExecutor;

    private final ArrayList<Uri> capturedUris = new ArrayList<>();
    private int maxPages = 4;
    private int flashMode = ImageCapture.FLASH_MODE_OFF;
    private boolean isCapturing = false;
    private boolean confirmed = false;

    private final ActivityResultLauncher<String> requestCameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                updateCameraPermissionState(isGranted);
                if (isGranted) {
                    startCamera();
                }
            });

    private final ActivityResultLauncher<PickVisualMediaRequest> pickMultipleGalleryLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.PickMultipleVisualMedia(PICKER_HARD_LIMIT),
                    this::onGalleryImagesSelected
            );

    private final ActivityResultLauncher<PickVisualMediaRequest> pickSingleGalleryLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.PickVisualMedia(),
                    uri -> {
                        if (uri != null) {
                            List<Uri> single = new ArrayList<>(1);
                            single.add(uri);
                            onGalleryImagesSelected(single);
                        }
                    }
            );

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        EdgeToEdge.enable(
                this,
                SystemBarStyle.dark(Color.TRANSPARENT),
                SystemBarStyle.dark(Color.TRANSPARENT)
        );
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_camera);

        maxPages = Math.min(getIntent().getIntExtra(EXTRA_MAX_PAGES, 4), PICKER_HARD_LIMIT);
        if (savedInstanceState != null) {
            ArrayList<Uri> saved = BundleCompat.getParcelableArrayList(
                    savedInstanceState, EXTRA_CAPTURED_URIS, Uri.class
            );
            if (saved != null) {
                capturedUris.addAll(saved);
            }
            flashMode = savedInstanceState.getInt("flashMode", ImageCapture.FLASH_MODE_OFF);
        }

        previewView = findViewById(R.id.previewView);
        permissionPlaceholder = findViewById(R.id.permissionPlaceholder);
        grantPermissionButton = findViewById(R.id.grantPermissionButton);
        topControls = findViewById(R.id.topControls);
        bottomControls = findViewById(R.id.bottomControls);
        closeButton = findViewById(R.id.closeButton);
        flashButton = findViewById(R.id.flashButton);
        pageCounterText = findViewById(R.id.pageCounterText);
        galleryButton = findViewById(R.id.galleryButton);
        thumbnailContainer = findViewById(R.id.thumbnailContainer);
        lastPageThumbnail = findViewById(R.id.lastPageThumbnail);
        removeLastButton = findViewById(R.id.removeLastButton);
        captureButton = findViewById(R.id.captureButton);
        confirmButton = findViewById(R.id.confirmButton);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root), (v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            int pad8 = dpToPx(8);
            int pad16 = dpToPx(16);
            int pad24 = dpToPx(24);

            topControls.setPadding(
                    bars.left + pad8,
                    bars.top + pad8,
                    bars.right + pad8,
                    pad8
            );
            bottomControls.setPadding(
                    bars.left + pad16,
                    pad16,
                    bars.right + pad16,
                    bars.bottom + pad24
            );
            return insets;
        });

        cameraExecutor = Executors.newSingleThreadExecutor();

        closeButton.setOnClickListener(v -> cancelAndFinish());
        flashButton.setOnClickListener(v -> cycleFlashMode());
        galleryButton.setOnClickListener(v -> openGalleryPicker());
        captureButton.setOnClickListener(v -> capturePage());
        removeLastButton.setOnClickListener(v -> removeLastPage());
        confirmButton.setOnClickListener(v -> confirmAndFinish());
        grantPermissionButton.setOnClickListener(v ->
                requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        );

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                cancelAndFinish();
            }
        });

        setupTapToFocus();
        updateFlashIcon();

        boolean granted = hasCameraPermission();
        updateCameraPermissionState(granted);
        if (granted) {
            startCamera();
        } else if (savedInstanceState == null) {
            requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hasCameraPermission() && camera == null) {
            updateCameraPermissionState(true);
            startCamera();
        }
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void updateCameraPermissionState(boolean granted) {
        permissionPlaceholder.setVisibility(granted ? View.GONE : View.VISIBLE);
        if (!granted) {
            flashButton.setVisibility(View.INVISIBLE);
        }
        updateUiState();
    }

    private void startCamera() {
        if (!hasCameraPermission()) return;

        ListenableFuture<ProcessCameraProvider> cameraProviderFuture =
                ProcessCameraProvider.getInstance(this);

        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();

                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .setJpegQuality(90)
                        .setFlashMode(flashMode)
                        .build();

                CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;

                cameraProvider.unbindAll();
                camera = cameraProvider.bindToLifecycle(
                        this,
                        cameraSelector,
                        preview,
                        imageCapture
                );

                boolean hasFlash = camera.getCameraInfo().hasFlashUnit();
                flashButton.setVisibility(hasFlash ? View.VISIBLE : View.INVISIBLE);
            } catch (ExecutionException | InterruptedException e) {
                Snackbar.make(previewView, R.string.error_cant_open_camera, Snackbar.LENGTH_SHORT).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupTapToFocus() {
        previewView.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP && camera != null) {
                MeteringPoint point = previewView.getMeteringPointFactory()
                        .createPoint(event.getX(), event.getY());
                FocusMeteringAction action = new FocusMeteringAction.Builder(point)
                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                        .build();
                camera.getCameraControl().startFocusAndMetering(action);
            }
            return true;
        });
    }

    private void openGalleryPicker() {
        int remaining = maxPages - capturedUris.size();
        if (remaining <= 0) return;

        if (remaining == 1) {
            pickSingleGalleryLauncher.launch(new PickVisualMediaRequest.Builder()
                    .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                    .build());
        } else {
            pickMultipleGalleryLauncher.launch(new PickVisualMediaRequest.Builder()
                    .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                    .setMaxItems(remaining)
                    .build());
        }
    }

    private void onGalleryImagesSelected(@Nullable List<Uri> uris) {
        if (uris == null || uris.isEmpty()) return;

        int remaining = maxPages - capturedUris.size();
        if (remaining <= 0) return;

        int toAdd = Math.min(uris.size(), remaining);
        for (int i = 0; i < toAdd; i++) {
            capturedUris.add(uris.get(i));
        }

        if (uris.size() > remaining) {
            Snackbar.make(
                    previewView,
                    getString(R.string.label_added_images, toAdd),
                    Snackbar.LENGTH_SHORT
            ).show();
        }

        updateUiState();
    }

    private void capturePage() {
        if (imageCapture == null || isCapturing || capturedUris.size() >= maxPages) return;

        isCapturing = true;
        updateUiState();

        File photoFile = new File(getCacheDir(), "scan_" + System.currentTimeMillis() + ".jpg");
        ImageCapture.OutputFileOptions outputOptions =
                new ImageCapture.OutputFileOptions.Builder(photoFile).build();

        imageCapture.takePicture(
                outputOptions,
                cameraExecutor,
                new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull ImageCapture.OutputFileResults outputFileResults) {
                        Uri savedUri = Uri.fromFile(photoFile);
                        runOnUiThread(() -> {
                            if (isDestroyed()) return;
                            isCapturing = false;
                            capturedUris.add(savedUri);
                            updateUiState();
                        });
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        runOnUiThread(() -> {
                            if (isDestroyed()) return;
                            isCapturing = false;
                            updateUiState();
                            Snackbar.make(previewView, R.string.error_picture_take_failed, Snackbar.LENGTH_SHORT).show();
                        });
                    }
                }
        );
    }

    private void removeLastPage() {
        if (capturedUris.isEmpty()) return;
        Uri removed = capturedUris.remove(capturedUris.size() - 1);
        deleteTempFile(removed);
        updateUiState();
    }

    private void cycleFlashMode() {
        if (flashMode == ImageCapture.FLASH_MODE_OFF) {
            flashMode = ImageCapture.FLASH_MODE_AUTO;
        } else if (flashMode == ImageCapture.FLASH_MODE_AUTO) {
            flashMode = ImageCapture.FLASH_MODE_ON;
        } else {
            flashMode = ImageCapture.FLASH_MODE_OFF;
        }

        if (imageCapture != null) {
            imageCapture.setFlashMode(flashMode);
        }
        updateFlashIcon();
    }

    private void updateFlashIcon() {
        if (flashMode == ImageCapture.FLASH_MODE_ON) {
            flashButton.setIconResource(R.drawable.flash_on);
        } else if (flashMode == ImageCapture.FLASH_MODE_AUTO) {
            flashButton.setIconResource(R.drawable.flash_auto);
        } else {
            flashButton.setIconResource(R.drawable.flash_off);
        }
    }

    private void updateUiState() {
        int count = capturedUris.size();
        boolean canAddMore = count < maxPages;
        boolean hasPages = count > 0;

        pageCounterText.setText(getString(R.string.label_image_count, count, maxPages));
        thumbnailContainer.setVisibility(hasPages ? View.VISIBLE : View.GONE);
        confirmButton.setVisibility(hasPages ? View.VISIBLE : View.GONE);

        if (hasPages) {
            confirmButton.setText(getString(R.string.action_done_image_count, count));
            Uri lastUri = capturedUris.get(count - 1);
            Glide.with(this)
                    .load(lastUri)
                    .centerCrop()
                    .into(lastPageThumbnail);
        }

        captureButton.setEnabled(hasCameraPermission() && !isCapturing && canAddMore);
        galleryButton.setEnabled(!isCapturing && canAddMore);
    }

    private void confirmAndFinish() {
        if (capturedUris.isEmpty()) return;
        confirmed = true;
        Intent result = new Intent();
        result.putParcelableArrayListExtra(EXTRA_CAPTURED_URIS, new ArrayList<>(capturedUris));
        setResult(RESULT_OK, result);
        finish();
    }

    private void cancelAndFinish() {
        cleanupTempFiles();
        setResult(RESULT_CANCELED);
        finish();
    }

    private void cleanupTempFiles() {
        for (Uri uri : capturedUris) {
            deleteTempFile(uri);
        }
        capturedUris.clear();
    }

    private static void deleteTempFile(@Nullable Uri uri) {
        if (uri != null && "file".equals(uri.getScheme()) && uri.getPath() != null) {
            File file = new File(uri.getPath());
            if (file.exists()) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putParcelableArrayList(EXTRA_CAPTURED_URIS, new ArrayList<>(capturedUris));
        outState.putInt("flashMode", flashMode);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cameraExecutor != null) {
            cameraExecutor.shutdown();
        }
        if (isFinishing() && !confirmed) {
            cleanupTempFiles();
        }
    }
}