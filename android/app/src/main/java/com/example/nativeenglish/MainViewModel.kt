package com.example.nativeenglish

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

enum class AppPage { CHAT, CAPSULES, CAPSULE_DETAIL, SCENE_SETUP, SCENE_THEATER, BRANCH_TREE, HANDBOOK, REVIEW, PROFILE, SETTINGS, METRICS, AUTO_TESTS, MANUAL_TESTS }

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val config = ConfigurationStore(app)
    val evaluation = EvaluationStore(app)
    val knowledge = CapsuleStore(app)
    private val service = RewriteService(config)
    val messages = mutableStateListOf<ConversationMessage>()
    val autoResults = mutableStateListOf<AutoResult>()
    val tests: List<TestCase> = listOf("test_cases_v1.0.json", "test_cases_v2.0_supplement.json").flatMap { name ->
        runCatching {
            val root = JSONObject(app.assets.open(name).bufferedReader().use { it.readText() })
            root.getJSONArray("cases").objects().map(TestCase::fromJson)
        }.getOrDefault(emptyList())
    }
    val automaticTests get() = tests.filter { it.automatic }
    val manualTests get() = tests.filterNot { it.automatic }

    var page by mutableStateOf(AppPage.CHAT)
    var draft by mutableStateOf("")
    var isThinking by mutableStateOf(false)
    var isRecording by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var autoRunning by mutableStateOf(false)
    var autoCurrent by mutableStateOf<String?>(null)
    var connectionResult by mutableStateOf<String?>(null)
    var selectedManual by mutableStateOf<TestCase?>(null)
    var selectedCapsule by mutableStateOf<ScenarioCapsule?>(null)
    var pendingProposal by mutableStateOf<Pair<String, CapsuleProposal>?>(null)
    var autoSavedCapsuleTitle by mutableStateOf<String?>(null)
    private var activeConversationCapsuleId: String? = null
    var rehearsal by mutableStateOf<RehearsalUpdate?>(null)
    var learningPrompt by mutableStateOf<String?>(null)
    var theaterMode by mutableStateOf(RehearsalMode.immersion)
    var theaterDefinition by mutableStateOf<SceneDefinition?>(null)
    var theaterCompleted by mutableStateOf(false)
    private var learningCapsuleId: String? = null
    private var learningActivity: String? = null
    private var theaterParentNodeId: String? = null
    private var theaterCurrentNodeId: String? = null
    private var theaterBranchId: String = "main"
    var pendingManual by mutableStateOf<Pair<TestCase, RewriteResponse?>?>(null)
    var lastManualSeconds by mutableStateOf(0.0)
    private var lastManualLlmSeconds=0.0
    private var recordingStarted = 0L
    private var pendingSpeechSeconds = 0.0
    private var finalizationStarted = 0L
    private val speech = SpeechController(app) { active, text, failure ->
        isRecording = active; if (text.isNotBlank()) draft = text; if (failure != null) error = failure
        if (!active && finalizationStarted > 0L) {
            val finalization = (System.nanoTime() - finalizationStarted) / 1e9; finalizationStarted = 0L
            if (config.automaticVoiceSend && draft.isNotBlank() && page == AppPage.CHAT) send()
            else pendingFinalizationSeconds = finalization
        }
    }
    private var pendingFinalizationSeconds = 0.0
    private var autoJob: Job? = null
    val player = SpeechPlayer(app) { message -> error = message }

    fun toggleRecording() {
        player.stop()
        if (isRecording) {
            pendingSpeechSeconds = (System.nanoTime() - recordingStarted) / 1e9
            finalizationStarted = System.nanoTime(); speech.stop()
        } else {
            // Keep the editable draft until recognition actually returns text. A missing
            // language pack or transient recognizer error must never erase the user's work.
            pendingSpeechSeconds = 0.0
            pendingFinalizationSeconds = 0.0
            recordingStarted = System.nanoTime()
            speech.start()
        }
    }

    fun send(text: String = draft) {
        val clean = text.trim(); if (clean.isEmpty() || isThinking) return
        draft = ""; messages += ConversationMessage(user = true, text = clean); isThinking = true
        val speechSeconds = pendingSpeechSeconds; val finalization = pendingFinalizationSeconds
        pendingSpeechSeconds = 0.0; pendingFinalizationSeconds = 0.0
        val history = messages.dropLast(1).takeLast(8).map { ChatTurn(if (it.user) "user" else "assistant", it.response?.naturalEnglish ?: it.text) }
        viewModelScope.launch {
            val start = System.nanoTime()
            runCatching { withContext(Dispatchers.IO) { service.rewrite(clean, history, profile=knowledge.profile, capsules=knowledge.relevant(clean), rehearsal=rehearsal) } }.onSuccess { response ->
                val llm = (System.nanoTime() - start) / 1e9
                messages += ConversationMessage(user = false, text = response.coachReplyChinese, response = response)
                rehearsal = response.rehearsalUpdate
                if (learningActivity == "theater") {
                    response.rehearsalUpdate?.let { update ->
                        if (update.passed != null && update.sceneState != null && !update.aiTurn.isNullOrBlank()) {
                            val capsuleId = learningCapsuleId
                            if (capsuleId != null) {
                                val node = DialogueNode(
                                    parentNodeId = theaterCurrentNodeId, branchId = theaterBranchId,
                                    turn = update.turn, userText = clean, roleReply = update.aiTurn,
                                    sceneState = update.sceneState, feedback = update.coachFeedback,
                                    communicationEffect = update.endingDecision.reason,
                                    isKeyNode = update.branchSignal.isKey, keyReason = update.branchSignal.reason
                                )
                                knowledge.recordSceneTurn(capsuleId, node)
                                theaterCurrentNodeId = node.id
                                selectedCapsule = knowledge.capsules.firstOrNull { it.id == capsuleId }
                            }
                        }
                        theaterCompleted = update.completed || update.endingDecision.status in setOf("achieved", "userEnded", "safetyEnded", "failed")
                        val capsuleId = learningCapsuleId
                        if (capsuleId != null) knowledge.recordLearningArtifacts(capsuleId, update.debriefReport, update.branchComparison, update.nextTask)
                    }
                }
                response.rehearsalUpdate?.passed?.let { passed ->
                    val capsuleId = learningCapsuleId
                    val activity = learningActivity
                    if (capsuleId != null && activity != null) {
                        val evidenceActivity = when(activity) { "theater", "rehearsal" -> "responsePassed"; "recall" -> "recallPassed"; "transfer" -> "transferPassed"; else -> activity }
                        knowledge.recordEvidence(capsuleId, evidenceActivity, passed,
                            response.rehearsalUpdate.debrief ?: if (passed) "完成本次学习任务" else "需要再试一次",
                            response.rehearsalUpdate.variation)
                        selectedCapsule = knowledge.capsules.firstOrNull { it.id == capsuleId }
                        val updated = selectedCapsule
                        if (updated != null && (response.rehearsalUpdate.completed || !passed)) {
                            viewModelScope.launch {
                                val review = withContext(Dispatchers.IO) { service.scheduleReview(updated, if (passed) 4 else 1) }
                                knowledge.updateReview(capsuleId, review)
                            }
                        }
                    }
                }
                if (response.rehearsalUpdate?.completed == true) learningPrompt = null
                response.capsuleProposal?.let { proposal ->
                    val saved = activeConversationCapsuleId?.let { knowledge.merge(it, proposal) } ?: knowledge.save(proposal, clean).also { activeConversationCapsuleId = it.id }
                    autoSavedCapsuleTitle = saved?.title
                    response.sceneContinuity?.let { continuity -> saved?.let { knowledge.recordSceneContinuity(it.id, clean, continuity) } }
                }
                evaluation.add(EvaluationRecord(transcript=clean,intent=response.intent.name,speechSeconds=speechSeconds,finalizationSeconds=finalization,llmSeconds=llm,totalSeconds=llm+finalization,success=true,error=null,mode=config.mode.title))
                if (config.automaticPlayback) {
                    val roleTurn = response.rehearsalUpdate?.aiTurn
                    if (learningActivity == "theater" && !roleTurn.isNullOrBlank()) player.speak(listOf(SpokenSegment("en-US", roleTurn)))
                    else player.speak(response.spokenSegments)
                }
            }.onFailure { failure ->
                val llm = (System.nanoTime() - start) / 1e9; error = failure.message
                messages += ConversationMessage(user=false,text="回答失败：${failure.message}",failed=true)
                evaluation.add(EvaluationRecord(transcript=clean,intent=null,speechSeconds=speechSeconds,finalizationSeconds=finalization,llmSeconds=llm,totalSeconds=llm+finalization,success=false,error=failure.message,mode=config.mode.title))
            }
            isThinking = false
        }
    }

    fun runAutomatic(p0Only: Boolean) {
        if (autoRunning) return
        autoResults.clear(); autoRunning = true
        autoJob = viewModelScope.launch {
            for (test in automaticTests.filter { !p0Only || it.priority == "P0" }) {
                autoCurrent = test.caseId; val start = System.nanoTime()
                val result = runCatching { withContext(Dispatchers.IO) { service.rewrite(test.input, if(test.context=="无") emptyList() else listOf(ChatTurn("user","前置上下文：${test.context}"))) } }
                val seconds=(System.nanoTime()-start)/1e9
                result.onSuccess { response ->
                    val intent = test.expectedIntent == "不应调用" || response.intent.name == test.expectedIntent
                    val clarify = response.needsClarification == test.shouldClarify
                    val explanation = response.coachReplyChinese.isNotBlank() && (response.naturalEnglish == null || response.naturalnessPoints.isNotEmpty())
                    val reference = if(test.referenceEnglish.startsWith("不要求固定英文")) true else referenceOverlap(test.referenceEnglish,response.naturalEnglish)>=.45
                    autoResults += AutoResult(test.caseId,test.title,intent&&clarify&&explanation&&reference,seconds,response.intent.name,response.naturalEnglish,null)
                }.onFailure { autoResults += AutoResult(test.caseId,test.title,false,seconds,null,null,it.message) }
            }
            autoCurrent=null; autoRunning=false
        }
    }
    fun cancelAutomatic(){autoJob?.cancel();autoCurrent=null;autoRunning=false}
    fun testConnection(){connectionResult="正在测试…";viewModelScope.launch{runCatching{withContext(Dispatchers.IO){service.rewrite("你好，我想确认一下明天的会议。")}}.onSuccess{connectionResult="连接成功：${it.naturalEnglish?:it.coachReplyChinese}"}.onFailure{connectionResult="连接失败：${it.message}"}}}

    fun runManual(test: TestCase) {
        selectedManual = test
        if (test.inputMode.contains("系统")) { lastManualSeconds = 0.0;lastManualLlmSeconds=0.0; pendingManual = test to null; return }
        val clean=draft.trim(); if(clean.isEmpty()){error="请先录音或输入实际内容。";return}
        isThinking=true; viewModelScope.launch { val start=System.nanoTime(); val result=runCatching { withContext(Dispatchers.IO){service.rewrite(clean,if(test.context=="无") emptyList() else listOf(ChatTurn("user","前置上下文：${test.context}")))} };lastManualLlmSeconds=(System.nanoTime()-start)/1e9;lastManualSeconds=lastManualLlmSeconds+pendingSpeechSeconds+pendingFinalizationSeconds; result.onSuccess{pendingManual=test to it}.onFailure{error=it.message;pendingManual=test to null};isThinking=false }
    }
    fun saveManual(test: TestCase,response:RewriteResponse?,asr:Int?,meaning:Int?,naturalness:Int?,explanation:Int?,interaction:Int,passed:Boolean,notes:String){ evaluation.addManual(ManualRecord(test.caseId,test.title,draft,response?.intent?.name,response?.naturalEnglish,response?.coachReplyChinese,asr,meaning,naturalness,explanation,interaction,passed,notes,pendingSpeechSeconds,pendingFinalizationSeconds,lastManualLlmSeconds,lastManualSeconds));pendingManual=null }
    fun shareFile(file: File): File = file
    private fun referenceOverlap(reference:String,actual:String?):Double{if(actual.isNullOrBlank())return 0.0;val split={s:String->s.lowercase().split(Regex("[^a-z0-9]+" )).filter{it.isNotBlank()}.toSet()};val expected=split(reference);return if(expected.isEmpty())1.0 else expected.intersect(split(actual)).size.toDouble()/expected.size}
    fun clearConversation(){messages.clear();player.stop();rehearsal=null;learningCapsuleId=null;learningActivity=null;learningPrompt=null;activeConversationCapsuleId=null;autoSavedCapsuleTitle=null;pendingProposal=null}
    fun savePendingCapsule(){pendingProposal?.let{(source,proposal)->selectedCapsule=knowledge.save(proposal,source)};pendingProposal=null}
    fun dismissPendingCapsule(){pendingProposal=null}
    fun openCapsule(capsule:ScenarioCapsule){selectedCapsule=capsule;page=AppPage.CAPSULE_DETAIL}
    fun practiceCapsule(capsule:ScenarioCapsule){
        prepareTheater(capsule)
    }
    fun recallCapsule(capsule:ScenarioCapsule, answer:String){
        val clean=answer.trim();if(clean.isBlank()){error="请先不看答案，输入或说出你记得的表达。";return}
        learningCapsuleId=capsule.id;learningActivity="recall"
        rehearsal=RehearsalUpdate(true,"recall","口语教练",capsule.goal,null,null,
            turn=0,referenceExpression=capsule.expressions.firstOrNull())
        page=AppPage.CHAT;send(clean)
    }
    fun prepareRecall(capsule:ScenarioCapsule){
        learningCapsuleId=capsule.id;learningActivity="recall"
        rehearsal=RehearsalUpdate(true,"recall","口语教练",capsule.goal,null,null,
            turn=0,referenceExpression=capsule.expressions.firstOrNull())
        learningPrompt="回忆任务：${capsule.goal}。先不看答案，用英文说出一句核心表达。"
        draft="";messages.clear();page=AppPage.CHAT
    }
    fun transferCapsule(capsule:ScenarioCapsule){
        learningCapsuleId=capsule.id;learningActivity="transfer"
        rehearsal=RehearsalUpdate(true,"transfer","新场景中的对话对象",capsule.goal,null,null,
            turn=0,variation="更换关系或沟通渠道",referenceExpression=capsule.expressions.firstOrNull())
        page=AppPage.CHAT;send("请只改变一个变量，为“${capsule.title}”生成迁移任务。先不要展示参考答案，让我直接回答。")
    }
    fun handleSuggestedAction(action:String){
        val capsule=selectedCapsule
        when{
            capsule!=null && action.contains("迁移") -> transferCapsule(capsule)
            capsule!=null && action.contains("演练") -> practiceCapsule(capsule)
            else -> send(action)
        }
    }
    fun confirmRealUse(capsule:ScenarioCapsule,note:String){
        knowledge.recordEvidence(capsule.id,"realWorldUse",true,note.ifBlank{"用户确认已在真实交流中使用"})
        selectedCapsule=knowledge.capsules.firstOrNull{it.id==capsule.id}
    }
    fun prepareTheater(capsule: ScenarioCapsule, parentNode: DialogueNode? = null) {
        selectedCapsule = capsule
        theaterDefinition = capsule.sceneDefinition
        theaterParentNodeId = parentNode?.id
        theaterCurrentNodeId = parentNode?.id
        theaterBranchId = if (parentNode == null && capsule.dialogueNodes.isEmpty()) "main" else "branch-${parentNode?.id?.take(6) ?: "new"}-${System.currentTimeMillis()}"
        theaterCompleted = false
        page = AppPage.SCENE_SETUP
    }
    fun updateTheaterDefinition(definition: SceneDefinition) { theaterDefinition = definition }
    fun startTheater(mode: RehearsalMode) {
        val capsule = selectedCapsule ?: return
        val definition = theaterDefinition ?: capsule.sceneDefinition
        knowledge.updateSceneDefinition(capsule.id, definition)
        selectedCapsule = knowledge.capsules.firstOrNull { it.id == capsule.id }
        theaterMode = mode
        learningCapsuleId = capsule.id; learningActivity = "theater"
        messages.clear(); player.stop(); theaterCompleted = false
        val parentState = theaterParentNodeId?.let { id -> capsule.dialogueNodes.firstOrNull { it.id == id }?.sceneState }
        rehearsal = RehearsalUpdate(
            active = true, stage = "theater", role = definition.roleName, goal = definition.userGoal,
            aiTurn = null, debrief = null, turn = parentState?.turn ?: 0, variation = "动态小剧场",
            referenceExpression = capsule.expressions.firstOrNull(), mode = mode,
            sceneDefinition = definition, sceneState = parentState ?: SceneStateSnapshot(stance = definition.initialStance),
            parentNodeId = theaterParentNodeId, branchId = theaterBranchId
        )
        page = AppPage.SCENE_THEATER
        send("SCENE_START：开始小剧场《${capsule.title}》。保持角色设定，先以${definition.roleName}身份自然开场。")
    }
    fun switchTheaterMode(mode: RehearsalMode) {
        theaterMode = mode
        rehearsal = rehearsal?.copy(mode = mode)
    }
    fun continuePastSoftLimit() {
        val current = rehearsal ?: return
        val definition = current.sceneDefinition?.copy(maxTurns = maxOf(current.sceneDefinition.maxTurns, current.turn + 3))
        rehearsal = current.copy(
            sceneDefinition = definition,
            sceneState = current.sceneState?.copy(status = "continuing"),
            endingDecision = EndingDecision("continuing", "用户选择继续彩排", true)
        )
        theaterDefinition = definition
        theaterCompleted = false
    }
    fun endTheater() {
        if (isThinking) return
        val capsuleId = learningCapsuleId
        if (capsuleId != null) {
            knowledge.markRehearsed(capsuleId)
            selectedCapsule = knowledge.capsules.firstOrNull { it.id == capsuleId }
        }
        send("SCENE_END：用户主动结束。请只根据已发生的对话生成集中复盘和唯一下一任务，不要虚构表现。")
    }
    fun closeTheaterToCapsule() { page = AppPage.CAPSULE_DETAIL }
    fun openBranchTree(capsule: ScenarioCapsule) { selectedCapsule = capsule; page = AppPage.BRANCH_TREE }
    fun openHandbook(capsule: ScenarioCapsule) { selectedCapsule = capsule; page = AppPage.HANDBOOK }
    fun reviewCapsule(capsule:ScenarioCapsule,rating:Int){viewModelScope.launch{val review=withContext(Dispatchers.IO){service.scheduleReview(capsule,rating)};knowledge.updateReview(capsule.id,review);selectedCapsule=knowledge.capsules.firstOrNull{it.id==capsule.id}}}
    fun exportKnowledge():File=File(getApplication<Application>().cacheDir,"exports").apply{mkdirs()}.resolve("scenario-capsules.json").apply{writeText(knowledge.exportJson())}
    override fun onCleared(){speech.destroy();player.shutdown();super.onCleared()}
}
