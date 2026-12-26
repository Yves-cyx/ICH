package com.yingjian.feiyi.ui;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.yingjian.feiyi.ui.SceneBackdrop.Page;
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
import com.yingjian.feiyi.feature.sketch.SketchActivity;
import com.yingjian.feiyi.navigation.ExperienceLinks;
import com.yingjian.feiyi.navigation.ExperienceLinks.Target;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

// 管理页面切换和用户交互，通过 ViewModel 加载数据并提交修改。
public final class MainActivity extends AppCompatActivity {
    private final EditionController edition = new EditionController();
    private final CoverMotion covers = new CoverMotion();
    private enum ExplorePage { FEATURE, DIRECTORY, GUIDE }
    private enum Experience { HOME, STAGE, CREATE }
    private enum MyPage { HOME, FAVORITES, WORKS, HISTORY, ALBUM }

    // 外层布局常驻，当前页面的布局放在 shell.content 中。
    // 每一个 Binding 对应一个 XML 布局文件，同一时刻只有一个页面绑定不为 null，其余都是 null。
    private ActivityMainBinding shell;
    private Snackbar pageNotice;
    private FeiyiViewModel model;
    private PageAuthBinding auth;
    private PageDiscoverBinding discover;
    private PageCourtyardBinding courtyard;
    private boolean near;
    private boolean sceneReading;
    private Page scenePage = Page.PLAIN;
    private ExplorePage explorePage = ExplorePage.FEATURE;
    private PageExploreBinding explore;
    private PageStageBinding stage;
    private PageStudyBinding study;
    private PageProfileBinding folio;
    private ProfileViews profile;

    // Both the private home and the optional illustrated album use the same account actions.
    private record ProfileViews(androidx.core.widget.NestedScrollView root, View avatarAction,
            ImageView avatar, TextView name, TextView account, TextView bio, View edit, View history,
            View favorites, View myWorks, View passport, View personality, View assistant, View settings) {
        ProfileViews(PageStudyBinding v) {
            this(v.getRoot(), v.avatarAction, v.avatar, v.name, v.account, v.bio, v.edit, v.history,
                    v.favorites, v.myWorks, v.passport, v.personality, v.assistant, v.settings);
        }
        ProfileViews(PageProfileBinding v) {
            this(v.getRoot(), v.avatarAction, v.avatar, v.name, v.account, v.bio, v.edit, v.history,
                    v.favorites, v.myWorks, v.passport, v.personality, v.assistant, v.settings);
        }
    }
    private ProfileShelf shelf;
    private int profileScroll;
    private PageMyCollectionBinding collection;
    private PageDetailBinding detail;
    private CatalogCoverLoader catalogCovers;
    private WorksAdapter workCards;
    private CloudCraftWorksAdapter cloudCraftCards;
    private LocalWorksAdapter localWorkCards;
    private String pendingWorkExport;
    private boolean pendingMount;
    private boolean registering;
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

    private void loadStudy() {
        if (studyArt != null) {
            studyArt.apply(study);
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
                if (study != null) {
                    art.apply(study);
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
        if (study == null) return;
        var ids = new java.util.HashSet<>(model.favoriteIds.getValue());
        for (var entry : model.localFavorites()) ids.add(entry.id);
        boolean pending = Boolean.TRUE.equals(model.signedIn.getValue()) &&
                (Boolean.TRUE.equals(model.favoritesLoading.getValue()) || model.favoritesNote.getValue() != null);
        stat(study.favoriteStat, ProfileShelf.collectionCounter(ids.size(), pending), "收藏");
        var book = Passport.book(this,model.profileScope());
        int earned = Passport.count(book);
        stat(study.sealStat,String.valueOf(earned),"已集印章");
        study.sealShelf.stamps(book);
        profile.passport.setContentDescription("我的印谱，非遗探索护照，已集"+earned+"枚印章");
    }

    private void countLocal() {
        var page = study;
        var app = getApplicationContext();
        SAVED_FILES.execute(() -> {
            int total = CraftWorks.savedCount(app);
            runOnUiThread(() -> {
                if (page == study && !isDestroyed()) stat(page.workStat,String.valueOf(total),"本机作品");
            });
        });
    }
    private MyPage myPage = MyPage.HOME;
    private int tab = R.id.tab_discover;
    private long detailId;
    private String appliedAccent = "cinnabar";
    private Experience experience = Experience.HOME;
    private int exploreScroll;
    private int detailScroll;
    private final ActivityResultLauncher<Intent> passport = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
                if (result.getData().getBooleanExtra("quiz", false)) {
                    startActivity(PersonalityActivity.intent(this, model.profileScope(), model.favorites()));
                } else {
                    edition.reset();
                    selectTab(R.id.tab_discover);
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
        appliedAccent = AppAppearance.apply(this);
        super.onCreate(savedState);
        getTheme().applyStyle(R.style.FolioDialogs, true);
        shell = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(shell.getRoot());
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(android.os.Build.VERSION.SDK_INT >= 27
                ? Color.TRANSPARENT : getColor(R.color.legacy_navigation_bar));
        ViewCompat.setOnApplyWindowInsetsListener(shell.safeArea, (v, insets) -> {
            var bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            boolean compact = getResources().getConfiguration().screenHeightDp < 530
                    || insets.isVisible(WindowInsetsCompat.Type.ime());
            shell.scene.compact(compact);
            int top = sceneReading && !compact
                    ? Math.max(bars.top, Math.round(getResources().getDisplayMetrics().heightPixels * .207f))
                    : bars.top;
            if (scenePage == Page.FOLIO && explore != null) {
                explore.landing.setTopInset(bars.top);
                top = 0;
            } else if (auth != null && scenePage == Page.FOLIO) {
                top = 0;
            } else if (scenePage == Page.FOLIO && folio != null) {
                folio.portfolio.setTopInset(bars.top);
                top = 0;
            }
            v.setPadding(bars.left, top, bars.right, bars.bottom);
            // The study photo begins below the status bar, unlike the full-bleed album.
            boolean light = scenePage == Page.PLAIN || study != null || (sceneReading && compact);
            WindowCompat.getInsetsController(getWindow(), shell.getRoot()).setAppearanceLightStatusBars(
                    light && getResources().getBoolean(R.bool.use_dark_system_bar_icons));
            return WindowInsetsCompat.CONSUMED;
        });
        model = new ViewModelProvider(this).get(FeiyiViewModel.class);
        catalogCovers = CatalogCoverLoader.get(this);
        edition.restore(this, savedState);
        if (savedState != null) {
            tab = savedState.getInt("tab", R.id.tab_discover);
            detailId = savedState.getLong("detail");
            registering = savedState.getBoolean("register");
            authRequested = savedState.getBoolean("myAuth");
            assistantAfterLogin = savedState.getBoolean("assistantAfterLogin");
            assistantTopic = savedState.getString("assistantTopic");
            cloudWorks = savedState.getBoolean("myCloud");
            kindIndex = savedState.getInt("workKind");
            oldestFirst = savedState.getBoolean("oldestFirst");
            pendingWorkExport = savedState.getString("myWorkExport");
            pendingMount=savedState.getBoolean("workMount");
            myPage = MyPage.valueOf(savedState.getString("myPage", MyPage.HOME.name()));
            experience = Experience.valueOf(savedState.getString("experience", Experience.HOME.name()));
            exploreScroll = savedState.getInt("exploreScroll");
            profileScroll = savedState.getInt("profileScroll");
            detailScroll = savedState.getInt("detailScroll");
            near = savedState.getBoolean("near");
            explorePage = ExplorePage.valueOf(savedState.getString("explorePage", ExplorePage.FEATURE.name()));
        }
        for (int i = 0; i < shell.navigation.getChildCount(); i++) {
            shell.navigation.getChildAt(i).setOnClickListener(view -> selectTab(view.getId()));
        }
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (auth != null && registering) {
                    setRegisterMode(false);
                } else if (auth != null) {
                    authRequested = false;
                    assistantAfterLogin = false;
                    showCurrentPage();
                } else if (experience != Experience.HOME) {
                    hideKeyboard();
                    experience = Experience.HOME;
                    showCurrentPage();
                } else if (courtyard != null) {
                    if (near) setNear(false);
                    else showDetail(detailId);
                } else if (detailId != 0) {
                    long returning = detailId;
                    CoverMotion.Shot photo = detail != null && tab == R.id.tab_discover
                            ? CoverMotion.read(detail.cover, null, 0) : null;
                    detailId = 0;
                    showTab();
                    if (discover != null) covers.close(shell.content, photo, discover.items, returning);
                } else if (tab == R.id.tab_profile && myPage != MyPage.HOME) {
                    openMyPage(MyPage.HOME);
                } else if (explore != null && explorePage != ExplorePage.FEATURE) {
                    setExplorePage(ExplorePage.FEATURE);
                } else if (tab != R.id.tab_discover) {
                    selectTab(R.id.tab_discover);
                } else if (!edition.onBack()) {
                    finish();
                }
            }
        });
        observeModel();
    }

    private void selectTab(int id) {
        hideKeyboard();
        if (tab == id && id == R.id.tab_discover && discover != null) {
            edition.reset();
            return;
        }
        if (tab == id && id == R.id.tab_stage && explorePage != ExplorePage.FEATURE) {
            setExplorePage(ExplorePage.FEATURE);
            return;
        }
        if (tab == id && myPage == MyPage.HOME && detailId == 0) return;
        tab = id;
        detailId = 0;
        experience = Experience.HOME;
        myPage = MyPage.HOME;
        showTab();
    }

    private void scene(Page page, boolean textFirst) {
        scenePage = page;
        sceneReading = textFirst;
        shell.scene.show(page, textFirst);
        ViewCompat.requestApplyInsets(shell.safeArea);
    }

    private void observeModel() {
        model.signedIn.observe(this, signedIn -> {
            if (!signedIn && authRequested) {
                showAuth();
                return;
            }
            if (signedIn) authRequested = false;
            showCurrentPage();
            if (signedIn && assistantAfterLogin) {
                assistantAfterLogin = false;
                launchGuide();
            }
        });
        model.busy.observe(this, busy -> {
            visible(shell.progress, busy && discover == null && courtyard == null && explore == null && profile == null);
            if (auth != null) auth.submit.setEnabled(!busy);
            if (stage != null) stage.saveWork.setEnabled(!busy);
        });
        model.authError.observe(this, error -> {
            if (auth != null) showText(auth.error, error);
        });
        model.catalog.observe(this, ignored -> {
            renderCatalog();
            renderBookmark();
            if (detail != null && detailId == FeaturedDye.LOCAL) renderFavorite(model.isFavorite(featured().id));
            if (myPage == MyPage.FAVORITES || myPage == MyPage.HISTORY) renderCollection();
            renderProfile();
        });
        model.catalogNote.observe(this, ignored -> renderCatalog());
        model.finishedSearch.observe(this, ignored -> renderCatalog());
        model.favoriteIds.observe(this, ignored -> { renderDetail(); renderBookmark(); renderProfile(); });
        model.favoriteItems.observe(this, ignored -> renderCollection());
        model.favoritesNote.observe(this, ignored -> { renderCollection(); renderProfile(); });
        model.favoritesLoading.observe(this, ignored -> { renderCollection(); renderProfile(); });
        model.detail.observe(this, ignored -> renderDetail());
        model.detailNote.observe(this, ignored -> renderDetail());
        model.profile.observe(this, ignored -> renderProfile());
        model.preferences.observe(this, prefs -> {
            if (prefs == null) return;
            AppAppearance.nightMode(prefs.themeMode());
            if (!prefs.accentColor().equals(appliedAccent)) {
                appliedAccent = prefs.accentColor();
                recreate();
            }
        });
        model.works.observe(this, ignored -> { renderCollection(); renderProfile(); });
        model.craftWorks.observe(this, ignored -> { renderCollection(); renderProfile(); });
        model.worksNote.observe(this, ignored -> { renderCollection(); renderProfile(); });
        model.worksLoading.observe(this, ignored -> { renderCollection(); renderProfile(); });
        model.profileNote.observe(this, ignored -> renderProfile());
        model.message.observe(this, message -> {
            if (message == null) return;
            if (pageNotice != null) pageNotice.dismiss();
            pageNotice = Snackbar.make(shell.content, message, Snackbar.LENGTH_LONG);
            if (shell.navigation.isShown()) pageNotice.setAnchorView(shell.navigation);
            pageNotice.show();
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
        scene(Page.FOLIO, false);
        auth.hero.getLayoutParams().height = (int) Math.min(getResources().getDisplayMetrics().heightPixels * .365f,
                getResources().getDisplayMetrics().widthPixels * .79f);
        auth.password.setOnEditorActionListener((v, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
            if (auth.submit.isEnabled()) auth.submit.performClick();
            return true;
        });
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
            showCurrentPage();
        });
        showText(auth.error, model.authError.getValue());
        auth.submit.setEnabled(!Boolean.TRUE.equals(model.busy.getValue()));
        replace(auth.getRoot(), false);
    }

    private void setRegisterMode(boolean enabled) {
        registering = enabled;
        auth.caption.setText(enabled ? R.string.folio_register_note : R.string.folio_login_note);
        auth.submit.setText(enabled ? R.string.register : R.string.login);
        auth.switchMode.setText(enabled ? R.string.back_to_login : R.string.register);
    }

    // The studio can sit above the experience home, a catalog entry or a saved work.
    private void showCurrentPage() {
        if (experience != Experience.HOME) openStudio(experience);
        else if (detailId != 0) showDetail(detailId);
        else showTab();
    }

    private void showTab() {
        clearPage();
        for (int i = 0; i < shell.navigation.getChildCount(); i++) {
            View link = shell.navigation.getChildAt(i);
            link.setSelected(link.getId() == tab);
            TextView label = (TextView) ((android.view.ViewGroup) link).getChildAt(0);
            label.getPaint().setFakeBoldText(link.isSelected());
            label.setLetterSpacing(.075f);
            label.setTextSize(tab == R.id.tab_discover ? 14 : 16);
            int ink = getColor(tab == R.id.tab_discover
                    ? (link.isSelected() ? R.color.edition_ink : R.color.edition_quiet)
                    : (tab == R.id.tab_stage ? R.color.folio_ink : R.color.folio_profile));
            label.setTextColor(ink);
            for (var icon : label.getCompoundDrawablesRelative()) if (icon != null) icon.mutate().setTint(ink);
            link.setAlpha(1f);
        }
        visible(shell.toolbar, false);
        visible(shell.navigation, true);
        shell.toolbar.setNavigationIcon(null);
        shell.toolbar.setNavigationOnClickListener(null);
        shell.toolbar.setTitle(R.string.app_name);
        if (tab == R.id.tab_stage) {
            showExplore();
        } else if (tab == R.id.tab_profile) {
            shell.toolbar.setTitle(R.string.profile);
            if (myPage == MyPage.HOME || myPage == MyPage.ALBUM) showProfile();
            else showCollection();
        } else {
            showDiscover();
        }
    }

    private void requestCatalog() {
        if (catalogRequested) return;
        catalogRequested = true;
        model.loadCatalog();
    }

    private Heritage featured() {
        Heritage item = FeaturedDye.find(model.catalog.getValue());
        return item != null ? item : FeaturedDye.readingCopy();
    }

    private void showCourtyard() {
        clearPage();
        visible(shell.navigation, false);
        scene(Page.COURT, false);
        courtyard = PageCourtyardBinding.inflate(getLayoutInflater(), shell.content, false);
        courtyard.directory.setOnClickListener(v -> {
            near = false;
            detailId = 0;
            tab = R.id.tab_discover;
            showTab();
        });
        courtyard.zoom.setOnClickListener(v -> setNear(!near));
        courtyard.bookmark.setOnClickListener(v -> toggleFavorite(featured()));
        courtyard.read.setOnClickListener(v -> {
            near = false;
            showDetail(featured().id);
        });
        courtyard.make.setOnClickListener(v -> openExperience(Target.DYE, null));
        replace(courtyard.getRoot(), true);
        setNear(near);
        renderBookmark();
        requestCatalog();
    }

    private void setNear(boolean value) {
        near = value;
        shell.scene.reveal(near ? 1 : 0, true);
        courtyard.zoom.setText(near ? R.string.ich_wide : R.string.ich_zoom);
        courtyard.zoom.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0,
                near ? R.drawable.ich_less : R.drawable.ich_lens, 0);
    }

    private void renderBookmark() {
        if (courtyard == null) return;
        long id = featured().id;
        boolean marked = model.isFavorite(id) || model.isLegacyFavorite(id);
        courtyard.bookmark.setImageResource(marked ? R.drawable.ic_catalog_bookmark_filled : R.drawable.ich_save);
        courtyard.bookmark.setContentDescription(getString(marked ? R.string.catalog_unfavorite : R.string.catalog_favorite));
    }

    private void toggleFavorite(Heritage entry) {
        if (model.isLegacyFavorite(entry.id)) showLegacyFavorite(entry);
        else if (!Boolean.TRUE.equals(model.signedIn.getValue())) requestSignIn();
        else if (entry.id == FeaturedDye.LOCAL) {
            Snackbar.make(shell.content, R.string.ich_bookmark_offline, Snackbar.LENGTH_LONG).show();
            model.loadCatalog();
        } else model.setCloudFavorite(entry, !model.isFavorite(entry.id));
    }

    private void showDiscover() {
        discover = PageDiscoverBinding.inflate(getLayoutInflater(), shell.content, false);
        edition.attach(discover, model, catalogCovers, entry -> {
            hideKeyboard();
            CoverMotion.Shot photo = GalleryAdapter.photo(discover.items, entry.id);
            showDetail(entry.id);
            covers.open(shell.content, photo, detail.cover);
        });
        replace(discover.getRoot(), true);
        requestCatalog();
    }

    private void renderCatalog() { edition.update(false); }

    private void showDetail(long id) {
        clearPage();
        if (detailId != id) detailScroll = 0;
        // 记录条目 ID，用于返回判断和界面重建后的恢复。
        detailId = id;
        visible(shell.toolbar, false);
        visible(shell.navigation, false);
        detail = PageDetailBinding.inflate(getLayoutInflater(), shell.content, false);
        detail.detailBack.setOnClickListener(view -> getOnBackPressedDispatcher().onBackPressed());
        detail.favorite.setOnClickListener(view -> {
            Heritage entry = id == FeaturedDye.LOCAL ? featured() : model.detail.getValue();
            if (entry != null && (entry.id == id || id == FeaturedDye.LOCAL)) toggleFavorite(entry);
        });
        detail.askGuide.setOnClickListener(v -> {
            Heritage entry = id == FeaturedDye.LOCAL ? FeaturedDye.readingCopy() : model.detail.getValue();
            if (entry != null && entry.id == id) openAssistant(entry.title);
        });
        replace(detail.getRoot(), true);
        if (id != FeaturedDye.LOCAL) {
            detail.retry.setOnClickListener(view -> model.openHeritage(id));
            model.openHeritage(id);
        }
        model.ensureFavoritesLoaded();
        renderDetail();
    }

    private void renderDetail() {
        if (detail == null) return;
        boolean localStory = detailId == FeaturedDye.LOCAL;
        Heritage entry = localStory ? FeaturedDye.readingCopy() : model.detail.getValue();
        String note = localStory ? null : model.detailNote.getValue();
        boolean ready = entry != null && entry.id == detailId;
        visible(detail.askGuide, ready);
        visible(detail.coverFrame, ready);
        visible(detail.introHeading, ready);
        visible(detail.title, ready);
        detail.favorite.setVisibility(ready ? View.VISIBLE : View.INVISIBLE);
        if (ready) {
            Passport.read(this, entry.id);
            if ("tie_dye".equals(entry.artKey)) {
                visible(detail.magnify, true);
                detail.magnify.setOnClickListener(v -> showCourtyard());
                detail.coverFrame.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
                detail.coverFrame.setOnClickListener(v -> showCourtyard());
                detail.coverFrame.setContentDescription(getString(R.string.ich_zoom));
            }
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
            renderDetailExperiences(entry);
            if (detailScroll > 0) {
                var scroll = detail.detailScroll;
                int y = detailScroll;
                detailScroll = 0;
                scroll.post(() -> scroll.scrollTo(0, y));
            }
            renderDetailSources(entry.sources);
            long favoriteId = localStory ? featured().id : detailId;
            renderFavorite(model.isFavorite(favoriteId));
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

    private void renderDetailExperiences(Heritage entry) {
        List<ExperienceLinks.Link> links = ExperienceLinks.forEntry(entry);
        LinearLayout list = detail.experiencesList;
        list.removeAllViews();
        visible(detail.experiencesHeading, !links.isEmpty());
        visible(list, !links.isEmpty());
        var config = getResources().getConfiguration();
        int columns = config.screenWidthDp >= 340 * config.fontScale ? 2 : 1;
        int gap = Math.round(8 * getResources().getDisplayMetrics().density);
        for (int i = 0; i < links.size(); i += columns) {
            LinearLayout row = new LinearLayout(this);
            list.addView(row);
            for (int j = i; j < Math.min(i + columns, links.size()); j++) {
                var link = links.get(j);
                var button = new MaterialButton(this, null, com.google.android.material.R.attr.borderlessButtonStyle);
                button.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(this, R.font.ich_song));
                button.setTextSize(15);
                button.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
                button.setTextColor(getColor(R.color.ich_indigo));
                button.setIconResource(R.drawable.ic_explore_arrow);
                button.setIconTint(ColorStateList.valueOf(getColor(R.color.ich_indigo)));
                button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_END);
                button.setText(switch (link.target()) {
                    case WATERFALL -> R.string.explore_play;
                    case STAGE -> R.string.explore_stage;
                    case CREATE -> R.string.explore_create;
                    case VIEWER -> R.string.catalog_experience_viewer;
                    case PAPER -> R.string.craft_paper_entry;
                    case DYE -> R.string.explore_try_dye;
                    case TYPE -> R.string.craft_type_title;
                    case WORKSHOP -> R.string.catalog_experience_drawing;
                });
                button.setTag(link.target());
                button.setPaddingRelative(gap, button.getPaddingTop(), gap, button.getPaddingBottom());
                button.setOnClickListener(v -> openExperience(link.target(), link.assetId()));
                var params = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (j > i) params.setMarginStart(gap);
                row.addView(button, params);
            }
        }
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

    private void showLegacyFavorite(Heritage entry) {
        String scope = model.profileScope();
        boolean signedIn = Boolean.TRUE.equals(model.signedIn.getValue());
        var dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(entry.title)
                .setMessage(signedIn ? R.string.my_local_favorite_prompt : R.string.my_guest_favorite_prompt)
                .setNegativeButton(R.string.cancel, null)
                .setNeutralButton(R.string.catalog_unfavorite,
                        (d, action) -> model.resolveLegacyFavorite(entry, scope, false));
        if (signedIn) {
            dialog.setPositiveButton(R.string.my_upload_cloud,
                    (d, action) -> model.resolveLegacyFavorite(entry, scope, true));
        }
        dialog.show();
    }

    private void renderFavorite(boolean selected) {
        var button = detail.favorite;
        boolean local = model.isLegacyFavorite(detailId == FeaturedDye.LOCAL ? featured().id : detailId);
        selected = selected || local;
        button.setSelected(selected);
        button.setText(local ? R.string.my_local_favorite
                : selected ? R.string.catalog_favorited : R.string.catalog_favorite);
        button.setContentDescription(getString(local ? R.string.my_local_favorite
                : selected ? R.string.catalog_unfavorite : R.string.catalog_favorite));
        button.setIconResource(selected ? R.drawable.ic_catalog_bookmark_filled : R.drawable.ic_catalog_bookmark);
        int tint = MaterialColors.getColor(button, selected
                ? com.google.android.material.R.attr.colorPrimary
                : com.google.android.material.R.attr.colorOnSurface);
        button.setTextColor(tint);
        button.setIconTint(ColorStateList.valueOf(tint));
    }

    private void showExplore() {
        visible(shell.toolbar, false);
        explore = PageExploreBinding.inflate(getLayoutInflater(), shell.content, false);
        explore.directory.setOnClickListener(v -> setExplorePage(ExplorePage.DIRECTORY));
        explore.instructions.setOnClickListener(v -> setExplorePage(ExplorePage.GUIDE));
        explore.close.setOnClickListener(v -> setExplorePage(ExplorePage.FEATURE));
        explore.hero.setOnClickListener(v -> openExperience(Target.WATERFALL, null));
        explore.openGallery.setOnClickListener(v -> openExperience(Target.VIEWER, null));
        explore.openWorkshop.setOnClickListener(v -> openExperience(Target.WORKSHOP, null));
        explore.dyeNow.setOnClickListener(v -> openExperience(Target.DYE, null));
        explore.exploreWaterfall.setOnClickListener(v -> openExperience(Target.WATERFALL, null));
        explore.exploreGallery.setOnClickListener(v -> openExperience(Target.VIEWER, null));
        explore.exploreCreate.setOnClickListener(v -> openExperience(Target.CREATE, null));
        explore.exploreWorkshop.setOnClickListener(v -> openExperience(Target.WORKSHOP, null));
        explore.explorePaper.setOnClickListener(v -> openExperience(Target.PAPER, null));
        explore.exploreDye.setOnClickListener(v -> openExperience(Target.DYE, null));
        explore.exploreType.setOnClickListener(v -> openExperience(Target.TYPE, null));
        explore.exploreStage.setOnClickListener(v -> openExperience(Target.STAGE, null));
        var page = explore.getRoot();
        replace(page, true);
        setExplorePage(explorePage);
        if (exploreScroll > 0) {
            var scroll = explore.scroll;
            int y = exploreScroll;
            scroll.post(() -> scroll.scrollTo(0, y));
        }
    }

    private void setExplorePage(ExplorePage next) {
        if (explorePage != next) exploreScroll = 0;
        explorePage = next;
        boolean home = next == ExplorePage.FEATURE;
        scene(home ? Page.FOLIO : Page.WATER, !home);
        visible(explore.welcome, home);
        visible(explore.sheet, !home);
        visible(explore.choices, next == ExplorePage.DIRECTORY);
        visible(explore.instructionList, next == ExplorePage.GUIDE);
        explore.sheetTitle.setText(next == ExplorePage.GUIDE
                ? R.string.ich_explore_guide : R.string.ich_explore_directory);
        explore.scroll.scrollTo(0, 0);
    }

    private void openExperience(Target target, String assetId) {
        switch (target) {
            case WATERFALL -> AppNavigator.openWaterfall(this);
            case VIEWER -> AppNavigator.openViewer(this, assetId);
            case CREATE -> openStudio(Experience.CREATE);
            case STAGE -> openStudio(Experience.STAGE);
            case WORKSHOP -> AppNavigator.openCraftWorkshop(this);
            case PAPER -> AppNavigator.openPaper(this);
            case DYE -> AppNavigator.openDye(this);
            case TYPE -> AppNavigator.openType(this);
        }
    }

    private void openStudio(Experience mode) {
        clearPage();
        experience = mode;
        visible(shell.toolbar, true);
        visible(shell.navigation, false);
        shell.toolbar.setTitle(R.string.explore_studio);
        shell.toolbar.setNavigationIcon(R.drawable.ic_back);
        shell.toolbar.getNavigationIcon().mutate().setTint(MaterialColors.getColor(shell.toolbar,
                com.google.android.material.R.attr.colorOnSurface));
        shell.toolbar.setNavigationContentDescription(R.string.back);
        shell.toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        stage = PageStageBinding.inflate(getLayoutInflater(), shell.content, false);
        LanternPlay play = model.play;
        boolean landscape = getResources().getConfiguration().orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        stage.stageView.setClipToOutline(true);
        if (landscape) {
            stage.getRoot().setOrientation(LinearLayout.HORIZONTAL);
            stage.stageView.setLayoutParams(new LinearLayout.LayoutParams(0, -1, .56f));
            var params = new LinearLayout.LayoutParams(0, -1, .44f);
            params.setMarginStart(Math.round(16 * getResources().getDisplayMetrics().density));
            stage.controls.setLayoutParams(params);
        }
        stage.stage.setOnClickListener(view -> {
            play.take(model.draft);
            setExperience(Experience.STAGE);
        });
        stage.flip.setOnClickListener(v -> { play.flip(); renderStage(); });
        stage.bow.setOnClickListener(v -> stage.stageView.animatePose(LanternPlay.Action.BOW));
        stage.salute.setOnClickListener(v -> stage.stageView.animatePose(LanternPlay.Action.SALUTE));
        stage.walk.setOnClickListener(v -> stage.stageView.animatePose(LanternPlay.Action.STEP));
        stage.duet.setOnClickListener(v -> {
            play.pair = !play.pair;
            play.actor.x = play.pair ? .30f : .50f;
            renderStage();
        });
        stage.scenePicker.setOnClickListener(v -> {
            play.backdrop = (play.backdrop + 1) % getResources().getStringArray(R.array.lantern_views).length;
            renderStage();
        });
        stage.resetStage.setOnClickListener(v -> { play.reset(); renderStage(); });
        stage.openSketch.setOnClickListener(v -> startActivity(SketchActivity.intent(this, model.draft.shape, false)));
        stage.gallery.setOnClickListener(view -> AppNavigator.openViewer(this, null));
        stage.askGuide.setOnClickListener(v -> openAssistant("皮影戏"));
        stage.waterfall.setOnClickListener(view -> AppNavigator.openWaterfall(this));
        stage.workshop.setOnClickListener(view -> AppNavigator.openCraftWorkshop(this));
        stage.create.setOnClickListener(view -> setExperience(Experience.CREATE));
        stage.light.setOnClickListener(view -> {
            play.lit = !play.lit;
            renderStage();
            stage.stageView.setAlpha(.72f);
            stage.stageView.animate().alpha(1f).setDuration(240).start();
        });
        stage.shape.setOnCheckedStateChangeListener((group, checked) -> {
            if (updatingStage || checked.isEmpty()) return;
            int id = checked.get(0);
            Work changing = experience == Experience.STAGE ? play.actor : model.draft;
            changing.shape = id == R.id.warrior ? "warrior" : id == R.id.lady ? "lady" : "scholar";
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
        hideKeyboard();
        experience = next;
        stage.controls.scrollTo(0, 0);
        renderStage();
    }

    private void move(float dx, float dy) {
        // 限制归一化坐标，让影偶保持在舞台内的活动区域。
        model.draft.x = ShadowArtView.clamp(model.draft.x + dx, .08f, .92f);
        model.draft.y = ShadowArtView.clamp(model.draft.y + dy, .22f, .78f);
        stage.stageView.invalidate();
    }

    private void renderStage() {
        if (stage == null) return;
        boolean playing = experience == Experience.STAGE;
        boolean editing = experience == Experience.CREATE;
        LanternPlay play = model.play;
        stage.heading.setText(playing ? R.string.lantern_stage : R.string.create_title);
        String backdrop = getResources().getStringArray(R.array.lantern_views)[play.backdrop];
        stage.description.setText(playing ? getString(R.string.lantern_play_hint, backdrop)
                : getString(R.string.lantern_edit_hint));
        visible(stage.stage, editing);
        visible(stage.openSketch, editing);
        visible(stage.create, playing);
        visible(stage.performance, playing);
        visible(stage.characters, true);
        visible(stage.editor, editing);
        stage.light.setText(play.lit ? R.string.lantern_lit : R.string.lantern_dim);
        stage.duet.setText(play.pair ? R.string.lantern_solo : R.string.lantern_duet);
        Work work = playing ? play.actor : model.draft;
        if (playing) stage.stageView.perform(play);
        else stage.stageView.showWork(work, true, true);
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

    String journeyOwner() { return model.profileScope(); }

    private void showProfile() {
        scene(Page.FOLIO, false);
        if (myPage == MyPage.ALBUM) {
            folio = PageProfileBinding.inflate(getLayoutInflater(), shell.content, false);
            profile = new ProfileViews(folio);
            shelf = new ProfileShelf(folio, model, this::previewLocalWork,
                    this::craftWorkMenu, this::workMenu, target -> openExperience(target, null));
            new ClothRibbon(folio, folio.portfolio);
            folio.stampStrip.setOnClickListener(v -> folio.passport.performClick());
            folio.workHeading.setOnClickListener(v -> folio.myWorks.performClick());
        } else {
            study = PageStudyBinding.inflate(getLayoutInflater(), shell.content, false);
            profile = new ProfileViews(study);
            loadStudy();
            ProfileIllustration.fitToScreen(study);
            study.workStat.setOnClickListener(v -> study.myWorks.performClick());
            study.sealStat.setOnClickListener(v -> study.passport.performClick());
            study.favoriteStat.setOnClickListener(v -> study.favorites.performClick());
            stat(study.workStat, "…", "本机作品");
            countLocal();
        }
        profile.avatarAction.setOnClickListener(view -> chooseAvatarSource());
        profile.edit.setOnClickListener(view -> {
            if (Boolean.TRUE.equals(model.signedIn.getValue())) editProfile();
            else requestSignIn();
        });
        profile.history.setOnClickListener(view -> openMyPage(MyPage.HISTORY));
        profile.name.setOnClickListener(view -> profile.edit.performClick());
        profile.favorites.setOnClickListener(view -> openMyPage(MyPage.FAVORITES));
        profile.myWorks.setOnClickListener(view -> {
            cloudWorks = false;
            openMyPage(MyPage.WORKS);
        });
        profile.passport.setOnClickListener(view -> passport.launch(Passport.next(this, PassportActivity.class)));
        profile.personality.setOnClickListener(view -> {
            // Only confirmed cloud IDs may be used for an authenticated recommendation.
            var entries = Boolean.TRUE.equals(model.signedIn.getValue()) ? model.favorites() : model.localFavorites();
            startActivity(PersonalityActivity.intent(this, model.profileScope(), entries));
        });
        profile.assistant.setOnClickListener(view -> openAssistant(null));
        profile.settings.setOnClickListener(view -> showSettings());
        replace(profile.root, true);
        renderProfile();
        renderAvatar(ProfileAvatar.load(this, model.profileScope()));
        if (shelf != null) shelf.reload();
        model.loadProfile();
        model.loadWorks();
        model.ensureFavoritesLoaded();
        if (study != null && profileScroll > 0) {
            var scroll = profile.root;
            int y = profileScroll;
            scroll.post(() -> scroll.scrollTo(0, y));
        }
    }

    private void renderProfile() {
        if (profile == null) return;
        if (shelf != null) shelf.refresh();
        else refreshCounts();
        Profile person = model.profile.getValue();
        boolean signedIn = Boolean.TRUE.equals(model.signedIn.getValue());
        if (person == null) profile.name.setText(signedIn ? R.string.my_member : R.string.my_visitor);
        else profile.name.setText(person.nickname);
        showText(profile.account, person == null ? null : getString(R.string.account_label, person.username));
        showText(profile.bio, person == null ? null : person.bio);
        profile.edit.setContentDescription(getString(signedIn ? R.string.edit_profile : R.string.login));
        profile.edit.setEnabled(!signedIn || person != null);
    }

    private void openMyPage(MyPage page) {
        myPage = page;
        showTab();
    }

    private void showCollection() {
        visible(shell.toolbar, true);
        scene(Page.TABLE, true);
        boolean works = myPage == MyPage.WORKS;
        shell.toolbar.setTitle(works ? R.string.my_works : myPage == MyPage.HISTORY
                ? R.string.folio_history_page : R.string.catalog_favorite);
        shell.toolbar.setNavigationIcon(R.drawable.ic_back);
        shell.toolbar.setNavigationContentDescription(R.string.back);
        shell.toolbar.setNavigationOnClickListener(view -> openMyPage(MyPage.HOME));
        collection = PageMyCollectionBinding.inflate(getLayoutInflater(), shell.content, false);
        visible(collection.source, works);
        if (works) {
            collection.sketches.setOnClickListener(v -> startActivity(SketchActivity.intent(this, model.draft.shape, true)));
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
            collection.cards.setLayoutManager(new LinearLayoutManager(this));
            collection.cards.setAdapter(new CatalogAdapter(catalogCovers, entry -> showDetail(entry.id)));
        }
        replace(collection.getRoot(), true);
        if (works && cloudWorks) model.loadWorks();
        if (myPage == MyPage.FAVORITES) model.loadFavorites();
        renderCollection();
    }

    private void renderCollection() {
        if (collection == null) return;
        visible(collection.action, false);
        if (myPage == MyPage.HISTORY) {
            var prefs = Passport.book(this, model.profileScope());
            var ids = Passport.readEntries(prefs);
            List<CatalogAdapter.Slot> read = new ArrayList<>();
            for (Heritage entry : model.catalog.getValue()) {
                if (ids.contains(Long.toString(entry.id))) read.add(new CatalogAdapter.Slot(entry.id, entry));
            }
            read.sort((a, b) -> Long.compare(prefs.getLong("seen_" + b.entry().id, 0),
                    prefs.getLong("seen_" + a.entry().id, 0)));
            ((CatalogAdapter) collection.cards.getAdapter()).submitList(read);
            showText(collection.note, read.isEmpty() ? getString(R.string.folio_history_empty) : null);
            visible(collection.action, read.isEmpty());
            collection.action.setText(R.string.my_visit_catalog);
            collection.action.setOnClickListener(view -> { edition.reset(); selectTab(R.id.tab_discover); });
            return;
        }
        if (myPage == MyPage.FAVORITES) {
            CatalogAdapter adapter = (CatalogAdapter) collection.cards.getAdapter();
            boolean signedIn = Boolean.TRUE.equals(model.signedIn.getValue());
            var local = model.localFavorites();
            var favorites = new ArrayList<CatalogAdapter.Slot>();
            if (signedIn) {
                for (Heritage entry : model.favorites()) favorites.add(new CatalogAdapter.Slot(entry.id, entry));
            }
            for (Heritage entry : local) favorites.add(new CatalogAdapter.Slot(entry.id, entry));
            adapter.submitList(favorites);
            if (!signedIn) {
                showText(collection.note, getString(local.isEmpty() ? R.string.my_login_for_favorites
                        : R.string.my_guest_favorites));
                collection.action.setText(R.string.login);
                collection.action.setOnClickListener(view -> requestSignIn());
                visible(collection.action, true);
                return;
            }
            String note = model.favoritesNote.getValue();
            if (Boolean.TRUE.equals(model.favoritesLoading.getValue())) {
                note = getString(R.string.my_loading_favorites);
            } else if (note == null && !local.isEmpty()) {
                note = getString(R.string.my_local_favorites, local.size());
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
                collection.action.setOnClickListener(view -> { edition.reset(); selectTab(R.id.tab_discover); });
                visible(collection.action, true);
            }
            return;
        }

        visible(collection.cards, cloudWorks);
        visible(collection.localCards, !cloudWorks);
        visible(collection.sketches, !cloudWorks);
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
        if (shelf != null) shelf.reload();
        else if (study != null) countLocal();
        renderProfile();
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
        launchGuide();
    }

    private void showSettings() {
        boolean signedIn = Boolean.TRUE.equals(model.signedIn.getValue());
        DialogSettingsBinding form = DialogSettingsBinding.inflate(getLayoutInflater());
        var dialog = new MaterialAlertDialogBuilder(this).setTitle(R.string.my_settings)
                .setNeutralButton(folio == null ? R.string.my_open_album : R.string.my_return_profile,
                        (d, which) -> openMyPage(folio == null ? MyPage.ALBUM : MyPage.HOME))
                .setView(form.getRoot()).show();
        form.appearance.setOnClickListener(view -> {
            dialog.dismiss();
            showPreferencesDialog();
        });
        // Only one PATCH can be pending. A failed save restores the last confirmed values.
        model.preferenceStatus.observe(dialog, state -> {
            boolean saving = state == FeiyiViewModel.PreferenceStatus.SAVING;
            boolean ready = !saving && state != FeiyiViewModel.PreferenceStatus.LOADING;
            form.appearance.setEnabled(ready);
            form.assistantEnabled.setEnabled(ready);
            form.styleBrief.setEnabled(ready);
            form.styleDetailed.setEnabled(ready);
            visible(form.saveError, state == FeiyiViewModel.PreferenceStatus.SAVE_FAILED);
            if (!saving) {
                Preferences current = model.preferences.getValue();
                form.assistantEnabled.setChecked(current.assistantEnabled());
                form.responseStyle.check("detailed".equals(current.responseStyle()) ? R.id.style_detailed : R.id.style_brief);
            }
        });
        form.assistantEnabled.setOnCheckedChangeListener((button, checked) -> {
            Preferences current = model.preferences.getValue();
            if (checked != current.assistantEnabled())
                model.savePreferences(current.themeMode(), current.accentColor(), checked, current.responseStyle());
        });
        form.responseStyle.setOnCheckedChangeListener((group, id) -> {
            Preferences current = model.preferences.getValue();
            String style = id == R.id.style_detailed ? "detailed" : "brief";
            if (!style.equals(current.responseStyle()))
                model.savePreferences(current.themeMode(), current.accentColor(), current.assistantEnabled(), style);
        });
        visible(form.password, signedIn);
        form.password.setOnClickListener(view -> {
            dialog.dismiss();
            showChangePasswordDialog();
        });
        form.account.setText(signedIn ? R.string.logout : R.string.login);
        form.account.setOnClickListener(view -> {
            dialog.dismiss();
            if (signedIn) model.logout();
            else requestSignIn();
        });
        form.about.setOnClickListener(view -> {
            dialog.dismiss();
            new MaterialAlertDialogBuilder(this).setTitle(R.string.my_about)
                    .setMessage(R.string.my_about_summary)
                    .setNeutralButton(R.string.edition_credits, (d, action) -> showCredits())
                    .setPositiveButton(android.R.string.ok, null).show();
        });
        model.signedIn.observe(dialog, active -> {
            if (signedIn != Boolean.TRUE.equals(active)) dialog.dismiss();
        });
    }

    private void showCredits() {
        var dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.edition_credits)
                .setMessage(android.text.Html.fromHtml(getString(R.string.edition_photo_credits)
                        + getString(R.string.craft_photo_credits), android.text.Html.FROM_HTML_MODE_COMPACT))
                .setPositiveButton(android.R.string.ok, null).show();
        TextView text = dialog.findViewById(android.R.id.message);
        if (text != null) text.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
    }

    private void showPreferencesDialog() {
        Preferences current = model.preferences.getValue() == null ? Preferences.defaults() : model.preferences.getValue();
        DialogPreferencesBinding form = DialogPreferencesBinding.inflate(getLayoutInflater());
        form.themeMode.check("light".equals(current.themeMode()) ? R.id.theme_light
                : "dark".equals(current.themeMode()) ? R.id.theme_dark : R.id.theme_system);
        form.accentColor.check("indigo".equals(current.accentColor()) ? R.id.accent_indigo
                : "amber".equals(current.accentColor()) ? R.id.accent_amber : R.id.accent_cinnabar);
        new MaterialAlertDialogBuilder(this).setTitle(R.string.my_preferences)
                .setView(form.getRoot()).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    int themeId = form.themeMode.getCheckedRadioButtonId();
                    String theme = themeId == R.id.theme_light ? "light" : themeId == R.id.theme_dark ? "dark" : "system";
                    int accentId = form.accentColor.getCheckedRadioButtonId();
                    String accent = accentId == R.id.accent_indigo ? "indigo" : accentId == R.id.accent_amber ? "amber" : "cinnabar";
                    Preferences latest = model.preferences.getValue();
                    model.savePreferences(theme, accent, latest.assistantEnabled(), latest.responseStyle());
                }).show();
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
        boolean saved = image != null && ProfileAvatar.store(this, model.profileScope(), image);
        runOnUiThread(() -> {
            if (isDestroyed() || isFinishing()) return;
            if (saved) renderAvatar(ProfileAvatar.load(this, model.profileScope()));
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
        if (folio != null) {
            profile.avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (image == null) profile.avatar.setImageDrawable(StampSheet.avatar(this));
            else profile.avatar.setImageBitmap(image);
            return;
        }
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
        // 校验通过后再关闭弹窗，让用户可以就地修正空昵称。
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
                // 编辑副本，避免未保存的修改直接影响作品列表。
                model.draft = work.copy();
                openStudio(Experience.CREATE);
            } else {
                new MaterialAlertDialogBuilder(this).setTitle("删除这件皮影作品？")
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.remove, (confirm, option) -> model.deleteWork(work)).show();
            }
        }).show();
    }

    private void clearPage() {
        covers.stop();
        // A detail confirmation is anchored at the bottom while the tab bar is hidden.
        if (pageNotice != null) {
            pageNotice.dismiss();
            pageNotice = null;
        }
        rememberPosition();
        scene(Page.PLAIN, false);
        visible(shell.progress, false);
        if (discover != null) edition.detach();
        // 清空页面引用，让状态回调跳过已经离开的页面。
        courtyard = null;
        auth = null;
        discover = null;
        explore = null;
        stage = null;
        study = null;
        folio = null;
        profile = null;
        shelf = null;
        collection = null;
        detail = null;
    }

    private void rememberPosition() {
        if (study != null) profileScroll = profile.root.getScrollY();
        if (explore != null) exploreScroll = explore.scroll.getScrollY();
        if (detail != null) detailScroll = detail.detailScroll.getScrollY();
    }

    private void replace(View view, boolean animate) {
        shell.content.removeAllViews(); // 清空旧的页面
        shell.content.addView(view); // 填充新的页面
        // 可选淡入动画
        if (animate) {
            // The previous tab is already detached. Keep the new content visible from frame one.
            // A shared cover, when present, takes over during pre-draw.
            view.setAlpha(.90f);
            view.animate().alpha(1f).setDuration(145).start();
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
        rememberPosition();
        out.putInt("tab", tab);
        edition.save(out);
        out.putBoolean("near", near);
        out.putString("explorePage", explorePage.name());
        out.putLong("detail", detailId);
        out.putInt("detailScroll", detailScroll);
        out.putInt("profileScroll", profileScroll);
        out.putInt("exploreScroll", exploreScroll);
        out.putBoolean("register", registering);
        out.putBoolean("myAuth", authRequested);
        out.putBoolean("assistantAfterLogin", assistantAfterLogin);
        out.putString("assistantTopic", assistantTopic);
        out.putBoolean("myCloud", cloudWorks);
        out.putInt("workKind", kindIndex);
        out.putBoolean("oldestFirst", oldestFirst);
        out.putString("myWorkExport", pendingWorkExport);
        out.putBoolean("workMount",pendingMount);
        out.putString("myPage", myPage == MyPage.ALBUM ? MyPage.HOME.name() : myPage.name());
        out.putString("experience", experience.name());
        super.onSaveInstanceState(out);
    }
}
