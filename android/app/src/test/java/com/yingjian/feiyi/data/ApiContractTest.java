package com.yingjian.feiyi.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.yingjian.feiyi.data.Models.*;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import okhttp3.Request;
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
}
