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
            sourceText = sourceText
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

    fun delete(id: String) { capsules.removeAll { it.id == id }; persist() }

    fun updateReview(id: String, review: ReviewState) {
        val index = capsules.indexOfFirst { it.id == id }
        if (index < 0) return
        val current = capsules[index]
        capsules[index] = current.copy(review = review, mastery = (current.mastery + when (review.lastRating) { 4 -> 15; 3 -> 10; 2 -> 4; else -> -10 }).coerceIn(0, 100), updatedAt = Instant.now().toString())
        persist()
    }

    fun markRehearsed(id: String) {
        val index = capsules.indexOfFirst { it.id == id }
        if (index >= 0) capsules[index] = capsules[index].copy(rehearsalCount = capsules[index].rehearsalCount + 1, updatedAt = Instant.now().toString())
        persist()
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

    fun exportJson(): String = JSONObject().put("schemaVersion", 2).put("profile", profileJson(profile))
        .put("capsules", JSONArray(capsules.map(ScenarioCapsule::toJson))).toString(2)

    private fun persist() { prefs.edit().putString("capsules", JSONArray(capsules.map(ScenarioCapsule::toJson)).toString()).apply() }
    private fun persistProfile() { prefs.edit().putString("profile", profileJson(profile).toString()).apply() }
    private fun profileJson(value: LearnerProfile) = JSONObject().put("level", value.level).put("englishVariant", value.englishVariant)
        .put("explanationLanguage", value.explanationLanguage).put("dailyGoal", value.dailyGoal)
    private fun loadProfile(): LearnerProfile = runCatching {
        val j = JSONObject(prefs.getString("profile", "{}") ?: "{}")
        LearnerProfile(j.optString("level", "A2-B1"), j.optString("englishVariant", "美式英语"), j.optString("explanationLanguage", "中文为主"), j.optInt("dailyGoal", 5))
    }.getOrDefault(LearnerProfile())
}
