package com.yingjian.feiyi.data;

import androidx.room.Entity;
import androidx.room.PrimaryKey;
import java.util.List;

public final class Models {
    private Models() {}

    public static class Envelope<T> {
        public int code;
        public String message;
        public T data;
    }

    public static class Credentials {
        public final String username;
        public final String password;
        public Credentials(String username, String password) {
            this.username = username;
            this.password = password;
        }
    }

    public static class Token { public String token; }

    public static class PasswordChange {
        public final String currentPassword;
        public final String newPassword;
        public PasswordChange(String currentPassword, String newPassword) {
            this.currentPassword = currentPassword;
            this.newPassword = newPassword;
        }
    }

    public static class ChatTurn {
        public final String role;
        public final String content;

        public final transient boolean local;

        public ChatTurn(String role, String content) {
            this(role, content, false);
        }

        public ChatTurn(String role, String content, boolean local) {
            this.local = local;
            this.role = role;
            this.content = content;
        }
    }

    public static class ChatInput {
        public final List<ChatTurn> messages;

        public ChatInput(List<ChatTurn> messages) { this.messages = messages; }
    }

    public static class ChatAnswer {
        public String content;
        public boolean truncated;
    }

    public static class InterestRequest {
        public final String primary;
        public final String secondary;
        public final List<Long> favoriteIds;
        public final List<String> venues;

        public InterestRequest(String primary, String secondary, List<Long> favoriteIds, List<String> venues) {
            this.primary = primary;
            this.secondary = secondary;
            this.favoriteIds = favoriteIds;
            this.venues = venues;
        }
    }

    public static class HeritageSource {
        public String title;
        public String url;
    }

    public static class HeritageExperience {
        public String type;
        public String assetId;
    }

    @Entity(tableName = "heritage")
    public static class Heritage {
        @PrimaryKey public long id;
        public String title;
        public String category;
        public String region;
        public String summary;
        public String description;
        public String artKey;
        public String coverUrl;
        public String features;
        public String background;
        public List<HeritageSource> sources;
        public List<HeritageExperience> experiences;
    }

    public static final class HeritagePage {
        public final List<Heritage> items;
        // 未传分页参数时，服务端不会返回总数响应头。
        public final Long totalCount;

        HeritagePage(List<Heritage> items, Long totalCount) {
            this.items = items;
            this.totalCount = totalCount;
        }
    }

    // Request bodies only include fields that can be changed by the user.
    static final class ProfileInput {
        final String nickname;
        final String bio;

        ProfileInput(Profile profile) {
            nickname = profile.nickname;
            bio = profile.bio;
        }
    }

    static final class WorkInput {
        final String name;
        final String shape;
        final String palette;
        final float x;
        final float y;
        final float angle;

        WorkInput(Work work) {
            name = work.name;
            shape = work.shape;
            palette = work.palette;
            x = work.x;
            y = work.y;
            angle = work.angle;
        }
    }

    public static class Profile {
        public String username;
        public String nickname;
        public String bio;
        public Profile(String nickname, String bio) { this.nickname = nickname; this.bio = bio; }
    }

    public static class Work {
        public long id;
        public String name = "";
        public String shape = "scholar";
        public String palette = "cinnabar";
        public float x = .50f;
        public float y = .54f;
        public float angle = 0f;

        public Work copy() {
            Work duplicate = new Work();
            duplicate.id = id;
            duplicate.name = name;
            duplicate.shape = shape;
            duplicate.palette = palette;
            duplicate.x = x;
            duplicate.y = y;
            duplicate.angle = angle;
            return duplicate;
        }
    }

    public static class CraftWork {
        public long id;
        public String clientId;
        public String kind;
        public String title;
        public String createdAt;
        public int schemaVersion;
        public String imageUrl;
        public long sizeBytes;
    }

    public static final class CraftWorkPage {
        public final List<CraftWork> items;
        public final Long totalCount;

        CraftWorkPage(List<CraftWork> items, Long totalCount) {
            this.items = items;
            this.totalCount = totalCount;
        }
    }

    public static class Appearance {
        public String themeMode;
        public String accentColor;
        public Appearance() {}
        public Appearance(String themeMode, String accentColor) {
            this.themeMode = themeMode;
            this.accentColor = accentColor;
        }
    }

    public static class Assistant {
        public Boolean enabled;
        public String responseStyle;
        public Assistant() {}
        public Assistant(Boolean enabled, String responseStyle) {
            this.enabled = enabled;
            this.responseStyle = responseStyle;
        }
    }

    public static class Preferences {
        public static final boolean DEFAULT_ASSISTANT_ENABLED = true;
        public Appearance appearance;
        public Assistant assistant;
        public Preferences() {}
        public Preferences(Appearance appearance, Assistant assistant) {
            this.appearance = appearance;
            this.assistant = assistant;
        }

        public static Preferences defaults() {
            return new Preferences(new Appearance("system", "cinnabar"), new Assistant(DEFAULT_ASSISTANT_ENABLED, "brief"));
        }

        public String themeMode() {
            return appearance != null && appearance.themeMode != null ? appearance.themeMode : "system";
        }

        public String accentColor() {
            return appearance != null && appearance.accentColor != null ? appearance.accentColor : "cinnabar";
        }

        public boolean assistantEnabled() {
            return assistant == null || assistant.enabled == null ? DEFAULT_ASSISTANT_ENABLED : assistant.enabled;
        }

        public String responseStyle() {
            return assistant != null && assistant.responseStyle != null ? assistant.responseStyle : "brief";
        }
    }

    public static class PersonalityOption {
        public String id;
        public String text;
    }

    public static class PersonalityQuestion {
        public String id;
        public String text;
        public List<PersonalityOption> options;
    }

    public static class PersonalityQuiz {
        public String quizVersion;
        public List<PersonalityQuestion> questions;
    }

    public static class PersonalityAnswer {
        public final String questionId;
        public final String optionId;
        public PersonalityAnswer(String questionId, String optionId) {
            this.questionId = questionId;
            this.optionId = optionId;
        }
    }

    public static class PersonalityAnswers {
        public final String quizVersion;
        public final List<PersonalityAnswer> answers;
        public PersonalityAnswers(String quizVersion, List<PersonalityAnswer> answers) {
            this.quizVersion = quizVersion;
            this.answers = answers;
        }
    }

    public static class PersonalityResult {
        public String quizVersion;
        public String typeCode;
        public String title;
        public String description;
        public String completedAt;
        public String primaryAxis;
        public String secondaryAxis;
        public List<Integer> scores;
        public List<Integer> choices;
    }
}
