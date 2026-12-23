package com.yingjian.api.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public final class Models {
    private Models() {}

    @TableName("member")
    public static class Member {
        @TableId(type = IdType.AUTO) public Long id; // 自增
        public String username;
        public String passwordHash; // 密码哈希，不存明文
        public String nickname;
        public String bio;
        public Long tokenVersion;
    }

    public record HeritageSource(String title, String url) {}

    public record HeritageExperience(String type, String assetId) {}

    @TableName("heritage")
    public static class HeritageRow {
        @TableId public Long id;
        public String title;
        public String category;
        public String region;
        public String summary;
        public String description;
        public String artKey;
        public String coverUrl;
        public String features;
        public String background;
        public String sources;
        public String experiences;
    }

    public static class Heritage {
        public Long id;
        public String title;
        public String category;
        public String region;
        public String summary;
        public String description;
        public String artKey;
        public String coverUrl;
        @JsonInclude(JsonInclude.Include.NON_NULL) public String features;
        @JsonInclude(JsonInclude.Include.NON_NULL) public String background;
        public List<HeritageSource> sources;
        public List<HeritageExperience> experiences;
    }

    @TableName("puppet_work")
    public static class Work {
        @TableId(type = IdType.AUTO) public Long id;
        public Long ownerId;
        public String name;
        public String shape;
        public String palette;
        public BigDecimal x;
        public BigDecimal y;
        public BigDecimal angle;
    }

    @TableName("craft_work")
    public static class CraftWork {
        @TableId(type = IdType.AUTO) public Long id;
        public Long ownerId;
        public String clientId;
        public String kind;
        public String title;
        public String createdAt;
        public Integer schemaVersion;
        public String storageKey;
        public Long sizeBytes;
    }

    // 请求入参对象(接收并校验前端（Android App）发送过来的 JSON 请求数据，防止非法数据进入系统。)
    // record: 专门用来存数据的不可变类
    public record Credentials(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_]{3,24}", message = "账号须为 3 至 24 位字母、数字或下划线") String username,
            @NotBlank @Size(min = 8, max = 72, message = "密码长度须为 8 至 72 个字符") String password) {} // 72 字节恰好是 BCrypt 哈希算法的上限

    public record PasswordChange(
            @NotBlank @Size(min = 8, max = 72, message = "密码长度须为 8 至 72 个字符") String currentPassword,
            @NotBlank @Size(min = 8, max = 72, message = "密码长度须为 8 至 72 个字符") String newPassword) {}

    public record ProfileInput(
            @NotBlank @Size(max = 24) String nickname,
            @NotNull @Size(max = 160) String bio) {}

    public record WorkInput(
            @NotBlank @Size(max = 32) String name,
            @NotBlank @Pattern(regexp = "scholar|warrior|lady") String shape,
            @NotBlank @Pattern(regexp = "cinnabar|indigo|amber") String palette,
            @NotNull @DecimalMin("0.08") @DecimalMax("0.92") BigDecimal x,
            @NotNull @DecimalMin("0.22") @DecimalMax("0.78") BigDecimal y,
            @NotNull @DecimalMin("-45") @DecimalMax("45") BigDecimal angle) {}

    public record Profile(String username, String nickname, String bio) {
        public Profile(Member member) { this(member.username, member.nickname, member.bio); }
    }

    public record Token(String token) {}

    public record HeritagePage(List<Heritage> items, Long totalCount) {}

    // 皮影作品卡片响应
    public record WorkCard(Long id, String name, String shape, String palette,
                           BigDecimal x, BigDecimal y, BigDecimal angle) {
        public WorkCard(Work work) {
            this(work.id, work.name, work.shape, work.palette, work.x, work.y, work.angle);
        }
    }

    public record CraftWorkCard(Long id, String clientId, String kind, String title,
                                String createdAt, int schemaVersion, String imageUrl, long sizeBytes) {
        public CraftWorkCard(CraftWork work) {
            this(work.id, work.clientId, work.kind, work.title, work.createdAt,
                    work.schemaVersion == null ? 1 : work.schemaVersion,
                    "/api/craft-works/" + work.id + "/image",
                    work.sizeBytes == null ? 0L : work.sizeBytes);
        }
    }

    public record CraftWorkPage(List<CraftWorkCard> items, Long totalCount) {}

    public record CraftWorkUpload(CraftWorkCard work, boolean created) {}

    @TableName("member_preferences")
    public static class MemberPreferencesRow {
        @TableId public Long memberId;
        public String themeMode;
        public String accentColor;
        public Boolean assistantEnabled;
        public String responseStyle;
    }

    public record Appearance(String themeMode, String accentColor) {}

    public record Assistant(boolean enabled, String responseStyle) {}

    public record Preferences(Appearance appearance, Assistant assistant) {}

    @TableName("member_personality")
    public static class MemberPersonalityRow {
        @TableId public Long memberId;
        public String quizVersion;
        public String choicesJson;
        public String scoresJson;
        public String primaryAxis;
        public String secondaryAxis;
        public String typeCode;
        public String title;
        public String description;
        public String completedAt;
    }

    public record PersonalityOption(String id, String text) {}

    public record PersonalityQuestion(String id, String text, List<PersonalityOption> options) {}

    public record PersonalityQuiz(String quizVersion, List<PersonalityQuestion> questions) {}

    public record PersonalityAnswer(String questionId, String optionId) {}

    public record PersonalityAnswers(String quizVersion, List<PersonalityAnswer> answers) {}

    public record PersonalityResult(
            String quizVersion,
            String typeCode,
            String title,
            String description,
            String completedAt,
            String primaryAxis,
            String secondaryAxis,
            List<Integer> scores,
            List<Integer> choices) {}

    // 统一接口响应外壳，成功返回 ok，失败返回 error
    public record Envelope<T>(int code, String message, T data) {
        // 成功
        public static <T> Envelope<T> ok(T data) { return new Envelope<>(0, "成功", data); }
        // 失败
        public static Envelope<Void> error(int code, String message) {
            return new Envelope<>(code, message, null);
        }
    }
}
