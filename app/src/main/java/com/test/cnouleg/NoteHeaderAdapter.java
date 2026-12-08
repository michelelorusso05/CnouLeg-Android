package com.test.cnouleg;

import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

public class NoteHeaderAdapter extends RecyclerView.Adapter<NoteHeaderAdapter.ViewHolder> {

    private final NoteReaderView readerView;

    public NoteHeaderAdapter(@NonNull NoteReaderView readerView) {
        this.readerView = readerView;
        this.readerView.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(readerView);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        // Il contenuto è già costruito e mantenuto in memoria dentro NoteReaderView
    }

    @Override
    public int getItemCount() {
        return 1;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        ViewHolder(@NonNull NoteReaderView itemView) {
            super(itemView);
        }
    }
}