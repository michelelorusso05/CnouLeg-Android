package com.test.cnouleg;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.test.cnouleg.api.NotesResults;
import com.test.cnouleg.api.Profile;
import com.test.cnouleg.api.ProfileResults;
import com.test.cnouleg.utils.AccessTokenUtils;
import com.test.cnouleg.utils.SharedUtils;

import java.io.IOException;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class FragmentProfile extends Fragment {
    public static final String TAG = FragmentProfile.class.getSimpleName();

    private FragmentActivity context;
    private RecyclerView recyclerView;
    private LinearProgressIndicator progressIndicator;
    private ProfileHeaderAdapter headerAdapter;
    private SearchAdapter searchAdapter;

    private Profile loadedProfile;
    private String loadedProfileId;
    private final AtomicInteger loadGeneration = new AtomicInteger(0);
    private int lastProfilePicRevision;

    public FragmentProfile() {}

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        context = requireActivity();

        Bundle source = savedInstanceState != null ? savedInstanceState : getArguments();
        if (source != null) {
            loadedProfile = SharedUtils.GetParcelable(source, "profile", Profile.class);
            loadedProfileId = source.getString("profileID", null);
        }
    }

    @Override
    public void onResume() {
        super.onResume();

        int currentRevision = SharedUtils.getProfilePicRevision();
        if (currentRevision != lastProfilePicRevision) {
            lastProfilePicRevision = currentRevision;
            if (searchAdapter != null) {
                searchAdapter.refreshProfilePics();
            }
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (loadedProfile != null) {
            outState.putParcelable("profile", loadedProfile);
        }
        outState.putString("profileID", loadedProfileId);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_profile_wrapper, container, false);

        recyclerView = view.findViewById(R.id.recyclerView);
        recyclerView.setId(GetTag()); // Per liftOnScrollTargetViewId in ActivityMain
        int spanCount = getResources().getInteger(R.integer.note_grid_span_count);
        StaggeredGridLayoutManager layoutManager =
                new StaggeredGridLayoutManager(spanCount, StaggeredGridLayoutManager.VERTICAL);
        layoutManager.setGapStrategy(StaggeredGridLayoutManager.GAP_HANDLING_NONE);
        recyclerView.setLayoutManager(layoutManager);

        progressIndicator = view.findViewById(R.id.profileProgressIndicator);

        headerAdapter = new ProfileHeaderAdapter();
        headerAdapter.setOnLogoutListener(this::onUserLoggedOut);
        searchAdapter = new SearchAdapter(context);

        recyclerView.setAdapter(new ConcatAdapter(headerAdapter, searchAdapter));

        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        lastProfilePicRevision = SharedUtils.getProfilePicRevision();
    }

    @Override
    public void onStart() {
        super.onStart();
        loadProfileAndNotes();
    }

    private void loadProfileAndNotes() {
        final String targetId;
        final boolean isSelf;

        if (loadedProfile != null) {
            targetId = loadedProfile.getId();
            isSelf = false;
            headerAdapter.setProfile(loadedProfile, false);
        } else if (loadedProfileId != null) {
            targetId = loadedProfileId;
            isSelf = false;
        } else {
            String token = AccessTokenUtils.GetAccessToken(context);
            if (token == null || token.isEmpty()) {
                headerAdapter.showGuest();
                searchAdapter.ClearNotes();
                if (progressIndicator != null) progressIndicator.setVisibility(View.GONE);
                return;
            }
            targetId = AccessTokenUtils.GetMongoDBIDFromToken(token);
            isSelf = true;
        }

        searchAdapter.setAllowEdit(isSelf);

        final int requestId = loadGeneration.incrementAndGet();
        if (progressIndicator != null) {
            progressIndicator.setVisibility(View.VISIBLE);
        }

        new Thread(() -> {
            try {
                String utf8 = StandardCharsets.UTF_8.name();
                String encodedId = URLEncoder.encode(targetId, utf8);
                String srv = SharedUtils.GetServer(context);

                // 1. Recupera il profilo solo se non era già stato passato via Parcelable
                Profile profileToUse = loadedProfile;
                if (profileToUse == null) {
                    ProfileResults userResults = StaticData.getMapper().readValue(
                            new URL(srv + "/api/users/?include_id[]=" + encodedId),
                            ProfileResults.class
                    );
                    if (userResults.getUsers().length == 0 || userResults.getUsers()[0] == null) {
                        throw new IOException("Utente non trovato o token non valido");
                    }
                    profileToUse = userResults.getUsers()[0];
                }

                // 2. Recupera le note pubblicate dall'utente
                NotesResults notesResults = StaticData.getMapper().readValue(
                        new URL(srv + "/api/notes/?user_id=" + encodedId),
                        NotesResults.class
                );

                HashMap<String, Profile> authorMapping = new HashMap<>(1);
                authorMapping.put(profileToUse.getId(), profileToUse);

                final Profile finalProfile = profileToUse;
                context.runOnUiThread(() -> {
                    if (!isAdded() || requestId != loadGeneration.get()) return;

                    if (progressIndicator != null) progressIndicator.setVisibility(View.GONE);
                    headerAdapter.setProfile(finalProfile, isSelf);
                    searchAdapter.ReplaceNotes(Arrays.asList(notesResults.getNotes()), authorMapping);
                });

            } catch (IOException e) {
                context.runOnUiThread(() -> {
                    if (!isAdded() || requestId != loadGeneration.get()) return;

                    if (progressIndicator != null) progressIndicator.setVisibility(View.GONE);

                    if (loadedProfileId != null) {
                        new MaterialAlertDialogBuilder(context)
                                .setTitle(R.string.error_invalid_url)
                                .setMessage(R.string.error_invalid_user)
                                .setPositiveButton(android.R.string.ok, (d, w) -> d.dismiss())
                                .setOnDismissListener(d -> context.finish())
                                .show();
                    }
                });
            }
        }).start();
    }
    private void onUserLoggedOut() {
        loadGeneration.incrementAndGet();
        if (progressIndicator != null) {
            progressIndicator.setVisibility(View.GONE);
        }
        headerAdapter.showGuest();
        searchAdapter.setAllowEdit(false);
        searchAdapter.ClearNotes();
    }


    protected int GetTag() {
        return Math.abs(TAG.hashCode());
    }
}