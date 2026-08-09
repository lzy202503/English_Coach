package com.example.nativeenglish

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

class CapsuleStore(context: Context) {
    private val prefs = context.getSharedPreferences("scenario_knowledge_v2", Context.MODE_PRIVATE)
    val capsules = mutableStateListOf<ScenarioCapsule>()
    var profile by mutableStateOf(loadProfile())
        private set

    init {
        runCatching {
            val array = JSONArray(prefs.getString("capsules", "[]"))
            for (index in 0 until array.length()) capsules += ScenarioCapsule.fromJson(array.getJSONObject(index))
        }
    }

    fun save(proposal: CapsuleProposal, sourceText: String): ScenarioCapsule {
        val existing = capsules.firstOrNull { it.title.equals(proposal.title, ignoreCase = true) }
        val now = Instant.now().toString()
        val value = if (existing == null) ScenarioCapsule(
            title = proposal.title, summary = proposal.summary, category = proposal.category,
            relationship = proposal.relationship, goal = proposal.goal, expressions = proposal.expressions,
            learningPoints = proposal.learningPoints, strategy = proposal.strategy, tags = proposal.tags,
            sourceText = sourceText,
            sceneDefinition = SceneDefinition(
                background = proposal.summary, roleName = roleNameFor(proposal.relationship),
                relationship = proposal.relationship, userGoal = proposal.goal,
                roleGoal = "维护自己的立场，同时对合理关切作出真实回应",
                initialStance = "暂不接受，但愿意听完", hiddenFacts = emptyList(), maxTurns = 8
            )
        ) else existing.copy(
            summary = proposal.summary.ifBlank { existing.summary },
            expressions = (existing.expressions + proposal.expressions).distinct(),
            learningPoints = (existing.learningPoints + proposal.learningPoints).distinct(),
            tags = (existing.tags + proposal.tags).distinct(), updatedAt = now
        )
        if (existing != null) capsules.remove(existing)
        capsules.add(0, value)
        persist()
        return value
    }

    fun merge(id: String, proposal: CapsuleProposal): ScenarioCapsule? {
        val index = capsules.indexOfFirst { it.id == id }
        if (index < 0) return null
        val current = capsules[index]
        val value = current.copy(
            summary = proposal.summary.ifBlank { current.summary },
            expressions = (current.expressions + proposal.expressions).distinct(),
            learningPoints = (current.learningPoints + proposal.learningPoints).distinct(),
            tags = (current.tags + proposal.tags).distinct(), updatedAt = Instant.now().toString()
        )
        capsules[index] = value; persist(); return value
    }
    fun recordSceneContinuity(id: String, source: String, continuity: SceneContinuity) {
        val index = capsules.indexOfFirst { it.id == id }; if (index < 0) return
        val current = capsules[index]
        capsules[index] = current.copy(scenePathNotes = (current.scenePathNotes + "[${continuity.relation}] $source — ${continuity.reasonChinese}").takeLast(40), updatedAt = Instant.now().toString())
        persist()
    }

    fun delete(id: String) { capsules.removeAll { it.id == id }; persist() }

    fun updateReview(id: String, review: ReviewState) {
        val index = capsules.indexOfFirst { it.id == id }
        if (index < 0) return
        val current = capsules[index]
        capsules[index] = current.copy(review = review, updatedAt = Instant.now().toString())
        persist()
    }

    fun markRehearsed(id: String) {
        val index = capsules.indexOfFirst { it.id == id }
        if (index >= 0) capsules[index] = capsules[index].copy(rehearsalCount = capsules[index].rehearsalCount + 1, updatedAt = Instant.now().toString())
        persist()
    }

    fun updateSceneDefinition(id: String, definition: SceneDefinition) {
        val index = capsules.indexOfFirst { it.id == id }
        if (index < 0) return
        capsules[index] = capsules[index].copy(sceneDefinition = definition, updatedAt = Instant.now().toString())
        persist()
    }

    fun recordSceneTurn(id: String, node: DialogueNode) {
        val index = capsules.indexOfFirst { it.id == id }
        if (index < 0 || capsules[index].dialogueNodes.any { it.id == node.id }) return
        val current = capsules[index]
        val feedbackExpression = node.feedback?.improved?.takeIf { it.isNotBlank() }
        val languageNote = node.feedback?.takeIf { it.explanationChinese.isNotBlank() }?.let {
            "${it.category.ifBlank { "表达" }}：${it.explanationChinese}"
        }
        val storyStep = "第${node.turn}轮：你说“${node.userText}”；${current.sceneDefinition.roleName}回应“${node.roleReply}”；态度变为${node.sceneState.stance}。"
        val handbook = current.handbook.copy(
            storyline = (current.handbook.storyline + storyStep).distinct().takeLast(24),
            turningPoints = (current.handbook.turningPoints + listOfNotNull(node.keyReason.takeIf { node.isKeyNode && it.isNotBlank() })).distinct().takeLast(12),
            reusableExpressions = (current.handbook.reusableExpressions + listOfNotNull(feedbackExpression)).distinct().takeLast(30),
            languageNotes = (current.handbook.languageNotes + listOfNotNull(languageNote)).distinct().takeLast(30),
            responseStrategies = (current.handbook.responseStrategies + listOfNotNull(node.keyReason.takeIf { node.isKeyNode })).distinct().takeLast(16),
            referenceDialogue = (current.handbook.referenceDialogue + listOf("You: ${feedbackExpression ?: node.userText}", "${current.sceneDefinition.roleName}: ${node.roleReply}")).takeLast(24),
            sourceNodeIds = (current.handbook.sourceNodeIds + node.id).distinct().takeLast(50),
            version = current.handbook.version + 1
        )
        capsules[index] = current.copy(
            dialogueNodes = current.dialogueNodes + node, handbook = handbook, activeNodeId = node.id,
            updatedAt = Instant.now().toString()
        )
        persist()
    }

    fun markNodeForReplay(capsuleId: String, nodeId: String) {
        val index = capsules.indexOfFirst { it.id == capsuleId }
        if (index < 0) return
        val current = capsules[index]
        capsules[index] = current.copy(
            dialogueNodes = current.dialogueNodes.map { node ->
                if (node.id == nodeId) node.copy(isKeyNode = true, keyReason = node.keyReason.ifBlank { "用户标记为稍后重练" }) else node
            }, updatedAt = Instant.now().toString()
        )
        persist()
    }

    fun recordEvidence(id: String, activity: String, passed: Boolean, summary: String, variation: String? = null) {
        val index = capsules.indexOfFirst { it.id == id }
        if (index < 0) return
        val current = capsules[index]
        val normalized = runCatching { EvidenceActivity.valueOf(activity) }.getOrNull() ?: when (activity) {
            "recall" -> EvidenceActivity.recallPassed
            "rehearsalTurn", "rehearsal", "theater" -> EvidenceActivity.responsePassed
            "transfer" -> EvidenceActivity.transferPassed
            "realWorldUse" -> EvidenceActivity.realUseConfirmed
            else -> null
        }
        val turns = if (normalized == EvidenceActivity.responsePassed && passed) current.successfulRehearsalTurns + 1 else current.successfulRehearsalTurns
        val promoted = when {
            normalized == EvidenceActivity.realUseConfirmed && passed -> CapabilityStage.usedInRealLife
            normalized == EvidenceActivity.transferPassed && passed && current.capabilityStage.ordinal >= CapabilityStage.responded.ordinal -> CapabilityStage.transferred
            passed && (normalized == EvidenceActivity.branchImproved || (normalized == EvidenceActivity.responsePassed && turns >= 5)) -> CapabilityStage.responded
            passed && normalized in setOf(EvidenceActivity.recallPassed, EvidenceActivity.delayedRecallPassed) -> CapabilityStage.recalled
            else -> current.capabilityStage
        }
        capsules[index] = current.copy(
            capabilityStage = if (promoted.ordinal > current.capabilityStage.ordinal) promoted else current.capabilityStage,
            evidence = (current.evidence + LearningEvidence(activity = normalized?.name ?: activity, passed = passed, summary = summary, variation = variation)).takeLast(50),
            successfulRehearsalTurns = turns, updatedAt = Instant.now().toString()
        )
        persist()
    }

    fun recordLearningArtifacts(id: String, debrief: DebriefReport?, comparison: BranchComparison?, nextTask: NextLearningTask?) {
        val index = capsules.indexOfFirst { it.id == id }
        if (index < 0) return
        val current = capsules[index]
        capsules[index] = current.copy(
            latestDebrief = debrief ?: current.latestDebrief,
            latestBranchComparison = comparison ?: current.latestBranchComparison,
            nextTask = nextTask ?: debrief?.nextTask ?: current.nextTask,
            updatedAt = Instant.now().toString()
        )
        persist()
    }

    fun compareSiblingBranches(id: String, parentNodeId: String?): BranchComparison? {
        val index = capsules.indexOfFirst { it.id == id }
        if (index < 0) return null
        val candidates = capsules[index].dialogueNodes.filter { it.parentNodeId == parentNodeId }
        if (candidates.size < 2) return null
        val a = candidates[candidates.lastIndex - 1]; val b = candidates.last()
        if (a.branchId == b.branchId) return null
        val better = if (b.sceneState.goalProgress >= a.sceneState.goalProgress) b else a
        val comparison = BranchComparison(
            parentNodeId ?: "root", a.branchId, b.branchId,
            "两条路线均保留原始场景事实；请重点比较请求是否清楚。",
            "${b.feedback?.improved ?: b.userText} 更适合作为第二次尝试的完整表达。",
            "路线A使角色态度变为“${a.sceneState.stance}”；路线B变为“${b.sceneState.stance}”。",
            "路线A进展为${a.sceneState.goalProgress}，路线B为${b.sceneState.goalProgress}；这里只用于解释变化，不作为掌握分数。",
            "${a.feedback?.category ?: "表达选择"} 与 ${b.feedback?.category ?: "表达选择"} 造成了不同角色反应。",
            "直接表达适合紧急边界；协商式表达适合需要维护长期关系的场景。",
            better.branchId, "该路线在不改变既有事实的前提下带来更有利的角色反应或目标进展。", listOf(a.id, b.id)
        )
        capsules[index] = capsules[index].copy(
            latestBranchComparison = comparison,
            nextTask = NextLearningTask("singleVariableTransfer", "保持更有效的表达结构，只改变一个外部条件再试一次。", "验证改善是否可以迁移。", better.id),
            updatedAt = Instant.now().toString()
        )
        if (better.id == b.id) recordEvidence(id, EvidenceActivity.branchImproved.name, true, comparison.reason, "同父分支比较")
        persist()
        return comparison
    }

    fun dueCapsules(now: Instant = Instant.now()): List<ScenarioCapsule> = capsules.filter {
        runCatching { Instant.parse(it.review.due) <= now }.getOrDefault(true)
    }

    fun relevant(text: String): List<ScenarioCapsule> {
        val terms = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+" )).filter { it.length > 1 }
        return capsules.map { item ->
            val haystack = listOf(item.title, item.summary, item.goal, item.tags.joinToString(" "), item.expressions.joinToString(" ")).joinToString(" ").lowercase()
            item to terms.count(haystack::contains)
        }.filter { it.second > 0 }.sortedByDescending { it.second }.take(5).map { it.first }
    }

    fun updateProfile(value: LearnerProfile) { profile = value; persistProfile() }

    fun exportJson(): String = JSONObject().put("schemaVersion", 5).put("profile", profileJson(profile))
        .put("capsules", JSONArray(capsules.map(ScenarioCapsule::toJson))).toString(2)

    private fun persist() { prefs.edit().putString("capsules", JSONArray(capsules.map(ScenarioCapsule::toJson)).toString()).apply() }
    private fun persistProfile() { prefs.edit().putString("profile", profileJson(profile).toString()).apply() }
    private fun profileJson(value: LearnerProfile) = JSONObject().put("level", value.level).put("englishVariant", value.englishVariant)
        .put("explanationLanguage", value.explanationLanguage).put("dailyGoal", value.dailyGoal)
    private fun loadProfile(): LearnerProfile = runCatching {
        val j = JSONObject(prefs.getString("profile", "{}") ?: "{}")
        LearnerProfile(j.optString("level", "A2-B1"), j.optString("englishVariant", "美式英语"), j.optString("explanationLanguage", "中文为主"), j.optInt("dailyGoal", 5))
    }.getOrDefault(LearnerProfile())

    private fun roleNameFor(relationship: String): String = when {
        relationship.contains("父") -> "爸爸"
        relationship.contains("母") -> "妈妈"
        relationship.contains("老板") || relationship.contains("上级") -> "上级"
        relationship.contains("客户") -> "客户"
        else -> "对话对象"
    }
}
