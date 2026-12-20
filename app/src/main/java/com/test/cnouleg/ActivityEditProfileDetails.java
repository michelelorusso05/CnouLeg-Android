package com.test.cnouleg;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.util.Patterns;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.graphics.Insets;
import androidx.core.view.MenuItemCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.CollapsingToolbarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.test.cnouleg.api.Profile;
import com.test.cnouleg.utils.AccessTokenUtils;
import com.test.cnouleg.utils.SharedUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class ActivityEditProfileDetails extends AppCompatActivity {

    private static final MediaType JSON_MEDIA_TYPE = MediaType.parse("application/json; charset=utf-8");

    private AppBarLayout appBarLayout;
    private MaterialToolbar toolbar;
    private CollapsingToolbarLayout collapsingToolbar;

    private MaterialButton chooseImageButton;
    private ShapeableImageView profilePic;

    private TextInputLayout usernameEditText;
    private EditText usernameEditTextField;
    private TextInputLayout birthdateEditText;
    private EditText birthdateEditTextField;
    private TextInputLayout genderEditText;
    private MaterialAutoCompleteTextView genderEditTextField;
    private TextInputLayout rolesEditText;
    private MaterialAutoCompleteTextView rolesEditTextField;
    private TextInputLayout bioEditText, schoolEditText, subjectEditText;
    private EditText bioEditTextField, schoolEditTextField, subjectEditTextField;
    private MaterialButton nextButton;
    private View changeMailButton;
    private View changePasswordButton;
    private View deleteAccountButton;
    private CircularProgressIndicator progressIndicator;
    private NestedScrollView main;

    private Profile profile;
    private Bitmap croppedImageResult;
    private boolean hasDeletedImage = false;
    @Nullable private Long selectedBirthdateMillis = null;

    private final ExecutorService imageCacheExecutor = Executors.newSingleThreadExecutor();
    @Nullable private Future<?> pendingCacheTask;

    private static final String[] GENDERS = {
            "male",
            "female",
            "other"
    };

    private static final String[] ROLES = {
            "student",
            "teacher",
            "other"
    };

    private final ActivityResultLauncher<Intent> cropImage =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri croppedUri = result.getData().getData();
                    if (croppedUri == null) return;

                    Bitmap bmp;
                    try (InputStream is = getContentResolver().openInputStream(croppedUri)) {
                        if (is == null) return;
                        bmp = BitmapFactory.decodeStream(is);
                    } catch (IOException e) {
                        return;
                    }
                    if (bmp == null) return;

                    hasDeletedImage = false;
                    croppedImageResult = bmp;
                    profilePic.setImageBitmap(croppedImageResult);

                    final Bitmap scaled = Bitmap.createScaledBitmap(bmp, 256, 256, true);
                    pendingCacheTask = imageCacheExecutor.submit(() -> {
                        File cacheFile = new File(getCacheDir(), "temp.jpeg");
                        try (FileOutputStream out = new FileOutputStream(cacheFile)) {
                            scaled.compress(Bitmap.CompressFormat.JPEG, 95, out);
                            out.flush();
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    });
                }
            });

    private final ActivityResultLauncher<PickVisualMediaRequest> pickMedia =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), this::launchEdit);

    private final ActivityResultLauncher<String> pickMediaLegacy =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::launchEdit);

    private void launchEdit(@Nullable Uri uri) {
        if (uri == null) return;

        Intent intent = new Intent(this, ActivityCropper.class);
        intent.setData(uri);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        cropImage.launch(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this, SystemBarStyle.auto(0, 0), SystemBarStyle.auto(0, 0));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit_profile_details);

        appBarLayout = findViewById(R.id.appBarLayout);
        collapsingToolbar = findViewById(R.id.collapsingToolbar);
        toolbar = findViewById(R.id.topAppBar);
        main = findViewById(R.id.main);

        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowTitleEnabled(false);
        }
        collapsingToolbar.setTitle(getString(R.string.action_edit_profile_details));

        ViewCompat.setOnApplyWindowInsetsListener(main, (v, insets) -> {
            Insets systemBars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());

            appBarLayout.setPadding(systemBars.left, 0, systemBars.right, 0);
            v.setPadding(systemBars.left, 0, systemBars.right, Math.max(systemBars.bottom, ime.bottom));
            return insets;
        });

        Bundle source = savedInstanceState != null ? savedInstanceState : getIntent().getExtras();
        assert source != null;

        profile = SharedUtils.GetParcelable(source, "profileInfo", Profile.class);
        assert profile != null;
        hasDeletedImage = source.getBoolean("hasDeletedImage", false);

        chooseImageButton = findViewById(R.id.editImageButton);
        profilePic = findViewById(R.id.profile_pic);

        chooseImageButton.setOnClickListener(this::showAvatarMenu);

        if (source.getBoolean("hasEditedImage", false)) {
            Glide.with(this)
                    .asBitmap()
                    .load(new File(getCacheDir(), "temp.jpeg"))
                    .skipMemoryCache(true)
                    .diskCacheStrategy(DiskCacheStrategy.NONE)
                    .into(new CustomTarget<Bitmap>() {
                        @Override
                        public void onResourceReady(@NonNull Bitmap resource, @Nullable Transition<? super Bitmap> transition) {
                            croppedImageResult = resource;
                            profilePic.setImageBitmap(croppedImageResult);
                        }

                        @Override
                        public void onLoadCleared(@Nullable Drawable placeholder) {}
                    });
        } else if (!hasDeletedImage && profile.getProfilePicURL() != null && !profile.getProfilePicURL().isEmpty()) {
            Glide.with(this)
                    .load(SharedUtils.GetServer(this) + "/profile_pics/" + profile.getProfilePicURL())
                    .skipMemoryCache(true)
                    .diskCacheStrategy(DiskCacheStrategy.NONE)
                    .placeholder(R.drawable.account_circle_24px)
                    .into(profilePic);
        }

        // Nome utente
        usernameEditText = findViewById(R.id.username_text_field);
        usernameEditTextField = usernameEditText.getEditText();
        assert usernameEditTextField != null;
        usernameEditTextField.setText(profile.getUsername());
        clearErrorOnTextChange(usernameEditText, usernameEditTextField);

        // Bio
        bioEditText = findViewById(R.id.bio_text_field);
        bioEditTextField = bioEditText.getEditText();
        assert bioEditTextField != null;
        bioEditTextField.setText(profile.getBio());

        // Data di nascita
        birthdateEditText = findViewById(R.id.birthdate_text_field);
        birthdateEditTextField = birthdateEditText.getEditText();
        assert birthdateEditTextField != null;

        selectedBirthdateMillis = parseApiDateToUtcMillis(profile.getBirthdate());
        if (selectedBirthdateMillis != null) {
            birthdateEditTextField.setText(SharedUtils.FormatDateLocale(this, selectedBirthdateMillis));
        } else if (profile.getBirthdate() != null && !profile.getBirthdate().isEmpty()) {
            birthdateEditTextField.setText(profile.getBirthdate());
        }

        View.OnClickListener openDatePicker = v -> {
            if (getSupportFragmentManager().findFragmentByTag("birthday") != null) return;

            MaterialDatePicker.Builder<Long> pickerBuilder = MaterialDatePicker.Builder.datePicker()
                    .setTitleText(R.string.form_birth_date);
            if (selectedBirthdateMillis != null) {
                pickerBuilder.setSelection(selectedBirthdateMillis);
            }

            MaterialDatePicker<Long> datePicker = pickerBuilder.build();
            datePicker.addOnPositiveButtonClickListener(date -> {
                selectedBirthdateMillis = date;
                birthdateEditTextField.setText(SharedUtils.FormatDateLocale(this, date));
                profile.setBirthdate(SharedUtils.FormatDateApi(date));
            });

            datePicker.show(getSupportFragmentManager(), "birthday");
        };

        birthdateEditTextField.setOnClickListener(openDatePicker);
        birthdateEditText.setEndIconOnClickListener(openDatePicker);
        clearErrorOnTextChange(birthdateEditText, birthdateEditTextField);

        // Genere
        genderEditText = findViewById(R.id.gender_text_field);
        genderEditTextField = findViewById(R.id.genderEditText);

        String[] genderStrings = getResources().getStringArray(R.array.genders);
        ArrayAdapter<String> genderAdapter = new ArrayAdapter<>(this, R.layout.dropdown_item, genderStrings);
        genderEditTextField.setAdapter(genderAdapter);
        clearErrorOnTextChange(genderEditText, genderEditTextField);

        genderEditTextField.setOnItemClickListener((parent, view, position, id) ->
                profile.setGender(GENDERS[position])
        );

        String currentGender = profile.getGender();
        if (currentGender != null && !currentGender.isEmpty()) {
            for (int i = 0; i < GENDERS.length; i++) {
                if (GENDERS[i].equals(currentGender)) {
                    genderEditTextField.setText(genderStrings[i], false);
                    break;
                }
            }
        }

        // Ruolo
        rolesEditText = findViewById(R.id.role_text_field);
        rolesEditTextField = findViewById(R.id.roleEditText);

        String[] roleStrings = getResources().getStringArray(R.array.roles);
        ArrayAdapter<String> roleAdapter = new ArrayAdapter<>(this, R.layout.dropdown_item, roleStrings);
        rolesEditTextField.setAdapter(roleAdapter);
        clearErrorOnTextChange(rolesEditText, rolesEditTextField);

        schoolEditText = findViewById(R.id.school_text_field);
        schoolEditTextField = schoolEditText.getEditText();
        assert schoolEditTextField != null;
        schoolEditTextField.setText(profile.getSchool());

        subjectEditText = findViewById(R.id.subject_text_field);
        subjectEditTextField = subjectEditText.getEditText();
        assert subjectEditTextField != null;
        subjectEditTextField.setText(profile.getSubject());

        rolesEditTextField.setOnItemClickListener((parent, view, position, id) -> {
            String selectedRole = ROLES[position];
            profile.setRole(selectedRole);
            updateRoleFieldsVisibility(selectedRole);
        });

        int pos = ROLES.length - 1;
        for (int i = 0; i < ROLES.length; i++) {
            if (ROLES[i].equals(profile.getRole())) {
                pos = i;
                break;
            }
        }
        profile.setRole(ROLES[pos]);
        rolesEditTextField.setText(roleStrings[pos], false);
        updateRoleFieldsVisibility(ROLES[pos]);

        nextButton = findViewById(R.id.nextButton);
        changeMailButton = findViewById(R.id.changeMailButton);
        changePasswordButton = findViewById(R.id.changePasswordButton);
        deleteAccountButton = findViewById(R.id.deleteAccountButton);
        progressIndicator = findViewById(R.id.formProgressBar);

        changeMailButton.setOnClickListener(v -> showChangeEmailDialog());
        changePasswordButton.setOnClickListener(v -> showChangePasswordDialog());
        deleteAccountButton.setOnClickListener(v -> showDeleteAccountDialog());

        nextButton.setOnClickListener(v -> {
            applyTextFields();
            if (!validate()) return;

            progressIndicator.setVisibility(View.VISIBLE);
            nextButton.setEnabled(false);

            new Thread(this::submitProfileChanges).start();
        });
    }

    private static void clearErrorOnTextChange(@NonNull TextInputLayout layout, @NonNull EditText editText) {
        editText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                layout.setError(null);
                layout.setErrorEnabled(false);
            }
        });
    }


    private void showChangeEmailDialog() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_change_email, null);
        LinearProgressIndicator dialogProgress = dialogView.findViewById(R.id.dialogProgress);
        TextInputLayout newEmailLayout = dialogView.findViewById(R.id.newEmailLayout);
        TextInputEditText newEmailField = dialogView.findViewById(R.id.newEmailEditText);
        TextInputLayout currentPasswordLayout = dialogView.findViewById(R.id.currentPasswordLayout);
        TextInputEditText currentPasswordField = dialogView.findViewById(R.id.currentPasswordEditText);

        clearErrorOnTextChange(newEmailLayout, newEmailField);
        clearErrorOnTextChange(currentPasswordLayout, currentPasswordField);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_change_email_title)
                .setView(dialogView)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.form_save, null)
                .create();

        dialog.show();

        Button positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        Button negativeButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);

        positiveButton.setOnClickListener(v -> {
            String newEmail = newEmailField.getText() != null
                    ? newEmailField.getText().toString().trim() : "";
            String currentPassword = currentPasswordField.getText() != null
                    ? currentPasswordField.getText().toString() : "";

            boolean valid = true;
            if (newEmail.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(newEmail).matches()) {
                newEmailLayout.setErrorEnabled(true);
                newEmailLayout.setError(getString(R.string.error_email_invalid));
                valid = false;
            }
            if (currentPassword.isEmpty()) {
                currentPasswordLayout.setErrorEnabled(true);
                currentPasswordLayout.setError(getString(R.string.error_password_empty));
                valid = false;
            }
            if (!valid) return;

            setDialogLoading(true, dialog, dialogProgress, positiveButton, negativeButton, newEmailLayout, currentPasswordLayout);

            ObjectNode payload = StaticData.getMapper().createObjectNode();
            payload.put("email", newEmail);
            payload.put("password", currentPassword);

            sendAuthenticatedJsonPut("/api/user/email", payload, new JsonCallback() {
                @Override
                public void onSuccess(@Nullable JsonNode body) {
                    if (isFinishing() || isDestroyed()) return;
                    dialog.dismiss();
                    Snackbar.make(main, R.string.label_email_updated, Snackbar.LENGTH_SHORT).show();
                }

                @Override
                public void onError(int statusCode, @Nullable String serverMessage) {
                    if (isFinishing() || isDestroyed()) return;
                    setDialogLoading(false, dialog, dialogProgress, positiveButton, negativeButton, newEmailLayout, currentPasswordLayout);
                    if (statusCode == 401 || statusCode == 403) {
                        currentPasswordLayout.setErrorEnabled(true);
                        currentPasswordLayout.setError(getString(R.string.error_wrong_password));
                    } else if (statusCode == 409) {
                        newEmailLayout.setErrorEnabled(true);
                        newEmailLayout.setError(getString(R.string.error_email_already_exists));
                    } else {
                        newEmailLayout.setErrorEnabled(true);
                        newEmailLayout.setError(serverMessage != null && !serverMessage.isEmpty()
                                ? serverMessage : getString(R.string.error_generic_server));
                    }
                }
            });
        });
    }

    private void showChangePasswordDialog() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_change_password, null);
        LinearProgressIndicator dialogProgress = dialogView.findViewById(R.id.dialogProgress);
        TextInputLayout currentPasswordLayout = dialogView.findViewById(R.id.currentPasswordLayout);
        TextInputEditText currentPasswordField = dialogView.findViewById(R.id.currentPasswordEditText);
        TextInputLayout newPasswordLayout = dialogView.findViewById(R.id.newPasswordLayout);
        TextInputEditText newPasswordField = dialogView.findViewById(R.id.newPasswordEditText);

        clearErrorOnTextChange(currentPasswordLayout, currentPasswordField);
        clearErrorOnTextChange(newPasswordLayout, newPasswordField);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_change_password_title)
                .setView(dialogView)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.form_save, null)
                .create();

        dialog.show();

        Button positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        Button negativeButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);

        positiveButton.setOnClickListener(v -> {
            String currentPassword = currentPasswordField.getText() != null
                    ? currentPasswordField.getText().toString() : "";
            String newPassword = newPasswordField.getText() != null
                    ? newPasswordField.getText().toString() : "";

            boolean valid = true;
            if (currentPassword.isEmpty()) {
                currentPasswordLayout.setErrorEnabled(true);
                currentPasswordLayout.setError(getString(R.string.error_insert_current_password));
                valid = false;
            }
            if (newPassword.equals(currentPassword)) {
                newPasswordLayout.setErrorEnabled(true);
                newPasswordLayout.setError(getString(R.string.error_password_match));
                valid = false;
            }
            if (!valid) return;

            setDialogLoading(true, dialog, dialogProgress, positiveButton, negativeButton, currentPasswordLayout, newPasswordLayout);

            ObjectNode payload = StaticData.getMapper().createObjectNode();
            payload.put("current_password", currentPassword);
            payload.put("new_password", newPassword);

            sendAuthenticatedJsonPut("/api/user/password", payload, new JsonCallback() {
                @Override
                public void onSuccess(@Nullable JsonNode body) {
                    if (isFinishing() || isDestroyed()) return;
                    if (body != null) {
                        String refreshedToken = body.path("token").asText("");
                        if (!refreshedToken.isEmpty()) {
                            AccessTokenUtils.SaveToken(getApplicationContext(), refreshedToken);
                        }
                    }
                    dialog.dismiss();
                    Snackbar.make(main, R.string.label_password_updated, Snackbar.LENGTH_SHORT).show();
                }

                @Override
                public void onError(int statusCode, @Nullable String serverMessage) {
                    if (isFinishing() || isDestroyed()) return;
                    setDialogLoading(false, dialog, dialogProgress, positiveButton, negativeButton, currentPasswordLayout, newPasswordLayout);
                    if (statusCode == 401 || statusCode == 403) {
                        currentPasswordLayout.setErrorEnabled(true);
                        currentPasswordLayout.setError(getString(R.string.error_wrong_password));
                    } else {
                        newPasswordLayout.setErrorEnabled(true);
                        newPasswordLayout.setError(serverMessage != null && !serverMessage.isEmpty()
                                ? serverMessage : getString(R.string.error_generic_server));
                    }
                }
            });
        });
    }

    private static void setDialogLoading(
            boolean loading,
            @NonNull AlertDialog dialog,
            @NonNull View progressBar,
            @NonNull Button positiveButton,
            @NonNull Button negativeButton,
            @NonNull TextInputLayout... inputs
    ) {
        dialog.setCancelable(!loading);
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        positiveButton.setEnabled(!loading);
        negativeButton.setEnabled(!loading);
        for (TextInputLayout input : inputs) {
            input.setEnabled(!loading);
        }
    }

    private interface JsonCallback {
        void onSuccess(@Nullable JsonNode body);
        void onError(int statusCode, @Nullable String serverMessage);
    }

    private void sendAuthenticatedJsonPut(
            @NonNull String endpoint,
            @NonNull ObjectNode payload,
            @NonNull JsonCallback callback
    ) {
        RequestBody body = RequestBody.create(payload.toString(), JSON_MEDIA_TYPE);
        Request.Builder builder = new Request.Builder()
                .url(SharedUtils.GetServer(this) + endpoint)
                .put(body);

        String token = AccessTokenUtils.GetAccessToken(this);
        if (token != null && !token.isEmpty()) {
            builder.header("authorization", "Bearer " + token);
        }

        StaticData.getClient().newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                runOnUiThread(() -> callback.onError(-1, null));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                int status = response.code();
                boolean success = response.isSuccessful();
                JsonNode parsedBody = null;
                String errorMessage = null;

                try (Response res = response) {
                    String raw = res.body().string();
                    if (!raw.isEmpty()) {
                        parsedBody = StaticData.getMapper().readTree(raw);
                        if (!success) {
                            errorMessage = parsedBody.path("message").asText(
                                    parsedBody.path("error").asText("")
                            );
                        }
                    }
                } catch (Exception ignored) {}

                final JsonNode finalBody = parsedBody;
                final String finalError = errorMessage;
                runOnUiThread(() -> {
                    if (success) {
                        callback.onSuccess(finalBody);
                    } else {
                        callback.onError(status, finalError);
                    }
                });
            }
        });
    }

    @Nullable
    private static Long parseApiDateToUtcMillis(@Nullable String apiDate) {
        if (apiDate == null || apiDate.trim().isEmpty()) return null;
        String datePart = apiDate.trim();
        if (datePart.length() >= 10) {
            datePart = datePart.substring(0, 10);
        }
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
        try {
            Date parsed = sdf.parse(datePart);
            return parsed != null ? parsed.getTime() : null;
        } catch (ParseException e) {
            return null;
        }
    }

    private void showAvatarMenu(@NonNull View anchor) {
        PopupMenu popupMenu = new PopupMenu(this, anchor);
        popupMenu.getMenuInflater().inflate(R.menu.edit_profile_pic_menu, popupMenu.getMenu());
        popupMenu.setForceShowIcon(true);

        boolean hasCurrentAvatar = croppedImageResult != null
                || (!hasDeletedImage && profile.getProfilePicURL() != null && !profile.getProfilePicURL().isEmpty());

        MenuItem removeItem = popupMenu.getMenu().findItem(R.id.removeImage);
        if (removeItem != null) {
            removeItem.setVisible(hasCurrentAvatar);
            int errorColor = MaterialColors.getColor(anchor, androidx.appcompat.R.attr.colorError);
            SpannableString coloredTitle = new SpannableString(removeItem.getTitle());
            coloredTitle.setSpan(new ForegroundColorSpan(errorColor), 0, coloredTitle.length(), 0);
            removeItem.setTitle(coloredTitle);
            MenuItemCompat.setIconTintList(removeItem, ColorStateList.valueOf(errorColor));
        }

        popupMenu.setOnMenuItemClickListener(menuItem -> {
            int itemId = menuItem.getItemId();
            if (itemId == R.id.chooseImage) {
                if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(this)) {
                    pickMedia.launch(new PickVisualMediaRequest.Builder()
                            .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                            .build());
                } else {
                    pickMediaLegacy.launch("image/*");
                }
                return true;
            } else if (itemId == R.id.removeImage) {
                croppedImageResult = null;
                profilePic.setImageResource(R.drawable.account_circle_24px);
                hasDeletedImage = true;
                return true;
            }
            return false;
        });

        popupMenu.show();
    }

    private void updateRoleFieldsVisibility(@Nullable String role) {
        int visibility = "other".equals(role) ? View.GONE : View.VISIBLE;
        schoolEditText.setVisibility(visibility);
        subjectEditText.setVisibility(visibility);
    }

    private void submitProfileChanges() {
        if (pendingCacheTask != null) {
            try {
                pendingCacheTask.get();
            } catch (Exception ignored) {}
        }

        MultipartBody.Builder requestBodyBuilder = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("username", safeString(profile.getUsername()))
                .addFormDataPart("bio", safeString(profile.getBio()))
                .addFormDataPart("birthdate", safeString(profile.getBirthdate()))
                .addFormDataPart("gender", safeString(profile.getGender()))
                .addFormDataPart("role", safeString(profile.getRole()))
                .addFormDataPart("school", safeString(profile.getSchool()))
                .addFormDataPart("subject", safeString(profile.getSubject()));

        if (croppedImageResult != null) {
            File avatarFile = new File(getCacheDir(), "temp.jpeg");
            if (avatarFile.exists()) {
                RequestBody profilePicBody = RequestBody.create(avatarFile, MediaType.parse("image/jpeg"));
                requestBodyBuilder.addFormDataPart("avatar", "avatar.jpg", profilePicBody);
            }
        } else if (hasDeletedImage) {
            requestBodyBuilder.addFormDataPart("pic_deleted", "true");
            profile.setProfilePicURL("");
        }

        String token = AccessTokenUtils.GetAccessToken(this);
        Request.Builder builder = new Request.Builder()
                .url(SharedUtils.GetServer(this) + "/api/user/")
                .put(requestBodyBuilder.build());

        if (token != null) {
            builder.header("authorization", "Bearer " + token);
        }

        StaticData.getClient().newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    progressIndicator.setVisibility(View.GONE);
                    nextButton.setEnabled(true);
                    Snackbar.make(nextButton, R.string.error_generic_server, Snackbar.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                int status = response.code();
                boolean success = response.isSuccessful();
                response.body().close();

                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    progressIndicator.setVisibility(View.GONE);
                    nextButton.setEnabled(true);

                    if (success) {
                        File tempAvatar = new File(getCacheDir(), "temp.jpeg");
                        if (tempAvatar.exists()) {
                            //noinspection ResultOfMethodCallIgnored
                            tempAvatar.delete();
                        }
                        SharedUtils.invalidateProfilePic(profile.getProfilePicURL());
                        finish();
                    } else if (status == 401) {
                        Snackbar.make(nextButton, R.string.error_authentication_error, Snackbar.LENGTH_SHORT).show();
                    } else {
                        Snackbar.make(nextButton, R.string.error_generic_server, Snackbar.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private static String safeString(@Nullable String value) {
        return value != null ? value : "";
    }

    private boolean validate() {
        boolean isValid = true;

        if (profile.getUsername() == null || profile.getUsername().trim().isEmpty()) {
            usernameEditText.setErrorEnabled(true);
            usernameEditText.setError(getString(R.string.error_username_empty));
            isValid = false;
        }
        if (profile.getBirthdate() == null || profile.getBirthdate().trim().isEmpty()) {
            birthdateEditText.setErrorEnabled(true);
            birthdateEditText.setError(getString(R.string.error_birthdate_empty));
            isValid = false;
        }
        if (profile.getGender() == null || profile.getGender().trim().isEmpty()) {
            genderEditText.setErrorEnabled(true);
            genderEditText.setError(getString(R.string.error_gender_empty));
            isValid = false;
        }

        return isValid;
    }

    private void applyTextFields() {
        profile.setUsername(usernameEditTextField.getText() != null ? usernameEditTextField.getText().toString().trim() : "");
        profile.setBio(bioEditTextField.getText() != null ? bioEditTextField.getText().toString().trim() : "");
        profile.setSchool(schoolEditTextField.getText() != null ? schoolEditTextField.getText().toString().trim() : "");
        profile.setSubject(subjectEditTextField.getText() != null ? subjectEditTextField.getText().toString().trim() : "");
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        applyTextFields();

        outState.putParcelable("profileInfo", profile);
        outState.putBoolean("hasEditedImage", croppedImageResult != null);
        outState.putBoolean("hasDeletedImage", hasDeletedImage);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        imageCacheExecutor.shutdown();
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    private void showDeleteAccountDialog() {
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_delete_account_title)
                .setMessage(R.string.dialog_delete_account_desc)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.action_delete, (d, which) -> deleteAccount())
                .create();

        dialog.show();

        int errorColor = MaterialColors.getColor(deleteAccountButton, androidx.appcompat.R.attr.colorError);
        Button positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positiveButton != null) {
            positiveButton.setTextColor(errorColor);
        }
    }

    private void deleteAccount() {
        progressIndicator.setVisibility(View.VISIBLE);
        nextButton.setEnabled(false);
        deleteAccountButton.setEnabled(false);

        String token = AccessTokenUtils.GetAccessToken(this);
        Request.Builder builder = new Request.Builder()
                .url(SharedUtils.GetServer(this) + "/api/user/")
                .delete();

        if (token != null && !token.isEmpty()) {
            builder.header("authorization", "Bearer " + token);
        }

        StaticData.getClient().newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    progressIndicator.setVisibility(View.GONE);
                    nextButton.setEnabled(true);
                    deleteAccountButton.setEnabled(true);
                    Snackbar.make(deleteAccountButton, R.string.error_generic_server, Snackbar.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                int status = response.code();
                boolean success = response.isSuccessful();
                response.body().close();

                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    progressIndicator.setVisibility(View.GONE);
                    nextButton.setEnabled(true);
                    deleteAccountButton.setEnabled(true);

                    if (success) {
                        File tempAvatar = new File(getCacheDir(), "temp.jpeg");
                        if (tempAvatar.exists()) {
                            //noinspection ResultOfMethodCallIgnored
                            tempAvatar.delete();
                        }

                        AccessTokenUtils.SaveToken(getApplicationContext(), null);
                        Intent intent = new Intent(ActivityEditProfileDetails.this, ActivityMain.class);
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(intent);
                        finish();
                    } else if (status == 401) {
                        Snackbar.make(deleteAccountButton, R.string.error_authentication_error, Snackbar.LENGTH_SHORT).show();
                    } else {
                        Snackbar.make(deleteAccountButton, R.string.error_generic_server, Snackbar.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }
}