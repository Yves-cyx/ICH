package com.yingjian.feiyi.ui;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.color.MaterialColors;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.data.Models.ChatTurn;
import com.yingjian.feiyi.databinding.ActivityAssistantBinding;
import com.yingjian.feiyi.databinding.ItemAssistantMessageBinding;

public final class AssistantActivity extends AppCompatActivity {
    private ActivityAssistantBinding page;
    private AssistantViewModel model;
    private MessagesAdapter messages;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        page = ActivityAssistantBinding.inflate(getLayoutInflater());
        setContentView(page.getRoot());
        model = new ViewModelProvider(this).get(AssistantViewModel.class);
        messages = new MessagesAdapter(ProfileAvatar.load(this));
        page.toolbar.setNavigationOnClickListener(view -> finish());
        page.messages.setLayoutManager(new LinearLayoutManager(this));
        page.messages.setAdapter(messages);
        page.tryShadow.setOnClickListener(view -> model.send(getString(R.string.assistant_try_shadow)));
        page.tryCraft.setOnClickListener(view -> model.send(getString(R.string.assistant_try_craft)));
        page.send.setOnClickListener(view -> {
            var text = page.question.getText();
            if (text == null || text.toString().trim().isEmpty()) return;
            String question = text.toString();
            text.clear();
            model.send(question);
        });
        page.editQuestion.setOnClickListener(view -> {
            page.question.setText(model.editLastQuestion());
            page.question.setSelection(page.question.length());
            page.question.requestFocus();
        });
        page.question.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { updateSend(); }
            @Override public void afterTextChanged(Editable text) {}
        });
        model.state.observe(this, this::render);
    }

    private void render(AssistantViewModel.State state) {
        boolean empty = state.turns().isEmpty();
        page.welcomePanel.setVisibility(empty ? View.VISIBLE : View.GONE);
        page.messages.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (!empty) {
            messages.submitList(state.turns(), () -> page.messages.scrollToPosition(state.turns().size() - 1));
        }
        CharSequence status = state.error();
        if (state.sending()) status = getText(R.string.assistant_waiting);
        else if (state.truncated()) status = getText(R.string.assistant_truncated);
        page.status.setText(status);
        page.status.setVisibility(status == null ? View.GONE : View.VISIBLE);
        page.errorActions.setVisibility(state.error() == null ? View.GONE : View.VISIBLE);
        page.editQuestion.setVisibility(state.sessionExpired() ? View.GONE : View.VISIBLE);
        page.retry.setText(state.sessionExpired() ? R.string.login : R.string.reload);
        page.retry.setOnClickListener(view -> {
            if (state.sessionExpired()) {
                setResult(RESULT_FIRST_USER);
                finish();
            } else model.retry();
        });
        page.question.setEnabled(!state.sending() && state.error() == null);
        updateSend();
    }

    private void updateSend() {
        var text = page.question.getText();
        var state = model.state.getValue();
        page.send.setEnabled(state != null && !state.sending() && state.error() == null
                && text != null && !text.toString().trim().isEmpty());
    }

    private static final class MessagesAdapter extends ListAdapter<ChatTurn, MessagesAdapter.Bubble> {
        private final Bitmap userPhoto;

        MessagesAdapter(Bitmap userPhoto) {
            super(new DiffUtil.ItemCallback<>() {
                @Override public boolean areItemsTheSame(@NonNull ChatTurn first, @NonNull ChatTurn second) {
                    return first.equals(second);
                }
                @Override public boolean areContentsTheSame(@NonNull ChatTurn first, @NonNull ChatTurn second) {
                    return first.role.equals(second.role) && first.content.equals(second.content);
                }
            });
            this.userPhoto = userPhoto;
        }

        @NonNull @Override public Bubble onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new Bubble(ItemAssistantMessageBinding.inflate(LayoutInflater.from(parent.getContext()),
                    parent, false));
        }

        @Override public void onBindViewHolder(@NonNull Bubble bubble, int position) {
            ChatTurn turn = getItem(position);
            boolean user = "user".equals(turn.role);
            var root = bubble.views.getRoot();
            int alignment = user ? Gravity.END : Gravity.START;
            root.setGravity(alignment | Gravity.TOP);
            bubble.views.messageColumn.setGravity(alignment);
            bubble.views.assistantAvatar.setVisibility(user ? View.GONE : View.VISIBLE);
            bubble.views.userAvatar.setVisibility(user ? View.VISIBLE : View.GONE);
            if (user) bindUserAvatar(bubble.views.userAvatar);
            bubble.views.author.setText(user ? R.string.assistant_author_user : R.string.assistant_author_bot);
            bubble.views.message.setText(turn.content);
            var metrics = root.getResources().getDisplayMetrics();
            bubble.views.message.setMaxWidth(Math.round(Math.min(metrics.widthPixels * .73f, 520 * metrics.density)));
            var background = new GradientDrawable();
            background.setCornerRadius(16 * metrics.density);
            background.setColor(MaterialColors.getColor(root, user
                    ? com.google.android.material.R.attr.colorPrimaryContainer
                    : com.google.android.material.R.attr.colorSurfaceVariant));
            bubble.views.message.setBackground(background);
        }

        private void bindUserAvatar(ImageView image) {
            var background = new GradientDrawable();
            background.setShape(GradientDrawable.OVAL);
            background.setColor(MaterialColors.getColor(image, com.google.android.material.R.attr.colorPrimaryContainer));
            image.setBackground(background);
            image.setClipToOutline(true);
            if (userPhoto != null) {
                image.setImageBitmap(userPhoto);
            } else {
                image.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                image.setImageResource(R.drawable.ic_profile);
                image.setImageTintList(ColorStateList.valueOf(
                        MaterialColors.getColor(image, com.google.android.material.R.attr.colorPrimary)));
            }
        }

        static final class Bubble extends RecyclerView.ViewHolder {
            final ItemAssistantMessageBinding views;

            Bubble(ItemAssistantMessageBinding views) {
                super(views.getRoot());
                this.views = views;
            }
        }
    }
}
