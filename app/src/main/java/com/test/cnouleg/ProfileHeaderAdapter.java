package com.test.cnouleg;

import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import com.test.cnouleg.api.Profile;

public class ProfileHeaderAdapter extends RecyclerView.Adapter<ProfileHeaderAdapter.ViewHolder> {

    private enum State { LOADING, GUEST, PROFILE }

    private State currentState = State.LOADING;
    @Nullable private Profile currentProfile;
    private boolean isSelf = false;
    @Nullable private Runnable onLogoutListener;

    public void setOnLogoutListener(@Nullable Runnable onLogoutListener) {
        this.onLogoutListener = onLogoutListener;
    }

    public void showGuest() {
        currentState = State.GUEST;
        currentProfile = null;
        isSelf = false;
        notifyItemChanged(0);
    }

    public void setProfile(@NonNull Profile profile, boolean isSelf) {
        currentState = State.PROFILE;
        currentProfile = profile;
        this.isSelf = isSelf;
        notifyItemChanged(0);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ProfileHeaderView view = new ProfileHeaderView(parent.getContext());
        view.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        view.setOnLogoutListener(onLogoutListener);
        return new ViewHolder(view);
    }

    @Override
    public void onViewAttachedToWindow(@NonNull ViewHolder holder) {
        super.onViewAttachedToWindow(holder);
        ViewGroup.LayoutParams lp = holder.itemView.getLayoutParams();
        if (lp instanceof StaggeredGridLayoutManager.LayoutParams) {
            ((StaggeredGridLayoutManager.LayoutParams) lp).setFullSpan(true);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.headerView.setOnLogoutListener(onLogoutListener);
        switch (currentState) {
            case GUEST:
                holder.headerView.showGuestState();
                break;
            case PROFILE:
                if (currentProfile != null) {
                    holder.headerView.applyProfile(currentProfile, isSelf);
                }
                break;
            case LOADING:
            default:
                holder.headerView.showLoadingState();
                break;
        }
    }

    @Override
    public int getItemCount() {
        return 1;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        final ProfileHeaderView headerView;

        ViewHolder(@NonNull ProfileHeaderView itemView) {
            super(itemView);
            this.headerView = itemView;
        }
    }
}