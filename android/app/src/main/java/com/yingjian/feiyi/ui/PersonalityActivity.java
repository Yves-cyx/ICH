package com.yingjian.feiyi.ui;

import android.content.Context;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.TextViewCompat;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.snackbar.Snackbar;
import android.widget.RadioGroup;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.data.Models.Heritage;
import com.yingjian.feiyi.data.Models.InterestRequest;
import com.yingjian.feiyi.data.Models.PersonalityAnswer;
import com.yingjian.feiyi.data.Models.PersonalityResult;
import com.yingjian.feiyi.data.Models.Preferences;
import com.yingjian.feiyi.data.Repository;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public final class PersonalityActivity extends AppCompatActivity {
    private static final String QUIZ_VERSION = "ich-interest-v1";
    private static final String[] OPTION_IDS = {"a", "b", "c"};
    private static final int[] LABELS = {R.string.my_interest_craft, R.string.my_interest_art,
            R.string.my_interest_opera, R.string.my_interest_music, R.string.my_interest_customs,
            R.string.my_interest_games};

    private ScrollView scroll;
    private LinearLayout content;
    private int[] choices;
    private int[] saved;
    private int step;
    private String scope;
    private final int[] favoriteScores = new int[LABELS.length];
    private ArrayList<String> favoriteTitles;
    private final List<Long> favoriteIds = new ArrayList<>();
    private String requesting;
    private HeritageArt cover;
    private Radar radar;
    private InterestPortrait portrait;
    public static final class PosterProvider extends androidx.core.content.FileProvider {}
    private final androidx.activity.result.ActivityResultLauncher<String> savePoster = registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.CreateDocument("image/png"),
            uri -> { if (uri != null && saved != null) exportPoster(uri); });

    static Intent intent(Context context, String scope, List<Heritage> favorites) {
        int[] favoriteScores = new int[LABELS.length];
        long[] ids = new long[Math.min(20, favorites.size())];
        var titles = new ArrayList<String>();
        for (int i = 0; i < favorites.size(); i++) {
            Heritage favorite = favorites.get(i);
            InterestQuiz.Axis axis = InterestQuiz.Axis.category(favorite.category, favorite.artKey);
            if (axis != null) favoriteScores[axis.ordinal()]++;
            if (favorite.title != null && !favorite.title.trim().isEmpty()) titles.add(favorite.title);
            if (i < ids.length) ids[i] = favorite.id;
        }
        return new Intent(context, PersonalityActivity.class).putExtra(Passport.OWNER, scope)
                .putExtra("favoriteScores", favoriteScores).putExtra("favoriteIds", ids)
                .putStringArrayListExtra("favoriteTitles", titles);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        scope = Passport.owner(this);
        if (scope == null || scope.isEmpty()) scope = "guest";
        saved = readResult();
        if (state != null) {
            choices = state.getIntArray("choices");
            step = state.getInt("step");
        }
        int[] counts = getIntent().getIntArrayExtra("favoriteScores");
        if (counts != null && counts.length == favoriteScores.length) {
            System.arraycopy(counts, 0, favoriteScores, 0, counts.length);
        }
        favoriteTitles = getIntent().getStringArrayListExtra("favoriteTitles");
        if (favoriteTitles == null) favoriteTitles = new ArrayList<>();
        long[] ids = getIntent().getLongArrayExtra("favoriteIds");
        if (ids != null) for (long id : ids) favoriteIds.add(id);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setTitle(R.string.my_personality);
        toolbar.setNavigationIcon(R.drawable.ic_back);
        toolbar.setNavigationContentDescription(R.string.back);
        toolbar.setMinimumHeight(dp(56));
        toolbar.setNavigationOnClickListener(view -> getOnBackPressedDispatcher().onBackPressed());
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, -2));
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(12), dp(22), dp(24));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (choices == null) finish();
                else if (step > 0) { step--; render(); }
                else { choices = null; render(); }
            }
        });
        render();
        if (!scope.equals("guest")) syncPersonalityWithServer();
    }

    private void render() {
        content.removeAllViews();
        if (choices != null) showQuestion();
        else if (saved != null) showResult();
        else {
            addText(getString(R.string.my_personality), R.style.Feiyi_Headline);
            addText(getString(R.string.my_quiz_intro), R.style.Feiyi_Copy);
            addButton(R.string.my_quiz_start, this::begin);
            showFavorites();
        }
        scroll.scrollTo(0, 0);
    }

    private android.graphics.Bitmap poster() {
        var image = android.graphics.Bitmap.createBitmap(1080, 1530, android.graphics.Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(image);
        c.drawColor(0xfffbf5e7);
        cover.drawCover(c, 36, 36, 2.8f);
        c.save();
        c.translate(0, 468);
        radar.drawChart(c, 3, 540, 323, 1, true);
        c.restore();
        var text = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        text.setColor(0xff392822);
        text.setTextSize(38);
        c.save();
        c.translate(84, 1130);
        String quote = portrait.invitation();
        android.text.StaticLayout.Builder.obtain(quote, 0, quote.length(), text, 912)
                .setLineSpacing(12,1).build().draw(c);
        c.restore();
        text.setColor(0xffa1392e);
        text.setTextSize(34);
        c.drawLine(84,1310,996,1310,text);
        c.drawText("下一站   /   " + portrait.topic(),84,1380,text);
        var venues = InterestVenues.select(InterestQuiz.score(saved).scores(), favoriteScores, favoriteTitles);
        if (!venues.isEmpty()) {
            text.setColor(0xff533d30);
            text.setTextSize(36);
            String stop = venues.get(0).region() + "  ·  " + venues.get(0).name();
            text.setTextScaleX(Math.min(1f, 910f / text.measureText(stop)));
            c.drawText(stop,84,1450,text);
            text.setTextScaleX(1f);
        }
        return image;
    }

    private void exportPoster(Uri destination) {
        var image = poster();
        new Thread(() -> {
            try {
                java.io.File file = null;
                if (destination == null) {
                    var folder = new java.io.File(getCacheDir(), "portrait-share");
                    if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException();
                    java.io.File[] old = folder.listFiles();
                    if (old != null) for (var f : old) {
                        if (f.lastModified() < System.currentTimeMillis() - 86400000L) f.delete();
                    }
                    file = java.io.File.createTempFile("portrait-", ".png", folder);
                }
                try (var out = file == null ? getContentResolver().openOutputStream(destination)
                        : new java.io.FileOutputStream(file)) {
                    if (out == null || !image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out))
                        throw new IOException();
                }
                Uri share = file == null ? null : androidx.core.content.FileProvider.getUriForFile(
                        this, getPackageName() + ".portrait", file);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (share == null) Snackbar.make(content, "海报已保存", Snackbar.LENGTH_SHORT).show();
                    else startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("image/png")
                            .putExtra(Intent.EXTRA_STREAM, share).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "分享海报"));
                });
            } catch (IOException | SecurityException | IllegalArgumentException failure) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed())
                        Snackbar.make(content, "海报导出失败，请重试", Snackbar.LENGTH_SHORT).show();
                });
            } finally { image.recycle(); }
        }, "portrait-export").start();
    }

    private void begin() {
        choices = new int[InterestQuiz.QUESTIONS.length];
        Arrays.fill(choices, -1);
        step = 0;
        render();
        if (!scope.equals("guest")) syncPersonalityWithServer();
    }

    private void showQuestion() {
        content.setCameraDistance(dp(1400));
        content.setRotationY(-19);
        content.setAlpha(.45f);
        content.animate().rotationY(0).alpha(1).setDuration(300)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        var question = InterestQuiz.QUESTIONS[step];
        addText(getString(R.string.my_quiz_step, step + 1, choices.length), R.style.Feiyi_Copy);
        addText(question.text(), R.style.Feiyi_Headline);
        RadioGroup group = new RadioGroup(this);
        group.setOrientation(RadioGroup.VERTICAL);
        content.addView(group, new LinearLayout.LayoutParams(-1, -2));
        var options = question.options();
        int[] ids = new int[options.length];
        for (int index = 0; index < options.length; index++) {
            MaterialRadioButton choice = new MaterialRadioButton(this);
            ids[index] = View.generateViewId();
            choice.setId(ids[index]);
            choice.setText(options[index].text());
            choice.setMinHeight(dp(64));
            choice.setPadding(dp(4), dp(8), dp(6), dp(8));
            var surface = new android.graphics.drawable.StateListDrawable();
            for (boolean picked : new boolean[]{true,false}) {
                var tile = new android.graphics.drawable.GradientDrawable();
                tile.setColor(picked ? 0xffe2eee7 : 0xfffdfaf4);
                tile.setStroke(dp(1), picked ? 0xff286256 : 0xffebdfce);
                tile.setCornerRadius(dp(13));
                surface.addState(picked ? new int[]{android.R.attr.state_checked} : new int[]{},tile);
            }
            choice.setBackground(surface);
            var row = new RadioGroup.LayoutParams(-1, -2);
            row.topMargin = dp(10);
            group.addView(choice, row);
        }
        if (choices[step] >= 0) group.check(ids[choices[step]]);
        boolean last = step == choices.length - 1;
        MaterialButton advance = addButton(last ? R.string.my_quiz_result : R.string.my_quiz_next, () -> {
            if (last) {
                saved = choices;
                storeLocalResult(saved);
                if (!scope.equals("guest")) uploadPersonality(saved.clone());
                choices = null;
            } else step++;
            render();
        });
        advance.setEnabled(choices[step] >= 0);
        group.setOnCheckedChangeListener((buttons, checked) -> {
            for (int i = 0; i < ids.length; i++) {
                if (ids[i] == checked) {
                    var selected = buttons.getChildAt(i);
                    selected.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                    selected.setScaleX(.96f);
                    selected.setScaleY(.96f);
                    selected.animate().scaleX(1).scaleY(1).setDuration(215)
                            .setInterpolator(new android.view.animation.OvershootInterpolator()).start();
                    choices[step] = i;
                    advance.setEnabled(true);
                    break;
                }
            }
        });
        if (step > 0) addButton(R.string.my_quiz_prev, () -> { step--; render(); });
    }

    private void showResult() {
        Passport.earn(this, Passport.Stamp.QUIZ);
        InterestQuiz.Result result = InterestQuiz.score(saved);
        int axis = result.primary().ordinal();
        portrait = InterestPortrait.forAxis(result.primary());
        String subtitle = getString(LABELS[axis]);
        if (result.secondary() != null) subtitle += "  ·  " + getString(LABELS[result.secondary().ordinal()]);
        cover = new HeritageArt(this, axis, portrait.title(), subtitle);
        content.addView(cover, new LinearLayout.LayoutParams(-1, dp(146)));
        content.animate().cancel();
        content.setAlpha(1);
        content.setRotationY(0);
        cover.setAlpha(0f);
        cover.setTranslationY(dp(15));
        cover.animate().alpha(1f).translationY(0f).setDuration(520)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        addText(portrait.invitation(), R.style.Feiyi_Copy).setPadding(0,dp(6),0,0);
        radar = addRadar(result.scores(), 3);
        showRecommendations(result);
        addButton(R.string.portrait_export, () -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("我的非遗人格海报")
                .setItems(new String[]{"保存 PNG 到本机", "分享海报"}, (dialog, index) -> {
                    if (index == 0) savePoster.launch("遗境智游-" + portrait.title() + ".png");
                    else exportPoster(null);
                }).show());
        if (!favoriteTitles.isEmpty()) showFavorites();
        addButton(R.string.my_quiz_redo, this::begin);
    }

    private void showRecommendations(InterestQuiz.Result result) {
        var venues = InterestVenues.select(result.scores(), favoriteScores, favoriteTitles);
        CharSequence primary = getText(LABELS[result.primary().ordinal()]);
        var followed = new java.util.StringJoiner("、");
        for (String title : favoriteTitles.subList(0, Math.min(3, favoriteTitles.size()))) {
            followed.add("「" + title + "」");
        }
        TextView heading = addText(getString(R.string.my_recommendations),
                com.google.android.material.R.style.TextAppearance_Material3_TitleMedium);
        TextView intro = addText(followed.length() == 0 ? getString(R.string.my_recommendation_intro, primary)
                : getString(R.string.my_recommendation_favorites, primary, followed), R.style.Feiyi_Copy);
        var guide = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        guide.setText("问小影  ·  " + portrait.topic());
        guide.setOnClickListener(v -> Guide.open(this, portrait.topic()));
        content.addView(guide, new LinearLayout.LayoutParams(-2,-2));
        if (venues.isEmpty()) return;
        addVenue(content, venues.get(0), true);
        if (venues.size() > 1) {
            var additional = new LinearLayout(this);
            additional.setOrientation(LinearLayout.VERTICAL);
            additional.setVisibility(View.GONE);
            for (InterestVenues.Venue venue : venues.subList(1, venues.size())) addVenue(additional, venue, false);
            var toggle = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            toggle.setText(R.string.my_more_venues);
            toggle.setOnClickListener(view -> {
                boolean show = additional.getVisibility() != View.VISIBLE;
                additional.setVisibility(show ? View.VISIBLE : View.GONE);
                toggle.setText(show ? R.string.my_fewer_venues : R.string.my_more_venues);
            });
            var margin = new LinearLayout.LayoutParams(-2, -2);
            margin.bottomMargin = dp(14);
            content.addView(toggle, margin);
            content.addView(additional, new LinearLayout.LayoutParams(-1, -2));
        }
        boolean canPersonalize = com.yingjian.feiyi.BuildConfig.DIRECT_AI_TEST
                ? DirectDeepSeek.configured() : !scope.equals("guest")
                && getSharedPreferences("member_preferences", MODE_PRIVATE)
                        .getBoolean("assistantEnabled", Preferences.DEFAULT_ASSISTANT_ENABLED);
        if (canPersonalize) personalizeRecommendations(result, venues, heading, intro);
    }

    private void addVenue(LinearLayout parent, InterestVenues.Venue venue, boolean primary) {
        var card = new MaterialCardView(this);
        card.setCardBackgroundColor(MaterialColors.getColor(card, com.google.android.material.R.attr.colorSurfaceVariant));
        card.setRadius(dp(16));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(MaterialColors.getColor(card, primary
                ? com.google.android.material.R.attr.colorPrimary : com.google.android.material.R.attr.colorOutline));
        var body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(12), dp(14), dp(6));
        card.addView(body, new LinearLayout.LayoutParams(-1, -2));
        addText(body, venue.name(), primary
                ? com.google.android.material.R.style.TextAppearance_Material3_TitleLarge
                : com.google.android.material.R.style.TextAppearance_Material3_TitleMedium);
        addText(body, venue.region(), R.style.Feiyi_Copy);
        String matched = favoriteTitles.stream().filter(venue::matches).findFirst().orElse(null);
        addText(body, matched == null ? venue.focus()
                : getString(R.string.my_recommendation_match, matched, venue.focus()), R.style.Feiyi_Copy);
        var source = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        source.setText(R.string.my_recommendation_source);
        source.setOnClickListener(view -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(venue.url())));
            } catch (ActivityNotFoundException unavailable) {
                Snackbar.make(content, R.string.my_recommendation_link_unavailable, Snackbar.LENGTH_SHORT).show();
            }
        });
        body.addView(source, new LinearLayout.LayoutParams(-2, -2));
        var params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(12);
        parent.addView(card, params);
    }

    private void personalizeRecommendations(InterestQuiz.Result result, List<InterestVenues.Venue> venues,
                                            TextView heading, TextView intro) {
        var venueIds = venues.stream().map(venue -> venue.id().toUpperCase(java.util.Locale.ROOT))
                .collect(Collectors.toList());
        var input = new InterestRequest(result.primary().name(),
                result.secondary() == null ? null : result.secondary().name(), favoriteIds, venueIds);
        String signature = scope + "|" + input.primary + "|" + input.secondary + "|" + input.favoriteIds + "|" + venueIds;
        var cache = getSharedPreferences("interest_recommendation", MODE_PRIVATE);
        if (signature.equals(cache.getString("signature", ""))) {
            String previous = cache.getString("intro", "");
            if (previous != null && !previous.isEmpty()) {
                heading.setText(R.string.my_ai_recommendations);
                intro.setText(previous);
                return;
            }
        }
        if (signature.equals(requesting)) return;
        requesting = signature;
        String directContext = com.yingjian.feiyi.BuildConfig.DIRECT_AI_TEST
                ? buildDirectContext(result, venues) : "";
        new Thread(() -> {
            try {
                String message;
                if (com.yingjian.feiyi.BuildConfig.DIRECT_AI_TEST) {
                    var answer = DirectDeepSeek.complete(List.of(
                            new com.yingjian.feiyi.data.Models.ChatTurn("system",
                                    "用中文写一段80字以内的非遗观展建议。关联兴趣和收藏。仅提及给定的场馆，"
                                    + "避免补充未经提供的展期、票务和开放时间。只输出正文。"),
                            new com.yingjian.feiyi.data.Models.ChatTurn("user", directContext)), 192);
                    message = answer.truncated ? null : answer.content;
                } else {
                    try (var repository = new Repository(getApplicationContext())) {
                        String token = repository.session();
                        if (token.isEmpty() || !scope.equals(repository.localFavoriteAccount(token))) return;
                        message = repository.recommendInterest(token, input);
                    }
                }
                if (message == null || message.trim().isEmpty()) return;
                cache.edit().putString("signature", signature).putString("intro", message).apply();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !heading.isAttachedToWindow()) return;
                    heading.setText(R.string.my_ai_recommendations);
                    intro.setText(message);
                });
            } catch (IOException unavailable) {
                // The venue cards and local explanation remain available.
            } finally {
                runOnUiThread(() -> { if (signature.equals(requesting)) requesting = null; });
            }
        }, "interest-recommendation").start();
    }

    private String buildDirectContext(InterestQuiz.Result result, List<InterestVenues.Venue> venues) {
        return "主倾向：" + getString(LABELS[result.primary().ordinal()])
                + "；次倾向：" + (result.secondary() == null ? "无" : getString(LABELS[result.secondary().ordinal()]))
                + "；收藏：" + (favoriteTitles.isEmpty() ? "暂无"
                        : String.join("、", favoriteTitles.subList(0, Math.min(6, favoriteTitles.size()))))
                + "；候选场馆：" + venues.stream().map(InterestVenues.Venue::name).collect(Collectors.joining("、"));
    }

    private void showFavorites() {
        addText(getString(R.string.my_quiz_favorite_scores), com.google.android.material.R.style.TextAppearance_Material3_TitleMedium);
        int maximum = Arrays.stream(favoriteScores).max().orElse(0);
        if (maximum == 0) {
            addText(getString(R.string.my_quiz_no_favorites), R.style.Feiyi_Copy);
            return;
        }
        addRadar(favoriteScores, maximum);
    }

    private Radar addRadar(int[] scores, int maximum) {
        int peak = Arrays.stream(scores).max().orElse(0);
        var description = new java.util.StringJoiner("，");
        for (int i = 0; i < scores.length; i++) {
            int level = scores[i] == 0 ? R.string.my_quiz_interest_unshown
                    : scores[i] == peak ? R.string.my_quiz_interest_distinct : R.string.my_quiz_interest_present;
            description.add(getString(R.string.my_quiz_radar_item, getText(LABELS[i]), getText(level)));
        }
        Radar radar = new Radar(this, scores, maximum);
        radar.setContentDescription(description.toString());
        radar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        content.addView(radar, new LinearLayout.LayoutParams(-1, dp(230)));
        return radar;
    }

    private void storeLocalResult(int[] picks) {
        StringBuilder answer = new StringBuilder(picks.length);
        for (int choice : picks) answer.append(choice);
        getSharedPreferences("heritage_interests", MODE_PRIVATE).edit().putString(scope, answer.toString()).apply();
    }

    private List<PersonalityAnswer> toAnswers(int[] picks) {
        List<PersonalityAnswer> list = new ArrayList<>(picks.length);
        for (int i = 0; i < picks.length; i++) {
            list.add(new PersonalityAnswer("q" + (i + 1), OPTION_IDS[picks[i]]));
        }
        return list;
    }

    private void syncPersonalityWithServer() {
        int[] localSnapshot = saved == null ? null : saved.clone();
        new Thread(() -> {
            try (var repository = new Repository(getApplicationContext())) {
                String token = repository.session();
                if (token.isEmpty() || !scope.equals(repository.localFavoriteAccount(token))) return;
                PersonalityResult remote = repository.myPersonality(token);
                if (remote != null && remote.choices != null && remote.choices.size() == InterestQuiz.QUESTIONS.length) {
                    int[] restored = new int[remote.choices.size()];
                    boolean valid = true;
                    for (int i = 0; i < restored.length; i++) {
                        Integer pick = remote.choices.get(i);
                        if (pick == null || pick < 0 || pick >= OPTION_IDS.length) {
                            valid = false;
                            break;
                        }
                        restored[i] = pick;
                    }
                    if (valid && localSnapshot == null) {
                        storeLocalResult(restored);
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed() || choices != null || saved != null) return;
                            saved = restored;
                            render();
                        });
                    }
                } else if (remote == null && localSnapshot != null) {
                    repository.submitPersonality(token, QUIZ_VERSION, toAnswers(localSnapshot));
                }
            } catch (IOException unavailable) {
                // Keep offline/local result usable when the server is unreachable.
            }
        }, "personality-sync").start();
    }

    private void uploadPersonality(int[] picks) {
        new Thread(() -> {
            try (var repository = new Repository(getApplicationContext())) {
                String token = repository.session();
                if (token.isEmpty() || !scope.equals(repository.localFavoriteAccount(token))) return;
                repository.submitPersonality(token, QUIZ_VERSION, toAnswers(picks));
            } catch (IOException unavailable) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Snackbar.make(content, R.string.my_quiz_sync_failed, Snackbar.LENGTH_SHORT).show();
                    }
                });
            }
        }, "personality-upload").start();
    }

    private int[] readResult() {
        String value = getSharedPreferences("heritage_interests", MODE_PRIVATE).getString(scope, "");
        if (value == null || !value.matches("[012]{" + InterestQuiz.QUESTIONS.length + "}")) return null;
        int[] answer = new int[value.length()];
        for (int i = 0; i < value.length(); i++) answer[i] = value.charAt(i) - '0';
        return answer;
    }

    private TextView addText(CharSequence value, int appearance) {
        return addText(content, value, appearance);
    }

    private TextView addText(LinearLayout parent, CharSequence value, int appearance) {
        TextView text = new TextView(this);
        TextViewCompat.setTextAppearance(text, appearance);
        text.setText(value);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(12);
        parent.addView(text, params);
        return text;
    }

    private MaterialButton addButton(int label, Runnable action) {
        MaterialButton button = new MaterialButton(this);
        button.setText(label);
        button.setOnClickListener(view -> action.run());
        content.addView(button, new LinearLayout.LayoutParams(-1, -2));
        return button;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putIntArray("choices", choices);
        state.putInt("step", step);
        super.onSaveInstanceState(state);
    }

    private static final class Radar extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final int[] values;
        private final int maximum;
        private final int outline;
        private final int fill;
        private final int ink;
        private final int labelInk;
        private final String[] labels = new String[LABELS.length];

        Radar(Context context, int[] values, int maximum) {
            super(context);
            this.values = values;
            this.maximum = maximum;
            outline = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutline);
            fill = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimaryContainer);
            ink = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary);
            labelInk = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface);
            for (int i = 0; i < labels.length; i++) labels[i] = context.getString(LABELS[i]);
            labels[5] = context.getString(R.string.my_interest_games_short);
        }

        private long start;
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            long now = android.os.SystemClock.uptimeMillis();
            if (start == 0) start = now;
            float t = Math.min(1f, (now - start) / 780f);
            if (android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled()) t = 1;
            drawChart(canvas, getResources().getDisplayMetrics().density, getWidth()/2f, getHeight()/2f,
                    1 - (1-t)*(1-t)*(1-t), false);
            if (t < 1) postInvalidateOnAnimation();
        }

        private void drawChart(Canvas canvas, float density, float cx, float cy, float progress, boolean print) {
            float radius = Math.max(0, Math.min(cx - 53 * density, cy - 28 * density));
            paint.setStrokeWidth(density);
            paint.setColor(print ? 0xffdccab4 : outline);
            paint.setStyle(Paint.Style.STROKE);
            for (int ring = 1; ring <= 3; ring++) {
                polygon(cx, cy, radius * ring / 3, false);
                canvas.drawPath(path, paint);
            }
            for (int i = 0; i < labels.length; i++) {
                double angle = angle(i);
                canvas.drawLine(cx, cy, cx + radius * (float) Math.cos(angle),
                        cy + radius * (float) Math.sin(angle), paint);
            }
            polygon(cx, cy, radius * progress, true);
            paint.setColor(print ? 0xfff2d6bb : fill);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawPath(path, paint);
            paint.setColor(print ? 0xffa1392e : ink);
            paint.setStrokeWidth(2 * density);
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < values.length; i++) {
                if (values[i] == 0) continue;
                float length = radius * progress * values[i] / maximum;
                float x = cx + length * (float) Math.cos(angle(i));
                float y = cy + length * (float) Math.sin(angle(i));
                canvas.drawCircle(x, y, 3 * density, paint);
            }
            paint.setColor(print ? 0xff392822 : labelInk);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(12 * density);
            for (int i = 0; i < labels.length; i++) {
                double angle = angle(i);
                float x = cx + (radius + 29 * density) * (float) Math.cos(angle);
                float y = cy + (radius + 14 * density) * (float) Math.sin(angle);
                canvas.drawText(labels[i], x, y - (paint.descent() + paint.ascent()) / 2, paint);
            }
        }

        private void polygon(float cx, float cy, float radius, boolean score) {
            path.reset();
            for (int i = 0; i < values.length; i++) {
                float length = score ? radius * values[i] / maximum : radius;
                float x = cx + length * (float) Math.cos(angle(i));
                float y = cy + length * (float) Math.sin(angle(i));
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            path.close();
        }

        private double angle(int axis) { return -Math.PI / 2 + axis * Math.PI / 3; }
    }
}
