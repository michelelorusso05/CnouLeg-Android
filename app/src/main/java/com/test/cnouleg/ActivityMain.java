package com.test.cnouleg;

import android.os.Bundle;
import android.view.Menu;
import android.view.ViewGroup;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.navigation.NavigationBarView;
import com.google.android.material.navigationrail.NavigationRailView;

public class ActivityMain extends AppCompatActivity {
    AppBarLayout appBarLayout;
    Toolbar toolbar;
    ViewPager2 viewPager;
    NavigationBarView bottomNavigation;

    ViewPager2.OnPageChangeCallback changeCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen splashScreen = SplashScreen.installSplashScreen(this);
        DynamicColors.applyToActivityIfAvailable(this);
        EdgeToEdge.enable(this, SystemBarStyle.auto(0, 0), SystemBarStyle.auto(0, 0));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        appBarLayout = findViewById(R.id.appBarlayout);
        toolbar = findViewById(R.id.home_toolbar);
        viewPager = findViewById(R.id.viewPager);
        bottomNavigation = findViewById(R.id.navigation);

        setSupportActionBar(toolbar);

        ViewCompat.setOnApplyWindowInsetsListener(toolbar, (v, insets) -> {
            Insets i = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            params.setMargins(i.left, 0, i.right, 0);
            v.setLayoutParams(params);
            return insets;
        });

        ViewCompat.setOnApplyWindowInsetsListener(viewPager, (v, insets) -> {
            Insets i = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            int bottomBarHeight = (bottomNavigation instanceof NavigationRailView) ? 0 : bottomNavigation.getHeight();

            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            params.setMargins(i.left, 0, i.right, bottomBarHeight);
            v.setLayoutParams(params);
            return insets;
        });

        bottomNavigation.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if ((bottom - top) != (oldBottom - oldTop)) {
                ViewCompat.requestApplyInsets(viewPager);
            }
        });

        viewPager.setAdapter(new MainActivityFragmentAdapter(this));
        viewPager.setOffscreenPageLimit(1);
        appBarLayout.setLiftOnScroll(true);

        bottomNavigation.setOnItemSelectedListener((menuItem) -> {
            if (menuItem.getItemId() == R.id.section_search)
                viewPager.setCurrentItem(0);
            else if (menuItem.getItemId() == R.id.section_profile)
                viewPager.setCurrentItem(1);
            else
                throw new IllegalStateException("No such menu was implemented");

            return true;
        });

        changeCallback = new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                Menu menu = bottomNavigation.getMenu();
                switch (position) {
                    case 0: {
                        menu.findItem(R.id.section_search).setChecked(true);

                        RecyclerView recyclerView = findViewById(GetRecyclerViewTag(FragmentSearch.TAG));
                        if (recyclerView != null)
                            appBarLayout.setLifted(recyclerView.computeVerticalScrollOffset() > 0);

                        appBarLayout.setLiftOnScrollTargetViewId(GetRecyclerViewTag(FragmentSearch.TAG));
                        break;
                    }
                    case 1: {
                        menu.findItem(R.id.section_profile).setChecked(true);

                        RecyclerView recyclerView = findViewById(GetRecyclerViewTag(FragmentProfile.TAG));
                        if (recyclerView != null)
                            appBarLayout.setLifted(recyclerView.computeVerticalScrollOffset() > 0);

                        appBarLayout.setLiftOnScrollTargetViewId(GetRecyclerViewTag(FragmentProfile.TAG));
                        break;
                    }
                }
            }
        };

        viewPager.registerOnPageChangeCallback(changeCallback);
    }

    private int GetRecyclerViewTag(String tag) {
        return Math.abs(tag.hashCode());
    }
}