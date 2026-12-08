package com.test.cnouleg;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.MenuProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.canhub.cropper.CropImageView;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;

import java.io.File;

public class ActivityCropper extends AppCompatActivity {

    private static final int MENU_CONFIRM_ID = 1001;

    private CropImageView cropImageView;
    private boolean isCropping = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cropper);

        MaterialToolbar toolbar = findViewById(R.id.topAppBar);
        cropImageView = findViewById(R.id.cropImageView);

        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        ViewCompat.setOnApplyWindowInsetsListener(cropImageView, (v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            v.setPadding(bars.left, 0, bars.right, bars.bottom);
            return insets;
        });

        addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                MenuItem confirmItem = menu.add(Menu.NONE, MENU_CONFIRM_ID, Menu.NONE, android.R.string.ok);
                confirmItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
                confirmItem.setEnabled(!isCropping);

                Drawable checkIcon = ContextCompat.getDrawable(ActivityCropper.this, R.drawable.check);
                if (checkIcon != null) {
                    checkIcon = DrawableCompat.wrap(checkIcon.mutate());
                    int iconColor = MaterialColors.getColor(
                            ActivityCropper.this,
                            com.google.android.material.R.attr.colorOnSurface,
                            0
                    );
                    DrawableCompat.setTint(checkIcon, iconColor);
                    confirmItem.setIcon(checkIcon);
                }
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                if (menuItem.getItemId() == MENU_CONFIRM_ID && !isCropping) {
                    isCropping = true;
                    invalidateOptionsMenu();

                    // Passando null, CropImageView genera in automatico un URI content://
                    cropImageView.croppedImageAsync(
                            Bitmap.CompressFormat.JPEG,
                            95,
                            256,
                            256,
                            CropImageView.RequestSizeOptions.RESIZE_EXACT,
                            null
                    );
                    return true;
                }
                return false;
            }
        });

        cropImageView.setOnCropImageCompleteListener((view, result) -> {
            if (result.isSuccessful() && result.getUriContent() != null) {
                Intent data = new Intent();
                data.setData(result.getUriContent());
                data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                setResult(RESULT_OK, data);
                finish();
            } else {
                isCropping = false;
                invalidateOptionsMenu();
            }
        });

        Uri sourceUri = getIntent().getData();
        if (sourceUri != null) {
            cropImageView.setImageUriAsync(sourceUri);
        } else {
            finish();
        }
    }
}