package com.example.nativeenglish

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import java.io.File
import java.time.Instant

@Composable
fun CapsulesScreen(vm: MainViewModel) {
    var query by remember { mutableStateOf("") }
    val items = vm.knowledge.capsules.filter { capsule ->
        query.isBlank() || listOf(capsule.title,capsule.summary,capsule.goal,capsule.tags.joinToString(" ")).any { it.contains(query, true) }
    }
    Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        OutlinedTextField(query,{query=it},label={Text("搜索场景、目标或表达")},leadingIcon={Icon(Icons.Default.Search,null)},singleLine=true,modifier=Modifier.fillMaxWidth())
        if(items.isEmpty()) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Column(horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.Default.AutoStories,null,tint=Color(0xFF2563EB),modifier=Modifier.size(48.dp));Spacer(Modifier.height(12.dp));Text(if(query.isBlank())"完成一个真实场景后生成你的第一颗胶囊" else "没有匹配的场景",fontWeight=FontWeight.Bold);Text("胶囊既是可查看的沟通手册，也是实战演练入口。",color=Color.Gray)}}
        else LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp)){
            items(items,key={it.id}){capsule->CapsuleCard(capsule){vm.openCapsule(capsule)}}
        }
    }
}

@Composable private fun CapsuleCard(capsule:ScenarioCapsule,onClick:()->Unit){
    Surface(onClick=onClick,shape=RoundedCornerShape(18.dp),color=Color.White,tonalElevation=1.dp){
        Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically){
            Surface(shape=RoundedCornerShape(14.dp),color=Color(0xFFDBEAFE)){Icon(Icons.Default.Forum,null,tint=Color(0xFF2563EB),modifier=Modifier.padding(14.dp))}
            Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text(capsule.title,fontWeight=FontWeight.Bold,fontSize=17.sp);Text(capsule.summary,color=Color.Gray,maxLines=2);Spacer(Modifier.height(5.dp));Text("${capsule.capabilityStage.label} · 下一步：${capsule.nextAction}",fontSize=12.sp,color=Color(0xFF2563EB),maxLines=2)};Icon(Icons.Default.ChevronRight,null,tint=Color.Gray)
        }
    }
}

@Composable
fun CapsuleDetailScreen(vm:MainViewModel){
    val capsule=vm.selectedCapsule?:return
    var confirmDelete by remember{mutableStateOf(false)}
    var confirmUse by remember{mutableStateOf(false)}
    var useNote by remember{mutableStateOf("")}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        GuideCard("场景目标"){Text(capsule.summary);InfoLine("关系",capsule.relationship);InfoLine("目标",capsule.goal);InfoLine("策略",capsule.strategy)}
        GuideCard("马上要用"){
            Text("先选一句能直接说出口的表达。",color=Color.Gray,fontSize=13.sp)
            capsule.expressions.take(3).forEachIndexed{i,text->
                Text(when(i){0->"自然版";1->"更温和";else->"更坚定"},fontSize=12.sp,color=Color(0xFF2563EB))
                Text(text,fontWeight=FontWeight.SemiBold)
                Row{TextButton(onClick={vm.player.speak(listOf(SpokenSegment("en-US",text)))}){Icon(Icons.AutoMirrored.Filled.VolumeUp,null);Text("听一遍")}}
                if(i< capsule.expressions.take(3).lastIndex)HorizontalDivider()
            }
            capsule.learningPoints.firstOrNull()?.let{Text("关键区别：$it",color=Color.Gray,fontSize=13.sp)}
        }
        GuideCard("我想练会"){
            InfoLine("当前能力",capsule.capabilityStage.label)
            Text("下一步只练一件事：${capsule.nextAction}",color=Color.Gray)
            Button(onClick={vm.prepareTheater(capsule)},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.TheaterComedy,null);Spacer(Modifier.width(6.dp));Text("进入实战小剧场")}
            OutlinedButton(onClick={vm.openBranchTree(capsule)},modifier=Modifier.fillMaxWidth()){Text("查看剧情分支（${capsule.dialogueNodes.count { it.isKeyNode }}个关键点）")}
            OutlinedButton(onClick={vm.openHandbook(capsule)},modifier=Modifier.fillMaxWidth()){Text("打开自生长沟通手册")}
            OutlinedButton(onClick={vm.transferCapsule(capsule)},modifier=Modifier.fillMaxWidth()){Text("换一个条件，练习迁移")}
            TextButton(onClick={confirmUse=true},modifier=Modifier.fillMaxWidth()){Text("我已经在真实交流中用过")}
        }
        GuideCard("可复用语言点"){capsule.learningPoints.forEach{Text("• $it")}}
        if(capsule.scenePathNotes.isNotEmpty())GuideCard("剧情规划"){capsule.scenePathNotes.takeLast(12).forEach{Text("• $it",fontSize=13.sp)}}
        if(capsule.tags.isNotEmpty())GuideCard("标签"){Text(capsule.tags.joinToString(" · "),color=Color.Gray)}
        TextButton(onClick={confirmDelete=true},modifier=Modifier.fillMaxWidth()){Text("删除胶囊",color=Color.Red)}
    }
    if(confirmDelete)AlertDialog(onDismissRequest={confirmDelete=false},title={Text("删除这个场景胶囊？")},text={Text("删除后只能通过之前导出的JSON恢复。")},dismissButton={TextButton(onClick={confirmDelete=false}){Text("取消")}},confirmButton={Button(onClick={vm.knowledge.delete(capsule.id);vm.selectedCapsule=null;vm.page=AppPage.CAPSULES}){Text("删除")}})
    if(confirmUse)AlertDialog(onDismissRequest={confirmUse=false},title={Text("记录一次真实使用")},text={OutlinedTextField(useNote,{useNote=it},label={Text("结果或困难（可选）")})},dismissButton={TextButton(onClick={confirmUse=false}){Text("取消")}},confirmButton={Button(onClick={vm.confirmRealUse(capsule,useNote);confirmUse=false}){Text("确认记录")}})
}

@Composable
fun SceneSetupScreen(vm: MainViewModel) {
    val capsule = vm.selectedCapsule ?: return
    var definition by remember(capsule.id) { mutableStateOf(vm.theaterDefinition ?: capsule.sceneDefinition) }
    var editing by remember(capsule.id) { mutableStateOf(false) }
    fun update(value: SceneDefinition) { definition = value; vm.updateTheaterDefinition(value) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GuideCard("这次小剧场") {
            Text(definition.background, fontWeight = FontWeight.SemiBold)
            InfoLine("你和谁练", "${definition.roleName} · ${definition.relationship}")
            InfoLine("你的目标", definition.userGoal)
            InfoLine("角色立场", definition.initialStance)
            Text("最长 ${definition.maxTurns} 轮；目标达成、明确失败或剧情自然收束时会提前结束。", fontSize = 12.sp, color = Color.Gray)
            TextButton(onClick = { editing = !editing }) { Text(if (editing) "收起场景设置" else "需要时修改场景设置") }
            if (editing) {
                Text("只需修改真正影响剧情的内容。", color = Color.Gray, fontSize = 13.sp)
                OutlinedTextField(definition.background, { update(definition.copy(background = it)) }, label = { Text("背景") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                OutlinedTextField(definition.roleName, { update(definition.copy(roleName = it)) }, label = { Text("AI扮演") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(definition.relationship, { update(definition.copy(relationship = it)) }, label = { Text("你们的关系") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(definition.userGoal, { update(definition.copy(userGoal = it)) }, label = { Text("你的沟通目标") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                OutlinedTextField(definition.roleGoal, { update(definition.copy(roleGoal = it)) }, label = { Text("角色自己的目标") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                OutlinedTextField(definition.initialStance, { update(definition.copy(initialStance = it)) }, label = { Text("角色初始态度") }, modifier = Modifier.fillMaxWidth())
            }
        }
        Text("选择这一次怎么练", fontWeight = FontWeight.Bold, fontSize = 20.sp)
        RehearsalMode.entries.forEach { mode ->
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { vm.startTheater(mode) },
                shape = RoundedCornerShape(18.dp), color = if (mode == RehearsalMode.immersion) Color(0xFFEEF4FF) else Color(0xFFFFF3E8),
                tonalElevation = 1.dp
            ) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (mode == RehearsalMode.immersion) Icons.Default.TheaterComedy else Icons.Default.School, null, tint = if (mode == RehearsalMode.immersion) Color(0xFF2563EB) else Color(0xFFD46618))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) { Text(mode.label, fontWeight = FontWeight.Bold, fontSize = 17.sp); Text(mode.subtitle, color = Color.Gray, fontSize = 13.sp) }
                    Icon(Icons.Default.ChevronRight, "开始")
                }
            }
        }
        Text("每次进入都重新选择；演练中可以切换，不会清空剧情。", color = Color.Gray, fontSize = 12.sp)
    }
}

@Composable
fun SceneTheaterScreen(vm: MainViewModel) {
    val capsule = vm.selectedCapsule ?: return
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) vm.toggleRecording() else vm.error = "请允许麦克风权限，仍可使用文字输入。"
    }
    val currentNodes = capsule.dialogueNodes.filter { it.branchId == (vm.rehearsal?.branchId ?: "main") }
    Column(Modifier.fillMaxSize().background(Color(0xFFF4F1ED))) {
        Column(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("你和${vm.rehearsal?.role ?: capsule.sceneDefinition.roleName}", fontWeight = FontWeight.Bold); Text("目标：${vm.rehearsal?.goal ?: capsule.goal}", fontSize = 12.sp, color = Color.Gray, maxLines = 2) }
                TextButton(onClick = vm::endTheater) { Text("结束并复盘") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RehearsalMode.entries.forEach { mode -> FilterChip(selected = vm.theaterMode == mode, onClick = { vm.switchTheaterMode(mode) }, label = { Text(mode.label) }) }
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFFFF9E9)) {
                    Text("${capsule.sceneDefinition.background}\n角色初始态度：${capsule.sceneDefinition.initialStance}", Modifier.padding(14.dp), fontSize = 13.sp, color = Color(0xFF665A3A))
                }
            }
            items(vm.messages.filterNot { it.user && (it.text.contains("SCENE_START") || it.text.contains("SCENE_END")) }, key = { it.id }) { message ->
                if (message.user) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Text(message.text, Modifier.widthIn(max = 290.dp).background(Color(0xFF2563EB), RoundedCornerShape(18.dp)).padding(14.dp), color = Color.White) }
                } else {
                    val update = message.response?.rehearsalUpdate
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!update?.aiTurn.isNullOrBlank()) {
                            Surface(shape = RoundedCornerShape(18.dp), color = Color.White) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(capsule.sceneDefinition.roleName, fontSize = 12.sp, color = Color.Gray)
                                    Text(update?.aiTurn.orEmpty(), fontSize = 17.sp)
                                    Text("态度：${update?.sceneState?.stance ?: "保持设定"} · 第${update?.turn ?: 0}个有效回合", fontSize = 11.sp, color = Color.Gray)
                                }
                            }
                        }
                        if (vm.theaterMode == RehearsalMode.coached && update?.coachFeedback != null) {
                            Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFEAF2FF)) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("教练提示 · ${update.coachFeedback.category}", fontWeight = FontWeight.Bold, color = Color(0xFF2563EB), fontSize = 13.sp)
                                    if (update.coachFeedback.improved.isNotBlank() && update.coachFeedback.improved != update.coachFeedback.original) Text(update.coachFeedback.improved, fontWeight = FontWeight.SemiBold)
                                    Text(update.coachFeedback.explanationChinese, color = Color.DarkGray, fontSize = 13.sp)
                                }
                            }
                        }
                        if (update?.endingDecision?.status == "softLimit") {
                            GuideCard("已完成8个有效回合") {
                                Text("你可以继续让剧情发展，或现在结束并生成集中复盘。")
                                Button(onClick = vm::continuePastSoftLimit, modifier = Modifier.fillMaxWidth()) { Text("继续彩排") }
                                OutlinedButton(onClick = vm::endTheater, modifier = Modifier.fillMaxWidth()) { Text("结束并复盘") }
                            }
                        }
                    }
                }
            }
            if (vm.isThinking) item { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("角色正在回应…") } }
            if (currentNodes.isNotEmpty() && !vm.theaterCompleted) item {
                TextButton(onClick = { vm.knowledge.markNodeForReplay(capsule.id, currentNodes.last().id) }) { Text("标记上一轮，稍后从这里重练") }
            }
            if (vm.theaterCompleted) item {
                GuideCard("本次小剧场已收束") {
                    Text(vm.rehearsal?.endingDecision?.reason.orEmpty().ifBlank { "现在可以查看剧情路线和完整语言复盘。" })
                    vm.rehearsal?.debriefReport?.let { report ->
                        Text(report.outcome, fontWeight = FontWeight.Bold)
                        Text(report.outcomeReason, color = Color.Gray, fontSize = 13.sp)
                        report.whatWorked.forEach { Text("✓ $it") }
                        if (report.bestLine.isNotBlank()) Text("最佳表达：${report.bestLine}", fontWeight = FontWeight.SemiBold)
                        if (report.priorityCorrection.isNotBlank()) { Text("优先改进：${report.priorityCorrection}"); Text(report.improvedLine, color = Color(0xFF2563EB)) }
                        report.nextTask?.let { Text("下一步：${it.prompt}", color = Color(0xFF2563EB), fontSize = 13.sp) }
                    }
                    Button(onClick = { vm.openBranchTree(vm.selectedCapsule ?: capsule) }, modifier = Modifier.fillMaxWidth()) { Text("查看剧情分支") }
                    OutlinedButton(onClick = { vm.openHandbook(vm.selectedCapsule ?: capsule) }, modifier = Modifier.fillMaxWidth()) { Text("打开沟通手册") }
                }
            }
        }
        if (!vm.theaterCompleted) {
            Row(Modifier.fillMaxWidth().background(Color.White).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(text, { text = it }, placeholder = { Text("用英语回应角色…") }, modifier = Modifier.weight(1f), maxLines = 4)
                IconButton(onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.toggleRecording() else permission.launch(Manifest.permission.RECORD_AUDIO)
                }) { Icon(if (vm.isRecording) Icons.Default.StopCircle else Icons.Default.Mic, "语音输入", tint = if (vm.isRecording) Color.Red else Color(0xFF2563EB)) }
                IconButton(onClick = { if (text.isNotBlank()) { vm.send(text); text = "" } }, enabled = text.isNotBlank() && !vm.isThinking) { Icon(Icons.AutoMirrored.Filled.Send, "发送") }
            }
            LaunchedEffect(vm.draft) { if (vm.draft.isNotBlank()) text = vm.draft }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun BranchTreeScreen(vm: MainViewModel) {
    val capsule = vm.selectedCapsule ?: return
    var selected by remember { mutableStateOf<DialogueNode?>(null) }
    var comparison by remember { mutableStateOf<BranchComparison?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var translation by remember { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { zoom, pan, _ -> scale = (scale * zoom).coerceIn(.65f, 1.8f); translation += pan }
    val nodes = capsule.dialogueNodes.sortedWith(compareBy<DialogueNode> { it.turn }.thenBy { it.createdAt })
    val lanes = nodes.map { it.branchId }.distinct().ifEmpty { listOf("main") }
    if (nodes.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("完成一次小剧场后，这里会长出第一条剧情路线。", color = Color.Gray) }
        return
    }
    val positions = nodes.mapIndexed { index, node -> node.id to Pair((24 + lanes.indexOf(node.branchId) * 230).dp, (24 + index * 150).dp) }.toMap()
    val width = (lanes.size * 230 + 40).coerceAtLeast(360).dp
    val height = (nodes.size * 150 + 80).coerceAtLeast(560).dp
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize().background(Color(0xFFF5F6FA)).transformable(transform)) {
        Box(Modifier.size(width, height).graphicsLayer(scaleX = scale, scaleY = scale, translationX = translation.x, translationY = translation.y)) {
            Canvas(Modifier.matchParentSize()) {
                nodes.forEach { node ->
                    val child = positions[node.id] ?: return@forEach
                    val parent = node.parentNodeId?.let(positions::get) ?: return@forEach
                    with(density) {
                        drawLine(Color(0xFF9AA7BD), Offset(parent.first.toPx() + 100.dp.toPx(), parent.second.toPx() + 96.dp.toPx()), Offset(child.first.toPx() + 100.dp.toPx(), child.second.toPx()), strokeWidth = 3.dp.toPx())
                    }
                }
            }
            nodes.forEach { node ->
                val position = positions.getValue(node.id)
                Surface(
                    modifier = Modifier.offset(position.first, position.second).width(200.dp).clickable { selected = node },
                    shape = RoundedCornerShape(16.dp), color = if (node.isKeyNode) Color(0xFFFFF4D6) else Color.White,
                    shadowElevation = 2.dp
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("第${node.turn}轮 · ${if (node.branchId == "main") "主路线" else "新分支"}", color = Color(0xFF2563EB), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(node.userText, maxLines = 2, fontWeight = FontWeight.SemiBold)
                        Text("→ ${node.sceneState.stance}", maxLines = 1, color = Color.Gray, fontSize = 12.sp)
                        if (node.isKeyNode) Text("关键练习点", color = Color(0xFFB76B00), fontSize = 11.sp)
                    }
                }
            }
        }
        Surface(Modifier.align(Alignment.TopEnd).padding(12.dp), shape = RoundedCornerShape(12.dp), color = Color.White.copy(alpha = .92f)) {
            Text("双指缩放 · 拖动查看", Modifier.padding(horizontal = 10.dp, vertical = 7.dp), fontSize = 12.sp, color = Color.Gray)
        }
    }
    selected?.let { node ->
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            Column(Modifier.padding(20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("第${node.turn}轮", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text("你说：${node.userText}")
                Text("${capsule.sceneDefinition.roleName}：${node.roleReply}", color = Color.DarkGray)
                node.feedback?.let { feedback -> Text("推荐：${feedback.improved}", color = Color(0xFF2563EB), fontWeight = FontWeight.SemiBold); Text(feedback.explanationChinese, fontSize = 13.sp, color = Color.Gray) }
                if (node.keyReason.isNotBlank()) Text("为什么值得重练：${node.keyReason}", fontSize = 13.sp)
                Button(onClick = { selected = null; vm.prepareTheater(capsule, node) }, modifier = Modifier.fillMaxWidth()) { Text("从这里重新回答") }
                if (capsule.dialogueNodes.filter { it.parentNodeId == node.parentNodeId }.map { it.branchId }.distinct().size >= 2) {
                    OutlinedButton(onClick = { comparison = vm.knowledge.compareSiblingBranches(capsule.id, node.parentNodeId) }, modifier = Modifier.fillMaxWidth()) { Text("比较同一节点的两条路线") }
                }
                comparison?.let { result ->
                    GuideCard("路线比较") {
                        Text(result.relationshipEffect)
                        Text(result.goalEffect)
                        Text("关键差异：${result.keyDifference}", fontSize = 13.sp)
                        Text("更适合当前目标：${result.betterForCurrentGoal} · ${result.reason}", color = Color(0xFF2563EB), fontSize = 13.sp)
                    }
                }
                OutlinedButton(onClick = { vm.player.speak(listOf(SpokenSegment("en-US", node.feedback?.improved?.ifBlank { node.userText } ?: node.userText))) }, modifier = Modifier.fillMaxWidth()) { Text("听推荐表达") }
                OutlinedButton(onClick = { selected = null; vm.prepareTheater(capsule, node) }, modifier = Modifier.fillMaxWidth()) { Text("只改变一个条件做迁移") }
            }
        }
    }
}

@Composable
fun HandbookScreen(vm: MainViewModel) {
    val capsule = vm.selectedCapsule ?: return
    val handbook = capsule.handbook
    var recommended by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!recommended, { recommended = false }, { Text("我的实战") })
            FilterChip(recommended, { recommended = true }, { Text("推荐范例") })
        }
        if (recommended) {
            GuideCard("优化后的参考对话") {
                val dialogue = handbook.referenceDialogue.ifEmpty { capsule.expressions.flatMap { listOf("You: $it", "${capsule.sceneDefinition.roleName}: …") } }
                dialogue.forEach { Text(it) }
            }
        } else {
            GuideCard("剧情发展") { handbook.storyline.ifEmpty { listOf("完成小剧场后自动整理剧情脉络。") }.forEach { Text("• $it") } }
            GuideCard("关键转折") { handbook.turningPoints.ifEmpty { listOf("尚未形成关键分支。") }.forEach { Text("• $it") } }
            GuideCard("你的原话与优化") {
                capsule.dialogueNodes.takeLast(8).forEach { node ->
                    Text("你说：${node.userText}", fontSize = 13.sp)
                    node.feedback?.improved?.takeIf { it != node.userText }?.let { Text("推荐：$it", color = Color(0xFF2563EB), fontWeight = FontWeight.SemiBold) }
                    node.feedback?.explanationChinese?.let { Text(it, color = Color.Gray, fontSize = 12.sp) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { vm.player.speak(listOf(SpokenSegment("en-US", node.feedback?.improved ?: node.userText))) }) { Text("听") }
                        TextButton(onClick = { vm.prepareTheater(capsule, node) }) { Text("从此重练") }
                    }
                    HorizontalDivider()
                }
            }
            GuideCard("可复用表达") { (handbook.reusableExpressions + capsule.expressions).distinct().take(12).forEach { Text("• $it") } }
            GuideCard("语言与应对策略") { (handbook.languageNotes + handbook.responseStrategies + capsule.learningPoints).distinct().take(16).forEach { Text("• $it") } }
        }
        GuideCard("下一次练什么") {
            Text(capsule.nextTask?.prompt ?: "先隐藏答案主动回忆，再进入至少五轮情境应答。")
            Button(onClick = { vm.prepareRecall(capsule) }, modifier = Modifier.fillMaxWidth()) { Text("主动回忆") }
            OutlinedButton(onClick = { vm.transferCapsule(capsule) }, modifier = Modifier.fillMaxWidth()) { Text("单变量迁移") }
        }
        Text("手册 v${handbook.version} · 所有新增内容都来自已保存的对话节点。", color = Color.Gray, fontSize = 11.sp)
    }
}

@Composable
fun ReviewCenterScreen(vm:MainViewModel){
    val due=vm.knowledge.dueCapsules()
    Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        GuideCard("今天练什么"){InfoLine("待复习",due.size.toString());Text("每次只取一个薄弱场景：先主动回忆，再由教练判断是否保留原意、是否得体。点击查看答案或自我打分不会提升能力状态。",color=Color.Gray,fontSize=13.sp)}
        if(due.isEmpty())Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Text("今天的复习已经完成 🎉",fontWeight=FontWeight.Bold)}
        else LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp)){
            items(due,key={it.id}){capsule->
                Surface(shape=RoundedCornerShape(16.dp),color=Color.White){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                    Text(capsule.title,fontWeight=FontWeight.Bold)
                    Text("目标：${capsule.goal}",color=Color.Gray)
                    Text("先不看答案，用英文说出你会怎么表达。",fontWeight=FontWeight.Medium)
                    Button(onClick={vm.prepareRecall(capsule)},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Mic,null);Spacer(Modifier.width(6.dp));Text("开始回忆（语音或文字）")}
                    TextButton(onClick={vm.openCapsule(capsule)},modifier=Modifier.fillMaxWidth()){Text("这次先查看沟通手册（不计为学会）")}
                }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(vm:MainViewModel){
    val context=LocalContext.current
    val profile=vm.knowledge.profile
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        GuideCard("学习者设置"){InfoLine("当前水平",profile.level);Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("A1-A2","A2-B1","B1-B2","B2-C1").forEach{FilterChip(profile.level==it,{vm.knowledge.updateProfile(profile.copy(level=it))},{Text(it)})}};InfoLine("英语偏好",profile.englishVariant);Row{FilterChip(profile.englishVariant=="美式英语",{vm.knowledge.updateProfile(profile.copy(englishVariant="美式英语"))},{Text("美式")});Spacer(Modifier.width(8.dp));FilterChip(profile.englishVariant=="英式英语",{vm.knowledge.updateProfile(profile.copy(englishVariant="英式英语"))},{Text("英式")})}}
        GuideCard("模型与体验"){MenuButton("模型配置",Icons.Default.Settings){vm.page=AppPage.SETTINGS};MenuButton("运行指标与导出",Icons.Default.BarChart){vm.page=AppPage.METRICS}}
        GuideCard("开发者与评测"){MenuButton("自动测评",Icons.Default.CheckCircle){vm.page=AppPage.AUTO_TESTS};MenuButton("人工真机测试",Icons.AutoMirrored.Filled.FactCheck){vm.page=AppPage.MANUAL_TESTS}}
        GuideCard("个人知识库"){InfoLine("场景胶囊",vm.knowledge.capsules.size.toString());Button(onClick={shareKnowledge(context,vm.exportKnowledge())},modifier=Modifier.fillMaxWidth()){Text("导出知识库JSON")};Text("导出包含你的场景和表达，仅分享给可信人员。原始录音不会被保存。",color=Color.Gray,fontSize=13.sp)}
    }
}

@Composable private fun GuideCard(title:String,content:@Composable ColumnScope.()->Unit){Surface(shape=RoundedCornerShape(16.dp),color=Color.White,modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){Text(title,fontWeight=FontWeight.Bold,fontSize=17.sp);content()}}}
@Composable private fun InfoLine(label:String,value:String){Row(Modifier.fillMaxWidth()){Text(label);Spacer(Modifier.weight(1f));Text(value,color=Color.Gray)}}
@Composable private fun MenuButton(label:String,icon:androidx.compose.ui.graphics.vector.ImageVector,onClick:()->Unit){TextButton(onClick=onClick,modifier=Modifier.fillMaxWidth()){Icon(icon,null);Spacer(Modifier.width(8.dp));Text(label,Modifier.weight(1f));Icon(Icons.Default.ChevronRight,null)}}
private fun shareKnowledge(context:android.content.Context,file:File){val uri=FileProvider.getUriForFile(context,"${context.packageName}.files",file);context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply{type="application/json";putExtra(Intent.EXTRA_STREAM,uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)},"导出个人知识库"))}
