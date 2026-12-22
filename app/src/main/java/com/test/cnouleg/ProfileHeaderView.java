package com.test.cnouleg;

import android.content.Context;
import android.content.Intent;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.content.res.AppCompatResources;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textview.MaterialTextView;
import com.test.cnouleg.api.Profile;
import com.test.cnouleg.utils.AccessTokenUtils;
import com.test.cnouleg.utils.SharedUtils;

public class ProfileHeaderView extends LinearLayout {

    private final View infoCard;
    private final View loginControlsCard;
    private final MaterialTextView authorName;
    private final MaterialTextView bio;
    private final MaterialTextView birthdate;
    private final MaterialTextView studyingAt;
    private final MaterialTextView notesLabel;
    private final ShapeableImageView authorProfilePic;
    private final MaterialButton editProfile;
    private final MaterialButton logout;
    private final Chip roleChip;

    @Nullable
    private Runnable onLogoutListener;

    public ProfileHeaderView(Context context) {
        this(context, null);
    }

    public ProfileHeaderView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        LayoutInflater.from(context).inflate(R.layout.view_profile_header, this, true);

        infoCard = findViewById(R.id.infoCard);
        loginControlsCard = findViewById(R.id.accountFormsCard);
        authorName = findViewById(R.id.card_author);
        authorProfilePic = findViewById(R.id.profile_pic);
        bio = findViewById(R.id.profile_bio);
        birthdate = findViewById(R.id.profile_birthdate);
        studyingAt = findViewById(R.id.profile_studying);
        editProfile = findViewById(R.id.edit_profile_button);
        notesLabel = findViewById(R.id.notesLabel);
        logout = findViewById(R.id.logout_button);
        roleChip = findViewById(R.id.roleChip);

        MaterialButton loginButton = findViewById(R.id.loginButton);
        MaterialButton registrationButton = findViewById(R.id.registrationButton);

        loginButton.setOnClickListener(v -> {
            Intent i = new Intent(context, ActivityLogin.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY);
            context.startActivity(i);
        });

        registrationButton.setOnClickListener(v -> {
            Intent i = new Intent(context, ActivityRegistration.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY);
            context.startActivity(i);
        });

        logout.setOnClickListener(v -> {
            AlertDialog dialog = new MaterialAlertDialogBuilder(v.getContext())
                    .setTitle(R.string.action_logout)
                    .setMessage(R.string.dialog_logout_desc)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.dialog_logout_confirm, (d, which) -> {
                        AccessTokenUtils.SaveToken(context, null);
                        Snackbar.make(ProfileHeaderView.this, R.string.logout_successful, Snackbar.LENGTH_SHORT).show();
                        if (onLogoutListener != null) {
                            onLogoutListener.run();
                        } else {
                            showGuestState();
                        }
                    })
                    .show();

            Button positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (positiveButton != null) {
                int errorColor = MaterialColors.getColor(
                        positiveButton,
                        androidx.appcompat.R.attr.colorError
                );
                positiveButton.setTextColor(errorColor);
            }
        });
    }

    public void setOnLogoutListener(@Nullable Runnable onLogoutListener) {
        this.onLogoutListener = onLogoutListener;
    }

    public void showGuestState() {
        infoCard.setVisibility(GONE);
        loginControlsCard.setVisibility(VISIBLE);
        notesLabel.setVisibility(GONE);
        logout.setVisibility(GONE);
        authorProfilePic.setImageResource(R.drawable.account_circle_24px);
        authorName.setText(R.string.account_guest_name);
        roleChip.setVisibility(GONE);
    }

    public void showLoadingState() {
        infoCard.setVisibility(GONE);
        loginControlsCard.setVisibility(GONE);
        notesLabel.setVisibility(GONE);
        logout.setVisibility(GONE);
        roleChip.setVisibility(GONE);
    }

    public void applyProfile(@NonNull Profile profile, boolean isSelf) {
        Context context = getContext();

        infoCard.setVisibility(VISIBLE);
        loginControlsCard.setVisibility(GONE);
        notesLabel.setVisibility(VISIBLE);
        logout.setVisibility(isSelf ? VISIBLE : GONE);

        authorName.setText(profile.getUsername());

        if (profile.getProfilePicURL() != null && !profile.getProfilePicURL().isEmpty()) {
            SharedUtils.loadProfilePic(context, authorProfilePic, profile.getProfilePicURL());
        } else {
            authorProfilePic.setImageResource(R.drawable.account_circle_24px);
        }

        if (profile.getBio() == null || profile.getBio().isEmpty()) {
            bio.setText(R.string.bio_not_set);
        } else {
            bio.setText(profile.getBio());
        }

        birthdate.setText(context.getString(
                R.string.profile_birthday,
                SharedUtils.FormatDateLocale(context, profile.getBirthdate())
        ));

        String role = profile.getRole();
        if (role == null || role.isEmpty() || "other".equals(role)) {
            studyingAt.setVisibility(GONE);
        } else {
            studyingAt.setVisibility(VISIBLE);
            boolean hasSchool = profile.getSchool() != null && !profile.getSchool().isEmpty();
            boolean hasSubject = profile.getSubject() != null && !profile.getSubject().isEmpty();

            if ("student".equals(role)) {
                if (hasSchool && hasSubject) {
                    studyingAt.setText(context.getString(R.string.profile_studies, profile.getSubject(), profile.getSchool()));
                } else if (hasSchool) {
                    studyingAt.setText(context.getString(R.string.profile_studies_alt, profile.getSchool()));
                } else {
                    studyingAt.setText(R.string.profile_student);
                }
            } else if ("teacher".equals(role)) {
                if (hasSchool && hasSubject) {
                    studyingAt.setText(context.getString(R.string.profile_teaches, profile.getSubject(), profile.getSchool()));
                } else if (hasSchool) {
                    studyingAt.setText(context.getString(R.string.profile_teaches_alt, profile.getSchool()));
                } else {
                    studyingAt.setText(R.string.profile_teacher);
                }
            }
        }

        if (isSelf) {
            editProfile.setVisibility(VISIBLE);
            editProfile.setOnClickListener(v -> {
                Intent i = new Intent(context, ActivityEditProfileDetails.class);
                i.putExtra("profileInfo", profile);
                context.startActivity(i);
            });
        } else {
            editProfile.setVisibility(GONE);
        }

        switch (profile.getStaffRole()) {
            case "moderator":
                roleChip.setVisibility(VISIBLE);
                roleChip.setText(R.string.role_staff_mod);
                roleChip.setChipIcon(AppCompatResources.getDrawable(context, R.drawable.gavel));
                break;
            case "admin":
                roleChip.setVisibility(VISIBLE);
                roleChip.setText(R.string.role_staff_admin);
                roleChip.setChipIcon(AppCompatResources.getDrawable(context, R.drawable.shield_person));
                break;
            default:
                roleChip.setVisibility(GONE);
        }
    }
}