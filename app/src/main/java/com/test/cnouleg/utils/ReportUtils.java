package com.test.cnouleg.utils;

import android.app.Activity;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringDef;
import androidx.appcompat.app.AlertDialog;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputLayout;
import com.test.cnouleg.R;
import com.test.cnouleg.StaticData;

import java.io.IOException;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.util.HashMap;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

public final class ReportUtils {

    public static final String TYPE_NOTE = "note";
    public static final String TYPE_COMMENT = "comment";
    public static final String TYPE_USER = "user";

    @Retention(RetentionPolicy.SOURCE)
    @StringDef({TYPE_NOTE, TYPE_COMMENT, TYPE_USER})
    public @interface ContentType {}

    private ReportUtils() {}

    /**
     * Verifica se l'utente corrente è autenticato e non è l'autore/proprietario del contenuto.
     * Per un utente, {@code targetOwnerId} coincide con {@code targetId}.
     */
    public static boolean canReport(@NonNull Context context,
                                    @Nullable String targetId,
                                    @Nullable String targetOwnerId) {
        if (targetId == null || targetId.length() != 24
                || targetOwnerId == null || targetOwnerId.isEmpty()) {
            return false;
        }
        String token = AccessTokenUtils.GetAccessToken(context);
        if (token == null || token.isEmpty()) {
            return false;
        }
        String currentUserId = AccessTokenUtils.GetMongoDBIDFromToken(token);
        return currentUserId != null && !targetOwnerId.equals(currentUserId);
    }

    public static void showReportDialog(@NonNull Activity activity,
                                        @ContentType @NonNull String contentType,
                                        @NonNull String targetId) {
        showReportDialog(activity, null, contentType, targetId);
    }

    public static void showReportDialog(@NonNull Activity activity,
                                        @Nullable View snackbarAnchor,
                                        @ContentType @NonNull String contentType,
                                        @NonNull String targetId) {
        if (targetId.length() != 24) {
            return;
        }

        View dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_report, null);
        TextInputLayout reasonLayout = dialogView.findViewById(R.id.reason_text_field);
        AutoCompleteTextView reasonEditText = dialogView.findViewById(R.id.reason_edittext);
        TextInputLayout detailsLayout = dialogView.findViewById(R.id.details_text_field);
        EditText detailsEditText = dialogView.findViewById(R.id.details_edittext);

        String[] reasonValues = activity.getResources().getStringArray(R.array.report_reason_values);
        String[] reasonStrings = activity.getResources().getStringArray(R.array.report_reason_strings);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(activity, R.layout.dropdown_item, reasonStrings);
        reasonEditText.setAdapter(adapter);

        final int[] selectedIndex = {0};
        reasonEditText.setText(reasonStrings[0], false);

        reasonEditText.setOnItemClickListener((parent, view, position, id) -> {
            selectedIndex[0] = position;
            reasonLayout.setErrorEnabled(false);

            boolean isOther = "other".equals(reasonValues[position]);
            detailsLayout.setVisibility(isOther ? View.VISIBLE : View.GONE);
            if (!isOther) {
                detailsLayout.setErrorEnabled(false);
            }
        });

        detailsEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                detailsLayout.setErrorEnabled(false);
            }
        });

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.dialog_report_title)
                .setIcon(R.drawable.flag)
                .setView(dialogView)
                .setPositiveButton(R.string.action_report, null)
                .setNegativeButton(R.string.action_cancel, (d, which) -> d.cancel())
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String reason = reasonValues[selectedIndex[0]];
            String details = "";

            if ("other".equals(reason)) {
                details = detailsEditText.getText() != null
                        ? detailsEditText.getText().toString().trim()
                        : "";
                if (details.isEmpty()) {
                    detailsLayout.setErrorEnabled(true);
                    detailsLayout.setError(activity.getString(R.string.error_report_details_required));
                    return;
                }
            }

            dialog.dismiss();
            sendReport(activity, snackbarAnchor, contentType, targetId, reason, details);
        }));

        dialog.show();
    }

    private static void sendReport(@NonNull Activity activity,
                                   @Nullable View snackbarAnchor,
                                   @ContentType @NonNull String contentType,
                                   @NonNull String targetId,
                                   @NonNull String reason,
                                   @NonNull String details) {
        String token = AccessTokenUtils.GetAccessToken(activity);
        if (token == null || token.isEmpty()) {
            showSnackbar(activity, snackbarAnchor, activity.getString(R.string.error_authentication_error), Snackbar.LENGTH_SHORT);
            return;
        }

        HashMap<String, Object> bodyMap = new HashMap<>(4);
        bodyMap.put("target_type", contentType);
        bodyMap.put("target_id", targetId);
        bodyMap.put("reason", reason);
        bodyMap.put("details", details);

        String json;
        try {
            json = StaticData.getMapper().writeValueAsString(bodyMap);
        } catch (JsonProcessingException e) {
            showSnackbar(activity, snackbarAnchor, activity.getString(R.string.error_generic_server), Snackbar.LENGTH_SHORT);
            return;
        }

        RequestBody requestBody = RequestBody.create(json, MediaType.parse("application/json; charset=utf-8"));
        Request request = new Request.Builder()
                .url(SharedUtils.GetServer(activity) + "/api/reports")
                .header("authorization", "Bearer " + token)
                .post(requestBody)
                .build();

        StaticData.getClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    showSnackbar(activity, snackbarAnchor, activity.getString(R.string.error_generic_server), Snackbar.LENGTH_SHORT);
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                int code = response.code();
                String serverError = null;

                try (ResponseBody body = response.body()) {
                    if (body != null && code != 200 && code != 401 && code != 403) {
                        String raw = body.string();
                        if (!raw.isEmpty()) {
                            JsonNode root = StaticData.getMapper().readTree(raw);
                            if (root.hasNonNull("error")) {
                                serverError = root.get("error").asText();
                            }
                        }
                    }
                } catch (Exception ignored) {
                }

                final String finalServerError = serverError;

                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;

                    if (code == 200) {
                        showSnackbar(activity, snackbarAnchor, activity.getString(R.string.report_sent_success), Snackbar.LENGTH_SHORT);
                    } else if (code == 400) {
                        String msg = (finalServerError != null && !finalServerError.isEmpty())
                                ? finalServerError
                                : activity.getString(R.string.error_report_invalid);
                        showSnackbar(activity, snackbarAnchor, msg, Snackbar.LENGTH_SHORT);
                    } else if (code == 401 || code == 403) {
                        showSnackbar(activity, snackbarAnchor, activity.getString(R.string.error_authentication_error), Snackbar.LENGTH_SHORT);
                    } else if (code == 404) {
                        showSnackbar(activity, snackbarAnchor, activity.getString(R.string.error_report_not_found), Snackbar.LENGTH_SHORT);
                    } else if (code == 429) {
                        showSnackbar(activity, snackbarAnchor, activity.getString(R.string.error_report_rate_limit), Snackbar.LENGTH_LONG);
                    } else {
                        showSnackbar(activity, snackbarAnchor, activity.getString(R.string.error_generic_server), Snackbar.LENGTH_SHORT);
                    }
                });
            }
        });
    }

    private static void showSnackbar(@NonNull Activity activity,
                                     @Nullable View snackbarAnchor,
                                     @NonNull String message,
                                     int duration) {
        View anchor = snackbarAnchor != null ? snackbarAnchor : activity.findViewById(android.R.id.content);
        if (anchor != null) {
            Snackbar.make(anchor, message, duration).show();
        }
    }
}