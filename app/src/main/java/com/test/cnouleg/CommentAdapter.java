package com.test.cnouleg;

import android.app.Activity;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.PopupMenu;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.google.android.material.snackbar.Snackbar;
import com.test.cnouleg.api.Comment;
import com.test.cnouleg.api.CommentResults;
import com.test.cnouleg.api.Profile;
import com.test.cnouleg.api.ProfileResults;
import com.test.cnouleg.utils.AccessTokenUtils;
import com.test.cnouleg.utils.ReportUtils;
import com.test.cnouleg.utils.SharedUtils;

import java.io.IOException;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class CommentAdapter extends RecyclerView.Adapter<CommentAdapter.CommentHolder> {

    private final Activity context;
    private final ArrayList<Comment> comments = new ArrayList<>();
    private final HashMap<String, Profile> authorHashMap = new HashMap<>();
    private final HashMap<String, Integer> commentReplyLoadingStatus = new HashMap<>();
    private final HashMap<String, Boolean> isLoadingLike = new HashMap<>();
    private final HashSet<String> deletingCommentIds = new HashSet<>();
    private final BiConsumer<String, String> onReply;

    private ShapeAppearanceModel topCard;
    private ShapeAppearanceModel bottomCard;
    private ShapeAppearanceModel singleCard;
    private ShapeAppearanceModel middleCard;
    private final float density;

    private static final int VIEW_COMMENT = 1;
    private static final int VIEW_REPLY = 2;

    private static final int LOADING_REPLIES = 1;
    private static final int LOADED_REPLIES = 2;

    private static final String PAYLOAD_REPLIES = "status_replies";
    private static final String PAYLOAD_LIKES = "status_likes";
    private static final String PAYLOAD_DELETE = "status_delete";

    public CommentAdapter(@NonNull Activity ctx, @NonNull BiConsumer<String, String> onReply) {
        this.context = ctx;
        this.onReply = onReply;
        this.density = context.getResources().getDisplayMetrics().density;
    }

    @Override
    public int getItemViewType(int position) {
        return (comments.get(position).getParentID() != null) ? VIEW_REPLY : VIEW_COMMENT;
    }

    @NonNull
    @Override
    public CommentHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layoutRes = (viewType == VIEW_COMMENT) ? R.layout.item_comment : R.layout.item_comment_reply;
        CommentHolder holder = new CommentHolder(LayoutInflater.from(context).inflate(layoutRes, parent, false));

        if (viewType == VIEW_COMMENT) {
            if (topCard == null) {
                ShapeAppearanceModel.Builder model = holder.cardView.getShapeAppearanceModel().toBuilder();
                middleCard = model.build();

                model.setTopLeftCornerSize(16.0f * density)
                        .setTopRightCornerSize(16.0f * density);
                topCard = model.build();

                model.setBottomLeftCornerSize(16.0f * density)
                        .setBottomRightCornerSize(16.0f * density);
                singleCard = model.build();

                model.setTopLeftCornerSize(0)
                        .setTopRightCornerSize(0);
                bottomCard = model.build();
            }

            holder.loadRepliesButton.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    loadReplies(comments.get(pos));
                }
            });
        }

        holder.replyButton.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;

            Comment c = comments.get(pos);
            String parentID = c.getParentID() != null ? c.getParentID() : c.getId();
            Profile author = authorHashMap.get(c.getUserID());
            if (author != null) {
                onReply.accept(author.getUsername(), parentID);
            }
        });

        holder.authorClickableLayout.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;

            Comment c = comments.get(pos);
            Profile author = authorHashMap.get(c.getUserID());
            if (author != null) {
                Intent i = new Intent(context, ActivityViewProfileDetails.class);
                i.putExtra("profile", author);
                context.startActivity(i);
            }
        });

        holder.likeButton.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                setLike(comments.get(pos), 1);
            }
        });

        holder.dislikeButton.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                setLike(comments.get(pos), -1);
            }
        });

        holder.moreButton.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                showCommentMenu(v, comments.get(pos));
            }
        });

        return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull CommentHolder holder, int position) {
        Comment comment = comments.get(position);
        Profile author = authorHashMap.get(comment.getUserID());

        applyCardCorners(holder, position);

        holder.authorView.setText(author != null ? author.getUsername() : "");
        holder.contentView.setText(comment.getText());
        holder.likesView.setText(SharedUtils.formatPowerOrder(comment.getLikes()));
        holder.dateView.setText(SharedUtils.FormatDateLocale(context, comment.getDate()));

        bindMoreButtonState(holder, comment);
        bindReplyButtonState(holder, comment, position);

        if (author != null && author.getProfilePicURL() != null && !author.getProfilePicURL().isEmpty()) {
            SharedUtils.loadProfilePic(context, holder.authorProfilePic, author.getProfilePicURL());
        } else {
            holder.authorProfilePic.setImageResource(R.drawable.account_circle_24px);
        }

        bindLikeState(holder, comment);
    }

    @Override
    public void onBindViewHolder(@NonNull CommentHolder holder, int position, @NonNull List<Object> payloads) {
        if (payloads.isEmpty()) {
            onBindViewHolder(holder, position);
            return;
        }

        Comment comment = comments.get(position);
        if (payloads.contains(PAYLOAD_REPLIES)) {
            bindReplyButtonState(holder, comment, position);
            applyCardCorners(holder, position);
        }
        if (payloads.contains(PAYLOAD_LIKES)) {
            bindLikeState(holder, comment);
        }
        if (payloads.contains(PAYLOAD_DELETE)) {
            bindMoreButtonState(holder, comment);
        }
    }

    private void applyCardCorners(@NonNull CommentHolder holder, int position) {
        boolean isLastOrFollowedByTopComment = (position == comments.size() - 1)
                || (getItemViewType(position + 1) == VIEW_COMMENT);

        if (getItemViewType(position) == VIEW_COMMENT) {
            holder.cardView.setShapeAppearanceModel(isLastOrFollowedByTopComment ? singleCard : topCard);
        } else {
            holder.cardView.setShapeAppearanceModel(isLastOrFollowedByTopComment ? bottomCard : middleCard);
        }
    }

    private void bindMoreButtonState(@NonNull CommentHolder holder, @NonNull Comment comment) {
        String token = AccessTokenUtils.GetAccessToken(context);
        boolean loggedIn = token != null && !token.isEmpty();
        boolean isOwn = isOwnComment(token, comment);
        boolean canReport = ReportUtils.canReport(context, comment.getId(), comment.getUserID());
        boolean show = loggedIn && (isOwn || canReport);

        holder.moreButton.setVisibility(show ? View.VISIBLE : View.GONE);
        holder.moreButton.setEnabled(show && !deletingCommentIds.contains(comment.getId()));
    }

    private boolean isOwnComment(String token, @NonNull Comment comment) {
        if (token == null || token.isEmpty()) return false;
        String currentUserId = AccessTokenUtils.GetMongoDBIDFromToken(token);
        return currentUserId != null && currentUserId.equals(comment.getUserID());
    }

    private void bindReplyButtonState(@NonNull CommentHolder holder, @NonNull Comment comment, int position) {
        if (getItemViewType(position) != VIEW_COMMENT) return;

        if (!comment.hasChildren()) {
            holder.progressBar.setVisibility(View.GONE);
            holder.loadRepliesButton.setVisibility(View.GONE);
            return;
        }

        Integer status = commentReplyLoadingStatus.get(comment.getId());
        if (status == null) {
            holder.progressBar.setVisibility(View.GONE);
            holder.loadRepliesButton.setVisibility(View.VISIBLE);
            holder.loadRepliesButton.setEnabled(true);
        } else if (status == LOADING_REPLIES) {
            holder.progressBar.setVisibility(View.VISIBLE);
            holder.loadRepliesButton.setVisibility(View.VISIBLE);
            holder.loadRepliesButton.setEnabled(false);
        } else if (status == LOADED_REPLIES) {
            holder.progressBar.setVisibility(View.GONE);
            holder.loadRepliesButton.setVisibility(View.GONE);
        }
    }

    private void bindLikeState(@NonNull CommentHolder holder, @NonNull Comment comment) {
        Boolean loading = isLoadingLike.get(comment.getId());
        boolean enabled = (loading == null || !loading);

        holder.likeButton.setEnabled(enabled);
        holder.dislikeButton.setEnabled(enabled);

        holder.likeButton.setIconResource(
                (comment.getUserLike() > 0) ? R.drawable.thumb_up_filled_24px : R.drawable.thumb_up_24px
        );
        holder.dislikeButton.setIconResource(
                (comment.getUserLike() < 0) ? R.drawable.thumb_down_filled_24px : R.drawable.thumb_down_24px
        );
        holder.likesView.setText(SharedUtils.formatPowerOrder(comment.getLikes()));
    }

    public int addComment(@NonNull Comment c, @NonNull Profile a) {
        int pos = 0;

        if (c.getParentID() != null && !c.getParentID().isEmpty()) {
            boolean foundParent = false;
            pos = comments.size();

            for (int i = 0; i < comments.size(); i++) {
                Comment comment = comments.get(i);
                if (!foundParent && comment.getId().equals(c.getParentID())) {
                    foundParent = true;
                } else if (foundParent && comment.getParentID() == null) {
                    pos = i;
                    break;
                }
            }

            if (!foundParent) {
                throw new IllegalArgumentException("No parent with given ID");
            }
        }

        comments.add(pos, c);
        authorHashMap.put(a.getId(), a);
        notifyItemInserted(pos);

        // Aggiorna gli angoli arrotondati del commento precedente se era l'ultimo del gruppo
        if (pos > 0) {
            notifyItemChanged(pos - 1, PAYLOAD_REPLIES);
        }

        return pos;
    }

    public void addComments(@NonNull Collection<Comment> c, @NonNull HashMap<String, Profile> a) {
        int start = comments.size();
        comments.addAll(c);
        authorHashMap.putAll(a);
        notifyItemRangeInserted(start, c.size());
    }

    private void loadReplies(@NonNull Comment parent) {
        int currentPos = comments.indexOf(parent);
        if (currentPos == -1) return;

        commentReplyLoadingStatus.put(parent.getId(), LOADING_REPLIES);
        notifyItemChanged(currentPos, PAYLOAD_REPLIES);

        String token = AccessTokenUtils.GetAccessToken(context);
        String srv = SharedUtils.GetServer(context);

        Request.Builder builder = new Request.Builder()
                .url(srv + "/api/comments/?parent_id=" + parent.getId())
                .get();

        if (token != null) {
            builder.header("authorization", "Bearer " + token);
        }

        StaticData.getClient().newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                context.runOnUiThread(() -> {
                    if (context.isDestroyed()) return;
                    commentReplyLoadingStatus.remove(parent.getId());
                    int pos = comments.indexOf(parent);
                    if (pos != -1) notifyItemChanged(pos, PAYLOAD_REPLIES);
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                if (response.code() != 200 || response.body() == null) {
                    try (ResponseBody ignored = response.body()) {
                    }
                    context.runOnUiThread(() -> {
                        if (context.isDestroyed()) return;
                        commentReplyLoadingStatus.remove(parent.getId());
                        int pos = comments.indexOf(parent);
                        if (pos != -1) notifyItemChanged(pos, PAYLOAD_REPLIES);
                    });
                    return;
                }

                CommentResults commentResults;
                try (ResponseBody body = response.body()) {
                    commentResults = StaticData.getMapper().readValue(body.bytes(), CommentResults.class);
                }

                String utf8 = StandardCharsets.UTF_8.name();
                StringBuilder b = new StringBuilder(srv + "/api/users/?");
                if (token != null && !token.isEmpty()) {
                    b.append("include_id[]=").append(URLEncoder.encode(AccessTokenUtils.GetMongoDBIDFromToken(token), utf8));
                }
                for (Comment c : commentResults.getComments()) {
                    b.append("&include_id[]=").append(URLEncoder.encode(c.getUserID(), utf8));
                }

                ProfileResults authorResults = StaticData.getMapper().readValue(new URL(b.toString()), ProfileResults.class);
                HashMap<String, Profile> authorMapping = new HashMap<>(authorResults.getUsers().length);
                for (Profile author : authorResults.getUsers()) {
                    authorMapping.put(author.getId(), author);
                }

                context.runOnUiThread(() -> {
                    if (context.isDestroyed()) return;
                    commentReplyLoadingStatus.put(parent.getId(), LOADED_REPLIES);

                    int pos = comments.indexOf(parent);
                    if (pos == -1) return;

                    List<Comment> replies = new ArrayList<>(Arrays.asList(commentResults.getComments()));
                    Collections.reverse(replies);

                    Set<String> existingReplyIds = new HashSet<>();
                    for (int i = pos + 1; i < comments.size(); i++) {
                        Comment next = comments.get(i);
                        if (next.getParentID() == null) break;
                        existingReplyIds.add(next.getId());
                    }
                    if (!existingReplyIds.isEmpty()) {
                        replies.removeIf(r -> existingReplyIds.contains(r.getId()));
                    }

                    authorHashMap.putAll(authorMapping);
                    if (!replies.isEmpty()) {
                        comments.addAll(pos + 1, replies);
                        notifyItemRangeInserted(pos + 1, replies.size());
                    }
                    notifyItemChanged(pos, PAYLOAD_REPLIES);
                });
            }
        });
    }

    private void setLike(@NonNull Comment comment, int like) {
        String token = AccessTokenUtils.GetAccessToken(context);
        if (token == null) {
            Snackbar s = Snackbar.make(context.findViewById(android.R.id.content),
                    R.string.label_must_be_logged_in, Snackbar.LENGTH_SHORT);
            s.setAction(R.string.activity_login, v -> {
                Intent i = new Intent(context, ActivityRegistration.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY);
                context.startActivity(i);
            });
            s.show();
            return;
        }

        int currentPos = comments.indexOf(comment);
        if (currentPos == -1) return;

        final int likeValue = (comment.getUserLike() == like) ? 0 : like;
        final int delta = likeValue - comment.getUserLike();

        isLoadingLike.put(comment.getId(), true);
        notifyItemChanged(currentPos, PAYLOAD_LIKES);

        HashMap<String, Object> requestBodyMap = new HashMap<>();
        requestBodyMap.put("comment_id", comment.getId());
        requestBodyMap.put("value", likeValue);

        String json;
        try {
            json = StaticData.getMapper().writeValueAsString(requestBodyMap);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }

        RequestBody requestBody = RequestBody.create(json, MediaType.parse("application/json"));
        Request.Builder builder = new Request.Builder()
                .url(SharedUtils.GetServer(context) + "/api/like/")
                .header("authorization", "Bearer " + token)
                .post(requestBody);

        StaticData.getClient().newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                context.runOnUiThread(() -> {
                    if (context.isDestroyed()) return;
                    isLoadingLike.remove(comment.getId());
                    int pos = comments.indexOf(comment);
                    if (pos != -1) notifyItemChanged(pos, PAYLOAD_LIKES);
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                int status = response.code();
                try (ResponseBody ignored = response.body()) {
                }

                context.runOnUiThread(() -> {
                    if (context.isDestroyed()) return;
                    if (status == 200) {
                        comment.setUserLike(likeValue);
                        comment.setLikes(comment.getLikes() + delta);
                    }
                    isLoadingLike.remove(comment.getId());
                    int pos = comments.indexOf(comment);
                    if (pos != -1) notifyItemChanged(pos, PAYLOAD_LIKES);
                });
            }
        });
    }

    private void showCommentMenu(@NonNull View anchor, @NonNull Comment comment) {
        String token = AccessTokenUtils.GetAccessToken(context);
        if (token == null || token.isEmpty() || deletingCommentIds.contains(comment.getId())) return;

        boolean isOwn = isOwnComment(token, comment);
        boolean canReport = ReportUtils.canReport(context, comment.getId(), comment.getUserID());
        if (!isOwn && !canReport) return;

        PopupMenu popupMenu = new PopupMenu(context, anchor);
        popupMenu.getMenuInflater().inflate(R.menu.menu_comment, popupMenu.getMenu());

        popupMenu.getMenu().findItem(R.id.action_remove).setVisible(isOwn);
        popupMenu.getMenu().findItem(R.id.action_report).setVisible(canReport);

        popupMenu.setOnMenuItemClickListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.action_report) {
                ReportUtils.showReportDialog(context, ReportUtils.TYPE_COMMENT, comment.getId());
                return true;
            } else if (itemId == R.id.action_remove) {
                confirmDeleteComment(comment);
                return true;
            }
            return false;
        });

        popupMenu.show();
    }

    private void confirmDeleteComment(@NonNull Comment comment) {
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.dialog_delete_comment_title)
                .setMessage(R.string.dialog_delete_comment_message)
                .setIcon(R.drawable.delete_24px)
                .setPositiveButton(R.string.action_remove, (dialog, which) -> deleteComment(comment))
                .setNegativeButton(R.string.action_cancel, (dialog, which) -> dialog.cancel())
                .show();
    }

    private void deleteComment(@NonNull Comment comment) {
        String token = AccessTokenUtils.GetAccessToken(context);
        if (token == null || token.isEmpty()) {
            showSnackbar(R.string.error_authentication_error);
            return;
        }

        String commentId = comment.getId();
        if (commentId == null || commentId.isEmpty() || deletingCommentIds.contains(commentId)) {
            return;
        }

        int currentPos = comments.indexOf(comment);
        if (currentPos == -1) return;

        deletingCommentIds.add(commentId);
        notifyItemChanged(currentPos, PAYLOAD_DELETE);

        String srv = SharedUtils.GetServer(context);
        // TODO: verificare su Swagger se l'ID va in query string (?comment_id= / ?id=),
        // nel path (/api/comments/{id}) o nel corpo JSON della richiesta DELETE.
        String url;
        try {
            url = srv + "/api/comments/?comment_id=" + URLEncoder.encode(commentId, StandardCharsets.UTF_8.name());
        } catch (IOException e) {
            deletingCommentIds.remove(commentId);
            notifyItemChanged(currentPos, PAYLOAD_DELETE);
            showSnackbar(R.string.error_delete_comment);
            return;
        }

        Request request = new Request.Builder()
                .url(url)
                .header("authorization", "Bearer " + token)
                .delete()
                .build();

        StaticData.getClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                context.runOnUiThread(() -> {
                    if (context.isFinishing() || context.isDestroyed()) return;
                    deletingCommentIds.remove(commentId);
                    int pos = comments.indexOf(comment);
                    if (pos != -1) notifyItemChanged(pos, PAYLOAD_DELETE);
                    showSnackbar(R.string.error_generic_server);
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                int code = response.code();
                boolean success = response.isSuccessful();
                try (ResponseBody ignored = response.body()) {
                }

                context.runOnUiThread(() -> {
                    if (context.isFinishing() || context.isDestroyed()) return;

                    if (success) {
                        removeCommentLocally(comment);
                        showSnackbar(R.string.comment_deleted_success);
                    } else {
                        deletingCommentIds.remove(commentId);
                        int pos = comments.indexOf(comment);
                        if (pos != -1) notifyItemChanged(pos, PAYLOAD_DELETE);

                        if (code == 401 || code == 403) {
                            showSnackbar(R.string.error_authentication_error);
                        } else {
                            showSnackbar(R.string.error_delete_comment);
                        }
                    }
                });
            }
        });
    }

    private void removeCommentLocally(@NonNull Comment target) {
        int pos = comments.indexOf(target);
        if (pos == -1) return;

        isLoadingLike.remove(target.getId());
        deletingCommentIds.remove(target.getId());

        if (getItemViewType(pos) == VIEW_COMMENT) {
            commentReplyLoadingStatus.remove(target.getId());

            int count = 1;
            while (pos + count < comments.size()) {
                Comment next = comments.get(pos + count);
                if (next.getParentID() == null) break;
                isLoadingLike.remove(next.getId());
                deletingCommentIds.remove(next.getId());
                count++;
            }

            comments.subList(pos, pos + count).clear();
            notifyItemRangeRemoved(pos, count);
        } else {
            comments.remove(pos);
            notifyItemRemoved(pos);

            // Aggiorna gli angoli arrotondati del genitore o della risposta precedente
            if (pos > 0) {
                notifyItemChanged(pos - 1, PAYLOAD_REPLIES);
            }
        }
    }

    private void showSnackbar(int messageResId) {
        View root = context.findViewById(android.R.id.content);
        if (root != null) {
            Snackbar.make(root, messageResId, Snackbar.LENGTH_SHORT).show();
        }
    }

    @Override
    public int getItemCount() {
        return comments.size();
    }

    public static class CommentHolder extends RecyclerView.ViewHolder {
        final ShapeableImageView authorProfilePic;
        final TextView authorView, contentView, dateView, likesView;
        final MaterialCardView cardView;
        final MaterialButton replyButton, loadRepliesButton, moreButton;
        final MaterialButton likeButton, dislikeButton;
        final CircularProgressIndicator progressBar;
        final View authorClickableLayout;

        public CommentHolder(@NonNull View itemView) {
            super(itemView);
            authorProfilePic = itemView.findViewById(R.id.author_profile_pic);
            authorView = itemView.findViewById(R.id.authorView);
            contentView = itemView.findViewById(R.id.content);
            dateView = itemView.findViewById(R.id.upload_date);
            likesView = itemView.findViewById(R.id.likes);
            cardView = itemView.findViewById(R.id.cardView);
            replyButton = itemView.findViewById(R.id.replyButton);
            loadRepliesButton = itemView.findViewById(R.id.loadMoreButton);
            moreButton = itemView.findViewById(R.id.moreButton);
            progressBar = itemView.findViewById(R.id.progressBar);
            authorClickableLayout = itemView.findViewById(R.id.authorInfoButton);
            likeButton = itemView.findViewById(R.id.thumbsUpButton);
            dislikeButton = itemView.findViewById(R.id.thumbsDownButton);
        }
    }
}