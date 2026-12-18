package com.yingjian.api.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yingjian.api.mapper.PersonalityMapper;
import com.yingjian.api.model.Models.MemberPersonalityRow;
import com.yingjian.api.model.Models.PersonalityAnswer;
import com.yingjian.api.model.Models.PersonalityAnswers;
import com.yingjian.api.model.Models.PersonalityOption;
import com.yingjian.api.model.Models.PersonalityQuestion;
import com.yingjian.api.model.Models.PersonalityQuiz;
import com.yingjian.api.model.Models.PersonalityResult;
import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PersonalityService {
    public static final String QUIZ_VERSION = "ich-interest-v1";
    private static final TypeReference<List<Integer>> INT_LIST = new TypeReference<>() {};

    private enum Axis {
        CRAFT("传统技艺", "偏爱手作工序、材质肌理与器物成形的过程，适合近距离体验工坊与匠艺。"),
        ART("民间美术", "偏爱色彩构图、纹样造型与视觉细节，适合欣赏年画、剪纸、刺绣与皮影。"),
        OPERA("戏曲曲艺", "偏爱唱念做打、故事张力与舞台身段，适合走进戏台感受地方声腔与表演。"),
        MUSIC("传统音乐", "偏爱旋律余韵、乐器音色与聆听氛围，适合细品古琴、丝竹与传统民歌。"),
        CUSTOMS("民俗节庆", "偏爱节令氛围、人群互动与生活仪式感，适合在庙会、灯会与风俗中体味非遗。"),
        GAMES("传统体育与游艺", "偏爱动手参与、竞技节奏与互动趣味，适合体验投壶、龙舟、武术等传统游艺。");

        final String label;
        final String summary;
        Axis(String label, String summary) {
            this.label = label;
            this.summary = summary;
        }
    }

    private record OptionDef(String id, String text, Axis axis) {}
    private record QuestionDef(String id, String text, List<OptionDef> options) {}

    // 与 Android 端 InterestQuiz.java 保持完全一致的 6 题与计分规则。
    private static final List<QuestionDef> QUESTIONS = List.of(
            new QuestionDef("q1", "周末走进一座非遗综合展馆，进门就是分流口，你最先被哪边吸引？", List.of(
                    new OptionDef("a", "现场工坊：看匠人揉泥拉坯、选木开榫，一锤一凿把器物做出来", Axis.CRAFT),
                    new OptionDef("b", "年画与刺绣墙：满墙的刻版年画、剪纸窗花、皮影人物纹样", Axis.ART),
                    new OptionDef("c", "小戏台前：正有人勾脸开嗓，说书人一拍醒木", Axis.OPERA))),
            new QuestionDef("q2", "旅行到一座古镇，拿出半天自由活动，你更想怎么过？", List.of(
                    new OptionDef("a", "找家老茶馆，听一段古琴、丝竹，或当地方言山歌", Axis.MUSIC),
                    new OptionDef("b", "正好赶上庙会巡游、灯会或一场节庆表演，跟着人群走", Axis.CUSTOMS),
                    new OptionDef("c", "去广场上投壶、抖空竹，或看一场龙舟、武术表演", Axis.GAMES))),
            new QuestionDef("q3", "朋友约你报一门非遗体验课，名额只剩三个，你会挑？", List.of(
                    new OptionDef("a", "画一张年画、刻一版皮影，或做一幅扎染纹样", Axis.ART),
                    new OptionDef("b", "学几句唱腔、练一段水袖身段，或打一段快板", Axis.OPERA),
                    new OptionDef("c", "摸一摸古琴、竹笛，先学着听出曲牌和韵味", Axis.MUSIC))),
            new QuestionDef("q4", "你在规划两天一夜的文化小旅行，最想把行程定成？", List.of(
                    new OptionDef("a", "追着当地一个节令或庙会走，看祭典、逛灯会", Axis.CUSTOMS),
                    new OptionDef("b", "看龙舟赛、赛马或陀螺竞技，自己也想下场试试", Axis.GAMES),
                    new OptionDef("c", "住进手工作坊村，跟着匠人从头做一件完整器物", Axis.CRAFT))),
            new QuestionDef("q5", "逛文创市集，哪个摊位最让你挪不动脚？", List.of(
                    new OptionDef("a", "戏曲周边、说书摊，或看摊主来一段现场表演", Axis.OPERA),
                    new OptionDef("b", "乐器摊前试弹试吹，听摊主即兴来一段", Axis.MUSIC),
                    new OptionDef("c", "花灯、面具、节令小吃和手作节庆饰品", Axis.CUSTOMS))),
            new QuestionDef("q6", "社区要办一个非遗文化角，让你牵头选一个主题，你选？", List.of(
                    new OptionDef("a", "办一场投壶、毽子、棋类或武术的小比赛", Axis.GAMES),
                    new OptionDef("b", "摆开木工、陶艺、竹编的工作台，让大家动手做", Axis.CRAFT),
                    new OptionDef("c", "做剪纸、年画、泥塑的作品展和现场创作", Axis.ART)))
    );

    private static final Axis[] AXES = Axis.values();
    private static final PersonalityQuiz PUBLIC_QUIZ = new PersonalityQuiz(
            QUIZ_VERSION,
            QUESTIONS.stream()
                    .map(q -> new PersonalityQuestion(
                            q.id(),
                            q.text(),
                            q.options().stream().map(o -> new PersonalityOption(o.id(), o.text())).toList()))
                    .toList());

    private final PersonalityMapper personalities;
    private final ObjectMapper json;

    public PersonalityService(PersonalityMapper personalities, ObjectMapper json) {
        this.personalities = personalities;
        this.json = json;
    }

    public PersonalityQuiz quiz() { return PUBLIC_QUIZ; }

    public PersonalityResult latest(long memberId) {
        MemberPersonalityRow row = personalities.selectById(memberId);
        if (row == null) return null;
        return new PersonalityResult(
                row.quizVersion,
                row.typeCode,
                row.title,
                row.description,
                row.completedAt,
                row.primaryAxis,
                row.secondaryAxis,
                parseInts(row.scoresJson),
                parseInts(row.choicesJson));
    }

    @Transactional
    public PersonalityResult submit(long memberId, PersonalityAnswers input) {
        if (input == null || input.quizVersion() == null || input.quizVersion().isBlank()) {
            throw badRequest("缺少题库版本 quizVersion");
        }
        if (!QUIZ_VERSION.equals(input.quizVersion().strip())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "题库版本已更新，请重新获取题目");
        }
        List<PersonalityAnswer> answers = input.answers();
        if (answers == null || answers.size() != QUESTIONS.size()) {
            throw badRequest("请完成全部 " + QUESTIONS.size() + " 道题目后再提交");
        }
        Map<String, String> byQuestion = new HashMap<>(QUESTIONS.size());
        for (PersonalityAnswer answer : answers) {
            if (answer == null || answer.questionId() == null || answer.optionId() == null
                    || answer.questionId().isBlank() || answer.optionId().isBlank()) {
                throw badRequest("答案缺少题目或选项编号");
            }
            if (byQuestion.putIfAbsent(answer.questionId(), answer.optionId()) != null) {
                throw badRequest("不能重复提交同一道题：" + answer.questionId());
            }
        }

        int[] choices = new int[QUESTIONS.size()];
        int[] scores = new int[AXES.length];
        int[] first = new int[AXES.length];
        Arrays.fill(first, QUESTIONS.size());

        for (int i = 0; i < QUESTIONS.size(); i++) {
            QuestionDef question = QUESTIONS.get(i);
            String chosenOptionId = byQuestion.get(question.id());
            if (chosenOptionId == null) {
                throw badRequest("缺少题目答案：" + question.id());
            }
            int optionIndex = -1;
            Axis chosenAxis = null;
            for (int j = 0; j < question.options().size(); j++) {
                OptionDef option = question.options().get(j);
                if (option.id().equals(chosenOptionId)) {
                    optionIndex = j;
                    chosenAxis = option.axis();
                    break;
                }
            }
            if (optionIndex < 0 || chosenAxis == null) {
                throw badRequest("题目 " + question.id() + " 的选项无效：" + chosenOptionId);
            }
            choices[i] = optionIndex;
            int axisIndex = chosenAxis.ordinal();
            scores[axisIndex]++;
            first[axisIndex] = Math.min(first[axisIndex], i);
        }

        int primaryIndex = best(scores, first, -1);
        int secondaryIndex = best(scores, first, primaryIndex);
        Axis primary = AXES[primaryIndex];
        Axis secondary = secondaryIndex < 0 ? null : AXES[secondaryIndex];

        String description = secondary == null
                ? "主倾向为" + primary.label + "。" + primary.summary
                : "主倾向为" + primary.label + "，次倾向为" + secondary.label + "。" + primary.summary;
        String completedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
        List<Integer> choiceList = Arrays.stream(choices).boxed().toList();
        List<Integer> scoreList = Arrays.stream(scores).boxed().toList();

        personalities.upsert(
                memberId,
                QUIZ_VERSION,
                toJson(choiceList),
                toJson(scoreList),
                primary.name(),
                secondary == null ? null : secondary.name(),
                primary.name(),
                primary.label,
                description,
                completedAt);

        return new PersonalityResult(
                QUIZ_VERSION,
                primary.name(),
                primary.label,
                description,
                completedAt,
                primary.name(),
                secondary == null ? null : secondary.name(),
                scoreList,
                choiceList);
    }

    private static int best(int[] scores, int[] first, int excluded) {
        int winner = -1;
        for (int axis = 0; axis < scores.length; axis++) {
            if (axis == excluded || scores[axis] == 0) continue;
            if (winner < 0 || scores[axis] > scores[winner]
                    || (scores[axis] == scores[winner] && first[axis] < first[winner])) {
                winner = axis;
            }
        }
        return winner;
    }

    private String toJson(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException failure) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "保存测评结果失败", failure);
        }
    }

    private List<Integer> parseInts(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        try {
            List<Integer> parsed = json.readValue(raw, INT_LIST);
            return parsed == null ? List.of() : parsed;
        } catch (IOException malformed) {
            return List.of();
        }
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
