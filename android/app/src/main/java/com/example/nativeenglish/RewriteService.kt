package com.example.nativeenglish

import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class RewriteService(private val config: ConfigurationStore) {
    suspend fun rewrite(
        transcript: String, history: List<ChatTurn> = emptyList(), tone: String = "日常口语",
        profile: LearnerProfile = LearnerProfile(), capsules: List<ScenarioCapsule> = emptyList(),
        rehearsal: RehearsalUpdate? = null
    ): RewriteResponse {
        config.validationError()?.let { error(it) }
        if (config.mode == ModelMode.MOCK) return mock(transcript, rehearsal)
        return if (config.mode == ModelMode.BACKEND) backend(transcript, history, tone, profile, capsules, rehearsal)
        else direct(transcript, history, tone, profile, rehearsal)
    }

    suspend fun scheduleReview(capsule: ScenarioCapsule, rating: Int): ReviewState {
        if (config.mode != ModelMode.BACKEND) return fallbackReview(capsule.review, rating)
        val base = config.baseUrl.trimEnd('/')
        val body = JSONObject().put("rating", rating).put("reviewCount", capsule.review.reviewCount)
            .put("cardJson", capsule.review.cardJson)
        return runCatching {
            val endpoint = if (base.endsWith("/v1")) "$base/review/schedule" else "$base/v1/review/schedule"
            val json = post(endpoint, body, null)
            ReviewState(json.getString("due"), capsule.review.reviewCount + 1, rating, json.optJSONObject("cardJson"))
        }.getOrElse { fallbackReview(capsule.review, rating) }
    }

    private fun fallbackReview(review: ReviewState, rating: Int): ReviewState {
        val days = listOf(1L, 2L, 4L, 7L)[rating.coerceIn(1, 4) - 1] * (1L shl review.reviewCount.coerceIn(0, 4))
        return ReviewState(java.time.Instant.now().plusSeconds(days * 86_400).toString(), review.reviewCount + 1, rating, review.cardJson)
    }

    private suspend fun mock(source: String, rehearsal: RehearsalUpdate?): RewriteResponse {
        delay(450)
        if (rehearsal?.active == true) {
            val isSetup = listOf("开始五轮", "开始小剧场", "SCENE_START", "生成迁移任务").any(source::contains)
            val userEnded = "SCENE_END" in source
            val passed = if (isSetup || userEnded) null else Regex("[A-Za-z]+").findAll(source).count() >= 4
            val nextTurn = if (passed == true) rehearsal.turn + 1 else rehearsal.turn
            val lower = source.lowercase()
            val commanding = listOf("you must", "stop now", "have to stop").any(lower::contains)
            val supportive = listOf("worried", "care about", "together", "help you", "consider").any(lower::contains)
            val formIssue = "i very worry" in lower || "i am worried about your health" in lower
            val polishedSource = when {
                "i very worry" in lower -> "Dad, I'm really worried about your health."
                "i am worried about your health" in lower -> "Dad, I'm really worried about your health."
                else -> source
            }
            val priorState = rehearsal.sceneState ?: SceneStateSnapshot(stance = rehearsal.sceneDefinition?.initialStance ?: "暂不接受")
            val progress = if (isSetup || passed == false) priorState.goalProgress else (priorState.goalProgress + if (supportive) 30 else 12).coerceAtMost(100)
            val maxTurns = rehearsal.sceneDefinition?.maxTurns ?: 8
            val status = if (userEnded) "userEnded" else if (nextTurn >= 5 && progress >= 75) "achieved" else if (nextTurn >= maxTurns) "softLimit" else "continuing"
            val completed = userEnded || (passed == true && (rehearsal.stage in setOf("recall", "transfer") || status == "achieved"))
            val variations = listOf("对方先不接受", "对方追问原因", "对方误解了你的意思", "对方提出新的条件", "对方要求一个可执行的下一步")
            val variation = if (rehearsal.stage == "recall") null else variations[(nextTurn - 1).coerceIn(0, 4)]
            val roleReply = when {
                isSetup -> "You said you wanted to talk about my smoking. What's on your mind?"
                rehearsal.stage == "recall" || userEnded -> null
                commanding -> "I know you mean well, but don't tell me what I have to do."
                status == "achieved" -> "All right. I can't promise it'll be easy, but I'll talk to a doctor and make a plan."
                nextTurn <= 1 -> "I know you’re worried, but quitting isn't as easy as you think."
                supportive -> "What kind of help do you think would actually make a difference?"
                else -> "Do you mean you want me to stop immediately?"
            }
            val feedback = if (isSetup || userEnded) null else CoachTurnFeedback(
                original = source,
                improved = if (commanding || passed == false) "Dad, I'm really worried about your health. Would you consider quitting smoking?" else polishedSource,
                category = if (commanding) "语气" else if (passed == false) "表达完整性" else if (formIssue) "自然度与搭配" else "自然度",
                explanationChinese = if (commanding) "用 Would you consider…? 给对方回应空间，减少命令感。" else if (passed == false) "先用完整英文保留核心意图。" else if (formIssue) "口语里更常用 I'm worried；加 really 自然强化关心，health 是名词，healthy 是形容词。" else "这轮表达清楚，继续根据对方回应推进。",
                priority = if (commanding || passed == false || formIssue) "high" else "normal"
            )
            val isKey = !isSetup && !userEnded && (commanding || passed == false || nextTurn in setOf(1, 2))
            val previousTurns = rehearsal.pathContext?.recentTurns.orEmpty()
            val previousLearnerLine = previousTurns.lastOrNull { it.startsWith("Learner: ") }?.removePrefix("Learner: ")
            val evidenceLine = if (userEnded) previousLearnerLine ?: "尚无有效用户回答" else polishedSource
            val state = SceneStateSnapshot(
                emotion = if (commanding) "防御" else if (supportive) "愿意继续谈" else priorState.emotion,
                stance = if (commanding) "更抗拒" else if (progress >= 45) "开始考虑" else priorState.stance,
                goalProgress = progress, unresolvedConflict = if (progress < 75) "如何把关心转化为可执行的戒烟计划" else "",
                turn = nextTurn, status = status
            )
            val nextTask = if (completed) NextLearningTask(if (isKey) "branchReplay" else "singleVariableTransfer", if (isKey) "回到关键节点，换一种表达重新回答。" else "只改变一个外部条件，再完成相同沟通目标。", "检验表达是否能在变化中独立调用。", rehearsal.parentNodeId) else null
            val debriefReport = if (completed) DebriefReport(
                if (status == "achieved") "形成下一步" else if (status == "userEnded") "用户主动结束" else "暂未解决",
                if (status == "achieved") "连续回应变化后形成了可执行下一步。" else if (status == "userEnded") "用户选择在当前节点结束，复盘只引用已发生的对话。" else "达到八轮软上限，核心分歧仍未解决。",
                listOf("持续回应对方的新信息", "保持关心而非指责"), evidenceLine, rehearsal.parentNodeId,
                feedback?.category ?: "保持连续回应", feedback?.improved ?: evidenceLine,
                feedback?.explanationChinese ?: "继续用具体、可协商的下一步推动沟通。", rehearsal.parentNodeId,
                nextTask, previousTurns + if (userEnded) emptyList() else listOf("Learner: $source", "Role: ${roleReply.orEmpty()}")
            ) else null
            val newTurns = if (isSetup || userEnded) emptyList() else listOf("Learner: $source", "Role: ${roleReply.orEmpty()}")
            val pathContext = PathContext(rehearsal.pathContext?.summary ?: "围绕“${rehearsal.sceneDefinition?.userGoal ?: rehearsal.goal}”进行真实沟通彩排。",
                rehearsal.pathContext?.establishedFacts ?: listOfNotNull(rehearsal.sceneDefinition?.background), rehearsal.pathContext?.revealedFacts.orEmpty(), rehearsal.pathContext?.userCommitments.orEmpty(),
                if (status == "achieved") listOf("愿意讨论下一步") else rehearsal.pathContext?.roleCommitments.orEmpty(),
                if (status == "continuing") listOf("如何形成可执行下一步") else emptyList(),
                (previousTurns + newTurns).takeLast(10),
                rehearsal.pathContext?.immutableConstraints ?: listOfNotNull(rehearsal.sceneDefinition?.relationship, rehearsal.sceneDefinition?.roleGoal))
            val update = rehearsal.copy(active=!completed, aiTurn=roleReply,
                debrief=if(isSetup) null else if(passed==true) "核心意图和语气可用。" else "请用一句完整英文再表达一次。",
                turn=nextTurn,passed=passed,completed=completed,variation=variation,sceneState=state,coachFeedback=feedback,
                branchSignal=BranchSignal(isKey,if(isKey)"这一选择明显改变了角色态度，适合从这里尝试另一种回应。" else "",if(isKey)listOf("先表达担心","提出一起寻找帮助") else emptyList()),
                endingDecision=EndingDecision(status,if(status=="achieved")"沟通目标已形成可执行承诺" else if(status=="userEnded")"用户主动结束，已按真实回合生成复盘" else if(status=="softLimit")"达到八轮软上限，可继续或结束复盘" else "冲突仍可继续推进",false),
                pathContext=pathContext,debriefReport=debriefReport,nextTask=nextTask)
            return RewriteResponse(CoachIntent.practice,
                if(isSetup) "我会根据你的回答自然追问、拒绝或改变条件。先直接回应对方，至少五个有效回合后再集中复盘。" else if(passed==true) "你表达了核心意图，而且语气可以用于这个场景。" else "目前还不能确认你能独立表达。请用一句完整英文保留核心意图，再试一次。",
                source,null,null,emptyList(),emptyList(),emptyList(),false,
                if(completed) listOf("练习迁移") else listOf("继续回应"),2,.98,rehearsalUpdate=update,
                skillTrace=listOf(SkillTrace("assess-learner-performance","local-mock","applied")),
                metrics=ResponseMetrics(0,450,"mock",null,null),warnings=listOf("这是 Mock 返回，仅验证学习链路。"))
        }
        val scenario = listOf("怎么", "如何", "劝", "拒绝", "老板", "客户", "问路", "路线", "地图", "politeness").any(source::contains)
        val smoking = scenario && listOf("烟", "smok").any { source.contains(it, true) }
        val natural = if (smoking) "Dad, I’m really worried about your health. Would you consider quitting smoking?"
        else if (scenario) "I understand your concern, and I’d like to find an option that works for both of us."
        else "I might be a little late tomorrow, so please go ahead without me."
        val expressions = if(smoking) listOf(natural,"Dad, I care about you a lot. Would you be open to getting some help to quit?","Dad, please stop smoking. I’m seriously worried about your health.") else listOf(natural)
        val proposal = if (scenario) CapsuleProposal(if(smoking)"温和劝爸爸戒烟" else "兼顾双方的沟通", if(smoking)"用关心开场，并根据需要选择温和或坚定的戒烟请求。" else "先认可对方，再提出共同寻找方案。", "真实沟通", if(smoking)"成年子女与父亲" else "根据用户描述", if(smoking)"温和劝说并保持尊重" else "得体表达诉求", expressions, if(smoking) listOf("Would you consider…? 表示温和请求","quit smoking 是戒烟；smoke less 是少抽","be open to… 给对方回应空间") else listOf("I understand your concern", "works for both of us"), if(smoking)"关心 → 明确顾虑 → 可商量的请求" else "认可 → 诉求 → 共同方案", listOf("沟通", "协商"), true) else null
        val points=if(smoking)listOf(NaturalnessPoint("Would you consider…?","把命令改成可商量的请求。"),NaturalnessPoint("quit smoking vs smoke less","quit smoking 是戒烟；smoke less 只是少抽。"),NaturalnessPoint("I’m worried about your health","先说明关心的原因，让请求不像指责。"))else listOf(NaturalnessPoint("works for both of us", "强调共同解决问题，比单方面要求更得体。"))
        val recommended=if(smoking)listOf(RecommendedExpression(expressions[0],"先关心再请求","温和推荐","Would you consider…? 给对方回应空间。"),RecommendedExpression(expressions[1],"强调支持","更温暖、协作","be open to… 把重点从责备转为支持。"),RecommendedExpression(expressions[2],"明确要求停止","更直接、坚定","please stop 是清楚的直接请求。"))else listOf(RecommendedExpression(natural,"推荐表达","自然、得体","保留原意并照顾关系。"))
        return RewriteResponse(if (scenario) CoachIntent.scenario else CoachIntent.express, if (smoking) "最推荐先用“I’m worried about your health”表达关心，再用“Would you consider…?”提出请求。下面三个版本分别适合温和、协作和坚定的语气。" else if (scenario) "这个场景需要兼顾表达内容和双方关系，可以先认可对方，再提出诉求。" else "可以这样自然地表达：", source,
            natural, expressions.getOrNull(1) ?: "Could we look at another option together?", points,
            listOf(natural), listOf(SpokenSegment("en-US", natural)), false,
            listOf("开始实战演练", "保存为场景胶囊"), 2, .93,
            ScenarioFrame("表达诉求", "根据用户描述", "spoken", "自然", if (scenario) "medium" else "low"),
            recommended,
            listOf(LearningPoint("沟通顺序", "先认可，再提出诉求。", natural)), null, proposal,
            listOf(SkillTrace("mock-skill-runtime", "local", "applied")), ResponseMetrics(0, 450, "mock", null, null), listOf("这是 Mock 返回。"),
            if(Regex("[A-Za-z]").containsMatchIn(source)) RequestExpression(source,"你本轮提出的问题","这是向英语教练提问时更清楚的说法。") else null,
            listOf(KeyPhrase(if(smoking)"Would you consider…?" else "works for both of us",if(smoking)"你是否愿意考虑……？" else "对双方都合适","适合口语中直接复用。")),
            listOf(ExampleSentence(natural,if(smoking)"爸爸，我真的很担心你的健康。你愿意考虑戒烟吗？" else "我理解你的顾虑，也想找一个对双方都合适的方案。",if(smoking)"Would you consider…?" else "works for both of us")),
            SceneContinuity("sameScene","用户仍在当前沟通任务中。"))
    }

    private fun backend(transcript: String, history: List<ChatTurn>, tone: String, profile: LearnerProfile, capsules: List<ScenarioCapsule>, rehearsal: RehearsalUpdate?): RewriteResponse {
        val body = JSONObject().put("text", transcript).put("inputMode", "text").put("tone", tone)
            .put("history", JSONArray(history.map { JSONObject().put("role", it.role).put("content", it.content) }))
            .put("learnerProfile", JSONObject().put("level", profile.level).put("englishVariant", profile.englishVariant).put("explanationLanguage", profile.explanationLanguage))
            .put("relevantCapsules", JSONArray(capsules.take(5).map { JSONObject().put("id", it.id).put("title", it.title).put("summary", it.summary).put("expressions", JSONArray(it.expressions)) }))
        rehearsal?.let { body.put("rehearsalState", rehearsalJson(it)) }
        val base = config.baseUrl.trimEnd('/')
        val endpoint = if (base.endsWith("/v1")) "$base/coach" else "$base/v1/coach"
        return RewriteResponse.fromJson(post(endpoint, body, null))
    }

    private fun direct(transcript: String, history: List<ChatTurn>, tone: String, profile: LearnerProfile, rehearsal: RehearsalUpdate?): RewriteResponse {
        val context = history.takeLast(8).joinToString("\n") { "${it.role}: ${it.content}" }.ifBlank { "(none)" }
        val prompt = """
You are a Chinese-first situational spoken-English coach. The user may mix Chinese and English.
Infer express, polish, teach, clarify, scenario, practice, or review without asking for a mode.
Preserve facts, names, numbers, negation and commitment. Adapt register to relationship and scene.
Use Chinese for concise coaching and English for expressions. Do not claim pronunciation evidence from text.
Return JSON matching contractVersion 2 with every field: contractVersion, intent, routeConfidence,
coachReplyChinese, originalText, naturalEnglish, alternative, naturalnessPoints, examples, spokenSegments,
needsClarification, suggestedActions, scenarioFrame, recommendedExpressions, learningPoints,
rehearsalUpdate, capsuleProposal, skillTrace, metrics, warnings, requestExpression, keyPhrases, exampleSentences, sceneContinuity.
Separate the learner's own question wording in requestExpression from the requested answer in recommendedExpressions.
Until the user explicitly starts a new conversation, keep sceneContinuity within sameScene, progression, or branch; slow speech/map help are progression and agree/refuse hypotheticals are branch.
During an active learning state, rehearsalUpdate also returns turn, passed (null for an AI setup command),
completed, variation, referenceExpression, mode, sceneDefinition, sceneState, coachFeedback, branchSignal,
endingDecision, parentNodeId, and branchId. Put only the in-character response in aiTurn; never mix teaching
into the role reply. Judge only observable learner performance; viewing, copying,
time spent, and self-rating never count. Give at most one highest-priority correction.
Profile: ${profile.level}, ${profile.englishVariant}. Tone: $tone. Context: $context.
Active learning state: ${rehearsal?.let { rehearsalJson(it).toString() } ?: "none"}
Input: $transcript
""".trimIndent()
        val body = JSONObject().put("model", config.model).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
            .put("temperature", 0.2).put("response_format", JSONObject().put("type", "json_object"))
        val base = config.baseUrl.trimEnd('/')
        val endpoint = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val outer = try {
            post(endpoint, body, config.loadApiKey())
        } catch (failure: IllegalStateException) {
            if (!failure.message.orEmpty().contains("HTTP 400")) throw failure
            body.remove("response_format")
            post(endpoint, body, config.loadApiKey())
        }
        val content = outer.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        return RewriteResponse.fromJson(JSONObject(extractJson(content)))
    }

    private fun post(endpoint: String, body: JSONObject, apiKey: String?): JSONObject {
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        connection.requestMethod = "POST"; connection.connectTimeout = 15_000; connection.readTimeout = 60_000
        connection.doOutput = true; connection.setRequestProperty("Content-Type", "application/json")
        if (!apiKey.isNullOrBlank()) connection.setRequestProperty("Authorization", "Bearer $apiKey")
        connection.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = connection.responseCode
        val text = (if (code in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        connection.disconnect()
        if (code !in 200..299) error("模型服务错误 HTTP $code：${text.take(500)}")
        return JSONObject(text)
    }

    private fun extractJson(text: String): String {
        val start = text.indexOf('{'); val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) error("模型返回格式无法解析。")
        return text.substring(start, end + 1)
    }

    private fun rehearsalJson(it: RehearsalUpdate) = JSONObject().put("active", it.active).put("stage", it.stage)
        .put("role", it.role).put("goal", it.goal).put("turn", it.turn).put("mode", it.mode.name)
        .put("variation", it.variation).put("referenceExpression", it.referenceExpression)
        .put("sceneDefinition", it.sceneDefinition?.toJson()).put("sceneState", it.sceneState?.toJson())
        .put("parentNodeId", it.parentNodeId).put("branchId", it.branchId).put("pathContext", it.pathContext?.toJson())
        .put("debriefReport", it.debriefReport?.toJson()).put("branchComparison", it.branchComparison?.toJson())
        .put("nextTask", it.nextTask?.toJson())
}
