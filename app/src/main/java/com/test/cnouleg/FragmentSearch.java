package com.test.cnouleg;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.test.cnouleg.api.Note;
import com.test.cnouleg.api.NoteSort;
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

public class FragmentSearch extends Fragment {
    public static final String TAG = FragmentSearch.class.getSimpleName();
    private static final String KEY_SORT = "search_sort";

    private FragmentActivity context;
    private RecyclerView recyclerView;
    private SearchHeaderAdapter headerAdapter;
    private SearchAdapter searchAdapter;
    private SwipeRefreshLayout refreshLayout;
    private LinearProgressIndicator progressIndicator;
    private FloatingActionButton createNote;
    private int lastProfilePicRevision;

    private final AtomicInteger searchGeneration = new AtomicInteger(0);
    private SearchBarView.SearchParams currentParams =
            new SearchBarView.SearchParams("", 0, new String[0], "any", "any", NoteSort.DEFAULT);

    public FragmentSearch() {}

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        context = requireActivity();

        if (savedInstanceState != null) {
            NoteSort savedSort = NoteSort.parse(savedInstanceState.getString(KEY_SORT));
            currentParams = new SearchBarView.SearchParams("", 0, new String[0], "any", "any", savedSort);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_SORT, currentParams.sort.getApiValue());
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_search, container, false);

        recyclerView = view.findViewById(R.id.recyclerView);
        recyclerView.setId(GetTag()); // Mantiene la compatibilità con liftOnScrollTargetViewId di ActivityMain
        refreshLayout = view.findViewById(R.id.refreshLayout);
        progressIndicator = view.findViewById(R.id.searchProgressIndicator);

        int primaryColor = MaterialColors.getColor(
                refreshLayout,
                androidx.appcompat.R.attr.colorPrimary
        );
        int surfaceContainerHigh = MaterialColors.getColor(
                refreshLayout,
                com.google.android.material.R.attr.colorSurfaceContainerHigh
        );

        refreshLayout.setColorSchemeColors(primaryColor);
        refreshLayout.setProgressBackgroundColorSchemeColor(surfaceContainerHigh);

        createNote = view.findViewById(R.id.create_note_fab);
        createNote.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), ActivityNoteUploadSelection.class)));

        createNote.setVisibility(AccessTokenUtils.GetAccessToken(context) != null ? View.VISIBLE : View.GONE);

        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Il pull-to-refresh mantiene la query, i filtri e l'ordinamento attuali
        refreshLayout.setOnRefreshListener(() -> beginSearch(currentParams, true, false));

        int spanCount = getResources().getInteger(R.integer.note_grid_span_count);
        StaggeredGridLayoutManager layoutManager =
                new StaggeredGridLayoutManager(spanCount, StaggeredGridLayoutManager.VERTICAL);
        layoutManager.setGapStrategy(StaggeredGridLayoutManager.GAP_HANDLING_NONE);
        recyclerView.setLayoutManager(layoutManager);

        refreshLayout.setOnChildScrollUpCallback((parent, child) -> recyclerView.canScrollVertically(-1));

        headerAdapter = new SearchHeaderAdapter(currentParams.sort, params -> {
            boolean sortChanged = params.sort != currentParams.sort;
            currentParams = params;
            headerAdapter.setSort(params.sort);
            beginSearch(params, false, sortChanged);
        });

        searchAdapter = new SearchAdapter(context);

        recyclerView.setAdapter(new ConcatAdapter(headerAdapter, searchAdapter));

        // Primo caricamento (già con l'ordine ripristinato)
        beginSearch(currentParams, false, false);

        lastProfilePicRevision = SharedUtils.getProfilePicRevision();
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
    public void onStart() {
        super.onStart();
        createNote.setVisibility(AccessTokenUtils.GetAccessToken(context) != null ? View.VISIBLE : View.GONE);
    }

    public void beginSearch(@NonNull SearchBarView.SearchParams params, boolean fromSwipeRefresh) {
        beginSearch(params, fromSwipeRefresh, false);
    }

    public void beginSearch(@NonNull SearchBarView.SearchParams params,
                            boolean fromSwipeRefresh,
                            boolean scrollToTop) {
        final int requestId = searchGeneration.incrementAndGet();

        if (!fromSwipeRefresh && progressIndicator != null) {
            progressIndicator.setVisibility(View.VISIBLE);
        }

        new Thread(() -> {
            try {
                String utf8 = StandardCharsets.UTF_8.name();
                String srv = SharedUtils.GetServer(context);
                StringBuilder notesQuery = new StringBuilder(srv).append("/api/notes/?");

                if (params.text != null && !params.text.trim().isEmpty()) {
                    notesQuery.append("&text=").append(URLEncoder.encode(params.text.trim(), utf8));
                }
                if (params.rating > 0) {
                    notesQuery.append("&rating=").append(params.rating);
                }
                if (params.tags != null) {
                    for (String tag : params.tags) {
                        notesQuery.append("&tags[]=").append(URLEncoder.encode(tag, utf8));
                    }
                }
                if (params.subject != null && !"any".equals(params.subject)) {
                    notesQuery.append("&subject=").append(URLEncoder.encode(params.subject, utf8));
                }
                if (params.classLevel != null && !"any".equals(params.classLevel)) {
                    notesQuery.append("&school=").append(URLEncoder.encode(params.classLevel, utf8));
                }
                notesQuery.append(NoteSort.sortParam(params.sort));

                NotesResults notesResults = StaticData.getMapper()
                        .readValue(new URL(notesQuery.toString()), NotesResults.class);

                HashMap<String, Profile> authorMapping = new HashMap<>();

                if (notesResults.getNotes().length > 0) {
                    StringBuilder usersQuery = new StringBuilder(srv).append("/api/users/?");
                    for (Note note : notesResults.getNotes()) {
                        usersQuery.append("&include_id[]=")
                                .append(URLEncoder.encode(note.getAuthorID(), utf8));
                    }

                    ProfileResults authorResults = StaticData.getMapper()
                            .readValue(new URL(usersQuery.toString()), ProfileResults.class);
                    for (Profile author : authorResults.getUsers()) {
                        authorMapping.put(author.getId(), author);
                    }
                }

                context.runOnUiThread(() -> {
                    if (!isAdded() || requestId != searchGeneration.get()) return;

                    refreshLayout.setRefreshing(false);
                    progressIndicator.setVisibility(View.GONE);
                    searchAdapter.ReplaceNotes(Arrays.asList(notesResults.getNotes()), authorMapping);

                    if (scrollToTop) {
                        recyclerView.post(() -> {
                            if (isAdded() && recyclerView.getLayoutManager() instanceof StaggeredGridLayoutManager) {
                                ((StaggeredGridLayoutManager) recyclerView.getLayoutManager())
                                        .scrollToPositionWithOffset(0, 0);
                            }
                        });
                    }
                });
            } catch (IOException e) {
                context.runOnUiThread(() -> {
                    if (!isAdded() || requestId != searchGeneration.get()) return;

                    refreshLayout.setRefreshing(false);
                    progressIndicator.setVisibility(View.GONE);
                });
            }
        }).start();
    }

    protected int GetTag() {
        return Math.abs(TAG.hashCode());
    }
}