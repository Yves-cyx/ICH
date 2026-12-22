package com.yingjian.feiyi.ui;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ImageView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.color.MaterialColors;
import com.yingjian.feiyi.BuildConfig;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.data.Models.ChatTurn;
import com.yingjian.feiyi.databinding.ActivityAssistantBinding;
import com.yingjian.feiyi.databinding.ItemAssistantMessageBinding;

public final class AssistantActivity extends AppCompatActivity {
    private ActivityAssistantBinding page;
    private AssistantViewModel model;
    private MessagesAdapter messages;
    private GuideTopic topic;
    private MenuItem clear;
    private int dot;
    private final Runnable waiting = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed() || !model.state.getValue().sending()) return;
            page.status.setText("小影正在回复" + new String[]{"·", "··", "···"}[dot++ % 3]);
            page.status.postDelayed(this, 420);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        page = ActivityAssistantBinding.inflate(getLayoutInflater());
        setContentView(page.getRoot());
        model = new ViewModelProvider(this).get(AssistantViewModel.class);
        topic = GuideTopic.describe(getIntent().getStringExtra("guideTopic"));
        model.bind(Passport.owner(this), topic);
        messages = new MessagesAdapter(ProfileAvatar.load(this, Passport.owner(this)), getIntent().getBundleExtra("guideCatalog"));
        clear = page.toolbar.getMenu().add("清空本话题对话").setOnMenuItemClickListener(item -> {
            new MaterialAlertDialogBuilder(this).setTitle("清空本话题对话？")
                    .setNegativeButton(R.string.cancel,null)
                    .setPositiveButton("清空", (dialog,which) -> model.startOver()).show();
            return true;
        });
        if (topic.title().isEmpty()) {
            page.greeting.setText("你好，我是小影");
            page.focusText.setText("在图鉴、展馆或工坊里点「问小影」，我会接着你正在看的内容聊。");
        } else {
            page.toolbar.setSubtitle(topic.title());
            page.greeting.setText("一起看「" + topic.title() + "」");
            page.focusText.setText(topic.tip());
            page.tryShadow.setText(topic.first());
            page.tryCraft.setText(topic.second());
            String source = getIntent().getStringExtra("fromActivity");
            page.continueVisit.setVisibility(View.VISIBLE);
            if (source != null && source.contains(".feature.")) {
                page.continueVisit.setText("回到" + topic.title());
                page.continueVisit.setOnClickListener(v -> finish());
            } else if (!topic.destination().isEmpty()) {
                page.continueVisit.setText("去体验  ·  " + topic.destination() + "  ›");
                page.continueVisit.setOnClickListener(v -> Guide.visit(this, topic.destination()));
            } else {
                page.continueVisit.setText("返回" + (getIntent().getBooleanExtra("returnCatalog",false) ? "图鉴详情" : "非遗人格"));
                page.continueVisit.setOnClickListener(v -> finish());
            }
        }
        page.toolbar.setNavigationOnClickListener(view -> finish());
        if (!BuildConfig.DIRECT_AI_TEST && "guest".equals(Passport.owner(this))
                && getIntent().getBooleanExtra("returnCatalog", false)) {
            page.toolbar.getMenu().add(R.string.login).setOnMenuItemClickListener(item -> {
                setResult(RESULT_FIRST_USER);
                finish();
                return true;
            }).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        }
        if (BuildConfig.DIRECT_AI_TEST) {
            page.toolbar.getMenu().add(R.string.assistant_direct_key)
                    .setOnMenuItemClickListener(item -> { promptForKey(); return true; })
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        }
        page.messages.setLayoutManager(new LinearLayoutManager(this));
        page.messages.setAdapter(messages);
        page.tryShadow.setOnClickListener(view -> suggest(page.tryShadow.getText().toString()));
        page.tryCraft.setOnClickListener(view -> suggest(page.tryCraft.getText().toString()));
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

    private void suggest(String sample) {
        page.question.setText(sample);
        page.question.setSelection(page.question.length());
        if (BuildConfig.DIRECT_AI_TEST && !DirectDeepSeek.configured()) promptForKey();
        else page.question.requestFocus();
    }

    @Override protected void onStop() {
        page.status.removeCallbacks(waiting);
        super.onStop();
    }

    @Override protected void onStart() {
        super.onStart();
        render(model.state.getValue());
    }

    private void promptForKey() {
        var field = new TextInputLayout(this);
        int margin = Math.round(24 * getResources().getDisplayMetrics().density);
        var input = new TextInputEditText(field.getContext());
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setSaveEnabled(false);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        field.setHint(getText(R.string.assistant_direct_key));
        field.setPadding(margin, 0, margin, 0);
        field.addView(input);
        var dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.assistant_direct_key_title)
                .setMessage(R.string.assistant_direct_key_description)
                .setView(field)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(button -> {
                    var text = input.getText();
                    String value = text == null ? "" : text.toString().trim();
                    if (!value.matches("[!-~]{1,256}")) {
                        field.setError(getText(R.string.assistant_direct_key_required));
                        return;
                    }
                    DirectDeepSeek.setKey(value);
                    text.clear();
                    dialog.dismiss();
                    render(model.state.getValue());
                }));
        if (dialog.getWindow() != null) dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }

    private void render(AssistantViewModel.State state) {
        boolean empty = state.turns().isEmpty();
        clear.setVisible(!empty && !state.sending());
        page.status.removeCallbacks(waiting);
        if (state.sending()) page.status.post(waiting);
        page.welcomePanel.setVisibility(empty ? View.VISIBLE : View.GONE);
        page.messages.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) messages.submitList(java.util.Collections.emptyList());
        else {
            messages.submitList(state.turns(), () -> page.messages.scrollToPosition(state.turns().size() - 1));
        }
        CharSequence status = state.error();
        if (state.sending()) status = getText(R.string.assistant_waiting);
        else if (state.truncated()) status = getText(R.string.assistant_truncated);
        if (status == null && !hasCredential()) status = BuildConfig.DIRECT_AI_TEST
                ? "点右上角 API Key 连接小影，发送后才发起问答。" : getString(R.string.guide_local);
        if (status == null && !BuildConfig.DIRECT_AI_TEST) {
            boolean guest = "guest".equals(Passport.owner(this));
            boolean enabled = getSharedPreferences("member_preferences", MODE_PRIVATE)
                    .getBoolean("assistantEnabled", false);
            if (guest) status = getString(R.string.guide_local);
            else if (!enabled) status = getString(R.string.guide_local_member);
            else if (!state.turns().isEmpty() && state.turns().get(state.turns().size() - 1).local)
                status = getString(R.string.guide_local_unavailable);
        }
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
        page.question.setEnabled(!state.sending() && state.error() == null && hasCredential());
        updateSend();
    }

    private void updateSend() {
        var text = page.question.getText();
        var state = model.state.getValue();
        page.send.setEnabled(state != null && !state.sending() && state.error() == null && hasCredential()
                && text != null && !text.toString().trim().isEmpty());
    }

    private boolean hasCredential() {
        return !BuildConfig.DIRECT_AI_TEST || DirectDeepSeek.configured();
    }

    private final class MessagesAdapter extends ListAdapter<ChatTurn, MessagesAdapter.Bubble> {
        private final Bitmap userPhoto;

        private final Bundle catalog;
        MessagesAdapter(Bitmap userPhoto, Bundle catalog) {
            super(new DiffUtil.ItemCallback<>() {
                @Override public boolean areItemsTheSame(@NonNull ChatTurn first, @NonNull ChatTurn second) {
                    return first.equals(second);
                }
                @Override public boolean areContentsTheSame(@NonNull ChatTurn first, @NonNull ChatTurn second) {
                    return first.role.equals(second.role) && first.content.equals(second.content);
                }
            });
            this.userPhoto = userPhoto;
            this.catalog = catalog;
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
            bubble.views.author.setText(user ? R.string.assistant_author_user
                    : turn.local ? R.string.guide_sources : R.string.assistant_author_bot);
            var label = bubble.views.message;
            label.setMovementMethod(null);
            label.setTextIsSelectable(false);
            android.text.SpannableString message = new android.text.SpannableString(turn.content);
            boolean linked = false;
            if (!user && catalog != null) {
                for (String title : catalog.keySet()) {
                    String match = GuideTopic.describe(title).linkText(turn.content);
                    if (match.isEmpty()) continue;
                    int start = turn.content.indexOf(match);
                    int end = start + match.length();
                    if (message.getSpans(start, end, android.text.style.ClickableSpan.class).length != 0) continue;
                    message.setSpan(new android.text.style.ClickableSpan() {
                        @Override public void onClick(@NonNull View view) {
                            setResult(RESULT_OK, new android.content.Intent().putExtra("heritage", catalog.getLong(title)));
                            finish();
                        }
                    }, start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    linked = true;
                }
            }
            label.setText(message);
            if (linked) label.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
            else label.setTextIsSelectable(true);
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
