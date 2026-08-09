package com.example.nativeenglish

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { NativeEnglishApp() } }
}

private val Blue = Color(0xFF2563EB)
private val Grouped = Color(0xFFF2F2F7)
private val Paper = Color(0xFFFFFCF8)
private val Ink = Color(0xFF171717)
private val Muted = Color(0xFF6B7280)
private val Coral = Color(0xFFFF5B45)

@Composable
fun NativeEnglishApp(vm: MainViewModel = viewModel()) {
    BackHandler(enabled = vm.page == AppPage.CAPSULE_DETAIL || vm.page in listOf(AppPage.SCENE_SETUP, AppPage.SCENE_THEATER, AppPage.BRANCH_TREE, AppPage.HANDBOOK, AppPage.SETTINGS, AppPage.METRICS, AppPage.AUTO_TESTS, AppPage.MANUAL_TESTS) || (vm.page == AppPage.CHAT && (vm.messages.isNotEmpty() || vm.learningPrompt != null))) {
        when {
            vm.page == AppPage.CAPSULE_DETAIL -> vm.page = AppPage.CAPSULES
            vm.page == AppPage.SCENE_THEATER -> vm.closeTheaterToCapsule()
            vm.page in listOf(AppPage.SCENE_SETUP, AppPage.BRANCH_TREE, AppPage.HANDBOOK) -> vm.page = AppPage.CAPSULE_DETAIL
            vm.page == AppPage.CHAT -> vm.clearConversation()
            else -> vm.page = AppPage.PROFILE
        }
    }
    MaterialTheme(colorScheme = lightColorScheme(primary = Blue, background = Paper, surface = Paper)) {
        Scaffold(topBar = { if (vm.page != AppPage.CHAT) AppBar(vm) }, bottomBar = { MainBottomBar(vm) }) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                when (vm.page) {
                    AppPage.CHAT -> ChatScreen(vm)
                    AppPage.CAPSULES -> CapsulesScreen(vm)
                    AppPage.CAPSULE_DETAIL -> CapsuleDetailScreen(vm)
                    AppPage.SCENE_SETUP -> SceneSetupScreen(vm)
                    AppPage.SCENE_THEATER -> SceneTheaterScreen(vm)
                    AppPage.BRANCH_TREE -> BranchTreeScreen(vm)
                    AppPage.HANDBOOK -> HandbookScreen(vm)
                    AppPage.REVIEW -> ReviewCenterScreen(vm)
                    AppPage.PROFILE -> ProfileScreen(vm)
                    AppPage.SETTINGS -> SettingsScreen(vm)
                    AppPage.METRICS -> MetricsScreen(vm)
                    AppPage.AUTO_TESTS -> AutoTestsScreen(vm)
                    AppPage.MANUAL_TESTS -> ManualTestsScreen(vm)
                }
            }
        }
        vm.error?.let { AlertDialog(onDismissRequest={vm.error=null},confirmButton={TextButton(onClick={vm.error=null}){Text("好")}},title={Text("提示")},text={Text(it)}) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun AppBar(vm: MainViewModel) {
    val primary = vm.page in listOf(AppPage.CHAT,AppPage.CAPSULES,AppPage.REVIEW,AppPage.PROFILE)
    val title=when(vm.page){AppPage.CHAT->"AI情境英语教练";AppPage.CAPSULES->"场景胶囊";AppPage.CAPSULE_DETAIL->vm.selectedCapsule?.title?:"胶囊详情";AppPage.SCENE_SETUP->"小剧场预告";AppPage.SCENE_THEATER->"实战小剧场";AppPage.BRANCH_TREE->"剧情分支";AppPage.HANDBOOK->"沟通手册";AppPage.REVIEW->"今日复习";AppPage.PROFILE->"我的";AppPage.SETTINGS->"模型配置";AppPage.METRICS->"评测与导出";AppPage.AUTO_TESTS->"自动测评";AppPage.MANUAL_TESTS->"人工测试"}
    TopAppBar(title={Text(title)}, navigationIcon={
        when { vm.page==AppPage.CHAT -> IconButton(onClick=vm::clearConversation){Icon(Icons.Default.Edit,"新对话")}
            !primary -> IconButton(onClick={
                when(vm.page){
                    AppPage.CAPSULE_DETAIL -> vm.page=AppPage.CAPSULES
                    AppPage.SCENE_THEATER -> vm.closeTheaterToCapsule()
                    AppPage.SCENE_SETUP,AppPage.BRANCH_TREE,AppPage.HANDBOOK -> vm.page=AppPage.CAPSULE_DETAIL
                    else -> vm.page=AppPage.PROFILE
                }
            }){Icon(Icons.AutoMirrored.Filled.ArrowBack,"返回")}
        }
    })
}

@Composable private fun MainBottomBar(vm:MainViewModel){
    if(vm.page !in listOf(AppPage.CHAT,AppPage.CAPSULES,AppPage.REVIEW,AppPage.PROFILE))return
    NavigationBar(containerColor=Paper,tonalElevation=0.dp){
        listOf(Triple(AppPage.CHAT,Icons.Default.RadioButtonChecked,"场景"),Triple(AppPage.CAPSULES,Icons.Default.AutoStories,"胶囊"),Triple(AppPage.REVIEW,Icons.Default.Replay,"复习"),Triple(AppPage.PROFILE,Icons.Default.Person,"我的")).forEach{(page,icon,label)->
            NavigationBarItem(
                selected=vm.page==page,
                onClick={vm.page=page},
                icon={Icon(icon,label)},
                label={Text(label)},
                colors=NavigationBarItemDefaults.colors(
                    selectedIconColor=Blue,selectedTextColor=Blue,
                    indicatorColor=Blue.copy(alpha=.10f),
                    unselectedIconColor=Color(0xFF49454F),unselectedTextColor=Color(0xFF49454F)
                )
            )
        }
    }
}

@Composable private fun ChatScreen(vm: MainViewModel) {
    if (vm.messages.isEmpty()) {
        SceneLauncherHome(vm)
        return
    }
    Column(Modifier.fillMaxSize().background(Grouped)) {
        Row(
            Modifier.fillMaxWidth().background(Paper).padding(horizontal=8.dp,vertical=8.dp),
            verticalAlignment=Alignment.CenterVertically
        ) {
            IconButton(onClick=vm::clearConversation){Icon(Icons.AutoMirrored.Filled.ArrowBack,"返回场景首页")}
            Column(Modifier.weight(1f)){Text("场景对话",fontWeight=FontWeight.Bold,fontSize=17.sp);Text("表达 · 讲解 · 排练",color=Muted,fontSize=12.sp)}
            IconButton(onClick=vm::clearConversation){Icon(Icons.Default.AddCircleOutline,"新场景")}
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            vm.autoSavedCapsuleTitle?.let{title->item{Text("已自动保存到：$title",color=Blue,fontSize=12.sp)}}
            items(vm.messages,key={it.id}) { Bubble(it,vm) }
            if(vm.isThinking)item{Row(verticalAlignment=Alignment.CenterVertically){CircularProgressIndicator(Modifier.size(20.dp));Spacer(Modifier.width(8.dp));Text("正在思考…",color=Color.Gray)}}
        }
        Composer(vm)
    }
}

@Composable private fun SceneLauncherHome(vm: MainViewModel) {
    val context=LocalContext.current
    var editing by remember{mutableStateOf(false)}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){
        if(it)vm.toggleRecording() else vm.error="请允许麦克风权限，仍可使用文字输入。"
    }
    val toggleVoice={
        if(vm.isRecording)vm.toggleRecording()
        else if(ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)vm.toggleRecording()
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
    val recent=vm.knowledge.capsules.firstOrNull()
    Column(
        Modifier.fillMaxSize().background(Paper).verticalScroll(rememberScrollState()).padding(horizontal=28.dp),
        horizontalAlignment=Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth().padding(top=20.dp),verticalAlignment=Alignment.CenterVertically){
            Text("开口之前",fontWeight=FontWeight.Bold,fontSize=24.sp,color=Ink)
            Text("  ···",fontWeight=FontWeight.Bold,fontSize=15.sp,color=Blue)
            Spacer(Modifier.weight(1f))
            IconButton(onClick={vm.page=AppPage.PROFILE}){Icon(Icons.Default.AccountCircle,"我的",tint=Ink,modifier=Modifier.size(30.dp))}
        }
        Spacer(Modifier.height(46.dp))
        Text("想对谁，说什么？",modifier=Modifier.fillMaxWidth(),fontWeight=FontWeight.Bold,fontSize=36.sp,lineHeight=44.sp,color=Ink)
        Spacer(Modifier.height(12.dp))
        Text(vm.learningPrompt ?: "说出情境，我会把关系、目的和语气一起考虑",modifier=Modifier.fillMaxWidth(),fontSize=16.sp,lineHeight=24.sp,color=if(vm.learningPrompt==null)Muted else Blue,fontWeight=if(vm.learningPrompt==null)FontWeight.Normal else FontWeight.SemiBold)
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Text("对谁说",color=Muted,fontSize=14.sp);Text("·",color=Blue);Text("想达到什么",color=Muted,fontSize=14.sp);Text("·",color=Blue);Text("希望什么语气",color=Muted,fontSize=14.sp)
        }
        Spacer(Modifier.height(30.dp))
        Box(Modifier.size(206.dp),contentAlignment=Alignment.Center){
            Box(Modifier.size(196.dp).border(1.dp,Blue.copy(alpha=.10f),CircleShape))
            Box(Modifier.size(154.dp).border(1.dp,Blue.copy(alpha=.18f),CircleShape))
            Surface(onClick=toggleVoice,shape=CircleShape,color=if(vm.isRecording)Coral else Blue,shadowElevation=2.dp,modifier=Modifier.size(112.dp)){
                Box(contentAlignment=Alignment.Center){Icon(if(vm.isRecording)Icons.Default.Stop else Icons.Default.Mic,if(vm.isRecording)"停止录音" else "开始录音",tint=Color.White,modifier=Modifier.size(48.dp))}
            }
        }
        Text(if(vm.isRecording)"正在聆听，点击停止" else if(vm.learningPrompt!=null)"点击，说出你的回忆答案" else "点击，说说发生了什么",fontWeight=FontWeight.SemiBold,fontSize=17.sp,color=Ink)
        TextButton(onClick={editing=true}){Text(if(editing||vm.draft.isNotBlank())"编辑文字草稿" else "键盘输入",color=Blue)}
        if(editing||vm.draft.isNotBlank()){
            OutlinedTextField(vm.draft,{vm.draft=it},placeholder={Text("输入中文、英文或中英混合…")},modifier=Modifier.fillMaxWidth(),minLines=2,maxLines=4,enabled=!vm.isRecording,shape=RoundedCornerShape(16.dp))
            Spacer(Modifier.height(10.dp))
            Button(onClick={vm.send()},enabled=vm.draft.isNotBlank()&&!vm.isThinking&&!vm.isRecording,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp)){Text("发送给教练")}
        } else {
            Row(
                Modifier.fillMaxWidth().clickable{vm.draft="我想委婉地劝爸爸少抽烟";editing=true}.padding(vertical=16.dp),
                verticalAlignment=Alignment.CenterVertically
            ) {Icon(Icons.Default.Lightbulb,null,tint=Muted);Spacer(Modifier.width(12.dp));Text("比如：我想委婉地劝爸爸少抽烟",color=Muted,fontSize=14.sp)}
        }
        Spacer(Modifier.height(22.dp));HorizontalDivider(color=Color(0xFFE8E4DE));Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth().clickable{
                if(recent!=null)vm.practiceCapsule(recent) else {vm.draft="我想委婉地劝爸爸少抽烟";editing=true}
            }.padding(vertical=10.dp),
            verticalAlignment=Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)){
                Text(recent?.title?:"和爸爸谈戒烟",fontWeight=FontWeight.Bold,fontSize=18.sp,color=Ink)
                Spacer(Modifier.height(5.dp));Text(if(recent!=null)"${recent.capabilityStage.label} · 下一步：${recent.nextAction}" else "示例场景 · 点击试试",color=Muted,fontSize=13.sp,maxLines=2)
            }
            Icon(Icons.Default.ChevronRight,"打开场景",tint=Muted)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable private fun Bubble(message:ConversationMessage,vm:MainViewModel){
    val clipboard=LocalClipboardManager.current;var details by remember(message.id){mutableStateOf(false)}
    Row(Modifier.fillMaxWidth(),horizontalArrangement=if(message.user)Arrangement.End else Arrangement.Start,verticalAlignment=Alignment.Top){
        if(!message.user){Surface(shape=CircleShape,color=Blue.copy(alpha=.12f)){Icon(Icons.Default.School,null,tint=Blue,modifier=Modifier.padding(7.dp).size(18.dp))};Spacer(Modifier.width(8.dp))}
        Surface(shape=RoundedCornerShape(18.dp),color=if(message.user)Blue else Color.White,modifier=Modifier.widthIn(max=330.dp)){
            Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Text(message.text,color=if(message.user)Color.White else if(message.failed)Color.Red else Color.Unspecified)
                message.response?.let{r->
                    r.requestExpression?.let{item->
                        Text("你的问题可以这样说",fontWeight=FontWeight.Bold)
                        Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(item.english,fontWeight=FontWeight.SemiBold);Text(item.chinese,color=Color.Gray,fontSize=13.sp);Text(item.explanationChinese,color=Color.Gray,fontSize=12.sp)};IconButton(onClick={vm.player.speak(listOf(SpokenSegment("en-US",item.english)))}){Icon(Icons.AutoMirrored.Filled.VolumeUp,"朗读问题")}}
                    }
                    r.naturalEnglish?.takeIf{r.requestExpression==null&&r.recommendedExpressions.isEmpty()}?.let{english->HorizontalDivider();Row(verticalAlignment=Alignment.Top){Text(english,fontWeight=FontWeight.SemiBold,fontSize=18.sp,modifier=Modifier.weight(1f));IconButton(onClick={vm.player.speak(listOf(SpokenSegment("en-US",english)))}){Icon(Icons.AutoMirrored.Filled.VolumeUp,"朗读")};IconButton(onClick={clipboard.setText(AnnotatedString(english))}){Icon(Icons.Default.ContentCopy,"复制")}}}
                    if(r.recommendedExpressions.isNotEmpty()){
                        Text("你要的表达方案",fontWeight=FontWeight.Bold)
                        r.recommendedExpressions.forEach{item->
                            Surface(shape=RoundedCornerShape(10.dp),color=Blue.copy(alpha=.05f)){
                                Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){
                                    Column(Modifier.weight(1f)){Text(item.english,fontWeight=FontWeight.SemiBold);Text(item.chinese,color=Color.Gray,fontSize=13.sp);Text("${item.register} · ${item.rationaleChinese}",color=Color.Gray,fontSize=12.sp)}
                                    IconButton(onClick={vm.player.speak(listOf(SpokenSegment("en-US",item.english)))}){Icon(Icons.AutoMirrored.Filled.VolumeUp,"朗读表达")}
                                }
                            }
                        }
                    }
                    if(r.keyPhrases.isNotEmpty()){
                        Text("重点词语",fontWeight=FontWeight.Bold)
                        r.keyPhrases.forEach{item->Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(item.text,color=Blue,fontWeight=FontWeight.SemiBold);Text("${item.chinese} · ${item.noteChinese}",color=Color.Gray,fontSize=12.sp)};IconButton(onClick={vm.player.speak(listOf(SpokenSegment(item.language,item.text)))}){Icon(Icons.AutoMirrored.Filled.VolumeUp,"朗读词语")}}}
                    }
                    if(r.exampleSentences.isNotEmpty()){
                        Text("例句",fontWeight=FontWeight.Bold)
                        r.exampleSentences.forEach{item->Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(item.english);Text(item.chinese,color=Color.Gray,fontSize=13.sp)};IconButton(onClick={vm.player.speak(listOf(SpokenSegment("en-US",item.english)))}){Icon(Icons.AutoMirrored.Filled.VolumeUp,"朗读例句")}}}
                    }
                    r.scenarioFrame?.takeIf{it.goal.isNotBlank()}?.let{frame->Surface(shape=RoundedCornerShape(10.dp),color=Blue.copy(alpha=.07f)){Column(Modifier.padding(10.dp)){Text("场景目标 · ${frame.goal}",fontWeight=FontWeight.Bold,fontSize=13.sp);if(frame.relationship.isNotBlank())Text("关系：${frame.relationship} · 语气：${frame.tone}",color=Color.Gray,fontSize=12.sp)}}}
                    if(r.naturalnessPoints.isNotEmpty()){Text("为什么更自然",fontWeight=FontWeight.Bold);r.naturalnessPoints.take(if(details)10 else 3).forEach{Text(it.part,color=Blue,fontWeight=FontWeight.SemiBold);Text(it.explanationChinese,color=Color.Gray,fontSize=14.sp)}}
                    if(details){r.alternative?.let{Text("另一种说法",fontWeight=FontWeight.Bold);Text(it)};if(r.learningPoints.isNotEmpty()){Text("本轮语言点",fontWeight=FontWeight.Bold);r.learningPoints.forEach{Text(it.title,color=Blue,fontWeight=FontWeight.SemiBold);Text(it.explanationChinese,color=Color.Gray,fontSize=14.sp)}};if(r.examples.isNotEmpty()){Text("例句",fontWeight=FontWeight.Bold);r.examples.forEach{Text("• $it")}};if(r.skillTrace.isNotEmpty())Text("Skills：${r.skillTrace.joinToString(" → "){it.name}}",color=Color.Gray,fontSize=11.sp);r.metrics?.let{Text("模型 ${it.model} · 后端 ${it.totalMs}ms",color=Color.Gray,fontSize=11.sp)}}
                    if(r.alternative!=null||r.examples.isNotEmpty())TextButton(onClick={details=!details}){Text(if(details)"收起"else"查看详细解释")}
                    r.suggestedActions.take(2).forEach{suggestion->OutlinedButton(onClick={vm.handleSuggestedAction(suggestion)}){Text(suggestion)}}
                    Row(verticalAlignment=Alignment.CenterVertically){Text("这个回答有帮助吗？",color=Color.Gray,fontSize=12.sp,modifier=Modifier.weight(1f));IconButton(onClick={vm.evaluation.rateLatest(5)}){Icon(Icons.Default.ThumbUp,"有帮助")};IconButton(onClick={vm.evaluation.rateLatest(1)}){Icon(Icons.Default.ThumbDown,"没帮助")}}
                }
            }
        }
    }
}

@Composable private fun Composer(vm:MainViewModel){val context=LocalContext.current;val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){if(it)vm.toggleRecording()else vm.error="请允许麦克风权限，仍可使用文字输入。"};Surface(shadowElevation=8.dp){Column(Modifier.fillMaxWidth().padding(12.dp)){if(vm.isRecording)Text("正在聆听，点击停止后可修改…",color=Color.Gray,fontSize=13.sp);Row(verticalAlignment=Alignment.Bottom){OutlinedTextField(vm.draft,{vm.draft=it},placeholder={Text("输入中文、英文或中英混合…")},modifier=Modifier.weight(1f),maxLines=4,enabled=!vm.isRecording);Spacer(Modifier.width(8.dp));if(vm.draft.isNotBlank()&&!vm.isRecording)IconButton(onClick={vm.send()}){Icon(Icons.AutoMirrored.Filled.Send,"发送",tint=Blue,modifier=Modifier.size(32.dp))};IconButton(onClick={if(vm.isRecording)vm.toggleRecording()else if(ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)vm.toggleRecording()else permission.launch(Manifest.permission.RECORD_AUDIO)}){Icon(if(vm.isRecording)Icons.Default.StopCircle else Icons.Default.Mic,"语音",tint=if(vm.isRecording)Color.Red else Blue,modifier=Modifier.size(40.dp))}}}}}

@Composable private fun SettingsScreen(vm:MainViewModel){
    var mode by remember{mutableStateOf(vm.config.mode)}
    var url by remember{mutableStateOf(vm.config.baseUrl)}
    var model by remember{mutableStateOf(vm.config.model)}
    var key by remember{mutableStateOf(vm.config.loadApiKey())}
    var playback by remember{mutableStateOf(vm.config.automaticPlayback)}
    var autoSend by remember{mutableStateOf(vm.config.automaticVoiceSend)}
    val validationError = ConfigurationStore.validationError(mode,url,model,key.isNotBlank())
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        SectionCard("口语教练"){
            SwitchRow("回答后自动朗读",playback){playback=it;vm.config.automaticPlayback=it}
            SwitchRow("语音结束后自动发送",autoSend){autoSend=it;vm.config.automaticVoiceSend=it}
            Text(if(autoSend)"停止录音后立即请求教练回答。"else"推荐：语音先转成可编辑文字，确认或修改后再发送。",color=Color.Gray,fontSize=13.sp)
        }
        SectionCard("连接方式"){
            ModelMode.entries.forEach{FilterChip(selected=mode==it,onClick={mode=it;vm.config.mode=it},label={Text(it.title)})}
        }
        if(mode!=ModelMode.MOCK)SectionCard("模型服务"){
            OutlinedTextField(url,{url=it;vm.config.baseUrl=it},label={Text("API Base URL")},singleLine=true,modifier=Modifier.fillMaxWidth())
            if(mode==ModelMode.DIRECT){
                OutlinedTextField(model,{model=it;vm.config.model=it},label={Text("模型名称")},modifier=Modifier.fillMaxWidth())
                OutlinedTextField(key,{key=it;vm.config.saveApiKey(it)},label={Text("API Key")},visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
            }
            Button(onClick={
                runCatching { vm.config.saveConnectionSettings(mode,url,model,key) }
                    .onSuccess { vm.testConnection() }
                    .onFailure { vm.connectionResult="保存配置失败：${it.message}" }
            },enabled=validationError==null){Text("测试连接")}
            validationError?.let{Text(it,color=Color(0xFFB45309),fontSize=13.sp)}
            vm.connectionResult?.let{Text(it,color=Color.Gray)}
        }
        SectionCard("安全说明"){
            Text(if(mode==ModelMode.DIRECT)"开发直连的Key使用Android Keystore保护，但正式发布仍应切换业务后端。"else"业务后端模式不会在手机保存模型供应商Key。",color=if(mode==ModelMode.DIRECT)Color(0xFFF59E0B)else Color.Gray)
        }
    }
}

@Composable
private fun MetricsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val records = vm.evaluation.runtime
    var confirmClear by remember { mutableStateOf(false) }
    val times = records.map { it.totalSeconds }.sorted()
    fun percentile(p: Double): Double {
        if (times.isEmpty()) return 0.0
        val index = ((times.size - 1) * p).toInt().coerceIn(times.indices)
        return times[index]
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionCard("性能摘要") {
            Metric("测试轮次", records.size.toString())
            Metric("成功率", if (records.isEmpty()) "0%" else "%.1f%%".format(records.count { it.success } * 100.0 / records.size))
            Metric("平均总耗时", "%.2fs".format(times.average().takeUnless { it.isNaN() } ?: 0.0))
            Metric("P50总耗时", "%.2fs".format(percentile(.5)))
            Metric("P95总耗时", "%.2fs".format(percentile(.95)))
        }
        SectionCard("导出") {
            Text("导出包含转写文本，请仅分享给可信人员。", color = Color.Gray)
            Button(onClick = { share(context, vm.evaluation.exportRuntimeCsv()) }) { Text("分享 CSV") }
            Button(onClick = { share(context, vm.evaluation.exportRuntimeJson()) }) { Text("分享 JSON") }
        }
        SectionCard("最近记录") {
            records.takeLast(20).reversed().forEach { record ->
                Text(record.transcript, maxLines = 2)
                val label = record.intent ?: "失败"
                Text("$label · LLM %.2fs · 总计 %.2fs".format(record.llmSeconds, record.totalSeconds), color = Color.Gray, fontSize = 13.sp)
                HorizontalDivider()
            }
            TextButton(onClick = { confirmClear = true }) { Text("清除本地评测数据", color = Color.Red) }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清除全部评测数据？") },
            confirmButton = { Button(onClick = { vm.evaluation.clear(); confirmClear = false }) { Text("清除") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } }
        )
    }
}

@Composable private fun AutoTestsScreen(vm:MainViewModel){val context=LocalContext.current;Column(Modifier.fillMaxSize().padding(16.dp)){SectionCard("自动测评"){Metric("可自动执行",vm.automaticTests.size.toString());Metric("已完成",vm.autoResults.size.toString());Metric("通过率",if(vm.autoResults.isEmpty())"0%"else"%.1f%%".format(vm.autoResults.count{it.passed}*100.0/vm.autoResults.size));if(vm.autoRunning){LinearProgressIndicator(Modifier.fillMaxWidth());Text("正在执行 ${vm.autoCurrent.orEmpty()}");Button(onClick=vm::cancelAutomatic){Text("停止")}}else{Button(onClick={vm.runAutomatic(true)}){Text("运行P0文本用例")};Button(onClick={vm.runAutomatic(false)}){Text("运行全部文本用例")}};if(vm.autoResults.isNotEmpty()){Button(onClick={share(context,vm.evaluation.exportAuto(vm.autoResults,true))}){Text("分享CSV")};Button(onClick={share(context,vm.evaluation.exportAuto(vm.autoResults,false))}){Text("分享JSON")}}};LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.padding(top=12.dp)){items(vm.autoResults){r->Surface(shape=RoundedCornerShape(12.dp),color=Color.White){Row(Modifier.fillMaxWidth().padding(12.dp)){Icon(if(r.passed)Icons.Default.CheckCircle else Icons.Default.Cancel,null,tint=if(r.passed)Color(0xFF16A34A)else Color.Red);Spacer(Modifier.width(8.dp));Column{Text("${r.caseId} · ${r.title}");Text("%.2fs · ${r.actualIntent?:r.error.orEmpty()}",color=Color.Gray,fontSize=13.sp)}}}}}}}

@Composable private fun ManualTestsScreen(vm:MainViewModel){
    val context=LocalContext.current
    val selected=vm.selectedManual
    if(selected==null){
        Column(Modifier.fillMaxSize().padding(16.dp)){
            SectionCard("进度"){
                Metric("人工用例",vm.manualTests.size.toString())
                Metric("已保存记录",vm.evaluation.manual.size.toString())
                if(vm.evaluation.manual.isNotEmpty()){
                    Button(onClick={share(context,vm.evaluation.exportManual(true))}){Text("分享CSV")}
                    Button(onClick={share(context,vm.evaluation.exportManual(false))}){Text("分享JSON")}
                }
            }
            LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.padding(top=12.dp)){
                items(vm.manualTests){t->
                    Surface(onClick={vm.selectedManual=t;vm.draft=""},shape=RoundedCornerShape(12.dp),color=Color.White){
                        Row(Modifier.fillMaxWidth().padding(14.dp)){
                            Column(Modifier.weight(1f)){Text("${t.caseId} · ${t.title}");Text("${t.category} · ${t.inputMode} · ${t.priority}",color=Color.Gray,fontSize=13.sp)}
                            if(vm.evaluation.manual.any{it.caseId==t.caseId})Icon(Icons.Default.CheckCircle,null,tint=Color(0xFF16A34A))
                        }
                    }
                }
            }
        }
    }else ManualCase(vm,selected)
    vm.pendingManual?.let{(test,response)->ManualScoreDialog(test,response,vm)}
}

@Composable private fun ManualCase(vm:MainViewModel,t:TestCase){val context=LocalContext.current;val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){if(it)vm.toggleRecording()else vm.error="请允许麦克风权限。"};Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){OutlinedButton(onClick={vm.selectedManual=null}){Text("返回用例列表")};SectionCard("测试要求"){Metric("输入方式",t.inputMode);Metric("环境",t.environment);Metric("网络",t.network);Text(t.expectedBehavior);Text("硬失败：${t.hardFailureIf}",color=Color.Red)};if(t.inputMode.contains("系统")){SectionCard("执行"){Text(t.input);Button(onClick={vm.runManual(t)}){Text("已执行，进入评分")}}}else{SectionCard("预期说法"){Text(t.input)};SectionCard("实际输入"){OutlinedTextField(vm.draft,{vm.draft=it},label={Text("录音转写或手动输入")},modifier=Modifier.fillMaxWidth(),minLines=2,maxLines=6);Button(onClick={if(vm.isRecording)vm.toggleRecording()else if(ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)vm.toggleRecording()else permission.launch(Manifest.permission.RECORD_AUDIO)}){Icon(if(vm.isRecording)Icons.Default.StopCircle else Icons.Default.Mic,null);Text(if(vm.isRecording)"停止录音"else"开始录音")};Button(onClick={vm.runManual(t)},enabled=!vm.isThinking&&vm.draft.isNotBlank()){if(vm.isThinking)CircularProgressIndicator(Modifier.size(20.dp))else Text("发送给教练并评分")}}}}}

@Composable private fun ManualScoreDialog(test:TestCase,response:RewriteResponse?,vm:MainViewModel){var asr by remember{mutableIntStateOf(0)};var meaning by remember{mutableIntStateOf(0)};var naturalness by remember{mutableIntStateOf(0)};var explanation by remember{mutableIntStateOf(0)};var interaction by remember{mutableIntStateOf(0)};var passed by remember{mutableStateOf(true)};var notes by remember{mutableStateOf("")};val voice=test.inputMode.contains("语音");val valid=interaction>0&&(!voice||asr>0)&&(response==null||(meaning>0&&naturalness>0&&explanation>0));AlertDialog(onDismissRequest={},title={Text("人工评分")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){Text("${test.caseId} · ${test.title}");Row{FilterChip(passed,{passed=true},{Text("通过")});Spacer(Modifier.width(8.dp));FilterChip(!passed,{passed=false},{Text("不通过")})};if(voice)ScoreRow("转写准确度",asr){asr=it};if(response!=null){ScoreRow("语义保持",meaning){meaning=it};ScoreRow("英文自然度",naturalness){naturalness=it};ScoreRow("讲解帮助度",explanation){explanation=it}};ScoreRow("交互流畅度",interaction){interaction=it};OutlinedTextField(notes,{notes=it},label={Text("备注")},maxLines=4);Text("总耗时 %.2fs".format(vm.lastManualSeconds),color=Color.Gray)}},dismissButton={TextButton(onClick={vm.pendingManual=null}){Text("取消")}},confirmButton={Button(enabled=valid,onClick={vm.saveManual(test,response,asr.takeIf{it>0},meaning.takeIf{it>0},naturalness.takeIf{it>0},explanation.takeIf{it>0},interaction,passed,notes)}){Text("保存")}})}

@Composable private fun ScoreRow(title:String,value:Int,onChange:(Int)->Unit){Column{Text("$title：${if(value==0)"请选择"else value}");Row{(1..5).forEach{OutlinedButton(onClick={onChange(it)},contentPadding=PaddingValues(0.dp),modifier=Modifier.size(42.dp)){Text(it.toString())}}}}}
@Composable private fun SectionCard(title:String,content:@Composable ColumnScope.()->Unit){Surface(shape=RoundedCornerShape(16.dp),color=Color.White,modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){Text(title,fontWeight=FontWeight.Bold,fontSize=17.sp);content()}}}
@Composable private fun Metric(title:String,value:String){Row(Modifier.fillMaxWidth()){Text(title);Spacer(Modifier.weight(1f));Text(value,color=Color.Gray,textAlign=TextAlign.End)}}
@Composable private fun SwitchRow(title:String,value:Boolean,onChange:(Boolean)->Unit){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(title,Modifier.weight(1f));Switch(value,onChange)}}
private fun share(context:android.content.Context,file:File){val uri=FileProvider.getUriForFile(context,"${context.packageName}.files",file);context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply{type=if(file.extension=="csv")"text/csv"else"application/json";putExtra(Intent.EXTRA_STREAM,uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)},"分享测试结果"))}
