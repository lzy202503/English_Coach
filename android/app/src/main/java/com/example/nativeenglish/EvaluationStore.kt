package com.example.nativeenglish

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.util.UUID

data class EvaluationRecord(val id: String = UUID.randomUUID().toString(), val transcript: String, val intent: String?, val speechSeconds: Double,
    val finalizationSeconds: Double, val llmSeconds: Double, val totalSeconds: Double, val success: Boolean, val error: String?, val mode: String, val userRating:Int?=null, val createdAt: String = Instant.now().toString())
data class AutoResult(val caseId: String, val title: String, val passed: Boolean, val duration: Double, val actualIntent: String?, val actualEnglish: String?, val error: String?)
data class ManualRecord(val caseId: String, val title: String, val transcript: String, val actualIntent:String?, val actualEnglish: String?, val coachReplyChinese:String?, val asr: Int?, val meaning: Int?, val naturalness: Int?, val explanation: Int?, val interaction: Int, val passed: Boolean, val notes: String, val speechSeconds:Double, val finalizationSeconds:Double, val llmSeconds:Double, val totalSeconds: Double, val createdAt: String = Instant.now().toString())

class EvaluationStore(private val context: Context) {
    val runtime = mutableListOf<EvaluationRecord>()
    val manual = mutableListOf<ManualRecord>()
    init { load() }
    fun add(record: EvaluationRecord) { runtime += record; persist() }
    fun rateLatest(rating:Int){if(runtime.isNotEmpty()){runtime[runtime.lastIndex]=runtime.last().copy(userRating=rating);persist()}}
    fun addManual(record: ManualRecord) { manual += record; persist() }
    fun clear() { runtime.clear(); manual.clear(); persist() }
    fun exportRuntimeJson() = write("runtime-evaluation.json", JSONArray(runtime.map(::runtimeJson)).toString(2))
    fun exportRuntimeCsv() = write("runtime-evaluation.csv", "id,created_at,success,intent,speech_seconds,finalization_seconds,llm_seconds,total_seconds,model_mode,user_rating,error,transcript\n" + runtime.joinToString("\n") { listOf(it.id,it.createdAt,it.success,it.intent,it.speechSeconds,it.finalizationSeconds,it.llmSeconds,it.totalSeconds,it.mode,it.userRating,it.error,it.transcript).joinToString(",") { v -> csv(v?.toString().orEmpty()) } })
    fun exportAuto(results: List<AutoResult>, csv: Boolean): File = if (csv) write("automated-evaluation.csv", "case_id,title,passed,duration_seconds,actual_intent,actual_english,error\n" + results.joinToString("\n") { listOf(it.caseId,it.title,it.passed,it.duration,it.actualIntent,it.actualEnglish,it.error).joinToString(",") { v -> csv(v?.toString().orEmpty()) } }) else write("automated-evaluation.json", JSONArray(results.map { JSONObject().put("caseId",it.caseId).put("title",it.title).put("passed",it.passed).put("durationSeconds",it.duration).put("actualIntent",it.actualIntent).put("actualEnglish",it.actualEnglish).put("error",it.error) }).toString(2))
    fun exportManual(csv: Boolean): File = if (csv) write("manual-evaluation.csv", "case_id,title,passed,asr_score,meaning_score,naturalness_score,explanation_score,interaction_score,speech_seconds,finalization_seconds,llm_seconds,total_seconds,transcript,actual_intent,actual_english,coach_reply_chinese,notes,created_at\n" + manual.joinToString("\n") { listOf(it.caseId,it.title,it.passed,it.asr,it.meaning,it.naturalness,it.explanation,it.interaction,it.speechSeconds,it.finalizationSeconds,it.llmSeconds,it.totalSeconds,it.transcript,it.actualIntent,it.actualEnglish,it.coachReplyChinese,it.notes,it.createdAt).joinToString(",") { v -> csv(v?.toString().orEmpty()) } }) else write("manual-evaluation.json", JSONArray(manual.map(::manualJson)).toString(2))
    private fun write(name: String, text: String): File = File(context.cacheDir, "exports").apply { mkdirs() }.resolve(name).apply { writeText(text) }
    private fun persist() { context.getSharedPreferences("evaluation",0).edit().putString("runtime",JSONArray(runtime.map(::runtimeJson)).toString()).putString("manual",JSONArray(manual.map(::manualJson)).toString()).apply() }
    private fun load() {
        val prefs = context.getSharedPreferences("evaluation", 0)
        runCatching {
            val items = JSONArray(prefs.getString("runtime", "[]"))
            for (index in 0 until items.length()) items.getJSONObject(index).let { j -> runtime += EvaluationRecord(
                id=j.getString("id"), transcript=j.getString("transcript"), intent=j.optNullable("intent"),
                speechSeconds=j.getDouble("speechSeconds"), finalizationSeconds=j.getDouble("finalizationSeconds"),
                llmSeconds=j.getDouble("llmSeconds"), totalSeconds=j.getDouble("totalSeconds"),
                success=j.getBoolean("success"), error=j.optNullable("error"), mode=j.getString("mode"), userRating=j.optIntOrNull("userRating"), createdAt=j.getString("createdAt")) }
        }
        runCatching {
            val items = JSONArray(prefs.getString("manual", "[]"))
            for (index in 0 until items.length()) items.getJSONObject(index).let { j -> manual += ManualRecord(
                caseId=j.getString("caseId"), title=j.getString("title"), transcript=j.getString("transcript"),actualIntent=j.optNullable("actualIntent"),
                actualEnglish=j.optNullable("actualEnglish"),coachReplyChinese=j.optNullable("coachReplyChinese"), asr=j.optIntOrNull("asr"), meaning=j.optIntOrNull("meaning"),
                naturalness=j.optIntOrNull("naturalness"), explanation=j.optIntOrNull("explanation"),
                interaction=j.getInt("interaction"), passed=j.getBoolean("passed"), notes=j.getString("notes"),
                speechSeconds=j.optDouble("speechSeconds"),finalizationSeconds=j.optDouble("finalizationSeconds"),llmSeconds=j.optDouble("llmSeconds"),totalSeconds=j.getDouble("totalSeconds"), createdAt=j.getString("createdAt")) }
        }
    }
    private fun runtimeJson(r: EvaluationRecord)=JSONObject().put("id",r.id).put("transcript",r.transcript).put("intent",r.intent).put("speechSeconds",r.speechSeconds).put("finalizationSeconds",r.finalizationSeconds).put("llmSeconds",r.llmSeconds).put("totalSeconds",r.totalSeconds).put("success",r.success).put("error",r.error).put("mode",r.mode).put("userRating",r.userRating).put("createdAt",r.createdAt)
    private fun manualJson(r: ManualRecord)=JSONObject().put("caseId",r.caseId).put("title",r.title).put("transcript",r.transcript).put("actualIntent",r.actualIntent).put("actualEnglish",r.actualEnglish).put("coachReplyChinese",r.coachReplyChinese).put("asr",r.asr).put("meaning",r.meaning).put("naturalness",r.naturalness).put("explanation",r.explanation).put("interaction",r.interaction).put("passed",r.passed).put("notes",r.notes).put("speechSeconds",r.speechSeconds).put("finalizationSeconds",r.finalizationSeconds).put("llmSeconds",r.llmSeconds).put("totalSeconds",r.totalSeconds).put("createdAt",r.createdAt)
    private fun csv(s:String)="\"${s.replace("\"","\"\"")}\""
    private fun JSONObject.optIntOrNull(key:String):Int?=if(isNull(key))null else optInt(key).takeIf{it>0}
}
