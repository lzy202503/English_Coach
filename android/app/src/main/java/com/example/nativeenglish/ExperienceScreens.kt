package com.example.nativeenglish

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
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
            Button(onClick={vm.practiceCapsule(capsule)},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.PlayArrow,null);Spacer(Modifier.width(6.dp));Text("开始三轮变式演练")}
            OutlinedButton(onClick={vm.transferCapsule(capsule)},modifier=Modifier.fillMaxWidth()){Text("换一个条件，练习迁移")}
            TextButton(onClick={confirmUse=true},modifier=Modifier.fillMaxWidth()){Text("我已经在真实交流中用过")}
        }
        GuideCard("可复用语言点"){capsule.learningPoints.forEach{Text("• $it")}}
        if(capsule.tags.isNotEmpty())GuideCard("标签"){Text(capsule.tags.joinToString(" · "),color=Color.Gray)}
        TextButton(onClick={confirmDelete=true},modifier=Modifier.fillMaxWidth()){Text("删除胶囊",color=Color.Red)}
    }
    if(confirmDelete)AlertDialog(onDismissRequest={confirmDelete=false},title={Text("删除这个场景胶囊？")},text={Text("删除后只能通过之前导出的JSON恢复。")},dismissButton={TextButton(onClick={confirmDelete=false}){Text("取消")}},confirmButton={Button(onClick={vm.knowledge.delete(capsule.id);vm.selectedCapsule=null;vm.page=AppPage.CAPSULES}){Text("删除")}})
    if(confirmUse)AlertDialog(onDismissRequest={confirmUse=false},title={Text("记录一次真实使用")},text={OutlinedTextField(useNote,{useNote=it},label={Text("结果或困难（可选）")})},dismissButton={TextButton(onClick={confirmUse=false}){Text("取消")}},confirmButton={Button(onClick={vm.confirmRealUse(capsule,useNote);confirmUse=false}){Text("确认记录")}})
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
