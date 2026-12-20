package com.test.cnouleg;

import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import com.test.cnouleg.api.NoteSort;

public class SearchHeaderAdapter extends RecyclerView.Adapter<SearchHeaderAdapter.ViewHolder> {

    private final SearchBarView.OnSearchListener listener;
    @NonNull
    private NoteSort currentSort;

    public SearchHeaderAdapter(@NonNull NoteSort initialSort,
                               @NonNull SearchBarView.OnSearchListener listener) {
        this.currentSort = initialSort;
        this.listener = listener;
    }

    public void setSort(@NonNull NoteSort sort) {
        this.currentSort = sort;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        SearchBarView view = new SearchBarView(parent.getContext());
        view.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        view.setOnSearchListener(listener);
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
        ((SearchBarView) holder.itemView).setSort(currentSort);
    }

    @Override
    public int getItemCount() {
        return 1;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        ViewHolder(@NonNull View itemView) {
            super(itemView);
        }
    }
}