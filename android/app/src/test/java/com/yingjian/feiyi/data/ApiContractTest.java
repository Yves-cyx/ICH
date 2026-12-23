package com.yingjian.feiyi.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.yingjian.feiyi.data.Models.*;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.Request;
import okhttp3.RequestBody;
import okio.Buffer;
import org.junit.Test;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

import static org.junit.Assert.*;

/** Exercise Retrofit conversion without opening sockets or requiring a test account. */
public class ApiContractTest {
    private static final String AUTH = "Bearer local-test";
    private final FeiyiApi api = new Retrofit.Builder().baseUrl("https://example.invalid/")
            .addConverterFactory(GsonConverterFactory.create()).validateEagerly(true)
            .build().create(FeiyiApi.class);

    private static JsonObject body(Request request) throws IOException {
        Buffer buffer = new Buffer();
        request.body().writeTo(buffer);
        return JsonParser.parseString(buffer.readUtf8()).getAsJsonObject();
    }

    @Test public void publicCallsNeedNoSession() throws IOException {
        Credentials input = new Credentials("sample", "test-only");
        for (Request request : List.of(api.register(input).request(), api.login(input).request())) {
            assertNull(request.header("Authorization"));
            assertEquals(Set.of("username", "password"), body(request).keySet());
        }
        Request all = api.catalog(null, null, null, null).request();
        assertNull(all.url().query());
        assertNull(all.header("Authorization"));
        assertEquals("/api/heritage/7", api.detail(7).request().url().encodedPath());
        Request search = api.catalog("皮影", "表演", 1, 20).request();
        assertEquals("皮影", search.url().queryParameter("keyword"));
        assertEquals("表演", search.url().queryParameter("category"));
        assertEquals("1", search.url().queryParameter("page"));
        assertEquals("20", search.url().queryParameter("size"));
    }

    @Test public void assistantSendsAuthenticatedTurnsInOrder() throws IOException {
        ChatInput input = new ChatInput(List.of(new ChatTurn("user", "皮影"),
                new ChatTurn("assistant", "中国皮影戏"), new ChatTurn("user", "如何操纵？")));
        Request request = api.chat(AUTH, input).request();
        assertEquals("POST", request.method());
        assertEquals("/api/ai/chat", request.url().encodedPath());
        assertEquals(AUTH, request.header("Authorization"));
        var messages = body(request).getAsJsonArray("messages");
        assertEquals(3, messages.size());
        assertEquals("assistant", messages.get(1).getAsJsonObject().get("role").getAsString());
        assertEquals("如何操纵？", messages.get(2).getAsJsonObject().get("content").getAsString());
    }

    @Test public void onlyWritableFieldsAreSent() throws IOException {
        Profile profile = new Profile("访客", "");
        profile.username = "unchangeable";
        assertEquals(AUTH, api.profile(AUTH).request().header("Authorization"));
        assertEquals(Set.of("nickname", "bio"),
                body(api.saveProfile(AUTH, new ProfileInput(profile)).request()).keySet());
        Work work = new Work();
        work.id = 37;
        work.name = "影人";
        WorkInput input = new WorkInput(work);
        Request create = api.create(AUTH, input).request();
        Request edit = api.edit(AUTH, work.id, input).request();
        assertEquals(Set.of("name", "shape", "palette", "x", "y", "angle"), body(create).keySet());
        assertEquals(body(create), body(edit));
        assertEquals("/api/works/37", edit.url().encodedPath());
        for (Request r : List.of(create, edit, api.works(AUTH).request(), api.delete(AUTH, 37).request()))
            assertEquals(AUTH, r.header("Authorization"));
    }

    @Test public void recommendationsAcceptMissingSecondaryAndEmptyFavorites() throws IOException {
        InterestRequest input = new InterestRequest("ART", null, List.of(), List.of("CRAFTS"));
        Request request = api.recommendInterest(AUTH, input).request();
        assertEquals(AUTH, request.header("Authorization"));
        assertEquals("/api/ai/interest-recommendation", request.url().encodedPath());
        JsonObject data = body(request);
        assertEquals(Set.of("primary", "favoriteIds", "venues"), data.keySet());
        assertEquals(0, data.getAsJsonArray("favoriteIds").size());
        assertEquals("CRAFTS", data.getAsJsonArray("venues").get(0).getAsString());
    }

    @Test public void favoriteOperationsUseTheCurrentAccountAndHeritageId() {
        Request list = api.favorites(AUTH, null, null).request();
        assertEquals("/api/me/favorites", list.url().encodedPath());
        assertNull(list.url().query());
        Request put = api.addFavorite(AUTH, 56).request();
        Request remove = api.removeFavorite(AUTH, 56).request();
        assertEquals("PUT", put.method());
        assertEquals("DELETE", remove.method());
        assertEquals(put.url(), remove.url());
        assertEquals("/api/me/favorites/56", put.url().encodedPath());
        for (Request r : List.of(list, put, remove)) assertEquals(AUTH, r.header("Authorization"));
    }

    @Test public void assistantDefaultsOnUnlessExplicitlyDisabled() {
        assertTrue(Preferences.defaults().assistantEnabled());
        assertTrue(new Preferences().assistantEnabled());
        assertTrue(new Preferences(null, new Assistant(null, "brief")).assistantEnabled());
        assertFalse(new Preferences(null, new Assistant(false, "detailed")).assistantEnabled());
    }

    @Test public void accountSettingsUsePasswordChangeAndSparsePreferences() throws IOException {
        Request password = api.changePassword(AUTH, new PasswordChange("previous", "changed1")).request();
        assertEquals("PUT", password.method());
        assertEquals(Set.of("currentPassword", "newPassword"), body(password).keySet());

        // An explicit false is different from an omitted field on a PATCH.
        Preferences partial = new Preferences(null, new Assistant(false, null));
        Request patch = api.updatePreferences(AUTH, partial).request();
        assertEquals("PATCH", patch.method());
        assertEquals("{\"assistant\":{\"enabled\":false}}", body(patch).toString());
        for (Request r : List.of(password, patch, api.preferences(AUTH).request()))
            assertEquals(AUTH, r.header("Authorization"));
    }

    @Test public void questionsArePublicButAnswersAndResultsArePrivate() throws IOException {
        assertNull(api.personalityQuiz().request().header("Authorization"));
        assertEquals(AUTH, api.myPersonality(AUTH).request().header("Authorization"));
        List<PersonalityAnswer> answers = new java.util.ArrayList<>();
        for (int i = 1; i <= 6; i++) answers.add(new PersonalityAnswer("q" + i, "a"));
        Request submit = api.submitPersonality(AUTH, new PersonalityAnswers("ich-interest-v1", answers)).request();
        assertEquals(AUTH, submit.header("Authorization"));
        JsonObject data = body(submit);
        assertEquals("ich-interest-v1", data.get("quizVersion").getAsString());
        assertEquals(6, data.getAsJsonArray("answers").size());
        assertEquals(Set.of("questionId", "optionId"),
                data.getAsJsonArray("answers").get(5).getAsJsonObject().keySet());
    }

    private static RequestBody text(String value) {
        return RequestBody.create(value, MediaType.get("text/plain; charset=utf-8"));
    }

    @Test public void craftUploadUsesMultipartAndImageIsASeparateResource() throws IOException {
        byte[] signature = {(byte) 137, 80, 78, 71, 13, 10, 26, 10};
        MultipartBody.Part png = MultipartBody.Part.createFormData(
                "image", "sample.png", RequestBody.create(signature, MediaType.get("image/png")));
        Request upload = api.uploadCraftWork(AUTH, text("cf7bb442-335e-4bef-b308-d37e78b04eb2"),
                text("paper_cut"), text("剪纸"), text("2026-12-18T05:00:00Z"), text("1"), png).request();
        assertEquals("multipart", upload.body().contentType().type());
        assertEquals("form-data", upload.body().contentType().subtype());
        Buffer buffer = new Buffer();
        upload.body().writeTo(buffer);
        String payload = buffer.readUtf8();
        for (String part : List.of("clientId", "kind", "title", "createdAt", "schemaVersion", "image"))
            assertTrue(part, payload.contains("name=\"" + part + "\""));
        assertTrue(payload.contains("Content-Type: image/png"));
        Request list = api.craftWorks(AUTH, "paper_cut", 1, 10).request();
        assertEquals("paper_cut", list.url().queryParameter("kind"));
        assertEquals("10", list.url().queryParameter("size"));
        Request image = api.craftWorkImage(AUTH, 3).request();
        Request delete = api.deleteCraftWork(AUTH, 3).request();
        assertEquals(delete.url().encodedPath() + "/image", image.url().encodedPath());
        for (Request r : List.of(upload, list, image, delete))
            assertEquals(AUTH, r.header("Authorization"));
    }
}
