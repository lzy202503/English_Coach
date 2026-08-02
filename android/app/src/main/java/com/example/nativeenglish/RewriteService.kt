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
        if (config.mode == ModelMode.MOCK) return mock(transcript)
        return if (config.mode == ModelMode.BACKEND) backend(transcript, history, tone, profile, capsules, rehearsal)
        else direct(transcript, history, tone, profile)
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

    private suspend fun mock(source: String): RewriteResponse {
        delay(450)
        val scenario = listOf("怎么", "如何", "劝", "拒绝", "老板", "客户").any(source::contains)
        val natural = if (scenario) "I understand your concern, and I’d like to find an option that works for both of us."
        else "I might be a little late tomorrow, so please go ahead without me."
        val proposal = if (scenario) CapsuleProposal("兼顾双方的沟通", "先认可对方，再提出共同寻找方案。", "真实沟通", "根据用户描述", "得体表达诉求", listOf(natural), listOf("I understand your concern", "works for both of us"), "认可 → 诉求 → 共同方案", listOf("沟通", "协商"), true) else null
        return RewriteResponse(if (scenario) CoachIntent.scenario else CoachIntent.express, if (scenario) "这个场景需要兼顾表达内容和双方关系，可以先认可对方，再提出诉求。" else "可以这样自然地表达：", source,
            natural, "Could we look at another option together?",
            listOf(NaturalnessPoint("works for both of us", "强调共同解决问题，比单方面要求更得体。")),
            listOf(natural), listOf(SpokenSegment("en-US", natural)), false,
            listOf("开始实战演练", "保存为场景胶囊"), 2, .93,
            ScenarioFrame("表达诉求", "根据用户描述", "spoken", "自然", if (scenario) "medium" else "low"),
            listOf(RecommendedExpression(natural, "推荐表达", "自然、得体", "保留原意并照顾关系。")),
            listOf(LearningPoint("沟通顺序", "先认可，再提出诉求。", natural)), null, proposal,
            listOf(SkillTrace("mock-skill-runtime", "local", "applied")), ResponseMetrics(0, 450, "mock", null, null), listOf("这是 Mock 返回。"))
    }

    private fun backend(transcript: String, history: List<ChatTurn>, tone: String, profile: LearnerProfile, capsules: List<ScenarioCapsule>, rehearsal: RehearsalUpdate?): RewriteResponse {
        val body = JSONObject().put("text", transcript).put("inputMode", "text").put("tone", tone)
            .put("history", JSONArray(history.map { JSONObject().put("role", it.role).put("content", it.content) }))
            .put("learnerProfile", JSONObject().put("level", profile.level).put("englishVariant", profile.englishVariant).put("explanationLanguage", profile.explanationLanguage))
            .put("relevantCapsules", JSONArray(capsules.take(5).map { JSONObject().put("id", it.id).put("title", it.title).put("summary", it.summary).put("expressions", JSONArray(it.expressions)) }))
        rehearsal?.let { body.put("rehearsalState", JSONObject().put("active", it.active).put("stage", it.stage).put("role", it.role).put("goal", it.goal)) }
        val base = config.baseUrl.trimEnd('/')
        val endpoint = if (base.endsWith("/v1")) "$base/coach" else "$base/v1/coach"
        return RewriteResponse.fromJson(post(endpoint, body, null))
    }

    private fun direct(transcript: String, history: List<ChatTurn>, tone: String, profile: LearnerProfile): RewriteResponse {
        val context = history.takeLast(8).joinToString("\n") { "${it.role}: ${it.content}" }.ifBlank { "(none)" }
        val prompt = """
You are a Chinese-first situational spoken-English coach. The user may mix Chinese and English.
Infer express, polish, teach, clarify, scenario, practice, or review without asking for a mode.
Preserve facts, names, numbers, negation and commitment. Adapt register to relationship and scene.
Use Chinese for concise coaching and English for expressions. Do not claim pronunciation evidence from text.
Return JSON matching contractVersion 2 with every field: contractVersion, intent, routeConfidence,
coachReplyChinese, originalText, naturalEnglish, alternative, naturalnessPoints, examples, spokenSegments,
needsClarification, suggestedActions, scenarioFrame, recommendedExpressions, learningPoints,
rehearsalUpdate, capsuleProposal, skillTrace, metrics, warnings.
Profile: ${profile.level}, ${profile.englishVariant}. Tone: $tone. Context: $context. Input: $transcript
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
}
