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
enum class RehearsalMode(val label: String, val subtitle: String) {
    immersion("沉浸演练", "不中断剧情，结束后集中复盘"),
    coached("教练陪练", "角色回应后给一条关键纠正");

    companion object { fun parse(value: String?) = entries.firstOrNull { it.name == value } ?: immersion }
}

data class SceneDefinition(
    val background: String = "", val roleName: String = "对话对象", val relationship: String = "",
    val userGoal: String = "", val roleGoal: String = "", val initialStance: String = "谨慎",
    val hiddenFacts: List<String> = emptyList(), val maxTurns: Int = 8
) {
    fun toJson() = JSONObject().put("background", background).put("roleName", roleName)
        .put("relationship", relationship).put("userGoal", userGoal).put("roleGoal", roleGoal)
        .put("initialStance", initialStance).put("hiddenFacts", JSONArray(hiddenFacts)).put("maxTurns", maxTurns)
    companion object { fun fromJson(j: JSONObject?) = if (j == null) SceneDefinition() else SceneDefinition(
        j.optString("background"), j.optString("roleName", "对话对象"), j.optString("relationship"),
        j.optString("userGoal"), j.optString("roleGoal"), j.optString("initialStance", "谨慎"),
        j.optJSONArray("hiddenFacts").strings(), j.optInt("maxTurns", 8)
    ) }
}

data class SceneStateSnapshot(
    val emotion: String = "平静", val stance: String = "谨慎", val goalProgress: Int = 0,
    val unresolvedConflict: String = "", val turn: Int = 0, val status: String = "continuing"
) {
    fun toJson() = JSONObject().put("emotion", emotion).put("stance", stance).put("goalProgress", goalProgress)
        .put("unresolvedConflict", unresolvedConflict).put("turn", turn).put("status", status)
    companion object { fun fromJson(j: JSONObject?) = if (j == null) SceneStateSnapshot() else SceneStateSnapshot(
        j.optString("emotion", "平静"), j.optString("stance", "谨慎"), j.optInt("goalProgress"),
        j.optString("unresolvedConflict"), j.optInt("turn"), j.optString("status", "continuing")
    ) }
}

data class CoachTurnFeedback(
    val original: String = "", val improved: String = "", val category: String = "",
    val explanationChinese: String = "", val priority: String = "normal"
) {
    fun toJson() = JSONObject().put("original", original).put("improved", improved).put("category", category)
        .put("explanationChinese", explanationChinese).put("priority", priority)
    companion object { fun fromJson(j: JSONObject?) = j?.let { CoachTurnFeedback(
        it.optString("original"), it.optString("improved"), it.optString("category"),
        it.optString("explanationChinese"), it.optString("priority", "normal")
    ) } }
}

data class BranchSignal(val isKey: Boolean = false, val reason: String = "", val suggestedAlternatives: List<String> = emptyList()) {
    fun toJson() = JSONObject().put("isKey", isKey).put("reason", reason).put("suggestedAlternatives", JSONArray(suggestedAlternatives))
    companion object { fun fromJson(j: JSONObject?) = if (j == null) BranchSignal() else BranchSignal(j.optBoolean("isKey"), j.optString("reason"), j.optJSONArray("suggestedAlternatives").strings()) }
}

data class EndingDecision(val status: String = "continuing", val reason: String = "", val canRecover: Boolean = false) {
    fun toJson() = JSONObject().put("status", status).put("reason", reason).put("canRecover", canRecover)
    companion object { fun fromJson(j: JSONObject?) = if (j == null) EndingDecision() else EndingDecision(j.optString("status", "continuing"), j.optString("reason"), j.optBoolean("canRecover")) }
}

data class PathContext(
    val summary: String = "", val establishedFacts: List<String> = emptyList(),
    val revealedFacts: List<String> = emptyList(), val userCommitments: List<String> = emptyList(),
    val roleCommitments: List<String> = emptyList(), val unresolvedIssues: List<String> = emptyList(),
    val recentTurns: List<String> = emptyList(), val immutableConstraints: List<String> = emptyList()
) {
    fun toJson() = JSONObject().put("summary", summary).put("establishedFacts", JSONArray(establishedFacts))
        .put("revealedFacts", JSONArray(revealedFacts)).put("userCommitments", JSONArray(userCommitments))
        .put("roleCommitments", JSONArray(roleCommitments)).put("unresolvedIssues", JSONArray(unresolvedIssues))
        .put("recentTurns", JSONArray(recentTurns)).put("immutableConstraints", JSONArray(immutableConstraints))
    companion object { fun fromJson(j: JSONObject?) = j?.let { PathContext(
        it.optString("summary"), it.optJSONArray("establishedFacts").strings(), it.optJSONArray("revealedFacts").strings(),
        it.optJSONArray("userCommitments").strings(), it.optJSONArray("roleCommitments").strings(),
        it.optJSONArray("unresolvedIssues").strings(), it.optJSONArray("recentTurns").strings(),
        it.optJSONArray("immutableConstraints").strings()
    ) } }
}

data class NextLearningTask(val type: String = "", val prompt: String = "", val reason: String = "", val sourceNodeId: String? = null) {
    fun toJson() = JSONObject().put("type", type).put("prompt", prompt).put("reason", reason).put("sourceNodeId", sourceNodeId)
    companion object { fun fromJson(j: JSONObject?) = j?.let { NextLearningTask(it.optString("type"), it.optString("prompt"), it.optString("reason"), it.optNullable("sourceNodeId")) } }
}

data class DebriefReport(
    val outcome: String = "", val outcomeReason: String = "", val whatWorked: List<String> = emptyList(),
    val bestLine: String = "", val bestLineNodeId: String? = null, val priorityCorrection: String = "",
    val improvedLine: String = "", val explanationChinese: String = "", val recommendedNodeId: String? = null,
    val nextTask: NextLearningTask? = null, val referenceDialogue: List<String> = emptyList()
) {
    fun toJson() = JSONObject().put("outcome", outcome).put("outcomeReason", outcomeReason).put("whatWorked", JSONArray(whatWorked))
        .put("bestLine", bestLine).put("bestLineNodeId", bestLineNodeId).put("priorityCorrection", priorityCorrection)
        .put("improvedLine", improvedLine).put("explanationChinese", explanationChinese).put("recommendedNodeId", recommendedNodeId)
        .put("nextTask", nextTask?.toJson()).put("referenceDialogue", JSONArray(referenceDialogue))
    companion object { fun fromJson(j: JSONObject?) = j?.let { DebriefReport(
        it.optString("outcome"), it.optString("outcomeReason"), it.optJSONArray("whatWorked").strings(),
        it.optString("bestLine"), it.optNullable("bestLineNodeId"), it.optString("priorityCorrection"),
        it.optString("improvedLine"), it.optString("explanationChinese"), it.optNullable("recommendedNodeId"),
        NextLearningTask.fromJson(it.optJSONObject("nextTask")), it.optJSONArray("referenceDialogue").strings()
    ) } }
}

data class BranchComparison(
    val parentNodeId: String = "", val branchAId: String = "", val branchBId: String = "",
    val meaningAccuracy: String = "", val languageNaturalness: String = "", val relationshipEffect: String = "",
    val goalEffect: String = "", val keyDifference: String = "", val recommendedUse: String = "",
    val betterForCurrentGoal: String = "", val reason: String = "", val sourceNodeIds: List<String> = emptyList()
) {
    fun toJson() = JSONObject().put("parentNodeId", parentNodeId).put("branchAId", branchAId).put("branchBId", branchBId)
        .put("meaningAccuracy", meaningAccuracy).put("languageNaturalness", languageNaturalness)
        .put("relationshipEffect", relationshipEffect).put("goalEffect", goalEffect).put("keyDifference", keyDifference)
        .put("recommendedUse", recommendedUse).put("betterForCurrentGoal", betterForCurrentGoal).put("reason", reason)
        .put("sourceNodeIds", JSONArray(sourceNodeIds))
    companion object { fun fromJson(j: JSONObject?) = j?.let { BranchComparison(
        it.optString("parentNodeId"), it.optString("branchAId"), it.optString("branchBId"),
        it.optString("meaningAccuracy"), it.optString("languageNaturalness"), it.optString("relationshipEffect"),
        it.optString("goalEffect"), it.optString("keyDifference"), it.optString("recommendedUse"),
        it.optString("betterForCurrentGoal"), it.optString("reason"), it.optJSONArray("sourceNodeIds").strings()
    ) } }
}

data class RehearsalUpdate(
    val active: Boolean, val stage: String, val role: String, val goal: String,
    val aiTurn: String?, val debrief: String?, val turn: Int = 0,
    val passed: Boolean? = null, val completed: Boolean = false,
    val variation: String? = null, val referenceExpression: String? = null,
    val mode: RehearsalMode = RehearsalMode.immersion,
    val sceneDefinition: SceneDefinition? = null, val sceneState: SceneStateSnapshot? = null,
    val coachFeedback: CoachTurnFeedback? = null, val branchSignal: BranchSignal = BranchSignal(),
    val endingDecision: EndingDecision = EndingDecision(), val parentNodeId: String? = null,
    val branchId: String? = null, val pathContext: PathContext? = null,
    val debriefReport: DebriefReport? = null, val branchComparison: BranchComparison? = null,
    val nextTask: NextLearningTask? = null
)
data class SkillTrace(val name: String, val version: String, val status: String)
data class ResponseMetrics(val providerMs: Long, val totalMs: Long, val model: String, val inputTokens: Int?, val outputTokens: Int?)
data class RequestExpression(val english: String, val chinese: String, val explanationChinese: String)
data class KeyPhrase(val text: String, val chinese: String, val noteChinese: String, val language: String = "en-US")
data class ExampleSentence(val english: String, val chinese: String, val relatedPhrase: String? = null)
data class SceneContinuity(val relation: String, val reasonChinese: String, val parentNodeHint: String? = null)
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
    val metrics: ResponseMetrics? = null, val warnings: List<String> = emptyList(),
    val requestExpression: RequestExpression? = null, val keyPhrases: List<KeyPhrase> = emptyList(),
    val exampleSentences: List<ExampleSentence> = emptyList(), val sceneContinuity: SceneContinuity? = null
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
                    it.optBoolean("completed"), it.optNullable("variation"), it.optNullable("referenceExpression"),
                    RehearsalMode.parse(it.optString("mode")), SceneDefinition.fromJson(it.optJSONObject("sceneDefinition")),
                    SceneStateSnapshot.fromJson(it.optJSONObject("sceneState")), CoachTurnFeedback.fromJson(it.optJSONObject("coachFeedback")),
                    BranchSignal.fromJson(it.optJSONObject("branchSignal")), EndingDecision.fromJson(it.optJSONObject("endingDecision")),
                    it.optNullable("parentNodeId"), it.optNullable("branchId"), PathContext.fromJson(it.optJSONObject("pathContext")),
                    DebriefReport.fromJson(it.optJSONObject("debriefReport")), BranchComparison.fromJson(it.optJSONObject("branchComparison")),
                    NextLearningTask.fromJson(it.optJSONObject("nextTask")))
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
                metrics, json.optJSONArray("warnings").strings(),
                json.optJSONObject("requestExpression")?.let { RequestExpression(it.optString("english"), it.optString("chinese"), it.optString("explanationChinese")) },
                json.optJSONArray("keyPhrases").objects().map { KeyPhrase(it.optString("text"), it.optString("chinese"), it.optString("noteChinese"), it.optString("language", "en-US")) },
                json.optJSONArray("exampleSentences").objects().map { ExampleSentence(it.optString("english"), it.optString("chinese"), it.optNullable("relatedPhrase")) },
                json.optJSONObject("sceneContinuity")?.let { SceneContinuity(it.optString("relation", "sameScene"), it.optString("reasonChinese"), it.optNullable("parentNodeHint")) }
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
    recalled("能回忆", "至少五轮情境应答"),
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

enum class EvidenceActivity { recallPassed, responsePassed, branchImproved, transferPassed, delayedRecallPassed, realUseConfirmed }

data class DialogueNode(
    val id: String = UUID.randomUUID().toString(), val parentNodeId: String? = null,
    val branchId: String = "main", val turn: Int, val userText: String, val roleReply: String,
    val sceneState: SceneStateSnapshot, val feedback: CoachTurnFeedback? = null,
    val communicationEffect: String = "", val isKeyNode: Boolean = false,
    val keyReason: String = "", val createdAt: String = Instant.now().toString()
) {
    fun toJson() = JSONObject().put("id", id).put("parentNodeId", parentNodeId).put("branchId", branchId)
        .put("turn", turn).put("userText", userText).put("roleReply", roleReply).put("sceneState", sceneState.toJson())
        .put("feedback", feedback?.toJson()).put("communicationEffect", communicationEffect)
        .put("isKeyNode", isKeyNode).put("keyReason", keyReason).put("createdAt", createdAt)
    companion object { fun fromJson(j: JSONObject) = DialogueNode(
        j.optString("id", UUID.randomUUID().toString()), j.optNullable("parentNodeId"), j.optString("branchId", "main"),
        j.optInt("turn"), j.optString("userText"), j.optString("roleReply"), SceneStateSnapshot.fromJson(j.optJSONObject("sceneState")),
        CoachTurnFeedback.fromJson(j.optJSONObject("feedback")), j.optString("communicationEffect"),
        j.optBoolean("isKeyNode"), j.optString("keyReason"), j.optString("createdAt", Instant.now().toString())
    ) }
}

data class SceneHandbook(
    val storyline: List<String> = emptyList(), val turningPoints: List<String> = emptyList(),
    val reusableExpressions: List<String> = emptyList(), val languageNotes: List<String> = emptyList(),
    val responseStrategies: List<String> = emptyList(), val referenceDialogue: List<String> = emptyList(),
    val sourceNodeIds: List<String> = emptyList(), val version: Int = 0
) {
    fun toJson() = JSONObject().put("storyline", JSONArray(storyline)).put("turningPoints", JSONArray(turningPoints))
        .put("reusableExpressions", JSONArray(reusableExpressions)).put("languageNotes", JSONArray(languageNotes))
        .put("responseStrategies", JSONArray(responseStrategies)).put("referenceDialogue", JSONArray(referenceDialogue))
        .put("sourceNodeIds", JSONArray(sourceNodeIds)).put("version", version)
    companion object { fun fromJson(j: JSONObject?) = if (j == null) SceneHandbook() else SceneHandbook(
        j.optJSONArray("storyline").strings(), j.optJSONArray("turningPoints").strings(),
        j.optJSONArray("reusableExpressions").strings(), j.optJSONArray("languageNotes").strings(),
        j.optJSONArray("responseStrategies").strings(), j.optJSONArray("referenceDialogue").strings(),
        j.optJSONArray("sourceNodeIds").strings(), j.optInt("version")
    ) }
}

data class ScenarioCapsule(
    val id: String = UUID.randomUUID().toString(), val title: String, val summary: String,
    val category: String, val relationship: String, val goal: String, val expressions: List<String>,
    val learningPoints: List<String>, val strategy: String, val tags: List<String>,
    val sourceText: String, val createdAt: String = Instant.now().toString(),
    val updatedAt: String = Instant.now().toString(), val mastery: Int = 0,
    val rehearsalCount: Int = 0, val review: ReviewState = ReviewState(),
    val capabilityStage: CapabilityStage = CapabilityStage.captured,
    val evidence: List<LearningEvidence> = emptyList(), val successfulRehearsalTurns: Int = 0,
    val sceneDefinition: SceneDefinition = SceneDefinition(), val dialogueNodes: List<DialogueNode> = emptyList(),
    val handbook: SceneHandbook = SceneHandbook(), val activeNodeId: String? = null,
    val latestDebrief: DebriefReport? = null, val latestBranchComparison: BranchComparison? = null,
    val nextTask: NextLearningTask? = null, val scenePathNotes: List<String> = emptyList()
) {
    val nextAction: String get() = capabilityStage.nextAction

    fun toJson() = JSONObject().put("id", id).put("title", title).put("summary", summary)
        .put("category", category).put("relationship", relationship).put("goal", goal)
        .put("expressions", JSONArray(expressions)).put("learningPoints", JSONArray(learningPoints))
        .put("strategy", strategy).put("tags", JSONArray(tags)).put("sourceText", sourceText)
        .put("createdAt", createdAt).put("updatedAt", updatedAt).put("mastery", mastery)
        .put("rehearsalCount", rehearsalCount).put("capabilityStage", capabilityStage.name)
        .put("successfulRehearsalTurns", successfulRehearsalTurns)
        .put("sceneDefinition", sceneDefinition.toJson()).put("dialogueNodes", JSONArray(dialogueNodes.map(DialogueNode::toJson)))
        .put("handbook", handbook.toJson()).put("activeNodeId", activeNodeId)
        .put("latestDebrief", latestDebrief?.toJson()).put("latestBranchComparison", latestBranchComparison?.toJson())
        .put("nextTask", nextTask?.toJson()).put("scenePathNotes", JSONArray(scenePathNotes))
        .put("evidence", JSONArray(evidence.map(LearningEvidence::toJson)))
        .put("review", JSONObject().put("due", review.due)
            .put("reviewCount", review.reviewCount).put("lastRating", review.lastRating).put("cardJson", review.cardJson))

    companion object {
        fun fromJson(j: JSONObject): ScenarioCapsule {
            val r = j.optJSONObject("review") ?: JSONObject()
            val relationship = j.optString("relationship")
            val goal = j.optString("goal")
            val scene = j.optJSONObject("sceneDefinition")?.let { SceneDefinition.fromJson(it) } ?: SceneDefinition(
                background = j.optString("summary"), roleName = when {
                    relationship.contains("父") -> "爸爸"; relationship.contains("母") -> "妈妈"
                    relationship.contains("老板") || relationship.contains("上级") -> "上级"
                    relationship.contains("客户") -> "客户"; else -> "对话对象"
                }, relationship = relationship, userGoal = goal,
                roleGoal = "维护自己的立场，同时对合理关切作出真实回应", initialStance = "暂不接受，但愿意听完"
            )
            return ScenarioCapsule(j.getString("id"), j.optString("title"), j.optString("summary"),
                j.optString("category"), relationship, goal,
                j.optJSONArray("expressions").strings(), j.optJSONArray("learningPoints").strings(),
                j.optString("strategy"), j.optJSONArray("tags").strings(), j.optString("sourceText"),
                j.optString("createdAt", Instant.now().toString()), j.optString("updatedAt", Instant.now().toString()),
                j.optInt("mastery"), j.optInt("rehearsalCount"), ReviewState(r.optString("due", Instant.now().toString()),
                    r.optInt("reviewCount"), r.optIntOrNull("lastRating"), r.optJSONObject("cardJson")),
                CapabilityStage.parse(j.optString("capabilityStage")),
                j.optJSONArray("evidence").objects().map(LearningEvidence::fromJson),
                j.optInt("successfulRehearsalTurns"), scene,
                j.optJSONArray("dialogueNodes").objects().map(DialogueNode::fromJson), SceneHandbook.fromJson(j.optJSONObject("handbook")),
                j.optNullable("activeNodeId"), DebriefReport.fromJson(j.optJSONObject("latestDebrief")),
                BranchComparison.fromJson(j.optJSONObject("latestBranchComparison")), NextLearningTask.fromJson(j.optJSONObject("nextTask")),
                j.optJSONArray("scenePathNotes").strings())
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
