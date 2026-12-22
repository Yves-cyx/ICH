package com.yingjian.feiyi.data;

import com.yingjian.feiyi.data.Models.*;
import java.util.List;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.*;

interface FeiyiApi {
    @POST("api/auth/login") Call<Envelope<Token>> login(@Body Credentials input);
    @POST("api/auth/register") Call<Envelope<Token>> register(@Body Credentials input);
    @GET("api/heritage")
    Call<Envelope<List<Heritage>>> catalog(@Query("keyword") String keyword, @Query("category") String category,
                                         @Query("page") Integer page, @Query("size") Integer size);
    @GET("api/heritage/{id}") Call<Envelope<Heritage>> detail(@Path("id") long id);
    @GET("api/me") Call<Envelope<Profile>> profile(@Header("Authorization") String bearer);
    @PUT("api/me") Call<Envelope<Profile>> saveProfile(@Header("Authorization") String bearer, @Body ProfileInput input);
    @PUT("api/me/password") Call<Envelope<Void>> changePassword(@Header("Authorization") String bearer, @Body PasswordChange input);
    @GET("api/me/preferences") Call<Envelope<Preferences>> preferences(@Header("Authorization") String bearer);
    @PATCH("api/me/preferences") Call<Envelope<Preferences>> updatePreferences(
            @Header("Authorization") String bearer, @Body Preferences patch);
    @GET("api/me/favorites")
    Call<Envelope<List<Heritage>>> favorites(@Header("Authorization") String bearer,
                                           @Query("page") Integer page, @Query("size") Integer size);
    @PUT("api/me/favorites/{heritageId}")
    Call<Envelope<Void>> addFavorite(@Header("Authorization") String bearer, @Path("heritageId") long heritageId);
    @DELETE("api/me/favorites/{heritageId}")
    Call<Envelope<Void>> removeFavorite(@Header("Authorization") String bearer, @Path("heritageId") long heritageId);
    @POST("api/ai/interest-recommendation") Call<Envelope<String>> recommendInterest(
            @Header("Authorization") String bearer, @Body InterestRequest input);
    @GET("api/heritage-personality/questions") Call<Envelope<PersonalityQuiz>> personalityQuiz();
    @GET("api/me/heritage-personality") Call<Envelope<PersonalityResult>> myPersonality(
            @Header("Authorization") String bearer);
    @POST("api/me/heritage-personality") Call<Envelope<PersonalityResult>> submitPersonality(
            @Header("Authorization") String bearer, @Body PersonalityAnswers input);
    @POST("api/ai/chat") Call<Envelope<ChatAnswer>> chat(
            @Header("Authorization") String bearer, @Body ChatInput input);
    @GET("api/works") Call<Envelope<List<Work>>> works(@Header("Authorization") String bearer);
    @POST("api/works") Call<Envelope<Work>> create(@Header("Authorization") String bearer, @Body WorkInput input);
    @PUT("api/works/{id}") Call<Envelope<Work>> edit(@Header("Authorization") String bearer, @Path("id") long id, @Body WorkInput input);
    @DELETE("api/works/{id}") Call<Envelope<Void>> delete(@Header("Authorization") String bearer, @Path("id") long id);
    @Multipart
    @POST("api/craft-works")
    Call<Envelope<CraftWork>> uploadCraftWork(
            @Header("Authorization") String bearer,
            @Part("clientId") RequestBody clientId,
            @Part("kind") RequestBody kind,
            @Part("title") RequestBody title,
            @Part("createdAt") RequestBody createdAt,
            @Part("schemaVersion") RequestBody schemaVersion,
            @Part MultipartBody.Part image);
    @GET("api/craft-works")
    Call<Envelope<List<CraftWork>>> craftWorks(
            @Header("Authorization") String bearer,
            @Query("kind") String kind,
            @Query("page") Integer page,
            @Query("size") Integer size);
    @GET("api/craft-works/{id}/image")
    @Streaming
    Call<ResponseBody> craftWorkImage(@Header("Authorization") String bearer, @Path("id") long id);
    @DELETE("api/craft-works/{id}")
    Call<Envelope<Void>> deleteCraftWork(@Header("Authorization") String bearer, @Path("id") long id);
}
