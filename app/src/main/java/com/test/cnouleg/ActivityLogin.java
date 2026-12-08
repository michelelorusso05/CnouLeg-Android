package com.test.cnouleg;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputLayout;
import com.test.cnouleg.api.LoginResult;
import com.test.cnouleg.utils.AccessTokenUtils;
import com.test.cnouleg.utils.SharedUtils;

import java.io.IOException;
import java.util.HashMap;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class ActivityLogin extends AppCompatActivity {

    protected MaterialButton nextButton;
    protected CircularProgressIndicator progressIndicator;
    private TextInputLayout emailEditText;
    private EditText emailEditTextField;
    private TextInputLayout passwordEditText;
    private EditText passwordEditTextField;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this, SystemBarStyle.auto(0, 0), SystemBarStyle.auto(0, 0));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        AppBarLayout appBarLayout = findViewById(R.id.appBarLayout);
        MaterialToolbar toolbar = findViewById(R.id.topAppBar);
        NestedScrollView main = findViewById(R.id.main);

        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowTitleEnabled(false);
        }

        ViewCompat.setOnApplyWindowInsetsListener(main, (v, insets) -> {
            Insets systemBars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());

            appBarLayout.setPadding(systemBars.left, 0, systemBars.right, 0);
            v.setPadding(systemBars.left, 0, systemBars.right, Math.max(systemBars.bottom, ime.bottom));
            return insets;
        });

        nextButton = findViewById(R.id.nextButton);
        progressIndicator = findViewById(R.id.formProgressBar);

        emailEditText = findViewById(R.id.email_text_field);
        emailEditTextField = emailEditText.getEditText();
        assert emailEditTextField != null;
        emailEditTextField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                emailEditText.setError(null);
                emailEditText.setErrorEnabled(false);
            }
        });

        passwordEditText = findViewById(R.id.password_text_field);
        passwordEditTextField = passwordEditText.getEditText();
        assert passwordEditTextField != null;
        passwordEditTextField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                passwordEditText.setError(null);
                passwordEditText.setErrorEnabled(false);
            }
        });

        passwordEditTextField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                nextButton.performClick();
                return true;
            }
            return false;
        });

        findViewById(R.id.registerButton).setOnClickListener(v -> {
            Intent i = new Intent(this, ActivityRegistration.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY);
            startActivity(i);
        });

        nextButton.setOnClickListener(v -> attemptLogin());
    }

    private void attemptLogin() {
        String email = emailEditTextField.getText() != null ? emailEditTextField.getText().toString().trim() : "";
        String password = passwordEditTextField.getText() != null ? passwordEditTextField.getText().toString().trim() : "";

        if (!validate()) return;

        progressIndicator.setVisibility(View.VISIBLE);
        nextButton.setEnabled(false);

        HashMap<String, String> requestBodyMap = new HashMap<>();
        requestBodyMap.put("email", email);
        requestBodyMap.put("password", password);

        String json;
        try {
            json = StaticData.getMapper().writeValueAsString(requestBodyMap);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }

        RequestBody requestBody = RequestBody.create(json, MediaType.parse("application/json"));
        Request request = new Request.Builder()
                .url(SharedUtils.GetServer(this) + "/api/login/")
                .post(requestBody)
                .build();

        StaticData.getClient().newCall(request).enqueue(new Callback() {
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
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                int code = response.code();
                String bodyString = response.body() != null ? response.body().string() : "";
                if (response.body() != null) {
                    response.body().close();
                }

                if (response.isSuccessful()) {
                    String token = StaticData.getMapper().readValue(bodyString, LoginResult.class).getToken();
                    AccessTokenUtils.SaveToken(ActivityLogin.this, token);
                    runOnUiThread(() -> {
                        if (!isDestroyed()) {
                            finish();
                        }
                    });
                    return;
                }

                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    progressIndicator.setVisibility(View.GONE);
                    nextButton.setEnabled(true);

                    if (code == 404) {
                        emailEditText.setErrorEnabled(true);
                        emailEditText.setError(getString(R.string.error_no_user_found_with_email));
                    } else if (code == 401) {
                        passwordEditText.setErrorEnabled(true);
                        passwordEditText.setError(getString(R.string.error_wrong_password));
                    } else {
                        Snackbar.make(nextButton, R.string.error_generic_server, Snackbar.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    protected boolean validate() {
        boolean isValid = true;

        String email = emailEditTextField.getText() != null ? emailEditTextField.getText().toString().trim() : "";
        String password = passwordEditTextField.getText() != null ? passwordEditTextField.getText().toString().trim() : "";

        if (email.isEmpty()) {
            emailEditText.setErrorEnabled(true);
            emailEditText.setError(getString(R.string.error_email_empty));
            isValid = false;
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailEditText.setErrorEnabled(true);
            emailEditText.setError(getString(R.string.error_email_invalid));
            isValid = false;
        }

        if (password.isEmpty()) {
            passwordEditText.setErrorEnabled(true);
            passwordEditText.setError(getString(R.string.error_password_empty));
            isValid = false;
        }

        return isValid;
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }
}