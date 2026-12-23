package com.yingjian.feiyi.ui;

import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;
import com.yingjian.feiyi.data.Models.*;
import com.yingjian.feiyi.data.Repository;
import com.yingjian.feiyi.data.CatalogRequests;
import com.yingjian.feiyi.feature.craft.CraftWorks;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class FeiyiViewModel extends AndroidViewModel {
    enum PreferenceStatus { READY, LOADING, SAVING, SAVE_FAILED }
    final MutableLiveData<PreferenceStatus> preferenceStatus = new MutableLiveData<>(PreferenceStatus.READY);
    final MutableLiveData<Boolean> signedIn = new MutableLiveData<>(false);
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    final MutableLiveData<String> authError = new MutableLiveData<>();
    final MutableLiveData<String> message = new MutableLiveData<>();
    final MutableLiveData<String> catalogNote = new MutableLiveData<>();
    final MutableLiveData<String> detailNote = new MutableLiveData<>();
    final MutableLiveData<String> profileNote = new MutableLiveData<>();
    final MutableLiveData<String> worksNote = new MutableLiveData<>();
    final MutableLiveData<Boolean> worksLoading = new MutableLiveData<>(false);
    final MutableLiveData<String> favoritesNote = new MutableLiveData<>();
    final MutableLiveData<Boolean> favoritesLoading = new MutableLiveData<>(false);
    final MutableLiveData<CatalogRequests.Query> finishedSearch = new MutableLiveData<>();
    private final CatalogRequests searches = new CatalogRequests(24);
    private Runnable scheduledSearch;
    final MutableLiveData<List<Heritage>> catalog = new MutableLiveData<>(Collections.emptyList());
    final MutableLiveData<List<Heritage>> favoriteItems = new MutableLiveData<>(Collections.emptyList());
    final MutableLiveData<Set<Long>> favoriteIds = new MutableLiveData<>(Collections.emptySet());
    final MutableLiveData<Heritage> detail = new MutableLiveData<>();
    final MutableLiveData<Profile> profile = new MutableLiveData<>();
    final MutableLiveData<Preferences> preferences = new MutableLiveData<>(Preferences.defaults());
    final MutableLiveData<List<Work>> works = new MutableLiveData<>(Collections.emptyList());
    final MutableLiveData<List<CraftWork>> craftWorks = new MutableLiveData<>(Collections.emptyList());
    final MutableLiveData<Work> savedWork = new MutableLiveData<>();
    Work draft = new Work();
    final LanternPlay play = new LanternPlay();

    private final Repository repository;
    private final LegacyFavorites legacyFavorites;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService catalogWorker = Executors.newSingleThreadExecutor();
    private boolean refreshingCatalog;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<Long> togglingFavorites = new HashSet<>();
    private String session;
    private String favoriteAccount;
    private boolean favoritesLoaded;
    private int generation;
    private int pending;
    private long openDetail;

    public FeiyiViewModel(@NonNull Application app) {
        super(app);
        repository = new Repository(app);
        var old = app.getSharedPreferences("catalog_favorites", Context.MODE_PRIVATE);
        legacyFavorites = new LegacyFavorites(key -> old.getBoolean(key, false),
                key -> old.edit().remove(key).apply());
        session = repository.session();
        favoriteAccount = session.isEmpty() ? "guest" : repository.localFavoriteAccount(session);
        signedIn.setValue(!session.isEmpty());
        preferences.setValue(repository.cachedPreferences());
        // Read the public catalog before any account sync can block the I/O worker.
        catalogWorker.execute(() -> {
            try {
                List<Heritage> local = repository.cachedCatalog();
                main.post(() -> catalog.setValue(local));
            } catch (Exception e) {
                main.post(() -> catalogNote.setValue(explain(e)));
            }
        });
        if (!session.isEmpty()) {
            loadFavorites(false);
            loadPreferences();
        }
    }

    void authenticate(String username, String password, boolean register) {
        if (Boolean.TRUE.equals(busy.getValue())) return;
        authError.setValue(null);
        if (!username.matches("[A-Za-z0-9_]{3,24}") || password.length() < 8) {
            authError.setValue("请输入 3 至 24 位字母、数字或下划线账号，以及至少 8 位的密码。");
            return;
        }
        execute(() -> repository.authenticate(username, password, register), token -> {
            session = token;
            favoriteAccount = repository.localFavoriteAccount(token);
            clearFavorites();
            signedIn.setValue(true);
            loadFavorites(false);
            loadPreferences();
        }, error -> authError.setValue(explain(error)));
    }

    void logout() {
        AssistantViewModel.clearHistory();
        generation++;
        session = "";
        favoriteAccount = "guest";
        repository.signOut();
        profile.setValue(null);
        applyPreferences(Preferences.defaults());
        works.setValue(Collections.emptyList());
        craftWorks.setValue(Collections.emptyList());
        worksNote.setValue(null);
        worksLoading.setValue(false);
        clearFavorites();
        draft = new Work();
        play.reset();
        signedIn.setValue(false);
    }

    boolean refreshingCatalog() { return refreshingCatalog; }

    // The bundled/Room catalog answers on every keystroke. Only a settled filter
    // is sent to the server. A partial result is never written to the public cache.
    List<Heritage> matchingCatalog(String query, String category) {
        CatalogRequests.Query next = searches.select(CatalogSearch.normalize(query), category);
        if (next != null) {
            if (scheduledSearch != null) main.removeCallbacks(scheduledSearch);
            scheduledSearch = () -> catalogWorker.execute(() -> {
                try {
                    var matches = searches.load(next, repository::searchCatalog);
                    main.post(() -> {
                        if (searches.publish(next, matches)) finishedSearch.setValue(next);
                    });
                } catch (IOException | RuntimeException failure) {
                    // Keep local results. Network status belongs to full catalog refresh.
                }
            });
            main.postDelayed(scheduledSearch, 300);
        }
        return searches.itemsOr(catalog.getValue());
    }

    void loadCatalog() {
        // Public requests must never lock the login form, work controls or local browsing.
        if (refreshingCatalog) return;
        refreshingCatalog = true;
        catalogNote.setValue(null);
        catalogWorker.execute(() -> {
            try {
                List<Heritage> entries = repository.refreshCatalog();
                main.post(() -> {
                    refreshingCatalog = false;
                    searches.select("", "");
                    catalog.setValue(entries);
                    catalogNote.setValue(entries.isEmpty() ? "目录暂时没有内容" : null);
                    if (openDetail > 0) {
                        for (Heritage entry : entries) {
                            if (entry.id == openDetail) {
                                detailNote.setValue(null);
                                detail.setValue(entry);
                                break;
                            }
                        }
                    }
                });
            } catch (Exception failure) {
                main.post(() -> {
                    refreshingCatalog = false;
                    catalogNote.setValue(catalog.getValue().isEmpty()
                            ? explain(failure) : "离线浏览 · 使用本机图鉴");
                });
            }
        });
    }

    void openHeritage(long id) {
        openDetail = id;
        detailNote.setValue(null);
        // The catalog already contains the full Room rows. Opening one should
        // not wait behind a pending network refresh on the single I/O worker.
        List<Heritage> all = catalog.getValue();
        List<Heritage> shown = searches.itemsOr(all);
        if (publishInMemory(shown, id) || (shown != all && publishInMemory(all, id))) return;
        detail.setValue(null);
        int requestGeneration = generation;
        execute(() -> {
            Heritage cached = repository.cachedDetail(id);
            return cached != null ? cached : repository.detail(id);
        }, entry -> publishDetail(requestGeneration, id, entry), error -> {
            if (openDetail == id) detailNote.setValue(explain(error));
        });
    }

    private boolean publishInMemory(List<Heritage> entries, long id) {
        for (Heritage entry : entries) {
            if (entry.id == id && entry.description != null && !entry.description.isEmpty()) {
                detail.setValue(entry);
                return true;
            }
        }
        return false;
    }

    boolean isFavorite(long id) {
        Set<Long> ids = favoriteIds.getValue();
        return ids != null && ids.contains(id);
    }

    boolean isLegacyFavorite(long id) { return legacyFavorites.contains(favoriteAccount, id); }

    List<Heritage> localFavorites() {
        return legacyFavorites.localItems(favoriteAccount, catalog.getValue());
    }

    String profileScope() { return favoriteAccount; }

    List<Heritage> favorites() {
        List<Heritage> items = favoriteItems.getValue();
        return items == null ? Collections.emptyList() : items;
    }

    void ensureFavoritesLoaded() {
        if (!session.isEmpty() && !favoritesLoaded) loadFavorites(false);
    }

    void loadFavorites() { loadFavorites(true); }

    private void loadFavorites(boolean reportError) {
        if (session.isEmpty() || Boolean.TRUE.equals(favoritesLoading.getValue())) return;
        favoritesNote.setValue(null);
        favoritesLoading.setValue(true);
        String token = session;
        execute(() -> repository.listFavorites(token, null, null).items, items -> {
            Set<Long> ids = new LinkedHashSet<>(items.size());
            for (Heritage item : items) ids.add(item.id);
            legacyFavorites.acknowledge(favoriteAccount, items);
            favoriteItems.setValue(Collections.unmodifiableList(new ArrayList<>(items)));
            favoriteIds.setValue(Collections.unmodifiableSet(ids));
            favoritesLoaded = true;
            favoritesLoading.setValue(false);
        }, error -> {
            favoritesLoading.setValue(false);
            if (isUnauthorized(error)) {
                expireSession();
            } else {
                favoritesNote.setValue(explain(error));
                if (reportError) message.setValue(explain(error));
            }
        });
    }

    void resolveLegacyFavorite(Heritage entry, String scope, boolean upload) {
        // A login change or cloud refresh may have happened while the dialog was open.
        if (!scope.equals(favoriteAccount) || !isLegacyFavorite(entry.id) || togglingFavorites.contains(entry.id)) return;
        if (upload) {
            setCloudFavorite(entry, true);
        } else {
            legacyFavorites.discard(scope, entry.id);
            applyFavoriteChange(entry, false);
            message.setValue("已取消本机收藏");
        }
    }

    void setCloudFavorite(Heritage entry, boolean add) {
        if (session.isEmpty() || entry == null || !togglingFavorites.add(entry.id)) return;
        long id = entry.id;
        String token = session;
        execute(() -> {
            if (add) repository.addFavorite(token, id);
            else repository.removeFavorite(token, id);
            return add;
        }, saved -> {
            togglingFavorites.remove(id);
            legacyFavorites.discard(favoriteAccount, id);
            applyFavoriteChange(entry, saved);
            message.setValue(saved ? "已收藏" : "已取消收藏");
        }, error -> {
            togglingFavorites.remove(id);
            handlePrivateError(error);
        });
    }

    private void applyFavoriteChange(Heritage entry, boolean saved) {
        Set<Long> ids = new LinkedHashSet<>(favoriteIds.getValue() == null
                ? Collections.emptySet() : favoriteIds.getValue());
        List<Heritage> items = new ArrayList<>();
        for (Heritage existing : favorites()) {
            if (existing.id != entry.id) items.add(existing);
        }
        if (saved) {
            ids.add(entry.id);
            items.add(0, entry);
        } else {
            ids.remove(entry.id);
        }
        favoriteIds.setValue(Collections.unmodifiableSet(ids));
        favoriteItems.setValue(Collections.unmodifiableList(items));
    }

    private void clearFavorites() {
        togglingFavorites.clear();
        favoritesLoaded = false;
        favoritesLoading.setValue(false);
        favoritesNote.setValue(null);
        favoriteItems.setValue(Collections.emptyList());
        favoriteIds.setValue(Collections.emptySet());
    }

    private void publishDetail(int requestGeneration, long id, Heritage entry) {
        if (generation == requestGeneration && openDetail == id) detail.setValue(entry);
    }

    void loadProfile() {
        if (session.isEmpty()) return;
        profileNote.setValue(null);
        String token = session;
        execute(() -> repository.profile(token), profile::setValue, this::handlePrivateError);
    }

    void loadWorks() {
        if (session.isEmpty() || Boolean.TRUE.equals(worksLoading.getValue())) return;
        worksNote.setValue(null);
        worksLoading.setValue(true);
        String token = session;
        execute(() -> new CloudWorks(
                repository.works(token),
                repository.listCraftWorks(token, null, null, null).items
        ), bundle -> {
            works.setValue(bundle.works());
            craftWorks.setValue(bundle.craftWorks());
            worksLoading.setValue(false);
        }, error -> {
            worksLoading.setValue(false);
            worksNote.setValue(explain(error));
            handlePrivateError(error);
        });
    }

    // Only cache responses after finish() has verified the active account generation.
    private void applyPreferences(Preferences value) {
        repository.cachePreferences(value);
        preferences.setValue(value);
        preferenceStatus.setValue(PreferenceStatus.READY);
    }

    void loadPreferences() {
        if (session.isEmpty()) return;
        String token = session;
        preferenceStatus.setValue(PreferenceStatus.LOADING);
        execute(() -> repository.preferences(token), this::applyPreferences, error -> {
            if (isUnauthorized(error)) expireSession();
            else preferenceStatus.setValue(PreferenceStatus.READY);
        });
    }

    void savePreferences(String themeMode, String accentColor, boolean assistantEnabled, String responseStyle) {
        Preferences current = preferences.getValue() == null ? Preferences.defaults() : preferences.getValue();
        String nextTheme = themeMode.equals(current.themeMode()) ? null : themeMode;
        String nextAccent = accentColor.equals(current.accentColor()) ? null : accentColor;
        Boolean nextEnabled = assistantEnabled == current.assistantEnabled() ? null : assistantEnabled;
        String nextStyle = responseStyle.equals(current.responseStyle()) ? null : responseStyle;
        if (nextTheme == null && nextAccent == null && nextEnabled == null && nextStyle == null) return;

        Preferences full = new Preferences(new Appearance(themeMode, accentColor), new Assistant(assistantEnabled, responseStyle));
        if (session.isEmpty()) {
            applyPreferences(full);
            message.setValue("偏好已保存到本机");
            return;
        }
        Appearance appearancePatch = (nextTheme != null || nextAccent != null) ? new Appearance(nextTheme, nextAccent) : null;
        Assistant assistantPatch = (nextEnabled != null || nextStyle != null) ? new Assistant(nextEnabled, nextStyle) : null;
        Preferences patch = new Preferences(appearancePatch, assistantPatch);
        String token = session;
        preferenceStatus.setValue(PreferenceStatus.SAVING);
        execute(() -> repository.updatePreferences(token, patch), updated -> {
            applyPreferences(updated);
            message.setValue("偏好已保存");
        }, error -> {
            preferenceStatus.setValue(PreferenceStatus.SAVE_FAILED);
            handlePrivateError(error);
        });
    }

    void saveProfile(String nickname, String bio) {
        String token = session;
        execute(() -> repository.saveProfile(token, new Profile(nickname, bio)), item -> {
            profile.setValue(item);
            message.setValue("资料已保存");
        }, this::handlePrivateError);
    }

    void changePassword(String currentPassword, String newPassword, Runnable onSuccess, Consumer<String> onError) {
        if (session.isEmpty()) return;
        String token = session;
        execute(() -> {
            repository.changePassword(token, currentPassword, newPassword);
            return null;
        }, ignored -> {
            logout();
            authError.setValue("密码已修改，请使用新密码重新登录");
            message.setValue("密码已修改，请重新登录");
            onSuccess.run();
        }, error -> {
            if (isUnauthorized(error)) {
                expireSession();
                onSuccess.run();
            } else {
                onError.accept(explain(error));
            }
        });
    }

    void saveWork() {
        if (Boolean.TRUE.equals(busy.getValue())) return;
        if (draft.name.trim().isEmpty()) {
            message.setValue("请先为作品取个名字");
            return;
        }
        String token = session;
        Work activeDraft = draft;
        Work snapshot = activeDraft.copy();
        execute(() -> repository.saveWork(token, snapshot), result -> {
            if (draft == activeDraft) draft.id = result.id;
            savedWork.setValue(result);
            message.setValue("作品已保存，可以在「我的」查看");
        }, this::handlePrivateError);
    }

    void deleteWork(Work work) {
        String token = session;
        execute(() -> {
            repository.deleteWork(token, work.id);
            return repository.works(token);
        }, items -> {
            if (draft.id == work.id) draft = new Work();
            works.setValue(items);
            message.setValue("作品已删除");
        }, this::handlePrivateError);
    }

    void uploadCraftWork(CraftWorks.SavedWork saved) {
        if (session.isEmpty() || Boolean.TRUE.equals(busy.getValue())) return;
        CraftWorks.UploadMetadata meta = CraftWorks.parseMetadata(saved.file());
        if (meta == null) {
            message.setValue("无法识别该作品文件，请重新保存后再上传");
            return;
        }
        String token = session;
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        iso.setTimeZone(TimeZone.getTimeZone("UTC"));
        String createdAt = iso.format(new Date(saved.file().lastModified()));
        execute(() -> repository.uploadCraftWork(token, meta.clientId(), meta.kind(), saved.title(), createdAt, saved.file()),
                uploaded -> {
                    List<CraftWork> updated = new ArrayList<>();
                    updated.add(uploaded);
                    List<CraftWork> current = craftWorks.getValue();
                    if (current != null) {
                        for (CraftWork item : current) {
                            if (item.id != uploaded.id) updated.add(item);
                        }
                    }
                    craftWorks.setValue(updated);
                    message.setValue("已上传到云端作品");
                }, this::handlePrivateError);
    }

    void deleteCraftWork(CraftWork work) {
        if (session.isEmpty()) return;
        String token = session;
        execute(() -> {
            repository.deleteCraftWork(token, work.id);
            return repository.listCraftWorks(token, null, null, null).items;
        }, items -> {
            craftWorks.setValue(items);
            message.setValue("云端工坊作品已删除");
        }, this::handlePrivateError);
    }

    void loadCraftWorkImage(long id, Consumer<byte[]> onSuccess, Consumer<String> onError) {
        if (session.isEmpty()) return;
        String token = session;
        execute(() -> repository.downloadCraftWorkImage(token, id), onSuccess, error -> {
            if (isUnauthorized(error)) expireSession();
            else onError.accept(explain(error));
        });
    }

    private boolean isUnauthorized(Exception error) {
        return error instanceof Repository.Failure failure && failure.status == 401;
    }

    private void expireSession() {
        logout();
        authError.setValue("登录已过期，请重新登录");
        message.setValue("登录已过期，请重新登录");
    }

    private void handlePrivateError(Exception error) {
        if (isUnauthorized(error)) {
            expireSession();
        } else {
            profileNote.setValue(explain(error));
            message.setValue(explain(error));
        }
    }

    private String explain(Exception error) {
        if (error instanceof Repository.Failure) return error.getMessage();
        if (error instanceof IOException) return "无法连接服务，请检查网络或稍后重试";
        return "暂时无法完成操作，请重试";
    }

    private <T> void execute(Task<T> work, Consumer<T> success, Consumer<Exception> failure) {
        int requestGeneration = generation;
        pending++;
        busy.setValue(true);
        worker.execute(() -> {
            try {
                T result = work.run();
                main.post(() -> finish(requestGeneration, () -> success.accept(result)));
            } catch (Exception error) {
                main.post(() -> finish(requestGeneration, () -> failure.accept(error)));
            }
        });
    }

    private void finish(int requestGeneration, Runnable deliver) {
        pending--;
        busy.setValue(pending > 0);
        if (requestGeneration == generation) deliver.run();
    }

    @Override protected void onCleared() {
        generation++;
        if (scheduledSearch != null) main.removeCallbacks(scheduledSearch);
        searches.select("", "");
        // Drain both queues before closing their shared Room instance.
        catalogWorker.execute(() -> {
            worker.execute(repository::close);
            worker.shutdown();
        });
        catalogWorker.shutdown();
        super.onCleared();
    }

    private record CloudWorks(List<Work> works, List<CraftWork> craftWorks) {}

    private interface Task<T> { T run() throws Exception; }
}
