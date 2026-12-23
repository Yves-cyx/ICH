package com.yingjian.feiyi.ui;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Parcelable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.data.Models.*;
import com.yingjian.feiyi.databinding.*;
import com.yingjian.feiyi.feature.craft.CraftWorks;
import com.yingjian.feiyi.navigation.AppNavigator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class MainActivity extends AppCompatActivity {
    private static final int CATALOG_SLOTS = 50;
    private enum Experience { STAGE, CREATE }
    private enum MyPage { HOME, FAVORITES, WORKS }

    private ActivityMainBinding shell;
    private FeiyiViewModel model;
    private PageAuthBinding auth;
    private PageDiscoverBinding discover;
    private PageStageBinding stage;
    private PageProfileBinding profile;
    private PageMyCollectionBinding collection;
    private PageDetailBinding detail;
    private CatalogAdapter catalogCards;
    private CatalogCoverLoader catalogCovers;
    private WorksAdapter workCards;
    private CloudCraftWorksAdapter cloudCraftCards;
    private LocalWorksAdapter localWorkCards;
    private String pendingWorkExport;
    private boolean pendingMount;
    private boolean registering;
    private boolean lit;
    private boolean updatingStage;
    private boolean catalogRequested;
    private boolean authRequested;
    private boolean assistantAfterLogin;
    private String assistantTopic;
    private boolean cloudWorks;
    private int kindIndex;
    private boolean oldestFirst;
    private int scanVersion;
    private static final java.util.concurrent.ExecutorService SAVED_FILES =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    private String[] craftKinds() {
        return new String[]{"全部", getString(R.string.paper_cutting),getString(R.string.craft_dye_title),
                getString(R.string.craft_type_title)};
    }

    private void workTools() {
        collection.workKind.setOnClickListener(v -> {
            var menu = new android.widget.PopupMenu(this, v);
            String[] names = craftKinds();
            for (int i=0; i<names.length; i++) menu.getMenu().add(0,i,0,names[i]);
            menu.setOnMenuItemClickListener(item -> {
                kindIndex = item.getItemId();
                renderCollection();
                return true;
            });
            menu.show();
        });
        collection.workOrder.setOnClickListener(v -> {
            oldestFirst = !oldestFirst;
            renderCollection();
        });
    }

    private void scanLocal() {
        int version = ++scanVersion;
        var app = getApplicationContext();
        var current = collection;
        SAVED_FILES.execute(() -> {
            var files = CraftWorks.listSaved(app);
            runOnUiThread(() -> {
                if (version != scanVersion || isDestroyed() || current != collection ||
                        cloudWorks || myPage != MyPage.WORKS) return;
                var shown = new java.util.ArrayList<>(Arrays.asList(files));
                String selection = craftKinds()[kindIndex];
                if (kindIndex != 0) shown.removeIf(work -> !selection.equals(work.title()));
                if (oldestFirst) Collections.reverse(shown);
                localWorkCards.submitList(shown);
                visible(current.workKind,true);
                visible(current.workOrder,true);
                current.workKind.setText(selection + "  ▾");
                current.workOrder.setText(oldestFirst ? "最早优先 ↑" : "最新优先 ↓");
                current.workTotal.setText(shown.size()+" 件");
                visible(current.workTools, files.length > 0);
                showText(current.note, files.length==0 ? getString(R.string.craft_no_works)
                        : shown.isEmpty() ? "还没有「" + selection + "」作品" : null);
                visible(current.action,shown.isEmpty());
                if (shown.isEmpty()) {
                    current.action.setText(R.string.craft_workshop);
                    current.action.setOnClickListener(view -> AppNavigator.openCraftWorkshop(this));
                }
            });
        });
    }

    private ProfileIllustration.Art studyArt;
    private boolean loadingStudy;
    private int previousBar;
    private android.graphics.drawable.Drawable previousForeground;
    private boolean previousDarkIcons;
    private ColorStateList previousIcons, previousLabels, previousIndicator;

    private void styleStudy(boolean entering) {
        var bar = androidx.core.view.WindowCompat.getInsetsController(getWindow(),shell.getRoot());
        var nav = shell.navigation;
        if (entering) {
            previousBar = getWindow().getStatusBarColor();
            previousDarkIcons = bar.isAppearanceLightStatusBars();
            previousIcons = nav.getItemIconTintList();
            previousLabels = nav.getItemTextColor();
            previousIndicator = nav.getItemActiveIndicatorColor();
            getWindow().setStatusBarColor(0xff211a12);
            bar.setAppearanceLightStatusBars(false);
            ColorStateList ink = new ColorStateList(
                    new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
                    new int[]{getColor(R.color.study_ink),getColor(R.color.study_caption)});
            nav.setItemIconTintList(ink);
            nav.setItemTextColor(ink);
            nav.setItemActiveIndicatorColor(ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
            View current = nav.findViewById(R.id.tab_profile);
            previousForeground = current.getForeground();
            current.setForeground(getDrawable(R.drawable.study_underline));
        } else {
            getWindow().setStatusBarColor(previousBar);
            bar.setAppearanceLightStatusBars(previousDarkIcons);
            nav.setItemIconTintList(previousIcons);
            nav.setItemTextColor(previousLabels);
            nav.setItemActiveIndicatorColor(previousIndicator);
            nav.findViewById(R.id.tab_profile).setForeground(previousForeground);
        }
        nav.getMenu().findItem(R.id.tab_discover).setIcon(entering ? R.drawable.ic_study_book : R.drawable.ic_discover);
        nav.getMenu().findItem(R.id.tab_stage).setIcon(entering ? R.drawable.ic_study_star : R.drawable.ic_stage);
        nav.getMenu().findItem(R.id.tab_profile).setIcon(entering ? R.drawable.ic_study_me : R.drawable.ic_profile);
    }

    private void loadStudy() {
        if (studyArt != null) {
            studyArt.apply(profile);
            return;
        }
        if (loadingStudy) return;
        loadingStudy = true;
        var resources = getResources();
        SAVED_FILES.execute(() -> {
            var art = new ProfileIllustration.Art(resources);
            runOnUiThread(() -> {
                loadingStudy = false;
                if (isDestroyed()) return;
                studyArt = art;
                if (profile != null) {
                    art.apply(profile);
                    if (profile.avatar.getDrawable() == null) renderAvatar(null);
                }
            });
        });
    }

    private void stat(android.widget.TextView view, String value,String label) {
        String number = value.length()==1 && Character.isDigit(value.charAt(0)) ? "0"+value : value;
        var text = new android.text.SpannableString(number+"\n"+label);
        text.setSpan(new android.text.style.RelativeSizeSpan(1.74f),0,number.length(),0);
        text.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.ITALIC),0,number.length(),0);
        text.setSpan(new android.text.style.ForegroundColorSpan(getColor(R.color.study_ink)),0,number.length(),0);
        view.setText(text);
        view.setContentDescription(label + "，" + value);
    }

    private void refreshCounts() {
        if (profile==null) return;
        var ids = model.favoriteIds.getValue();
        stat(profile.favoriteStat,!Boolean.TRUE.equals(model.signedIn.getValue()) || ids == null || (ids.isEmpty() &&
                (Boolean.TRUE.equals(model.favoritesLoading.getValue()) || model.favoritesNote.getValue()!=null))
                ? "—" : String.valueOf(ids.size()),"收藏");
        var book = Passport.book(this,model.profileScope());
        int earned = Passport.count(book);
        stat(profile.sealStat,String.valueOf(earned),"已集印章");
        profile.sealShelf.stamps(book);
        profile.passport.setContentDescription("我的印谱，非遗探索护照，已集"+earned+"枚印章");
    }

    private void countLocal() {
        var page = profile;
        var app = getApplicationContext();
        SAVED_FILES.execute(() -> {
            int total = CraftWorks.savedCount(app);
            runOnUiThread(() -> {
                if (page == profile && !isDestroyed()) stat(page.workStat,String.valueOf(total),"本机作品");
            });
        });
    }
    private MyPage myPage = MyPage.HOME;
    private int tab = R.id.tab_discover;
    private String catalogQuery = "";
    private Parcelable catalogPosition;
    private long detailId;
    private String appliedAccent = "cinnabar";
    private Experience experience = Experience.STAGE;
    private final ActivityResultLauncher<Intent> passport = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
                if (result.getData().getBooleanExtra("quiz", false)) {
                    startActivity(PersonalityActivity.intent(this, model.profileScope(), model.favorites()));
                } else {
                    catalogQuery = "";
                    catalogPosition = null;
                    shell.navigation.setSelectedItemId(R.id.tab_discover);
                }
            });
    private final ActivityResultLauncher<Intent> assistant = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    long id = result.getData().getLongExtra("heritage", 0);
                    if (id > 0 && detailId != id) showDetail(id);
                    return;
                }
                if (result.getResultCode() != RESULT_FIRST_USER) return;
                assistantAfterLogin = true;
                authRequested = true;
                registering = false;
                model.logout();
            });
    private final ActivityResultLauncher<String> chooseAvatar = registerForActivityResult(
            new ActivityResultContracts.GetContent(), uri -> {
                if (uri == null) return;
                new Thread(() -> {
                    Bitmap image = ProfileAvatar.decode(this, uri);
                    runOnUiThread(() -> confirmAvatar(image));
                }, "profile-avatar").start();
            });
    private final ActivityResultLauncher<Void> takeAvatar = registerForActivityResult(
            new ActivityResultContracts.TakePicturePreview(), image -> {
                if (image != null) confirmAvatar(image);
            });
    private final ActivityResultLauncher<String> exportWork = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("image/png"), destination -> {
                String filename = pendingWorkExport;
                pendingWorkExport = null;
                boolean mount=pendingMount;
                pendingMount=false;
                if (destination == null || filename == null) return;
                new Thread(() -> {
                    boolean saved = mount ? WorkGallery.export(getApplicationContext(),filename,destination)
                            : CraftWorks.exportSaved(this, filename, destination);
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Snackbar.make(shell.content, saved ? R.string.my_work_exported
                                    : R.string.craft_work_save_failed, Snackbar.LENGTH_SHORT).show();
                        }
                    });
                }, "work-export").start();
            });

    @Override protected void onCreate(Bundle savedState) {
        var cachedPrefs = getSharedPreferences("member_preferences", Context.MODE_PRIVATE);
        applyNightMode(cachedPrefs.getString("themeMode", "system"));
        appliedAccent = cachedPrefs.getString("accentColor", "cinnabar");
        if ("indigo".equals(appliedAccent)) getTheme().applyStyle(R.style.ThemeOverlay_Yingjian_Indigo, true);
        else if ("amber".equals(appliedAccent)) getTheme().applyStyle(R.style.ThemeOverlay_Yingjian_Amber, true);
        super.onCreate(savedState);
        shell = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(shell.getRoot());
        model = new ViewModelProvider(this).get(FeiyiViewModel.class);
        catalogCovers = CatalogCoverLoader.get(this);
        if (savedState != null) {
            tab = savedState.getInt("tab", R.id.tab_discover);
            catalogQuery = savedState.getString("catalogQuery", "");
            catalogPosition = savedState.getParcelable("catalogPosition");
            detailId = savedState.getLong("detail");
            registering = savedState.getBoolean("register");
            lit = savedState.getBoolean("lit");
            authRequested = savedState.getBoolean("myAuth");
            assistantAfterLogin = savedState.getBoolean("assistantAfterLogin");
            assistantTopic = savedState.getString("assistantTopic");
            cloudWorks = savedState.getBoolean("myCloud");
            kindIndex = savedState.getInt("workKind");
            oldestFirst = savedState.getBoolean("oldestFirst");
            pendingWorkExport = savedState.getString("myWorkExport");
            pendingMount=savedState.getBoolean("workMount");
            myPage = MyPage.valueOf(savedState.getString("myPage", MyPage.HOME.name()));
            experience = Experience.CREATE.name().equals(savedState.getString("experience"))
                    ? Experience.CREATE : Experience.STAGE;
        }
        shell.navigation.setOnItemSelectedListener(item -> {
            detailId = 0;
            int selected = item.getItemId();
            if (selected == R.id.tab_stage && tab != selected) experience = Experience.STAGE;
            if (selected == R.id.tab_profile && tab != selected) myPage = MyPage.HOME;
            tab = selected;
            showTab();
            return true;
        });
        shell.navigation.setOnItemReselectedListener(item -> {
            if (detailId != 0) {
                detailId = 0;
                showTab();
            }
        });
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (detailId != 0) {
                    detailId = 0;
                    showTab();
                } else if (auth != null && registering) {
                    setRegisterMode(false);
                } else if (auth != null) {
                    authRequested = false;
                    assistantAfterLogin = false;
                    showTab();
                } else if (tab == R.id.tab_profile && myPage != MyPage.HOME) {
                    openMyPage(MyPage.HOME);
                } else if (tab != R.id.tab_discover) {
                    shell.navigation.setSelectedItemId(R.id.tab_discover);
                } else {
                    finish();
                }
            }
        });
        observeModel();
    }

    private void observeModel() {
        model.signedIn.observe(this, signedIn -> {
            if (!signedIn && authRequested) {
                showAuth();
                return;
            }
            if (signedIn) authRequested = false;
            if (detailId != 0) showDetail(detailId);
            else {
                if (shell.navigation.getSelectedItemId() == tab) showTab();
                else shell.navigation.setSelectedItemId(tab);
            }
            if (signedIn && assistantAfterLogin) {
                assistantAfterLogin = false;
                launchGuide();
            }
        });
        model.busy.observe(this, busy -> {
            visible(shell.progress, busy);
            if (auth != null) auth.submit.setEnabled(!busy);
            if (stage != null) stage.saveWork.setEnabled(!busy);
        });
        model.authError.observe(this, error -> {
            if (auth != null) showText(auth.error, error);
        });
        model.catalog.observe(this, ignored -> renderCatalog());
        model.catalogNote.observe(this, ignored -> renderCatalog());
        model.favoriteIds.observe(this, ignored -> { renderDetail(); refreshCounts(); });
        model.favoriteItems.observe(this, ignored -> renderCollection());
        model.favoritesNote.observe(this, ignored -> renderCollection());
        model.favoritesLoading.observe(this, ignored -> { renderCollection(); refreshCounts(); });
        model.detail.observe(this, ignored -> renderDetail());
        model.detailNote.observe(this, ignored -> renderDetail());
        model.profile.observe(this, ignored -> renderProfile());
        model.preferences.observe(this, prefs -> {
            if (prefs == null) return;
            applyNightMode(prefs.themeMode());
            if (!prefs.accentColor().equals(appliedAccent)) {
                appliedAccent = prefs.accentColor();
                recreate();
            }
        });
        model.works.observe(this, ignored -> renderCollection());
        model.craftWorks.observe(this, ignored -> renderCollection());
        model.worksNote.observe(this, ignored -> renderCollection());
        model.worksLoading.observe(this, ignored -> renderCollection());
        model.profileNote.observe(this, ignored -> renderProfile());
        model.message.observe(this, message -> {
            if (message == null) return;
            Snackbar reminder = Snackbar.make(shell.content, message, Snackbar.LENGTH_LONG);
            if (shell.navigation.isShown()) reminder.setAnchorView(shell.navigation);
            reminder.show();
            model.message.setValue(null);
        });
        model.savedWork.observe(this, saved -> {
            if (saved == null) return;
            renderStage();
            model.savedWork.setValue(null);
        });
    }

    private void showAuth() {
        clearPage();
        visible(shell.toolbar, false);
        visible(shell.navigation, false);
        auth = PageAuthBinding.inflate(getLayoutInflater(), shell.content, false);
        Work poster = new Work();
        poster.name = "host";
        poster.x = .37f;
        auth.hero.showWork(poster, true, false);
        setRegisterMode(registering);
        auth.switchMode.setOnClickListener(view -> {
            model.authError.setValue(null);
            setRegisterMode(!registering);
        });
        auth.submit.setOnClickListener(view -> {
            hideKeyboard();
            model.authenticate(value(auth.username).trim(), value(auth.password), registering);
        });
        auth.guestAccess.setOnClickListener(view -> {
            authRequested = false;
            assistantAfterLogin = false;
            registering = false;
            hideKeyboard();
            showTab();
        });
        showText(auth.error, model.authError.getValue());
        auth.submit.setEnabled(!Boolean.TRUE.equals(model.busy.getValue()));
        replace(auth.getRoot(), false);
    }

    private void setRegisterMode(boolean enabled) {
        registering = enabled;
        auth.submit.setText(enabled ? R.string.register : R.string.login);
        auth.switchMode.setText(enabled ? R.string.back_to_login : R.string.register);
    }

    private void showTab() {
        clearPage();
        visible(shell.toolbar, true);
        visible(shell.navigation, true);
        shell.toolbar.setNavigationIcon(null);
        shell.toolbar.setNavigationOnClickListener(null);
        shell.toolbar.setTitle(R.string.app_name);
        if (tab == R.id.tab_stage) {
            shell.toolbar.setTitle(R.string.experience);
            showExperience();
        } else if (tab == R.id.tab_profile) {
            shell.toolbar.setTitle(R.string.profile);
            if (myPage == MyPage.HOME) showProfile();
            else showCollection();
        } else {
            showDiscover();
        }
    }

    private void showDiscover() {
        visible(shell.toolbar, false);
        discover = PageDiscoverBinding.inflate(getLayoutInflater(), shell.content, false);
        catalogCards = new CatalogAdapter(catalogCovers, entry -> {
            hideKeyboard();
            showDetail(entry.id);
        });
        int spans = getResources().getConfiguration().screenWidthDp >= 600 ? 3 : 2;
        discover.items.setLayoutManager(new GridLayoutManager(this, spans));
        discover.items.setAdapter(catalogCards);
        discover.searchQuery.setText(catalogQuery);
        discover.searchQuery.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                catalogQuery = text.toString();
                catalogPosition = null;
                discover.items.scrollToPosition(0);
                renderCatalog();
            }
            @Override public void afterTextChanged(Editable text) {}
        });
        discover.searchQuery.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            hideKeyboard();
            discover.getRoot().requestFocus();
            return true;
        });
        discover.clearSearch.setOnClickListener(view -> discover.searchQuery.setText(""));
        discover.retry.setOnClickListener(view -> model.loadCatalog());
        replace(discover.getRoot(), true);
        discover.getRoot().requestFocus();
        renderCatalog();
        if (!catalogRequested) {
            catalogRequested = true;
            model.loadCatalog();
        }
    }

    private void renderCatalog() {
        if (discover == null) return;
        boolean searching = !CatalogSearch.normalize(catalogQuery).isEmpty();
        List<Heritage> matches = CatalogSearch.match(model.catalog.getValue(), catalogQuery);
        String note = model.catalogNote.getValue();
        boolean catalogReady = !model.catalog.getValue().isEmpty() || note != null;
        List<CatalogAdapter.Slot> cards = new ArrayList<>();
        for (Heritage entry : matches) cards.add(new CatalogAdapter.Slot(entry.id, entry));
        if (!searching && catalogReady) {
            for (int slot = cards.size(); slot < CATALOG_SLOTS; slot++) {
                cards.add(new CatalogAdapter.Slot(-1L - slot, null));
            }
        }
        boolean firstContent = !matches.isEmpty()
                && catalogCards.getCurrentList().stream().noneMatch(card -> card.entry() != null);
        PageDiscoverBinding page = discover;
        catalogCards.submitList(cards, () -> {
            if (discover != page) return;
            if (catalogPosition != null && !matches.isEmpty()) {
                page.items.getLayoutManager().onRestoreInstanceState(catalogPosition);
                catalogPosition = null;
            } else if (firstContent) {
                page.items.scrollToPosition(0);
            }
        });
        page.count.setText(getString(searching ? R.string.catalog_search_count : R.string.catalog_count, matches.size()));
        visible(page.clearSearch, !catalogQuery.isEmpty());
        if (searching && matches.isEmpty() && !model.catalog.getValue().isEmpty()) {
            note = getString(R.string.catalog_empty_search);
        }
        showText(page.message, note);
        visible(page.retry, model.catalogNote.getValue() != null);
    }

    private void showDetail(long id) {
        clearPage();
        detailId = id;
        visible(shell.toolbar, false);
        visible(shell.navigation, false);
        detail = PageDetailBinding.inflate(getLayoutInflater(), shell.content, false);
        detail.detailBack.setOnClickListener(view -> getOnBackPressedDispatcher().onBackPressed());
        detail.favorite.setOnClickListener(view -> {
            if (!Boolean.TRUE.equals(model.signedIn.getValue())) {
                requestSignIn();
                return;
            }
            Heritage entry = model.detail.getValue();
            if (entry == null || entry.id != id) return;
            model.toggleFavorite(entry);
        });
        detail.askGuide.setOnClickListener(v -> {
            Heritage entry = model.detail.getValue();
            if (entry != null && entry.id == id) openAssistant(entry.title);
        });
        detail.retry.setOnClickListener(view -> model.openHeritage(id));
        replace(detail.getRoot(), true);
        model.openHeritage(id);
        model.ensureFavoritesLoaded();
        renderDetail();
    }

    private void renderDetail() {
        if (detail == null) return;
        Heritage entry = model.detail.getValue();
        String note = model.detailNote.getValue();
        boolean ready = entry != null && entry.id == detailId;
        visible(detail.askGuide, ready);
        visible(detail.coverFrame, ready);
        visible(detail.introHeading, ready);
        visible(detail.title, ready);
        detail.favorite.setVisibility(ready ? View.VISIBLE : View.INVISIBLE);
        if (ready) {
            Passport.earn(this, Passport.Stamp.READ);
            catalogCovers.bind(detail.cover, detail.art, entry);
            showText(detail.meta, CatalogAdapter.metaLabel(detail.getRoot(), entry));
            detail.title.setText(entry.title);
            String body = entry.description;
            detail.body.setText(CatalogSearch.normalize(body).isEmpty()
                    ? getString(R.string.catalog_detail_missing) : body);
            boolean hasFeatures = entry.features != null && !entry.features.trim().isEmpty();
            visible(detail.featuresHeading, hasFeatures);
            showText(detail.features, hasFeatures ? entry.features.trim() : null);
            boolean hasBackground = entry.background != null && !entry.background.trim().isEmpty();
            visible(detail.backgroundHeading, hasBackground);
            showText(detail.background, hasBackground ? entry.background.trim() : null);
            renderDetailExperiences(entry.experiences);
            renderDetailSources(entry.sources);
            renderFavorite(model.isFavorite(detailId));
        } else {
            visible(detail.meta, false);
            visible(detail.featuresHeading, false);
            visible(detail.features, false);
            visible(detail.backgroundHeading, false);
            visible(detail.background, false);
            visible(detail.experiencesHeading, false);
            visible(detail.experiencesList, false);
            visible(detail.sourcesHeading, false);
            visible(detail.sourcesList, false);
            detail.body.setText(note == null ? getString(R.string.catalog_detail_loading) : note);
        }
        visible(detail.retry, note != null);
    }

    private void renderDetailExperiences(List<HeritageExperience> experiences) {
        detail.experiencesList.removeAllViews();
        boolean has = experiences != null && !experiences.isEmpty();
        visible(detail.experiencesHeading, has);
        visible(detail.experiencesList, has);
        if (!has) return;
        for (HeritageExperience exp : experiences) {
            if (exp == null || exp.type == null) continue;
            var button = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            if ("stage".equals(exp.type)) {
                button.setText(R.string.catalog_experience_stage);
                button.setOnClickListener(v -> {
                    detailId = 0;
                    experience = Experience.STAGE;
                    shell.navigation.setSelectedItemId(R.id.tab_stage);
                });
            } else if ("viewer".equals(exp.type)) {
                button.setText(R.string.catalog_experience_viewer);
                button.setOnClickListener(v -> AppNavigator.openViewer(this, exp.assetId));
            } else if ("drawing".equals(exp.type)) {
                button.setText(R.string.catalog_experience_drawing);
                button.setOnClickListener(v -> AppNavigator.openCraftWorkshop(this));
            } else {
                continue;
            }
            detail.experiencesList.addView(button, new android.widget.LinearLayout.LayoutParams(-2, -2));
        }
        boolean any = detail.experiencesList.getChildCount() > 0;
        visible(detail.experiencesHeading, any);
        visible(detail.experiencesList, any);
    }

    private void renderDetailSources(List<HeritageSource> sources) {
        detail.sourcesList.removeAllViews();
        boolean has = sources != null && !sources.isEmpty();
        visible(detail.sourcesHeading, has);
        visible(detail.sourcesList, has);
        if (!has) return;
        for (HeritageSource source : sources) {
            if (source == null || source.url == null || source.url.trim().isEmpty()) continue;
            String url = source.url.trim();
            if (!url.startsWith("https://") && !url.startsWith("http://")) continue;
            var button = new MaterialButton(this, null, com.google.android.material.R.attr.borderlessButtonStyle);
            button.setText(source.title != null && !source.title.trim().isEmpty() ? source.title : url);
            button.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
                } catch (android.content.ActivityNotFoundException unavailable) {
                    Snackbar.make(detail.getRoot(), R.string.my_recommendation_link_unavailable, Snackbar.LENGTH_SHORT).show();
                }
            });
            detail.sourcesList.addView(button, new android.widget.LinearLayout.LayoutParams(-2, -2));
        }
        boolean any = detail.sourcesList.getChildCount() > 0;
        visible(detail.sourcesHeading, any);
        visible(detail.sourcesList, any);
    }

    private void renderFavorite(boolean selected) {
        var button = detail.favorite;
        button.setSelected(selected);
        button.setText(selected ? R.string.catalog_favorited : R.string.catalog_favorite);
        button.setContentDescription(getString(selected ? R.string.catalog_unfavorite : R.string.catalog_favorite));
        button.setIconResource(selected ? R.drawable.ic_catalog_bookmark_filled : R.drawable.ic_catalog_bookmark);
        int tint = MaterialColors.getColor(button, selected
                ? com.google.android.material.R.attr.colorPrimary
                : com.google.android.material.R.attr.colorOnSurface);
        button.setTextColor(tint);
        button.setIconTint(ColorStateList.valueOf(tint));
    }

    private void showExperience() {
        stage = PageStageBinding.inflate(getLayoutInflater(), shell.content, false);
        stage.stage.setOnClickListener(view -> setExperience(Experience.STAGE));
        stage.gallery.setOnClickListener(view -> AppNavigator.openViewer(this, null));
        stage.askGuide.setOnClickListener(v -> openAssistant("皮影戏"));
        stage.waterfall.setOnClickListener(view -> AppNavigator.openWaterfall(this));
        stage.workshop.setOnClickListener(view -> AppNavigator.openCraftWorkshop(this));
        stage.create.setOnClickListener(view -> setExperience(Experience.CREATE));
        stage.light.setOnClickListener(view -> {
            lit = !lit;
            renderStage();
            stage.stageView.setAlpha(.72f);
            stage.stageView.animate().alpha(1f).setDuration(240).start();
        });
        stage.shape.setOnCheckedStateChangeListener((group, checked) -> {
            if (updatingStage || checked.isEmpty()) return;
            int id = checked.get(0);
            model.draft.shape = id == R.id.warrior ? "warrior" : id == R.id.lady ? "lady" : "scholar";
            renderStage();
        });
        stage.palette.setOnCheckedStateChangeListener((group, checked) -> {
            if (updatingStage || checked.isEmpty()) return;
            int id = checked.get(0);
            model.draft.palette = id == R.id.indigo ? "indigo" : id == R.id.amber ? "amber" : "cinnabar";
            renderStage();
        });
        stage.moveLeft.setOnClickListener(view -> move(-.05f, 0));
        stage.moveRight.setOnClickListener(view -> move(.05f, 0));
        stage.moveUp.setOnClickListener(view -> move(0, -.05f));
        stage.moveDown.setOnClickListener(view -> move(0, .05f));
        stage.rotation.addOnChangeListener((slider, angle, fromUser) -> {
            if (!fromUser) return;
            model.draft.angle = angle;
            stage.stageView.invalidate();
        });
        stage.workName.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!updatingStage) model.draft.name = s.toString();
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });
        stage.saveWork.setOnClickListener(view -> {
            hideKeyboard();
            if (!Boolean.TRUE.equals(model.signedIn.getValue())) {
                requestSignIn();
                return;
            }
            model.saveWork();
        });
        stage.newWork.setOnClickListener(view -> {
            model.draft = new Work();
            renderStage();
        });
        renderStage();
        replace(stage.getRoot(), true);
    }

    private void setExperience(Experience next) {
        experience = next;
        renderStage();
    }

    private void move(float dx, float dy) {
        model.draft.x = ShadowArtView.clamp(model.draft.x + dx, .08f, .92f);
        model.draft.y = ShadowArtView.clamp(model.draft.y + dy, .22f, .78f);
        stage.stageView.invalidate();
    }

    private void renderStage() {
        if (stage == null) return;
        boolean playing = experience == Experience.STAGE;
        boolean editing = experience == Experience.CREATE;
        stage.heading.setText(playing ? R.string.stage_title : R.string.create_title);
        stage.description.setText(playing ? R.string.stage_copy : R.string.create_copy);
        select(stage.stage, playing);
        select(stage.create, editing);
        visible(stage.light, playing);
        visible(stage.characters, editing);
        visible(stage.editor, editing);
        Work work = model.draft;
        if (playing) {
            work = new Work();
            work.name = "host";
            work.x = .36f;
        }
        stage.stageView.showWork(work, !playing || lit, editing);
        updatingStage = true;
        stage.shape.check("warrior".equals(work.shape) ? R.id.warrior : "lady".equals(work.shape) ? R.id.lady : R.id.scholar);
        if (editing) {
            stage.palette.check("indigo".equals(work.palette) ? R.id.indigo : "amber".equals(work.palette) ? R.id.amber : R.id.cinnabar);
            stage.rotation.setValue(Math.round(work.angle));
            if (!value(stage.workName).equals(work.name)) stage.workName.setText(work.name);
            stage.saveWork.setEnabled(!Boolean.TRUE.equals(model.busy.getValue()));
        }
        updatingStage = false;
    }

    private void select(MaterialButton button, boolean selected) {
        int fill = selected ? MaterialColors.getColor(button, com.google.android.material.R.attr.colorPrimaryContainer)
                : MaterialColors.getColor(button, com.google.android.material.R.attr.colorSurface);
        button.setBackgroundTintList(ColorStateList.valueOf(fill));
        button.setSelected(selected);
    }

    String journeyOwner() { return model.profileScope(); }

    private void showProfile() {
        profile = PageProfileBinding.inflate(getLayoutInflater(), shell.content, false);
        visible(shell.toolbar,false);
        styleStudy(true);
        loadStudy();
        ProfileIllustration.fitToScreen(profile);
        profile.workStat.setOnClickListener(v -> profile.myWorks.performClick());
        profile.sealStat.setOnClickListener(v -> profile.passport.performClick());
        stat(profile.workStat,"…","本机作品");
        countLocal();
        profile.avatarAction.setOnClickListener(view -> chooseAvatarSource());
        profile.edit.setOnClickListener(view -> {
            if (Boolean.TRUE.equals(model.signedIn.getValue())) editProfile();
            else requestSignIn();
        });
        profile.favorites.setOnClickListener(view -> openMyPage(MyPage.FAVORITES));
        profile.favoriteStat.setOnClickListener(view -> profile.favorites.performClick());
        profile.myWorks.setOnClickListener(view -> {
            cloudWorks = false;
            openMyPage(MyPage.WORKS);
        });
        profile.passport.setOnClickListener(view -> passport.launch(Passport.next(this, PassportActivity.class)));
        profile.personality.setOnClickListener(view -> {
            startActivity(PersonalityActivity.intent(this, model.profileScope(), model.favorites()));
        });
        profile.assistant.setOnClickListener(view -> openAssistant(null));
        profile.settings.setOnClickListener(view -> showSettings());
        replace(profile.getRoot(), true);
        renderProfile();
        renderAvatar(ProfileAvatar.load(this));
        model.loadProfile();
        model.ensureFavoritesLoaded();
    }

    private void renderProfile() {
        if (profile == null) return;
        refreshCounts();
        Profile person = model.profile.getValue();
        boolean signedIn = Boolean.TRUE.equals(model.signedIn.getValue());
        if (person == null) profile.name.setText(signedIn ? R.string.my_member : R.string.my_visitor);
        else profile.name.setText(person.nickname);
        showText(profile.account, person == null ? null : getString(R.string.account_label, person.username));
        showText(profile.bio, person == null ? null : person.bio);
        profile.edit.setText(signedIn ? R.string.edit_profile : R.string.login);
        profile.edit.setEnabled(!signedIn || person != null);
    }

    private void openMyPage(MyPage page) {
        myPage = page;
        showTab();
    }

    private void showCollection() {
        boolean works = myPage == MyPage.WORKS;
        shell.toolbar.setTitle(works ? R.string.my_works : R.string.catalog_favorite);
        shell.toolbar.setNavigationIcon(R.drawable.ic_back);
        shell.toolbar.setNavigationContentDescription(R.string.back);
        shell.toolbar.setNavigationOnClickListener(view -> openMyPage(MyPage.HOME));
        collection = PageMyCollectionBinding.inflate(getLayoutInflater(), shell.content, false);
        visible(collection.source, works);
        if (works) {
            collection.cards.setLayoutManager(new LinearLayoutManager(this));
            workCards = new WorksAdapter(this::workMenu);
            cloudCraftCards = new CloudCraftWorksAdapter(this::craftWorkMenu);
            collection.cards.setAdapter(new ConcatAdapter(workCards, cloudCraftCards));
            int columns = getResources().getConfiguration().screenWidthDp >= 600 ? 3 : 2;
            collection.localCards.setLayoutManager(new GridLayoutManager(this, columns));
            localWorkCards = new LocalWorksAdapter(this::previewLocalWork);
            collection.localCards.setAdapter(localWorkCards);
            workTools();
            collection.source.check(cloudWorks ? R.id.cloud : R.id.local);
            collection.source.addOnButtonCheckedListener((group, id, checked) -> {
                if (!checked) return;
                cloudWorks = id == R.id.cloud;
                if (cloudWorks) model.loadWorks();
                renderCollection();
            });
        } else {
            collection.cards.setLayoutManager(new GridLayoutManager(this, 2));
            collection.cards.setAdapter(new CatalogAdapter(catalogCovers, entry -> showDetail(entry.id)));
        }
        replace(collection.getRoot(), true);
        if (works && cloudWorks) model.loadWorks();
        if (!works) model.loadFavorites();
        renderCollection();
    }

    private void renderCollection() {
        if (collection == null) return;
        visible(collection.action, false);
        if (myPage == MyPage.FAVORITES) {
            CatalogAdapter adapter = (CatalogAdapter) collection.cards.getAdapter();
            if (!Boolean.TRUE.equals(model.signedIn.getValue())) {
                adapter.submitList(Collections.emptyList());
                showText(collection.note, getString(R.string.my_login_for_favorites));
                collection.action.setText(R.string.login);
                collection.action.setOnClickListener(view -> requestSignIn());
                visible(collection.action, true);
                return;
            }
            var favorites = new ArrayList<CatalogAdapter.Slot>();
            for (Heritage entry : model.favorites()) favorites.add(new CatalogAdapter.Slot(entry.id, entry));
            adapter.submitList(favorites);
            String note = model.favoritesNote.getValue();
            if (Boolean.TRUE.equals(model.favoritesLoading.getValue())) {
                note = getString(R.string.my_loading_favorites);
            } else if (note == null && favorites.isEmpty()) {
                note = getString(R.string.my_empty_favorites);
            }
            showText(collection.note, note);
            if (model.favoritesNote.getValue() != null) {
                collection.action.setText(R.string.reload);
                collection.action.setOnClickListener(view -> model.loadFavorites());
                visible(collection.action, true);
            } else if (favorites.isEmpty() && !Boolean.TRUE.equals(model.favoritesLoading.getValue())) {
                collection.action.setText(R.string.my_visit_catalog);
                collection.action.setOnClickListener(view -> shell.navigation.setSelectedItemId(R.id.tab_discover));
                visible(collection.action, true);
            }
            return;
        }

        visible(collection.cards, cloudWorks);
        visible(collection.localCards, !cloudWorks);
        if (!cloudWorks) {
            scanLocal();
            return;
        }
        ++scanVersion;
        visible(collection.workTools,false);

        if (!Boolean.TRUE.equals(model.signedIn.getValue())) {
            workCards.submitList(Collections.emptyList());
            cloudCraftCards.submitList(Collections.emptyList());
            showText(collection.note, getString(R.string.my_login_for_cloud));
            collection.action.setText(R.string.login);
            collection.action.setOnClickListener(view -> requestSignIn());
            visible(collection.action, true);
            return;
        }
        List<Work> works = model.works.getValue() == null ? Collections.emptyList() : model.works.getValue();
        List<CraftWork> craftWorks = model.craftWorks.getValue() == null
                ? Collections.emptyList() : model.craftWorks.getValue();
        workCards.submitList(works);
        cloudCraftCards.submitList(craftWorks);
        if (!Boolean.TRUE.equals(model.worksLoading.getValue()) && model.worksNote.getValue()==null
                && !(works.isEmpty() && craftWorks.isEmpty())) {
            visible(collection.workTools,true);
            visible(collection.workKind,false);
            visible(collection.workOrder,false);
            collection.workTotal.setText("云端作品   ·   "+(works.size()+craftWorks.size())+" 件");
        }
        String note = model.worksNote.getValue();
        if (Boolean.TRUE.equals(model.worksLoading.getValue())) note = getString(R.string.my_loading_cloud);
        else if (note == null && works.isEmpty() && craftWorks.isEmpty()) note = getString(R.string.my_empty_cloud);
        showText(collection.note, note);
        collection.action.setText(R.string.reload);
        collection.action.setOnClickListener(view -> model.loadWorks());
        visible(collection.action, model.worksNote.getValue() != null);
    }

    private void previewLocalWork(CraftWorks.SavedWork work) {
        var owner=journeyOwner();
        SAVED_FILES.execute(() -> {
            var image=CraftWorks.decodeImage(work.file(),2000);
            runOnUiThread(() -> {
                if(isFinishing() || isDestroyed() || myPage!=MyPage.WORKS ||
                        cloudWorks || !java.util.Objects.equals(owner,journeyOwner())) return;
                if(image==null) {
                    Snackbar.make(shell.content,R.string.craft_work_read_failed,Snackbar.LENGTH_SHORT).show();
                    return;
                }
                var meta=CraftWorks.parseMetadata(work.file());
                var cloud=model.craftWorks.getValue();
                boolean known=Boolean.TRUE.equals(model.signedIn.getValue()) && meta!=null && cloud!=null &&
                        cloud.stream().anyMatch(item -> meta.clientId().equals(item.clientId));
                var view=new WorkGallery(this,image,WorkGallery.name(this,work),meta==null?"":meta.kind());
                view.present((known?"本机及云端":"本机保存")+"  ·  "+work.date(),work,
                        () -> localWorkCards.notifyDataSetChanged(),
                        () -> exportLocal(work,false),() -> exportLocal(work,true),known ? null : () -> {
                            if (!Boolean.TRUE.equals(model.signedIn.getValue())) requestSignIn();
                            else model.uploadCraftWork(work);
                        });
            });
        });
    }

    private void exportLocal(CraftWorks.SavedWork work, boolean mount) {
        pendingWorkExport=work.file().getName();
        pendingMount=mount;
        exportWork.launch(WorkGallery.name(this,work).replace('/','_')+(mount?"-装裱":"")+".png");
    }

    private void craftWorkMenu(CraftWork work) {
        String[] choices = {getString(R.string.my_view_work), getString(R.string.remove)};
        new MaterialAlertDialogBuilder(this).setTitle(work.title).setItems(choices, (dialog, index) -> {
            if (index == 0) {
                model.loadCraftWorkImage(work.id, bytes -> {
                    if (isFinishing() || isDestroyed()) return;
                    Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (bitmap == null) {
                        Snackbar.make(shell.content, R.string.craft_work_read_failed, Snackbar.LENGTH_SHORT).show();
                        return;
                    }
                    new WorkGallery(this,bitmap,work.title==null?"云端作品":work.title,work.kind)
                            .present("云端作品",null,null,null,null,null);
                }, error -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Snackbar.make(shell.content, error, Snackbar.LENGTH_LONG).show();
                    }
                });
            } else {
                new MaterialAlertDialogBuilder(this).setTitle(R.string.my_delete_craft_work)
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.remove, (confirm, option) -> model.deleteCraftWork(work)).show();
            }
        }).show();
    }

    @Override protected void onResume() {
        super.onResume();
        if (profile != null) { renderProfile(); countLocal(); }
        if (collection != null && myPage == MyPage.WORKS && !cloudWorks) renderCollection();
    }

    private void requestSignIn() {
        registering = false;
        authRequested = true;
        showAuth();
    }

    private void launchGuide() {
        Intent request = Guide.intent(this, assistantTopic);
        Bundle titles = new Bundle();
        for (Heritage item : model.catalog.getValue()) {
            if (item.title != null && !item.title.trim().isEmpty() && titles.size() < 100)
                titles.putLong(item.title, item.id);
        }
        assistant.launch(request.putExtra("guideCatalog", titles));
    }

    private void openAssistant(String title) {
        assistantTopic = title;
        if (com.yingjian.feiyi.BuildConfig.DIRECT_AI_TEST || Boolean.TRUE.equals(model.signedIn.getValue())) {
            launchGuide();
            return;
        }
        new MaterialAlertDialogBuilder(this).setTitle(R.string.my_assistant)
                .setMessage(R.string.assistant_login_prompt)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.login, (dialog, which) -> {
                    assistantAfterLogin = true;
                    requestSignIn();
                }).show();
    }

    private void showSettings() {
        boolean signedIn = Boolean.TRUE.equals(model.signedIn.getValue());
        CharSequence[] items = signedIn
                ? new CharSequence[]{getText(R.string.my_preferences), getText(R.string.my_change_password),
                        getText(R.string.logout), getText(R.string.my_about)}
                : new CharSequence[]{getText(R.string.my_preferences), getText(R.string.login), getText(R.string.my_about)};
        new MaterialAlertDialogBuilder(this).setTitle(R.string.my_settings)
                .setItems(items, (dialog, index) -> {
                    if (index == 0) {
                        showPreferencesDialog();
                    } else if (signedIn && index == 1) {
                        showChangePasswordDialog();
                    } else if (index == items.length - 1) {
                        new MaterialAlertDialogBuilder(this).setTitle(R.string.my_about)
                                .setMessage(R.string.my_about_summary)
                                .setPositiveButton(android.R.string.ok, null).show();
                    } else if (signedIn) {
                        model.logout();
                    } else requestSignIn();
                }).show();
    }

    private void showPreferencesDialog() {
        Preferences current = model.preferences.getValue() == null ? Preferences.defaults() : model.preferences.getValue();
        DialogPreferencesBinding form = DialogPreferencesBinding.inflate(getLayoutInflater());
        form.themeMode.check("light".equals(current.themeMode()) ? R.id.theme_light
                : "dark".equals(current.themeMode()) ? R.id.theme_dark : R.id.theme_system);
        form.accentColor.check("indigo".equals(current.accentColor()) ? R.id.accent_indigo
                : "amber".equals(current.accentColor()) ? R.id.accent_amber : R.id.accent_cinnabar);
        form.assistantEnabled.setChecked(current.assistantEnabled());
        form.responseStyle.check("detailed".equals(current.responseStyle()) ? R.id.style_detailed : R.id.style_brief);
        new MaterialAlertDialogBuilder(this).setTitle(R.string.my_preferences)
                .setView(form.getRoot()).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    int themeId = form.themeMode.getCheckedRadioButtonId();
                    String theme = themeId == R.id.theme_light ? "light" : themeId == R.id.theme_dark ? "dark" : "system";
                    int accentId = form.accentColor.getCheckedRadioButtonId();
                    String accent = accentId == R.id.accent_indigo ? "indigo" : accentId == R.id.accent_amber ? "amber" : "cinnabar";
                    boolean enabled = form.assistantEnabled.isChecked();
                    String style = form.responseStyle.getCheckedRadioButtonId() == R.id.style_detailed ? "detailed" : "brief";
                    model.savePreferences(theme, accent, enabled, style);
                }).show();
    }

    private void applyNightMode(String mode) {
        int desired = "light".equals(mode) ? AppCompatDelegate.MODE_NIGHT_NO
                : "dark".equals(mode) ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        if (AppCompatDelegate.getDefaultNightMode() != desired) {
            AppCompatDelegate.setDefaultNightMode(desired);
        }
    }

    private void showChangePasswordDialog() {
        DialogPasswordBinding form = DialogPasswordBinding.inflate(getLayoutInflater());
        var dialog = new MaterialAlertDialogBuilder(this).setTitle(R.string.my_change_password)
                .setView(form.getRoot()).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null).show();
        var submit = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        submit.setOnClickListener(view -> {
            form.currentField.setError(null);
            form.newField.setError(null);
            form.confirmField.setError(null);
            String current = value(form.currentPassword);
            String next = value(form.newPassword);
            String confirm = value(form.confirmPassword);
            if (!validPassword(current)) {
                form.currentField.setError(getString(R.string.my_password_length_error));
                return;
            }
            if (!validPassword(next)) {
                form.newField.setError(getString(R.string.my_password_length_error));
                return;
            }
            if (current.equals(next)) {
                form.newField.setError(getString(R.string.my_password_same_error));
                return;
            }
            if (!next.equals(confirm)) {
                form.confirmField.setError(getString(R.string.my_password_mismatch_error));
                return;
            }
            submit.setEnabled(false);
            model.changePassword(current, next, () -> {
                if (!isFinishing() && !isDestroyed()) {
                    dialog.dismiss();
                    requestSignIn();
                }
            }, error -> {
                if (!isFinishing() && !isDestroyed()) {
                    submit.setEnabled(true);
                    form.currentField.setError(error);
                }
            });
        });
    }

    private boolean validPassword(String password) {
        return !password.trim().isEmpty()
                && password.length() >= 8
                && password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72;
    }

    private void chooseAvatarSource() {
        new MaterialAlertDialogBuilder(this).setTitle(R.string.my_local_avatar)
                .setItems(new CharSequence[]{getText(R.string.my_take_photo), getText(R.string.my_choose_photo)},
                        (dialog, index) -> {
                            try {
                                if (index == 0) takeAvatar.launch(null);
                                else chooseAvatar.launch("image/*");
                            } catch (android.content.ActivityNotFoundException unavailable) {
                                Snackbar.make(shell.content, R.string.my_avatar_failed, Snackbar.LENGTH_SHORT).show();
                            }
                        }).show();
    }

    private void saveAvatar(Bitmap image) {
        boolean saved = image != null && ProfileAvatar.store(this, image);
        runOnUiThread(() -> {
            if (isDestroyed() || isFinishing()) return;
            if (saved) renderAvatar(ProfileAvatar.load(this));
            else Snackbar.make(shell.content, R.string.my_avatar_failed, Snackbar.LENGTH_SHORT).show();
        });
    }

    private void confirmAvatar(Bitmap image) {
        if (isFinishing() || isDestroyed()) return;
        if (image == null) {
            Snackbar.make(shell.content, R.string.my_avatar_failed, Snackbar.LENGTH_SHORT).show();
            return;
        }
        int side = Math.min(image.getWidth(), image.getHeight());
        Bitmap square = Bitmap.createBitmap(image, (image.getWidth() - side) / 2,
                (image.getHeight() - side) / 2, side, side);
        var preview = new ImageView(this);
        preview.setImageBitmap(square);
        preview.setAdjustViewBounds(true);
        preview.setMaxHeight(Math.round(260 * getResources().getDisplayMetrics().density));
        preview.setContentDescription(getString(R.string.my_avatar_preview));
        new MaterialAlertDialogBuilder(this).setTitle(R.string.my_avatar_preview)
                .setView(preview).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dialog, which) ->
                        new Thread(() -> saveAvatar(square), "profile-avatar").start())
                .show();
    }

    private void renderAvatar(Bitmap image) {
        if (profile == null) return;
        // A null Bitmap would still install a non-null BitmapDrawable, preventing
        // loadStudy from filling in the default portrait when the art arrives.
        if (image == null && studyArt == null) profile.avatar.setImageDrawable(null);
        else profile.avatar.setImageBitmap(image == null ? studyArt.pine : image);
    }

    private void editProfile() {
        Profile current = model.profile.getValue();
        if (current == null) return;
        DialogProfileBinding form = DialogProfileBinding.inflate(getLayoutInflater());
        form.nickname.setText(current.nickname);
        form.bio.setText(current.bio);
        var dialog = new MaterialAlertDialogBuilder(this).setTitle(R.string.edit_profile)
                .setView(form.getRoot()).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null).show();
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(view -> {
            String nickname = value(form.nickname).trim();
            if (nickname.isEmpty()) {
                form.nicknameField.setError("请输入昵称");
                return;
            }
            model.saveProfile(nickname, value(form.bio).trim());
            dialog.dismiss();
        });
    }

    private void workMenu(Work work) {
        String[] choices = {getString(R.string.edit_work), getString(R.string.remove)};
        new MaterialAlertDialogBuilder(this).setTitle(work.name).setItems(choices, (dialog, index) -> {
            if (index == 0) {
                model.draft = work.copy();
                shell.navigation.setSelectedItemId(R.id.tab_stage);
                setExperience(Experience.CREATE);
            } else {
                new MaterialAlertDialogBuilder(this).setTitle("删除这件皮影作品？")
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.remove, (confirm, option) -> model.deleteWork(work)).show();
            }
        }).show();
    }

    private void clearPage() {
        rememberCatalogPosition();
        auth = null;
        discover = null;
        stage = null;
        if (profile != null) styleStudy(false);
        profile = null;
        collection = null;
        detail = null;
    }

    private void rememberCatalogPosition() {
        if (discover != null && discover.items.getLayoutManager() != null) {
            catalogPosition = discover.items.getLayoutManager().onSaveInstanceState();
        }
    }

    private void replace(View view, boolean animate) {
        shell.content.removeAllViews();
        shell.content.addView(view);
        if (animate) {
            view.setAlpha(0f);
            view.animate().alpha(1f).setDuration(160).start();
        }
    }

    private void hideKeyboard() {
        ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(shell.content.getWindowToken(), 0);
    }

    private void visible(View view, boolean show) { view.setVisibility(show ? View.VISIBLE : View.GONE); }

    private void showText(TextView view, String text) {
        view.setText(text);
        visible(view, text != null && !text.isEmpty());
    }

    private String value(TextView field) { return field.getText() == null ? "" : field.getText().toString(); }

    @Override protected void onSaveInstanceState(Bundle out) {
        rememberCatalogPosition();
        out.putInt("tab", tab);
        out.putString("catalogQuery", catalogQuery);
        out.putParcelable("catalogPosition", catalogPosition);
        out.putLong("detail", detailId);
        out.putBoolean("register", registering);
        out.putBoolean("lit", lit);
        out.putBoolean("myAuth", authRequested);
        out.putBoolean("assistantAfterLogin", assistantAfterLogin);
        out.putString("assistantTopic", assistantTopic);
        out.putBoolean("myCloud", cloudWorks);
        out.putInt("workKind", kindIndex);
        out.putBoolean("oldestFirst", oldestFirst);
        out.putString("myWorkExport", pendingWorkExport);
        out.putBoolean("workMount",pendingMount);
        out.putString("myPage", myPage.name());
        out.putString("experience", experience.name());
        super.onSaveInstanceState(out);
    }
}
