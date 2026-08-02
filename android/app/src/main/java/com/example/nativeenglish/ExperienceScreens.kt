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
            Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text(capsule.title,fontWeight=FontWeight.Bold,fontSize=17.sp);Text(capsule.summary,color=Color.Gray,maxLines=2);Spacer(Modifier.height(5.dp));Text("掌握 ${capsule.mastery}% · 演练 ${capsule.rehearsalCount} 次",fontSize=12.sp,color=Color(0xFF2563EB))};Icon(Icons.Default.ChevronRight,null,tint=Color.Gray)
        }
    }
}

@Composable
fun CapsuleDetailScreen(vm:MainViewModel){
    val capsule=vm.selectedCapsule?:return
    var confirmDelete by remember{mutableStateOf(false)}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        GuideCard("场景目标"){Text(capsule.summary);InfoLine("关系",capsule.relationship);InfoLine("目标",capsule.goal);InfoLine("策略",capsule.strategy)}
        GuideCard("推荐表达"){capsule.expressions.forEachIndexed{i,text->Text(text,fontWeight=FontWeight.SemiBold,color=Color(0xFF1D4ED8));if(i< capsule.expressions.lastIndex)HorizontalDivider()}}
        GuideCard("可复用语言点"){capsule.learningPoints.forEach{Text("• $it")}}
        if(capsule.tags.isNotEmpty())GuideCard("标签"){Text(capsule.tags.joinToString(" · "),color=Color.Gray)}
        Button(onClick={vm.practiceCapsule(capsule)},modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.PlayArrow,null);Spacer(Modifier.width(6.dp));Text("进入实战演练")}
        OutlinedButton(onClick={vm.page=AppPage.REVIEW},modifier=Modifier.fillMaxWidth()){Text("加入今日复习")}
        TextButton(onClick={confirmDelete=true},modifier=Modifier.fillMaxWidth()){Text("删除胶囊",color=Color.Red)}
    }
    if(confirmDelete)AlertDialog(onDismissRequest={confirmDelete=false},title={Text("删除这个场景胶囊？")},text={Text("删除后只能通过之前导出的JSON恢复。")},dismissButton={TextButton(onClick={confirmDelete=false}){Text("取消")}},confirmButton={Button(onClick={vm.knowledge.delete(capsule.id);vm.selectedCapsule=null;vm.page=AppPage.CAPSULES}){Text("删除")}})
}

@Composable
fun ReviewCenterScreen(vm:MainViewModel){
    val due=vm.knowledge.dueCapsules()
    Column(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        GuideCard("今天练什么"){InfoLine("待复习",due.size.toString());InfoLine("每日目标",vm.knowledge.profile.dailyGoal.toString());Text("先回忆表达，再选择真实掌握程度；复习时间由FSRS后端计算，离线时使用保守间隔。",color=Color.Gray,fontSize=13.sp)}
        if(due.isEmpty())Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Text("今天的复习已经完成 🎉",fontWeight=FontWeight.Bold)}
        else LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp)){
            items(due,key={it.id}){capsule->
                Surface(shape=RoundedCornerShape(16.dp),color=Color.White){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){Text(capsule.title,fontWeight=FontWeight.Bold);Text("先说出一句适合这个场景的英文，再展开答案。",color=Color.Gray);var answer by remember(capsule.id){mutableStateOf(false)};OutlinedButton(onClick={answer=!answer}){Text(if(answer)"隐藏答案" else "查看沟通手册")};if(answer){capsule.expressions.forEach{Text(it,color=Color(0xFF1D4ED8),fontWeight=FontWeight.SemiBold)};Text("你的掌握程度：",fontSize=13.sp);Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){listOf("忘记","困难","一般","轻松").forEachIndexed{i,label->AssistChip(onClick={vm.reviewCapsule(capsule,i+1)},label={Text(label)})}}}}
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
