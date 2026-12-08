package com.test.cnouleg;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

import com.test.cnouleg.utils.SharedUtils;

import java.util.ArrayList;

public class ActivityVideo extends FullscreenActivity {

    private String noteID;
    private String[] contents;
    private ExoPlayer player;
    private PlayerView playerView;
    private int position;
    private long elapsedVideoMs;

    private final Player.Listener playerListener = new Player.Listener() {
        @Override
        public void onMediaItemTransition(@Nullable MediaItem mediaItem, int reason) {
            if (player != null) {
                updateVideoTitle(player.getCurrentMediaItemIndex());
            }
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
        contents = state.getStringArray("contents");
        if (contents == null || contents.length == 0) {
            finish();
            return;
        }

        position = Math.max(0, Math.min(state.getInt("startVideo", 0), contents.length - 1));
        elapsedVideoMs = Math.max(0L, state.getLong("elapsedVideoMs", 0L));

        playerView = findViewById(R.id.playerView);
        updateVideoTitle(position);
    }

    @OptIn(markerClass = UnstableApi.class)
    @Override
    protected void onStart() {
        super.onStart();
        if (player != null || contents == null || contents.length == 0) {
            return;
        }

        player = new ExoPlayer.Builder(this).build();
        player.addListener(playerListener);
        playerView.setPlayer(player);

        playerView.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener) visibility ->
                onTouch.accept(visibility != View.VISIBLE));

        ArrayList<MediaItem> mediaItems = new ArrayList<>(contents.length);
        for (String content : contents) {
            mediaItems.add(MediaItem.fromUri(SharedUtils.GetServer(this) + "/content/" + noteID + "/" + content));
        }

        player.setRepeatMode(Player.REPEAT_MODE_OFF);
        player.setPauseAtEndOfMediaItems(true);
        player.setMediaItems(mediaItems, position, elapsedVideoMs);
        player.prepare();
        player.play();

        playerView.hideController();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (player == null) return;

        position = player.getCurrentMediaItemIndex();
        elapsedVideoMs = player.getContentPosition();

        player.removeListener(playerListener);
        if (playerView != null) {
            playerView.setPlayer(null);
        }
        player.release();
        player = null;
    }

    private void updateVideoTitle(int index) {
        if (getSupportActionBar() != null && contents != null) {
            if (contents.length > 1) {
                getSupportActionBar().setTitle((index + 1) + " / " + contents.length);
            } else {
                getSupportActionBar().setTitle("");
            }
        }
    }

    @Override
    protected int getLayout() {
        return R.layout.activity_video;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (player != null) {
            position = player.getCurrentMediaItemIndex();
            elapsedVideoMs = player.getContentPosition();
        }
        outState.putString("noteID", noteID);
        outState.putStringArray("contents", contents);
        outState.putInt("startVideo", position);
        outState.putLong("elapsedVideoMs", elapsedVideoMs);
    }
}