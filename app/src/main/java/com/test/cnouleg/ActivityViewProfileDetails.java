package com.test.cnouleg;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.MenuProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.test.cnouleg.api.Profile;
import com.test.cnouleg.utils.ReportUtils;
import com.test.cnouleg.utils.SharedUtils;

import java.util.List;

public class ActivityViewProfileDetails extends AppCompatActivity {
    private static final int MENU_SHARE_ID = 1001;

    String profileId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this, SystemBarStyle.auto(0, 0), SystemBarStyle.auto(0, 0));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_view_profile_details);

        AppBarLayout appBarLayout = findViewById(R.id.appBarLayout);
        MaterialToolbar toolbar = findViewById(R.id.topAppBar);
        View container = findViewById(R.id.container);

        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        ViewCompat.setOnApplyWindowInsetsListener(container, (v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );

            // Protegge freccia indietro, titolo espanso e titolo collassato dal notch in landscape
            appBarLayout.setPadding(bars.left, 0, bars.right, 0);

            // Applica i margini di sicurezza al fragment ospitato
            v.setPadding(bars.left, 0, bars.right, bars.bottom);
            return insets;
        });

        Intent intent = getIntent();
        Bundle extras = intent.getExtras() != null ? new Bundle(intent.getExtras()) : new Bundle();
        if (savedInstanceState != null) {
            extras.putAll(savedInstanceState);
        }

        if (!extras.containsKey("profile") && !extras.containsKey("profileID")) {
            Uri data = intent.getData();
            if (data == null) {
                throw new IllegalArgumentException("Must provide either a Profile through extras or an ID through data.");
            }

            List<String> linkParts = data.getPathSegments();
            String linkId = linkParts.isEmpty() ? "" : linkParts.get(linkParts.size() - 1);

            if (linkId.length() != 24) {
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.error_invalid_url)
                        .setMessage(R.string.error_invalid_user)
                        .setIcon(R.drawable.format_link_24px)
                        .setPositiveButton(android.R.string.ok, (d, w) -> d.dismiss())
                        .setOnDismissListener(d -> finish())
                        .show();
                return;
            }

            extras.putString("profileID", linkId);
        }

        profileId = extras.getString("profileID");
        if ((profileId == null || profileId.isEmpty()) && extras.containsKey("profile")) {
            Profile profile = SharedUtils.GetParcelable(extras, "profile", Profile.class);
            if (profile != null) {
                profileId = profile.getId();
                extras.putString("profileID", profileId);
            }
        }

        if (savedInstanceState == null) {
            FragmentProfile profileFragment = new FragmentProfile();
            profileFragment.setArguments(extras);

            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.container, profileFragment)
                    .commitNow();
        }

        setupToolbarMenu();
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    private void setupToolbarMenu() {
        addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.menu_profile, menu);
            }

            @Override
            public void onPrepareMenu(@NonNull Menu menu) {
                MenuItem reportItem = menu.findItem(R.id.action_report);
                if (reportItem != null) {
                    reportItem.setVisible(ReportUtils.canReport(
                            ActivityViewProfileDetails.this,
                            profileId,
                            profileId
                    ));
                }
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                int id = menuItem.getItemId();
                if (id == R.id.action_share) {
                    shareUserUrl();
                    return true;
                } else if (id == R.id.action_report) {

                    ReportUtils.showReportDialog(
                            ActivityViewProfileDetails.this,
                            ReportUtils.TYPE_USER,
                            profileId
                    );

                    return true;
                }
                return false;
            }
        });
    }

    private void shareUserUrl() {
        if (profileId == null || profileId.isEmpty()) return;

        String userUrl = "https://cnouleg.web.app/user/" + profileId;
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_TEXT, userUrl);

        startActivity(Intent.createChooser(shareIntent, getString(R.string.intent_share_user)));
    }
}