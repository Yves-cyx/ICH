package com.yingjian.feiyi.ui;

import android.content.res.ColorStateList;
import android.speech.RecognizerIntent;
import android.content.Intent;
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
    private MenuItem clear, narration;
    private GuideFigure speaking;
    private boolean streaming;
    private final GuideVoice voice = new GuideVoice(this);
    private final androidx.activity.result.ActivityResultLauncher<Intent> speech = registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
                var choices = result.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (choices == null || choices.isEmpty() || !page.question.isEnabled()) return;
                var draft = page.question.getText();
                if (draft == null) return;
                int a = Math.max(0,page.question.getSelectionStart());
                int b = Math.max(0,page.question.getSelectionEnd());
                draft.replace(Math.min(a,b), Math.max(a,b), choices.get(0));
                page.question.requestFocus();
            });

    private void dictate() {
        voice.stop();
        try {
            speech.launch(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"zh-CN")
                    .putExtra(RecognizerIntent.EXTRA_PROMPT,"说出问题，确认文字后再发送"));
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            android.widget.Toast.makeText(this,"系统语音输入不可用，请用键盘输入",android.widget.Toast.LENGTH_SHORT).show();
        }
    }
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
        page.guideFigure.setOnClickListener(v -> page.guideFigure.wave());
        page.toolbar.getMenu().add("最近话题").setOnMenuItemClickListener(item -> {
            var topics = model.topics();
            var dialog = new MaterialAlertDialogBuilder(this).setTitle("最近话题 · 仅本次使用")
                    .setNegativeButton(R.string.cancel,null);
            if (topics.isEmpty()) dialog.setMessage("完成一次问答后，话题会出现在这里。");
            else {
                var labels = topics.stream().map(t -> t.isEmpty() ? "自由问答" : t).toArray(String[]::new);
                dialog.setItems(labels,(d,i) -> {
                    if (topics.get(i).equals(topic.title())) return;
                    startActivity(Guide.intent(this,topics.get(i)).putExtra("recent",true)
                            .putExtra("guideCatalog",getIntent().getBundleExtra("guideCatalog"))
                            .addFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT));
                    finish();
                });
                if (!model.state.getValue().sending()) dialog.setNeutralButton("清空全部",(d,i) ->
                        new MaterialAlertDialogBuilder(this).setTitle("清空当前身份的全部临时对话？")
                        .setNegativeButton(R.string.cancel,null)
                        .setPositiveButton("清空",(confirm,which) -> model.clearMine()).show());
            }
            dialog.show();
            return true;
        });
        page.dictate.setOnClickListener(v -> dictate());
        narration = page.toolbar.getMenu().add("朗读回答").setOnMenuItemClickListener(item -> {
            var turns = model.state.getValue().turns();
            for (int i=turns.size()-1;i>=0;i--) {
                if ("assistant".equals(turns.get(i).role)) { voice.toggle(GuideText.format(turns.get(i).content).toString()); break; }
            }
            return true;
        });
        narration.setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        voice.onChange = active -> {
            narration.setTitle(active ? "停止朗读" : "朗读回答");
            if (!active && speaking != null) { speaking.mood(false,false); speaking=null; }
        };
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
                page.continueVisit.setText(getIntent().getBooleanExtra("recent",false) ? "返回" : "返回" + (getIntent().getBooleanExtra("returnCatalog",false) ? "图鉴详情" : "非遗人格"));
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
            voice.stop();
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
        page.messages.setItemAnimator(null);
        model.state.observe(this, this::render);
        model.partial.observe(this, text -> {
            var stateNow = model.state.getValue();
            if (text.isEmpty() || !stateNow.sending()) return;
            boolean follow = !page.messages.canScrollVertically(1);
            streaming = true;
            page.status.removeCallbacks(waiting);
            page.status.setVisibility(View.GONE);
            var items = new java.util.ArrayList<>(stateNow.turns());
            items.add(new ChatTurn("partial",text));
            messages.submitList(items, () -> {
                if (follow) page.messages.scrollToPosition(items.size()-1);
            });
        });
    }

    private void suggest(String sample) {
        page.question.setText(sample);
        page.question.setSelection(page.question.length());
        if (BuildConfig.DIRECT_AI_TEST && !DirectDeepSeek.configured()) promptForKey();
        else page.question.requestFocus();
    }

    @Override protected void onStop() {
        page.status.removeCallbacks(waiting);
        voice.stop();

        super.onStop();
    }

    @Override protected void onDestroy() {
        voice.close();
        super.onDestroy();
    }

    @Override protected void onStart() {
        super.onStart();

        if (!streaming) render(model.state.getValue());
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

    private android.graphics.drawable.Drawable thinkingAvatar() {
        var face = page.guideFigure.getDrawable().getConstantState().newDrawable(getResources()).mutate();
        int size = Math.round(40*getResources().getDisplayMetrics().density);
        face.setBounds(0,0,size,size);
        return face;
    }

    private void render(AssistantViewModel.State state) {
        boolean empty = state.turns().isEmpty();
        streaming = false;
        if (empty) voice.stop();
        narration.setVisible(!empty && !state.sending() && state.turns().stream().anyMatch(t -> "assistant".equals(t.role)));
        clear.setVisible(!empty && !state.sending());
        page.status.removeCallbacks(waiting);
        if (state.sending()) {
            page.status.post(waiting);
            page.status.setCompoundDrawablesRelative(thinkingAvatar(),null,null,null);
            page.status.setCompoundDrawablePadding(Math.round(6*getResources().getDisplayMetrics().density));
        } else {
            page.status.setCompoundDrawablesRelative(null,null,null,null);
        }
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
        page.dictate.setEnabled(page.question.isEnabled());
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
                    return first.equals(second) || ("partial".equals(first.role) && "partial".equals(second.role));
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
            boolean live = "partial".equals(turn.role);
            var avatar = bubble.views.assistantAvatar;
            avatar.mood(live,!user && avatar == speaking);
            avatar.setOnClickListener(user || live ? null : v -> {
                voice.toggle(GuideText.format(turn.content).toString());
                if (voice.active()) { speaking = avatar; avatar.mood(false,true); }
            });
            if (!user && !live && position == getItemCount()-1) {
                bubble.views.assistantAvatar.setRotation(-18);
                bubble.views.assistantAvatar.animate().rotation(0).setDuration(420).start();
            }
            if (user) bindUserAvatar(bubble.views.userAvatar);
            bubble.views.author.setText(user ? R.string.assistant_author_user
                    : turn.local ? R.string.guide_sources : R.string.assistant_author_bot);
            var label = bubble.views.message;
            label.setMovementMethod(null);
            label.setTextIsSelectable(false);
            android.text.SpannableString message = new android.text.SpannableString(user ? turn.content : GuideText.format(turn.content));
            String plain = message.toString();
            boolean linked = false;
            if (!user && !live && catalog != null) {
                for (String title : catalog.keySet()) {
                    String match = GuideTopic.describe(title).linkText(plain);
                    if (match.isEmpty()) continue;
                    int start = plain.indexOf(match);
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
            if (!user && !live) {
                for (String word : new String[]{"剪纸","扎染","活字","古琴","青花瓷","景泰蓝","雕漆","皮影","水帘洞"}) {
                    int start = plain.indexOf(word), end = start+word.length();
                    if (start < 0 || message.getSpans(start,end,android.text.style.ClickableSpan.class).length>0) continue;
                    String destination = GuideTopic.describe(word).destination();
                    if (destination.isEmpty()) continue;
                    message.setSpan(new android.text.style.ClickableSpan() {
                        @Override public void onClick(@NonNull View view) { Guide.visit(AssistantActivity.this,destination); }
                    },start,end,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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
