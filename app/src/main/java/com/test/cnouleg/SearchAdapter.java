package com.test.cnouleg;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.view.MenuItemCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import com.bumptech.glide.Glide;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textview.MaterialTextView;
import com.test.cnouleg.api.Note;
import com.test.cnouleg.api.Profile;
import com.test.cnouleg.api.ValuesTranslator;
import com.test.cnouleg.utils.AccessTokenUtils;
import com.test.cnouleg.utils.SharedUtils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class SearchAdapter extends RecyclerView.Adapter<SearchAdapter.NoteViewHolder> {

    private final Activity context;
    private final ArrayList<Note> notes = new ArrayList<>();
    private final HashMap<String, Profile> authorHashMap = new HashMap<>();
    private boolean allowEdit = false;

    @Nullable
    private RecyclerView attachedRecyclerView;

    public SearchAdapter(@NonNull Activity ctx) {
        this.context = ctx;
    }

    public void setAllowEdit(boolean allowEdit) {
        this.allowEdit = allowEdit;
    }

    @Override
    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        super.onAttachedToRecyclerView(recyclerView);
        this.attachedRecyclerView = recyclerView;
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        super.onDetachedFromRecyclerView(recyclerView);
        if (this.attachedRecyclerView == recyclerView) {
            this.attachedRecyclerView = null;
        }
    }

    private void invalidateStaggeredSpans() {
        if (attachedRecyclerView != null
                && attachedRecyclerView.getLayoutManager() instanceof StaggeredGridLayoutManager) {
            ((StaggeredGridLayoutManager) attachedRecyclerView.getLayoutManager()).invalidateSpanAssignments();
        }
    }

    @NonNull
    @Override
    public NoteViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_note, parent, false);
        NoteViewHolder holder = new NoteViewHolder(view);

        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;

            Note note = notes.get(pos);
            Profile author = authorHashMap.get(note.getAuthorID());

            Intent activity = new Intent(context, ActivityReader.class);
            activity.putExtra("note", note);
            activity.putExtra("author", author);
            context.startActivity(activity);
        });

        holder.editButton.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;

            showMaterialPopupMenu(v, notes.get(pos));
        });

        return holder;
    }

    private void showMaterialPopupMenu(@NonNull View anchor, @NonNull Note note) {
        PopupMenu popupMenu = new PopupMenu(context, anchor);
        popupMenu.getMenuInflater().inflate(R.menu.edit_note_menu, popupMenu.getMenu());
        popupMenu.setForceShowIcon(true);

        MenuItem deleteItem = popupMenu.getMenu().findItem(R.id.deleteNote);
        if (deleteItem != null) {
            int errorColor = MaterialColors.getColor(anchor, androidx.appcompat.R.attr.colorError);
            SpannableString coloredTitle = new SpannableString(deleteItem.getTitle());
            coloredTitle.setSpan(new ForegroundColorSpan(errorColor), 0, coloredTitle.length(), 0);
            deleteItem.setTitle(coloredTitle);
            MenuItemCompat.setIconTintList(deleteItem, ColorStateList.valueOf(errorColor));
        }

        popupMenu.setOnMenuItemClickListener(menuItem -> {
            int itemId = menuItem.getItemId();
            if (itemId == R.id.editNote) {
                editNote(note);
                return true;
            } else if (itemId == R.id.deleteNote) {
                confirmAndDeleteNote(note);
                return true;
            }
            return false;
        });

        popupMenu.show();
    }

    @Override
    public void onBindViewHolder(@NonNull NoteViewHolder holder, int position) {
        Note current = notes.get(position);
        Profile author = authorHashMap.get(current.getAuthorID());

        holder.title.setText(current.getTitle());
        holder.description.setText(current.getDescription());
        holder.classLevel.setText(ValuesTranslator.getTranslatedClassLevel(context, current.getClassLevel()));
        holder.subject.setText(ValuesTranslator.getTranslatedSubject(context, current.getSubject()));

        if (current.getAverageRating() == 0) {
            holder.ratings.setText("--");
        } else {
            holder.ratings.setText(String.format(Locale.getDefault(), "%.1f", current.getAverageRating()));
        }

        if (author != null) {
            holder.author.setText(author.getUsername());
            String server = SharedUtils.GetServer(context);

            if (author.getProfilePicURL() != null && !author.getProfilePicURL().isEmpty()) {
                SharedUtils.loadProfilePic(context, holder.picThumb, author.getProfilePicURL());
            } else {
                holder.picThumb.setImageResource(R.drawable.account_circle_24px);
            }
        } else {
            holder.author.setText("");
            holder.picThumb.setImageResource(R.drawable.account_circle_24px);
        }

        holder.editButton.setVisibility(allowEdit ? View.VISIBLE : View.GONE);
    }

    private static final String PAYLOAD_PROFILE_PIC = "status_profile_pic";

    public void refreshProfilePics() {
        int count = getItemCount();
        if (count > 0) {
            notifyItemRangeChanged(0, count, PAYLOAD_PROFILE_PIC);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull NoteViewHolder holder, int position, @NonNull List<Object> payloads) {
        if (payloads.isEmpty()) {
            onBindViewHolder(holder, position);
            return;
        }

        if (payloads.contains(PAYLOAD_PROFILE_PIC)) {
            Note current = notes.get(position);
            Profile author = authorHashMap.get(current.getAuthorID());
            if (author != null && author.getProfilePicURL() != null && !author.getProfilePicURL().isEmpty()) {
                SharedUtils.loadProfilePic(context, holder.picThumb, author.getProfilePicURL());
            } else {
                holder.picThumb.setImageResource(R.drawable.account_circle_24px);
            }
        }
    }

    @Override
    public int getItemCount() {
        return notes.size();
    }

    public void ReplaceNotes(@NonNull Collection<Note> newNotes, @NonNull HashMap<String, Profile> authors) {
        int oldSize = notes.size();
        int newSize = newNotes.size();
        int delta = newSize - oldSize;

        notes.clear();
        authorHashMap.clear();

        notes.addAll(newNotes);
        authorHashMap.putAll(authors);

        if (delta < 0) {
            notifyItemRangeRemoved(newSize, -delta);
            if (newSize > 0) {
                notifyItemRangeChanged(0, newSize);
            }
        } else if (delta == 0) {
            if (newSize > 0) {
                notifyItemRangeChanged(0, newSize);
            }
        } else {
            notifyItemRangeInserted(oldSize, delta);
            if (oldSize > 0) {
                notifyItemRangeChanged(0, oldSize);
            }
        }

        invalidateStaggeredSpans();
    }

    public void AddNotes(@NonNull Collection<Note> newNotes, @NonNull HashMap<String, Profile> authors) {
        int prevEnd = notes.size();
        notes.addAll(newNotes);
        authorHashMap.putAll(authors);
        notifyItemRangeInserted(prevEnd, newNotes.size());
    }

    public void ClearNotes() {
        int count = notes.size();
        if (count == 0) return;

        notes.clear();
        authorHashMap.clear();
        notifyItemRangeRemoved(0, count);
        invalidateStaggeredSpans();
    }

    private void editNote(@NonNull Note note) {
        Intent intent = new Intent(context, ActivityNoteEditor.class);
        intent.putExtra("id", note.getId());
        intent.putExtra("title", note.getTitle());
        intent.putExtra("description", note.getDescription());
        intent.putExtra("subject", note.getSubject());
        intent.putExtra("classLevel", note.getClassLevel());
        intent.putExtra("tags", note.getTags());
        intent.putExtra("markdown", note.getMarkdown());
        context.startActivity(intent);
    }

    private void confirmAndDeleteNote(@NonNull Note note) {
        new MaterialAlertDialogBuilder(context)
                .setTitle("Elimina appunto")
                .setMessage("Vuoi eliminare definitivamente \"" + note.getTitle() + "\"?")
                .setIcon(R.drawable.delete_24px)
                .setNegativeButton(R.string.action_cancel, (dialog, which) -> dialog.dismiss())
                .setPositiveButton("Elimina", (dialog, which) -> deleteNote(note))
                .show();
    }

    private void deleteNote(@NonNull Note note) {
        String token = AccessTokenUtils.GetAccessToken(context);
        String srv = SharedUtils.GetServer(context);

        HashMap<String, String> requestBodyMap = new HashMap<>();
        requestBodyMap.put("note_id", note.getId());

        String json;
        try {
            json = StaticData.getMapper().writeValueAsString(requestBodyMap);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }

        RequestBody requestBody = RequestBody.create(json, MediaType.parse("application/json"));
        Request.Builder builder = new Request.Builder()
                .url(srv + "/api/notes/")
                .delete(requestBody);

        if (token != null) {
            builder.header("authorization", "Bearer " + token);
        }

        StaticData.getClient().newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                context.runOnUiThread(() -> showErrorSnackbar("Errore di connessione durante l'eliminazione"));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                int status = response.code();
                if (response.body() != null) {
                    response.body().close();
                }

                context.runOnUiThread(() -> {
                    if (status == 200) {
                        int currentIndex = notes.indexOf(note);
                        if (currentIndex != -1) {
                            notes.remove(currentIndex);
                            notifyItemRemoved(currentIndex);
                            invalidateStaggeredSpans();
                        }
                    } else {
                        showErrorSnackbar("Impossibile eliminare l'appunto");
                    }
                });
            }
        });
    }

    private void showErrorSnackbar(String message) {
        View rootView = context.findViewById(android.R.id.content);
        if (rootView != null) {
            Snackbar.make(rootView, message, Snackbar.LENGTH_SHORT).show();
        }
    }

    public static class NoteViewHolder extends RecyclerView.ViewHolder {
        final MaterialTextView title, author, description;
        final Chip classLevel, subject, ratings;
        final ShapeableImageView picThumb;
        final MaterialButton editButton;

        public NoteViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.card_title);
            author = itemView.findViewById(R.id.card_author);
            description = itemView.findViewById(R.id.description);
            classLevel = itemView.findViewById(R.id.class_chip);
            subject = itemView.findViewById(R.id.subject_chip);
            ratings = itemView.findViewById(R.id.ratings_chip);
            picThumb = itemView.findViewById(R.id.author_profile_pic);
            editButton = itemView.findViewById(R.id.editNoteButton);
        }
    }
}