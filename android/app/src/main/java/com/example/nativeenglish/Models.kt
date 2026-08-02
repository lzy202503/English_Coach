package com.example.nativeenglish

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.UUID

enum class CoachIntent { express, polish, teach, clarify, scenario, practice, review }
enum class ModelMode(val title: String) { MOCK("Mock"), DIRECT("开发直连"), BACKEND("Skill 后端") }

data class ChatTurn(val role: String, val content: String)
data class NaturalnessPoint(val part: String, val explanationChinese: String)
data class SpokenSegment(val language: String, val text: String)
data class RecommendedExpression(val english: String, val chinese: String, val register: String, val rationaleChinese: String)
data class LearningPoint(val title: String, val explanationChinese: String, val example: String)
data class ScenarioFrame(val goal: String, val relationship: String, val channel: String, val tone: String, val risk: String)
data class RehearsalUpdate(
    val active: Boolean, val stage: String, val role: String, val goal: String,
    val aiTurn: String?, val debrief: String?, val turn: Int = 0,
    val passed: Boolean? = null, val completed: Boolean = false,
    val variation: String? = null, val referenceExpression: String? = null
)
data class SkillTrace(val name: String, val version: String, val status: String)
data class ResponseMetrics(val providerMs: Long, val totalMs: Long, val model: String, val inputTokens: Int?, val outputTokens: Int?)
data class CapsuleProposal(
    val title: String, val summary: String, val category: String, val relationship: String,
    val goal: String, val expressions: List<String>, val learningPoints: List<String>,
    val strategy: String, val tags: List<String>, val requiresConfirmation: Boolean
)

data class RewriteResponse(
    val intent: CoachIntent, val coachReplyChinese: String, val originalText: String,
    val naturalEnglish: String?, val alternative: String?, val naturalnessPoints: List<NaturalnessPoint>,
    val examples: List<String>, val spokenSegments: List<SpokenSegment>,
    val needsClarification: Boolean, val suggestedActions: List<String>,
    val contractVersion: Int = 1, val routeConfidence: Double = 1.0,
    val scenarioFrame: ScenarioFrame? = null, val recommendedExpressions: List<RecommendedExpression> = emptyList(),
    val learningPoints: List<LearningPoint> = emptyList(), val rehearsalUpdate: RehearsalUpdate? = null,
    val capsuleProposal: CapsuleProposal? = null, val skillTrace: List<SkillTrace> = emptyList(),
    val metrics: ResponseMetrics? = null, val warnings: List<String> = emptyList()
) {
    companion object {
        fun fromJson(json: JSONObject): RewriteResponse {
            val intentName = json.optString("intent", "express")
            val scenario = json.optJSONObject("scenarioFrame")?.let {
                ScenarioFrame(it.optString("goal"), it.optString("relationship"), it.optString("channel"), it.optString("tone"), it.optString("risk"))
            }
            val rehearsal = json.optJSONObject("rehearsalUpdate")?.let {
                RehearsalUpdate(it.optBoolean("active"), it.optString("stage"), it.optString("role"), it.optString("goal"), it.optNullable("aiTurn"), it.optNullable("debrief"),
                    it.optInt("turn"), if (it.has("passed") && !it.isNull("passed")) it.optBoolean("passed") else null,
                    it.optBoolean("completed"), it.optNullable("variation"), it.optNullable("referenceExpression"))
            }
            val proposal = json.optJSONObject("capsuleProposal")?.let {
                CapsuleProposal(it.optString("title"), it.optString("summary"), it.optString("category"),
                    it.optString("relationship"), it.optString("goal"), it.optJSONArray("expressions").strings(),
                    it.optJSONArray("learningPoints").strings(), it.optString("strategy"), it.optJSONArray("tags").strings(),
                    it.optBoolean("requiresConfirmation", true))
            }
            val metrics = json.optJSONObject("metrics")?.let {
                ResponseMetrics(it.optLong("providerMs"), it.optLong("totalMs"), it.optString("model"), it.optIntOrNull("inputTokens"), it.optIntOrNull("outputTokens"))
            }
            return RewriteResponse(
                runCatching { CoachIntent.valueOf(intentName) }.getOrDefault(CoachIntent.express),
                json.optString("coachReplyChinese"), json.optString("originalText"),
                json.optNullable("naturalEnglish"), json.optNullable("alternative"),
                json.optJSONArray("naturalnessPoints").objects().map { NaturalnessPoint(it.optString("part"), it.optString("explanationChinese")) },
                json.optJSONArray("examples").strings(),
                json.optJSONArray("spokenSegments").objects().map { SpokenSegment(it.optString("language", "en-US"), it.optString("text")) },
                json.optBoolean("needsClarification"), json.optJSONArray("suggestedActions").strings(),
                json.optInt("contractVersion", 1), json.optDouble("routeConfidence", 1.0), scenario,
                json.optJSONArray("recommendedExpressions").objects().map { RecommendedExpression(it.optString("english"), it.optString("chinese"), it.optString("register"), it.optString("rationaleChinese")) },
                json.optJSONArray("learningPoints").objects().map { LearningPoint(it.optString("title"), it.optString("explanationChinese"), it.optString("example")) },
                rehearsal, proposal,
                json.optJSONArray("skillTrace").objects().map { SkillTrace(it.optString("name"), it.optString("version"), it.optString("status")) },
                metrics, json.optJSONArray("warnings").strings()
            )
        }
    }
}

data class ConversationMessage(val id: String = UUID.randomUUID().toString(), val user: Boolean, val text: String, val response: RewriteResponse? = null, val failed: Boolean = false)

data class LearnerProfile(
    val level: String = "A2-B1", val englishVariant: String = "美式英语",
    val explanationLanguage: String = "中文为主", val dailyGoal: Int = 5
)

data class ReviewState(
    val due: String = Instant.now().toString(), val reviewCount: Int = 0,
    val lastRating: Int? = null, val cardJson: JSONObject? = null
)

enum class CapabilityStage(val label: String, val nextAction: String) {
    captured("已捕获", "主动回忆一句"),
    recalled("能回忆", "三轮变式应答"),
    responded("能应对", "单变量迁移"),
    transferred("能迁移", "记录真实使用"),
    usedInRealLife("已实用", "巩固薄弱点");

    companion object {
        fun parse(value: String?) = entries.firstOrNull { it.name == value } ?: captured
    }
}

data class LearningEvidence(
    val id: String = UUID.randomUUID().toString(), val activity: String, val passed: Boolean,
    val summary: String, val createdAt: String = Instant.now().toString(), val variation: String? = null
) {
    fun toJson() = JSONObject().put("id", id).put("activity", activity).put("passed", passed)
        .put("summary", summary).put("createdAt", createdAt).put("variation", variation)

    companion object {
        fun fromJson(j: JSONObject) = LearningEvidence(
            j.optString("id", UUID.randomUUID().toString()), j.optString("activity"),
            j.optBoolean("passed"), j.optString("summary"),
            j.optString("createdAt", Instant.now().toString()), j.optNullable("variation")
        )
    }
}

data class ScenarioCapsule(
    val id: String = UUID.randomUUID().toString(), val title: String, val summary: String,
    val category: String, val relationship: String, val goal: String, val expressions: List<String>,
    val learningPoints: List<String>, val strategy: String, val tags: List<String>,
    val sourceText: String, val createdAt: String = Instant.now().toString(),
    val updatedAt: String = Instant.now().toString(), val mastery: Int = 0,
    val rehearsalCount: Int = 0, val review: ReviewState = ReviewState(),
    val capabilityStage: CapabilityStage = CapabilityStage.captured,
    val evidence: List<LearningEvidence> = emptyList(), val successfulRehearsalTurns: Int = 0
) {
    val nextAction: String get() = capabilityStage.nextAction

    fun toJson() = JSONObject().put("id", id).put("title", title).put("summary", summary)
        .put("category", category).put("relationship", relationship).put("goal", goal)
        .put("expressions", JSONArray(expressions)).put("learningPoints", JSONArray(learningPoints))
        .put("strategy", strategy).put("tags", JSONArray(tags)).put("sourceText", sourceText)
        .put("createdAt", createdAt).put("updatedAt", updatedAt).put("mastery", mastery)
        .put("rehearsalCount", rehearsalCount).put("capabilityStage", capabilityStage.name)
        .put("successfulRehearsalTurns", successfulRehearsalTurns)
        .put("evidence", JSONArray(evidence.map(LearningEvidence::toJson)))
        .put("review", JSONObject().put("due", review.due)
            .put("reviewCount", review.reviewCount).put("lastRating", review.lastRating).put("cardJson", review.cardJson))

    companion object {
        fun fromJson(j: JSONObject): ScenarioCapsule {
            val r = j.optJSONObject("review") ?: JSONObject()
            return ScenarioCapsule(j.getString("id"), j.optString("title"), j.optString("summary"),
                j.optString("category"), j.optString("relationship"), j.optString("goal"),
                j.optJSONArray("expressions").strings(), j.optJSONArray("learningPoints").strings(),
                j.optString("strategy"), j.optJSONArray("tags").strings(), j.optString("sourceText"),
                j.optString("createdAt", Instant.now().toString()), j.optString("updatedAt", Instant.now().toString()),
                j.optInt("mastery"), j.optInt("rehearsalCount"), ReviewState(r.optString("due", Instant.now().toString()),
                    r.optInt("reviewCount"), r.optIntOrNull("lastRating"), r.optJSONObject("cardJson")),
                CapabilityStage.parse(j.optString("capabilityStage")),
                j.optJSONArray("evidence").objects().map(LearningEvidence::fromJson),
                j.optInt("successfulRehearsalTurns"))
        }
    }
}

data class TestCase(
    val caseId: String, val category: String, val title: String, val priority: String,
    val inputMode: String, val input: String, val context: String, val expectedIntent: String,
    val expectedBehavior: String, val referenceEnglish: String, val expectedExplanation: String,
    val shouldClarify: Boolean, val environment: String, val network: String,
    val hardFailureIf: String, val tags: String
) {
    val automatic get() = inputMode == "键盘文本" && input.isNotBlank()
    companion object {
        fun fromJson(j: JSONObject) = TestCase(j.getString("caseId"), j.getString("category"), j.getString("title"),
            j.getString("priority"), j.getString("inputMode"), j.getString("input"), j.getString("context"),
            j.getString("expectedIntent"), j.getString("expectedBehavior"), j.getString("referenceEnglish"),
            j.getString("expectedExplanation"), j.getBoolean("shouldClarify"), j.getString("environment"),
            j.getString("network"), j.getString("hardFailureIf"), j.getString("tags"))
    }
}

internal fun JSONObject.optNullable(key: String): String? = if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }
internal fun JSONObject.optIntOrNull(key: String): Int? = if (isNull(key) || !has(key)) null else optInt(key)
internal fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }
internal fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
