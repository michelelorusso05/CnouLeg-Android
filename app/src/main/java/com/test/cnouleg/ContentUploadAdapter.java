package com.test.cnouleg;

import android.content.Context;
import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.test.cnouleg.utils.AttachmentItem;
import com.test.cnouleg.utils.MarkdownAttachments;
import com.test.cnouleg.utils.SharedUtils;

import java.util.ArrayList;
import java.util.List;

public class ContentUploadAdapter extends RecyclerView.Adapter<ContentUploadAdapter.ViewHolder> {

    public interface Listener {
        void onRemoveClicked(@NonNull AttachmentItem item);
        void onRestoreClicked(@NonNull AttachmentItem item);
        void onInsertClicked(@NonNull AttachmentItem item);
    }

    private final Context context;
    private final Runnable loadData;
    private final String contentType;
    private final int maxContents;
    private final Listener listener;

    private final ArrayList<AttachmentItem> items = new ArrayList<>();
    private boolean addEnabled = true;
    @Nullable
    private String noteId = null;

    public ContentUploadAdapter(@NonNull Context ctx,
                                @NonNull Runnable openContent,
                                @NonNull String content,
                                int max,
                                @NonNull Listener listener) {
        this.context = ctx;
        this.loadData = openContent;
        this.contentType = content;
        this.maxContents = max;
        this.listener = listener;
    }

    public void setNoteId(@Nullable String noteId) {
        this.noteId = noteId;
    }

    public void setAddEnabled(boolean enabled) {
        if (this.addEnabled != enabled) {
            this.addEnabled = enabled;
            notifyDataSetChanged();
        }
    }

    public void setItems(@NonNull List<AttachmentItem> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    private int countActive() {
        int active = 0;
        for (AttachmentItem item : items) {
            if (!item.removed) active++;
        }
        return active;
    }

    private boolean showAddButton() {
        return countActive() < maxContents;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(LayoutInflater.from(context).inflate(R.layout.item_content, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Glide.with(context).clear(holder.preview);

        // Reset stato riusato dal ViewHolder
        holder.progressBar.setVisibility(View.GONE);
        holder.preview.setAlpha(1.0f);
        holder.name.setAlpha(1.0f);
        holder.name.setPaintFlags(holder.name.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
        holder.clickableLayout.setAlpha(1.0f);
        holder.clickableLayout.setEnabled(true);
        holder.preview.setScaleType(ImageView.ScaleType.FIT_CENTER);

        if (position == items.size()) {
            holder.preview.setImageResource(R.drawable.add_24px);
            holder.actionButton.setVisibility(View.GONE);
            holder.name.setText(R.string.action_add);

            holder.clickableLayout.setEnabled(addEnabled);
            holder.clickableLayout.setAlpha(addEnabled ? 1.0f : 0.4f);
            holder.clickableLayout.setContentDescription(context.getString(R.string.action_add));
            holder.clickableLayout.setOnClickListener(v -> {
                if (addEnabled) loadData.run();
            });
            return;
        }

        AttachmentItem item = items.get(position);
        holder.name.setText(item.fileName);

        if (!item.ready) {
            holder.preview.setImageResource(R.drawable.image_24px);
            holder.preview.setAlpha(0.35f);
            holder.progressBar.setVisibility(View.VISIBLE);
            holder.clickableLayout.setEnabled(false);
            holder.clickableLayout.setOnClickListener(null);

            holder.actionButton.setVisibility(View.VISIBLE);
            holder.actionButton.setIconResource(R.drawable.delete_24px);
            holder.actionButton.setContentDescription(context.getString(R.string.action_remove));
            holder.actionButton.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && pos < items.size()) {
                    listener.onRemoveClicked(items.get(pos));
                }
            });
            return;
        }

        switch (contentType) {
            case "image":
                holder.preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Object model = null;
                if (item.isServerItem && noteId != null && !noteId.isEmpty()) {
                    model = MarkdownAttachments.contentUrl(SharedUtils.GetServer(context), noteId, item.fileName);
                } else if (!item.isServerItem && item.sourceUri != null) {
                    model = item.sourceUri;
                }

                if (model != null) {
                    Glide.with(context)
                            .load(model)
                            .centerCrop()
                            .thumbnail(0.4f)
                            .placeholder(R.drawable.image_24px)
                            .error(R.drawable.image_24px)
                            .into(holder.preview);
                } else {
                    holder.preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    holder.preview.setImageResource(R.drawable.image_24px);
                }
                break;
            case "video":
                holder.preview.setImageResource(R.drawable.video_24px);
                break;
            case "document":
            default:
                holder.preview.setImageResource(R.drawable.document_24px);
                break;
        }

        if (item.removed) {
            holder.preview.setAlpha(0.35f);
            holder.name.setAlpha(0.5f);
            holder.name.setPaintFlags(holder.name.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);

            holder.clickableLayout.setEnabled(false);
            holder.clickableLayout.setOnClickListener(null);

            holder.actionButton.setVisibility(View.VISIBLE);
            holder.actionButton.setIconResource(R.drawable.undo_24px);
            holder.actionButton.setContentDescription(context.getString(R.string.action_restore));
            holder.actionButton.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && pos < items.size()) {
                    listener.onRestoreClicked(items.get(pos));
                }
            });
        } else {
            boolean canInsert = item.canInsertIntoText();
            holder.clickableLayout.setEnabled(canInsert);
            holder.clickableLayout.setContentDescription(
                    context.getString(R.string.action_insert_attachment_desc, item.fileName)
            );
            holder.clickableLayout.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && pos < items.size()) {
                    listener.onInsertClicked(items.get(pos));
                }
            });

            holder.actionButton.setVisibility(View.VISIBLE);
            holder.actionButton.setIconResource(R.drawable.delete_24px);
            holder.actionButton.setContentDescription(context.getString(R.string.action_remove));
            holder.actionButton.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && pos < items.size()) {
                    listener.onRemoveClicked(items.get(pos));
                }
            });
        }
    }

    @Override
    public int getItemCount() {
        return showAddButton() ? items.size() + 1 : items.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView name;
        final View clickableLayout;
        final ShapeableImageView preview;
        final CircularProgressIndicator progressBar;
        final MaterialButton actionButton;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            name = itemView.findViewById(R.id.contentName);
            preview = itemView.findViewById(R.id.preview);
            progressBar = itemView.findViewById(R.id.progressBar);
            actionButton = itemView.findViewById(R.id.actionButton);
            clickableLayout = itemView.findViewById(R.id.rowLayout);
        }
    }
}
