package com.yingjian.feiyi.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.util.Base64;
import androidx.room.Room;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.yingjian.feiyi.BuildConfig;
import com.yingjian.feiyi.data.Models.*;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class Repository implements AutoCloseable {
    private final SessionStore sessions;
    private final HeritageDatabase cache;
    private final FeiyiApi api;
    private final Gson gson = new Gson();
    private final SharedPreferences preferenceCache;
    private final AssetManager assets;

    public Repository(Context context) {
        assets = context.getAssets();
        sessions = new SessionStore(context);
        preferenceCache = context.getSharedPreferences("member_preferences", Context.MODE_PRIVATE);
        cache = Room.databaseBuilder(context, HeritageDatabase.class, "heritage.db")
                .addMigrations(HeritageDatabase.ADD_COVER_URL, HeritageDatabase.ADD_DETAIL_FIELDS).build();
        OkHttpClient http = new OkHttpClient.Builder().connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(24, TimeUnit.SECONDS).callTimeout(30, TimeUnit.SECONDS).build();
        api = new Retrofit.Builder().baseUrl(ApiEndpoint.url()).client(http)
                .addConverterFactory(GsonConverterFactory.create(gson)).build().create(FeiyiApi.class);
    }

    public String session() { return sessions.load(); }

    public String authenticate(String username, String password, boolean register) throws IOException, GeneralSecurityException {
        Credentials input = new Credentials(username, password);
        Token token = require(register ? api.register(input) : api.login(input));
        sessions.save(token.token);
        return token.token;
    }

    public void signOut() { sessions.clear(); }

    public List<Heritage> cachedCatalog() throws IOException {
        List<Heritage> entries = cache.catalog().read();
        // Do not persist the seed on top of a server catalog. The next successful
        // sync replaces the cache atomically, including server additions/removals.
        return entries.isEmpty() ? readBundledCatalog() : entries;
    }

    public List<Heritage> refreshCatalog() throws IOException {
        List<Heritage> entries = BuildConfig.BUNDLED_QA_CATALOG
                ? readBundledCatalog() : require(api.catalog(null, null, null, null));
        // 更新整个公共目录，读者不会看到被清空的中间态。
        cache.runInTransaction(() -> {
            cache.catalog().clear();
            cache.catalog().write(entries);
        });
        return entries;
    }

    private List<Heritage> readBundledCatalog() throws IOException {
        try (InputStreamReader reader = new InputStreamReader(
                assets.open(BuildConfig.BUNDLED_QA_CATALOG ? "qa-catalog.json" : "heritage-catalog.json"),
                StandardCharsets.UTF_8)) {
            return java.util.Arrays.asList(gson.fromJson(reader, Heritage[].class));
        }
    }

    public HeritagePage searchCatalog(String keyword, String category, Integer page, Integer size) throws IOException {
        // 搜索只返回匹配结果，避免用筛选后的列表覆盖整个离线目录。
        return readPage(api.catalog(keyword, category, page, size));
    }

    public HeritagePage listFavorites(String token, Integer page, Integer size) throws IOException {
        return readPage(api.favorites(bearer(token), page, size));
    }

    public void addFavorite(String token, long heritageId) throws IOException {
        require(api.addFavorite(bearer(token), heritageId));
    }

    public void removeFavorite(String token, long heritageId) throws IOException {
        require(api.removeFavorite(bearer(token), heritageId));
    }

    public Heritage cachedDetail(long id) { return cache.catalog().detail(id); }
    public Heritage detail(long id) throws IOException {
        Heritage entry = require(api.detail(id));
        cache.catalog().writeDetail(entry);
        return entry;
    }

    public String localFavoriteAccount(String token) {
        // The subject only namespaces device-local preferences, never authorizes a request.
        try {
            String[] jwt = token.split("\\.", -1);
            if (jwt.length != 3) return "";
            byte[] payload = Base64.decode(jwt[1], Base64.URL_SAFE | Base64.NO_WRAP);
            JsonObject claims = gson.fromJson(new String(payload, StandardCharsets.UTF_8), JsonObject.class);
            String subject = claims.get("sub").getAsString();
            return Long.parseLong(subject) > 0 ? ApiEndpoint.url() + "#" + subject : "";
        } catch (RuntimeException invalidToken) {
            return "";
        }
    }

    public Profile profile(String token) throws IOException { return require(api.profile(bearer(token))); }
    public Profile saveProfile(String token, Profile input) throws IOException {
        return require(api.saveProfile(bearer(token), new ProfileInput(input)));
    }
    public void changePassword(String token, String currentPassword, String newPassword) throws IOException {
        require(api.changePassword(bearer(token), new PasswordChange(currentPassword, newPassword)));
    }

    public Preferences cachedPreferences() {
        return new Preferences(
                new Appearance(
                        preferenceCache.getString("themeMode", "system"),
                        preferenceCache.getString("accentColor", "cinnabar")),
                new Assistant(
                        preferenceCache.getBoolean("assistantEnabled", Preferences.DEFAULT_ASSISTANT_ENABLED),
                        preferenceCache.getString("responseStyle", "brief")));
    }

    public void cachePreferences(Preferences prefs) {
        Preferences value = prefs == null ? Preferences.defaults() : prefs;
        preferenceCache.edit()
                .putString("themeMode", value.themeMode())
                .putString("accentColor", value.accentColor())
                .putBoolean("assistantEnabled", value.assistantEnabled())
                .putString("responseStyle", value.responseStyle())
                .apply();
    }

    public Preferences preferences(String token) throws IOException {
        return require(api.preferences(bearer(token)));
    }

    public Preferences updatePreferences(String token, Preferences patch) throws IOException {
        return require(api.updatePreferences(bearer(token), patch));
    }
    public String recommendInterest(String token, InterestRequest input) throws IOException {
        return require(api.recommendInterest(bearer(token), input));
    }

    public PersonalityQuiz personalityQuiz() throws IOException {
        return require(api.personalityQuiz());
    }

    public PersonalityResult myPersonality(String token) throws IOException {
        return require(api.myPersonality(bearer(token)));
    }

    public PersonalityResult submitPersonality(String token, String quizVersion, List<PersonalityAnswer> answers) throws IOException {
        return require(api.submitPersonality(bearer(token), new PersonalityAnswers(quizVersion, answers)));
    }

    public ChatAnswer chat(String token, List<ChatTurn> messages) throws IOException {
        Call<Envelope<ChatAnswer>> call = api.chat(bearer(token), new ChatInput(messages));
        call.timeout().timeout(25, TimeUnit.SECONDS);
        return require(call);
    }
    public List<Work> works(String token) throws IOException { return require(api.works(bearer(token))); }
    public Work saveWork(String token, Work work) throws IOException {
        WorkInput input = new WorkInput(work);
        return require(work.id == 0 ? api.create(bearer(token), input) : api.edit(bearer(token), work.id, input));
    }
    public void deleteWork(String token, long id) throws IOException { require(api.delete(bearer(token), id)); }

    public CraftWork uploadCraftWork(String token, String clientId, String kind, String title,
                                     String createdAt, File file) throws IOException {
        MediaType text = MediaType.get("text/plain; charset=utf-8");
        MultipartBody.Part image = MultipartBody.Part.createFormData(
                "image", file.getName(), RequestBody.create(file, MediaType.get("image/png")));
        return require(api.uploadCraftWork(
                bearer(token),
                RequestBody.create(clientId, text),
                RequestBody.create(kind, text),
                RequestBody.create(title, text),
                RequestBody.create(createdAt, text),
                RequestBody.create("1", text),
                image));
    }

    public CraftWorkPage listCraftWorks(String token, String kind, Integer page, Integer size) throws IOException {
        Response<Envelope<List<CraftWork>>> response = api.craftWorks(bearer(token), kind, page, size).execute();
        List<CraftWork> items = require(response);
        String totalCount = response.headers().get("X-Total-Count");
        return new CraftWorkPage(items, totalCount == null ? null : Long.valueOf(totalCount));
    }

    public byte[] downloadCraftWorkImage(String token, long id) throws IOException {
        Response<ResponseBody> response = api.craftWorkImage(bearer(token), id).execute();
        if (!response.isSuccessful() || response.body() == null) {
            throw new Failure(response.code(), readErrorMessage(response));
        }
        try (ResponseBody body = response.body();
             InputStream input = body.byteStream();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > 12 * 1024 * 1024) throw new Failure(413, "图片大小超过限制");
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    public void deleteCraftWork(String token, long id) throws IOException {
        require(api.deleteCraftWork(bearer(token), id));
    }

    private String bearer(String token) { return "Bearer " + token; }

    private HeritagePage readPage(Call<Envelope<List<Heritage>>> call) throws IOException {
        Response<Envelope<List<Heritage>>> response = call.execute();
        List<Heritage> items = require(response);
        String totalCount = response.headers().get("X-Total-Count");
        return new HeritagePage(items, totalCount == null ? null : Long.valueOf(totalCount));
    }

    private <T> T require(Call<Envelope<T>> call) throws IOException {
        return require(call.execute());
    }

    private <T> T require(Response<Envelope<T>> response) throws IOException {
        Envelope<T> body = response.body();
        if (response.isSuccessful() && body != null && body.code == 0) return body.data;
        throw new Failure(response.code(), readErrorMessage(response));
    }

    private String readErrorMessage(Response<?> response) {
        String message = "请求失败，请稍后再试";
        try (ResponseBody error = response.errorBody()) {
            if (error != null) {
                Envelope<?> data = gson.fromJson(error.charStream(), Envelope.class);
                if (data != null && data.message != null) message = data.message;
            }
        } catch (RuntimeException ignored) {
            // 网关返回 HTML 等非 JSON 内容时使用默认提示。
        }
        return message;
    }

    @Override public void close() { cache.close(); }

    public static final class Failure extends IOException {
        public final int status;
        Failure(int status, String message) { super(message); this.status = status; }
    }
}
