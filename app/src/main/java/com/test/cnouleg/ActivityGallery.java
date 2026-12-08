package com.test.cnouleg;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.viewpager2.widget.ViewPager2;

public class ActivityGallery extends FullscreenActivity {

    private String[] contents;
    private String noteID;
    private ViewPager2 pager;

    private final ViewPager2.OnPageChangeCallback pageChangeCallback = new ViewPager2.OnPageChangeCallback() {
        @Override
        public void onPageSelected(int position) {
            updatePageTitle(position);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Bundle state = savedInstanceState != null ? savedInstanceState : getIntent().getExtras();
        if (state == null) {
            finish();
            return;
        }

        noteID = state.getString("noteID");
        contents = state.getStringArray("content");
        if (contents == null || contents.length == 0) {
            finish();
            return;
        }

        int page = Math.max(0, Math.min(state.getInt("page", 0), contents.length - 1));

        pager = findViewById(R.id.pager);
        pager.setSaveEnabled(false);
        pager.setAdapter(new GalleryPagesAdapter(this, noteID, contents, () -> onTouch.accept(null)));
        pager.setCurrentItem(page, false);
        pager.setOffscreenPageLimit(1);
        pager.registerOnPageChangeCallback(pageChangeCallback);

        updatePageTitle(page);
    }

    private void updatePageTitle(int position) {
        if (getSupportActionBar() != null && contents != null && contents.length > 0) {
            getSupportActionBar().setTitle((position + 1) + " / " + contents.length);
        }
    }

    @Override
    protected int getLayout() {
        return R.layout.activity_gallery;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("noteID", noteID);
        outState.putStringArray("content", contents);
        if (pager != null) {
            outState.putInt("page", pager.getCurrentItem());
        }
    }

    @Override
    protected void onDestroy() {
        if (pager != null) {
            pager.unregisterOnPageChangeCallback(pageChangeCallback);
        }
        super.onDestroy();
    }
}