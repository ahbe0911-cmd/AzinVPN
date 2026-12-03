@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package org.azin.vpn.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import android.app.Activity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.appcompat.app.AppCompatDelegate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import org.azin.vpn.FoundationViewModel
import org.azin.vpn.R
import org.azin.vpn.data.ServerEntity
import org.azin.vpn.data.SubscriptionEntity
import org.azin.vpn.tunnel.*
import java.text.NumberFormat
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private enum class Page(val label: Int) { HOME(R.string.ui_home), SERVERS(R.string.vpn_servers), SUBS(R.string.ui_subscriptions), SETTINGS(R.string.ui_settings) }
private fun TunnelState.active() = this is TunnelState.Running || this is TunnelState.Starting || this is TunnelState.Stopping || this is TunnelState.Testing
@Composable fun AzinApp(model: FoundationViewModel, connect: (String)->Unit, batch: ()->Unit, disconnect: ()->Unit, probe: ()->Unit, scan: ()->Unit, language: (String)->Unit) {
    val prefs by model.preferences.collectAsStateWithLifecycle()
    val servers by model.servers.collectAsStateWithLifecycle()
    val subs by model.subscriptions.collectAsStateWithLifecycle()
    val state by model.connection.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val traffic by model.traffic.collectAsStateWithLifecycle()
    val ctx=LocalContext.current
    val view=LocalView.current
    val snack=remember { SnackbarHostState() }
    LaunchedEffect(model,ctx) { model.messages.collect { snack.showSnackbar(ctx.getString(it)) } }
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    BackHandler(enabled = page != Page.HOME) { page = Page.HOME }
    var add by remember { mutableStateOf(false) }
    var subDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SubscriptionEntity?>(null) }
    val running = state as? TunnelState.Running
    val selected = if (running != null) servers.find { it.id == running.serverId } else servers.find { it.id==prefs?.selected } ?: servers.firstOrNull()
    AzinTheme(prefs?.theme ?: ThemeChoice.SYSTEM) {
        val dark = (prefs?.theme == ThemeChoice.DARK) || ((prefs?.theme == ThemeChoice.SYSTEM || prefs == null) && isSystemInDarkTheme())
        SideEffect { (view.context as? Activity)?.window?.let { window -> WindowCompat.getInsetsController(window, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } } }
        Surface(Modifier.fillMaxSize(), color=MaterialTheme.colorScheme.background) {
            if (prefs==null) { LoadingSkeleton(); return@Surface }
            if (prefs?.introduced==false) { Intro(model::finishIntro); return@Surface }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide=maxWidth>=700.dp
                Scaffold(containerColor=MaterialTheme.colorScheme.background, snackbarHost={SnackbarHost(snack)}, topBar={ TopAppBar(title={ Column { Text(stringResource(R.string.app_name), fontWeight=FontWeight.Bold); Text(stringResource(page.label), style=MaterialTheme.typography.labelMedium, color=MaterialTheme.colorScheme.onSurfaceVariant) } }, actions={ if(busy) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp),strokeWidth=2.dp); if(page==Page.SERVERS) IconButton(onClick={add=true},enabled=!busy){ Icon(Icons.Default.Add,stringResource(R.string.ui_add_server)) }; if(page==Page.SUBS) IconButton(onClick={editing=null;subDialog=true},enabled=!busy){ Icon(Icons.Default.Add,stringResource(R.string.ui_add_sub)) } }) }, bottomBar={ if(!wide) NavigationBar { Page.entries.forEach { p -> NavigationBarItem(selected=page==p,onClick={page=p},icon={PageIcon(p)},label={Text(stringResource(p.label),maxLines=1)}) } } }) { padding ->
                    Row(Modifier.fillMaxSize().padding(padding)) {
                        if(wide) NavigationRail { Page.entries.forEach { p -> NavigationRailItem(selected=page==p,onClick={page=p},icon={PageIcon(p)},label={Text(stringResource(p.label))}) } }
                        Box(Modifier.weight(1f).fillMaxHeight(),contentAlignment=Alignment.TopCenter) {
                            Box(Modifier.widthIn(max=760.dp).fillMaxSize()) {
                                when(page) {
                                    Page.HOME -> Home(state,selected,traffic,{ selected?.id?.let(connect) },disconnect,probe,{page=Page.SERVERS},{add=true})
                                    Page.SERVERS -> Servers(servers,subs,selected?.id,state.active(),busy,model,batch,{add=true})
                                    Page.SUBS -> Subscriptions(subs,servers,state.active(),busy,model,{editing=it;subDialog=true},{editing=null;subDialog=true})
                                    Page.SETTINGS -> Settings(model,prefs!!,busy,language)
                                }
                            }
                        }
                    }
                }
            }
            if(add) ImportDialog(busy,{add=false},scan,model::importLink)
            if(subDialog) SubscriptionDialog(editing,busy,{subDialog=false}) { name,url -> model.saveSubscription(editing?.id,name,url){subDialog=false} }
        }
    }
}
@Composable private fun PageIcon(p:Page) = Icon(when(p){Page.HOME->Icons.Default.Home;Page.SERVERS->Icons.Default.List;Page.SUBS->Icons.Default.Menu;Page.SETTINGS->Icons.Default.Settings},null)
@Composable private fun Section(label:Int) = Text(stringResource(label),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
@Composable private fun Muted(text:String) = Text(text,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
@Composable private fun Panel(content:@Composable ColumnScope.()->Unit) = Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)) { Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content) }
@Composable private fun Intro(done:()->Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val titles=listOf(R.string.ui_welcome,R.string.ui_intro_iran,R.string.ui_intro_privacy)
    val desc=listOf(R.string.ui_welcome_desc,R.string.ui_intro_iran_desc,R.string.ui_intro_privacy_desc)
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp).verticalScroll(rememberScrollState()),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(24.dp)) {
        Text(stringResource(R.string.app_name),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
        TextButton(onClick=done){Text(stringResource(R.string.ui_skip))}
        AnimatedContent(index,label="intro") { i -> Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(20.dp)) {
            Box(Modifier.size(176.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),contentAlignment=Alignment.Center){ Icon(listOf(Icons.Default.Check,Icons.Default.Home,Icons.Default.Info)[i],null,Modifier.size(76.dp),tint=MaterialTheme.colorScheme.primary) }
            Text(stringResource(titles[i]),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold);Text(stringResource(desc[i]),style=MaterialTheme.typography.bodyLarge)
        } }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){repeat(3){Box(Modifier.width(if(it==index)24.dp else 8.dp).height(8.dp).clip(CircleShape).background(if(it==index)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline))}}
        Button(onClick={if(index==2)done() else index++},modifier=Modifier.fillMaxWidth()){Text(stringResource(if(index==2)R.string.ui_start else R.string.ui_next))}
        if(index>0) TextButton(onClick={index--}){Text(stringResource(R.string.ui_back))}
    }
}
@Composable private fun Home(state:TunnelState,server:ServerEntity?,traffic:TrafficSample?,connect:()->Unit,disconnect:()->Unit,probe:()->Unit,choose:()->Unit,add:()->Unit) {
    val running=state as? TunnelState.Running
    var elapsed by remember(running?.startedAt){mutableLongStateOf(0L)}
    LaunchedEffect(running?.startedAt){ val start=running?.startedAt ?: return@LaunchedEffect; while(true){elapsed=(SystemClock.elapsedRealtime()-start).coerceAtLeast(0)/1000;delay(1000)} }
    val history=remember(running?.startedAt){mutableStateListOf<Pair<Long,Long>>()}
    LaunchedEffect(traffic){traffic?.let{ if(history.size>=40)history.removeAt(0);history.add(it.down to it.up) }}
    val stateId=when(state){TunnelState.Idle->R.string.vpn_idle;TunnelState.Starting->R.string.vpn_starting;TunnelState.Stopping->R.string.vpn_stopping;is TunnelState.Testing->R.string.vpn_batch;is TunnelState.Running->R.string.vpn_running;is TunnelState.Failed->R.string.vpn_failed}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Panel {
            Row(verticalAlignment=Alignment.CenterVertically){ Box(Modifier.size(10.dp).clip(CircleShape).background(if(running!=null)Mint else MaterialTheme.colorScheme.outline));Spacer(Modifier.width(8.dp));Text(stringResource(stateId),fontWeight=FontWeight.Medium,color=if(state is TunnelState.Failed)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
            Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){Power(state,server!=null,if(state.active())disconnect else connect)}
            Text(String.format(Locale.getDefault(),"%02d:%02d:%02d",elapsed/3600,elapsed/60%60,elapsed%60),modifier=Modifier.align(Alignment.CenterHorizontally),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
            Muted(stringResource(R.string.ui_session))
            if(running!=null){Muted(stringResource(if(running.proxyLatencyMs!=null)R.string.ui_proxy_verified else R.string.ui_proxy_unverified));OutlinedButton(onClick=probe){Text(stringResource(R.string.vpn_test))}}
            if(server==null && running==null) Button(onClick=add,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.ui_add_server))}
        }
        Panel { Section(R.string.ui_selected); if(server!=null) ServerSummary(server) else Muted(stringResource(if(running!=null)R.string.ui_connected_server_missing else R.string.vpn_empty)); OutlinedButton(onClick=choose,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.ui_choose))} }
        Panel { Section(R.string.ui_traffic); Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){ Metric(Modifier.weight(1f),R.string.ui_download,traffic?.let{bytes(it.down)+"/s"});Metric(Modifier.weight(1f),R.string.ui_upload,traffic?.let{bytes(it.up)+"/s"}) }; Graph(history); if(traffic==null)Muted(stringResource(R.string.ui_traffic_wait));Section(R.string.ui_total);Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){Metric(Modifier.weight(1f),R.string.ui_download,traffic?.let{bytes(it.downTotal)});Metric(Modifier.weight(1f),R.string.ui_upload,traffic?.let{bytes(it.upTotal)})} }
        Panel { Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.Check,null,tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(8.dp));Text(stringResource(R.string.ui_routing_info))} }
    }
}
@Composable private fun Power(state:TunnelState,hasServer:Boolean,click:()->Unit){
    val running=state is TunnelState.Running; val moving=state is TunnelState.Starting || state is TunnelState.Stopping || state is TunnelState.Testing
    val color by animateColorAsState(if(running)Mint else MaterialTheme.colorScheme.primary,label="powerColor")
    val pulse = if (moving) { val inf=rememberInfiniteTransition(label="pulse"); val p by inf.animateFloat(0.1f,0.9f,infiniteRepeatable(tween(1600),RepeatMode.Reverse),label="pulse"); p } else 0f
    val haptic=LocalHapticFeedback.current;val label=stringResource(if(state.active())R.string.vpn_disconnect else R.string.vpn_connect)
    Box(Modifier.size(208.dp),contentAlignment=Alignment.Center){Canvas(Modifier.fillMaxSize()){drawCircle(color.copy(alpha=if(moving)pulse*.25f else .12f),radius=size.minDimension*.48f);drawCircle(color.copy(alpha=.28f),radius=size.minDimension*.43f,style=Stroke(1.dp.toPx()))};Surface(onClick={haptic.performHapticFeedback(HapticFeedbackType.LongPress);click()},enabled=state !is TunnelState.Stopping && (hasServer||state.active()),shape=CircleShape,color=MaterialTheme.colorScheme.primaryContainer,modifier=Modifier.size(158.dp).semantics{contentDescription=label;role=Role.Button}){Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){if(moving)CircularProgressIndicator(Modifier.size(46.dp),color=color) else Canvas(Modifier.size(58.dp)){val w=size.width; val sw=5.dp.toPx();drawArc(color,-48f,276f,false,Offset(w*.13f,w*.13f),Size(w*.74f,w*.74f),style=Stroke(sw,cap=StrokeCap.Round));drawLine(color,Offset(w*.5f,w*.02f),Offset(w*.5f,w*.48f),sw,StrokeCap.Round)};Spacer(Modifier.height(8.dp));Text(label,style=MaterialTheme.typography.labelLarge,fontWeight=FontWeight.Bold)}}}
}
@Composable private fun Metric(mod:Modifier,label:Int,value:String?){Column(mod.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp)){Muted(stringResource(label));Text(value?:"—",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)}}
@Composable private fun Graph(history:List<Pair<Long,Long>>){val c=MaterialTheme.colorScheme.primary;val secondary=Color(0xFF729DF0);val desc=stringResource(R.string.ui_traffic);Canvas(Modifier.fillMaxWidth().height(100.dp).semantics{contentDescription=desc}){repeat(4){val y=size.height*it/3;drawLine(c.copy(alpha=.12f),Offset(0f,y),Offset(size.width,y))};val max=history.maxOfOrNull{maxOf(it.first,it.second)}?.coerceAtLeast(1)?:1; if(history.size>1) for(i in 1 until history.size){val x1=size.width*(i-1)/39;val x2=size.width*i/39;drawLine(c,Offset(x1,size.height*(1-history[i-1].first.toFloat()/max)),Offset(x2,size.height*(1-history[i].first.toFloat()/max)),2.dp.toPx(),StrokeCap.Round);drawLine(secondary,Offset(x1,size.height*(1-history[i-1].second.toFloat()/max)),Offset(x2,size.height*(1-history[i].second.toFloat()/max)),2.dp.toPx(),StrokeCap.Round)}}}
private fun bytes(n:Long):String{val units=listOf("B","KiB","MiB","GiB","TiB");var x=n.coerceAtLeast(0).toDouble();var i=0;while(x>=1024&&i<units.lastIndex){x/=1024;i++};return NumberFormat.getNumberInstance().apply{maximumFractionDigits=1}.format(x)+" "+units[i]}
private fun flag(name:String):String=Regex("[\\x{1F1E6}-\\x{1F1FF}]{2}").find(name)?.value?:"🌐"
@Composable private fun ServerSummary(s:ServerEntity){Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){Text(flag(s.name),fontSize=28.sp);Column(Modifier.weight(1f)){Text(s.name,maxLines=2,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold);Muted(s.protocol)};Surface(color=MaterialTheme.colorScheme.primaryContainer,shape=RoundedCornerShape(12.dp)){Text(s.latencyMs?.let{stringResource(R.string.vpn_latency,it)}?:stringResource(R.string.ui_unknown_ping),modifier=Modifier.padding(8.dp),style=MaterialTheme.typography.labelSmall)}}}

@Composable private fun Servers(servers:List<ServerEntity>,subs:List<SubscriptionEntity>,selected:String?,active:Boolean,busy:Boolean,model:FoundationViewModel,batch:()->Unit,add:()->Unit){
    var query by rememberSaveable { mutableStateOf("") };var favorites by rememberSaveable{mutableStateOf(false)};var byPing by rememberSaveable{mutableStateOf(true)};var group by rememberSaveable{mutableStateOf<String?>(null)};var groupsOpen by remember{mutableStateOf(false)};var deleting by remember{mutableStateOf<ServerEntity?>(null)}
    val filtered=servers.filter{(!favorites||it.favorite)&&(group==null||it.scope==group)&&(it.name.contains(query,true)||it.protocol.contains(query,true))}.let{if(byPing)it.sortedWith(compareBy<ServerEntity>{it.latencyMs==null}.thenBy{it.latencyMs}.thenByDescending{it.favorite})else it.sortedBy{it.name.lowercase()}}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        item { OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text(stringResource(R.string.ui_search))},leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={if(query.isNotEmpty())IconButton(onClick={query=""}){Icon(Icons.Default.Close,stringResource(R.string.ui_clear))}}) }
        item { Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){FilterChip(!favorites,{favorites=false},{Text(stringResource(R.string.ui_all))});FilterChip(favorites,{favorites=true},{Text(stringResource(R.string.ui_favorites))});FilterChip(byPing,{byPing=!byPing},{Text(stringResource(if(byPing)R.string.ui_sort_ping else R.string.ui_sort_name))});Box{OutlinedButton(onClick={groupsOpen=true}){Text(if(group==null)stringResource(R.string.ui_all) else if(group=="manual")stringResource(R.string.ui_manual_group)else subs.find{it.id==group}?.name?:stringResource(R.string.ui_unknown))};DropdownMenu(groupsOpen,{groupsOpen=false}){DropdownMenuItem(text={Text(stringResource(R.string.ui_all))},onClick={group=null;groupsOpen=false});DropdownMenuItem(text={Text(stringResource(R.string.ui_manual_group))},onClick={group="manual";groupsOpen=false});subs.forEach{s->DropdownMenuItem(text={Text(s.name)},onClick={group=s.id;groupsOpen=false})}}}} }
        item { val state by model.connection.collectAsStateWithLifecycle(); if (state is TunnelState.Testing) { val progress = state as TunnelState.Testing; Text(stringResource(R.string.vpn_batch_progress,progress.completed,progress.total)); OutlinedButton(onClick={model.stopBatch()}){Text(stringResource(R.string.vpn_disconnect))} } else { OutlinedButton(onClick=batch,enabled=!active&&!busy&&servers.isNotEmpty(),modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.vpn_batch))};Muted(stringResource(R.string.vpn_batch_notice)) } }
        item { val best=filtered.filter{it.latencyMs!=null}.minByOrNull{it.latencyMs!!};Button(onClick={best?.let{model.select(it.id)}},enabled=!active&&!busy&&best!=null,modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.ui_best))};if(best==null)Muted(stringResource(R.string.ui_no_tested));if(active)Muted(stringResource(R.string.ui_reconnect_select)) }
        if(filtered.isEmpty())item { Panel{Section(if(servers.isEmpty())R.string.vpn_empty else R.string.ui_no_results);Button(onClick=add,enabled=!busy){Text(stringResource(R.string.ui_add_server))}} }
        items(filtered,key={it.id}){s->Panel{ServerSummary(s);Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=s.id==selected,onClick={model.select(s.id)},enabled=!busy&&!active);Text(stringResource(R.string.ui_select),modifier=Modifier.weight(1f));IconButton(onClick={model.favorite(s.id,!s.favorite)},enabled=!busy){Icon(if(s.favorite)Icons.Default.Favorite else Icons.Default.FavoriteBorder,stringResource(R.string.ui_favorite),tint=MaterialTheme.colorScheme.primary)};if(s.subscriptionId==null)IconButton(onClick={deleting=s},enabled=!busy&&!active){Icon(Icons.Default.Delete,stringResource(R.string.ui_remove))}}} }
        item{Muted(stringResource(R.string.ui_flag_note))}
    }
    deleting?.let{s->Confirm(R.string.ui_remove_confirm,{deleting=null}){model.delete(s.id);deleting=null}}
}
@Composable private fun Subscriptions(subs:List<SubscriptionEntity>,servers:List<ServerEntity>,active:Boolean,busy:Boolean,model:FoundationViewModel,edit:(SubscriptionEntity)->Unit,add:()->Unit){
    var deleting by remember{mutableStateOf<SubscriptionEntity?>(null)}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick=add,enabled=!busy,modifier=Modifier.weight(1f)){Text(stringResource(R.string.ui_add_sub))};OutlinedButton(onClick=model::refreshAll,enabled=!busy&&subs.isNotEmpty()){Icon(Icons.Default.Refresh,null);Spacer(Modifier.width(6.dp));Text(stringResource(R.string.ui_refresh_all))}}}
        if(subs.isEmpty())item{Panel{Section(R.string.ui_no_subs);Muted(stringResource(R.string.ui_url))}}
        items(subs,key={it.id}){s->Panel{
            Text(s.name,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis);Muted(stringResource(R.string.ui_server_count,servers.count{it.subscriptionId==s.id}))
            val used=if(s.upload!=null&&s.download!=null) (s.upload!!).coerceAtMost(Long.MAX_VALUE-s.download!!)+s.download!! else null
            val total=s.total;val remaining=if(total!=null&&used!=null)(total-used).coerceAtLeast(0)else null
            Row(verticalAlignment=Alignment.CenterVertically){Section(R.string.ui_usage);Spacer(Modifier.weight(1f));Text(if(used!=null&&total!=null)"${bytes(used)} / ${bytes(total)}" else stringResource(R.string.ui_unknown),style=MaterialTheme.typography.labelMedium)}
            if(total!=null&&total>0&&used!=null)LinearProgressIndicator(progress={ (used.toDouble()/total).coerceIn(0.0,1.0).toFloat() },modifier=Modifier.fillMaxWidth())
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Metric(Modifier.weight(1f),R.string.ui_remaining,remaining?.let(::bytes));Metric(Modifier.weight(1f),R.string.ui_expiry,s.expires?.takeIf{it>0&&it<=Long.MAX_VALUE/1000}?.let{DateFormat.getDateInstance().format(Date(it*1000))})}
            Muted(stringResource(R.string.ui_last_update)+": "+(s.updatedAt?.let{DateFormat.getDateTimeInstance().format(Date(it))}?:stringResource(R.string.ui_never)))
            if(s.error!=null)Text(stringResource(R.string.ui_refresh_failed),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)else if(s.rejected>0)Muted(stringResource(R.string.ui_partial))
            Row { TextButton(onClick={model.refresh(s.id)},enabled=!busy){Icon(Icons.Default.Refresh,null);Text(stringResource(R.string.ui_refresh))};Spacer(Modifier.weight(1f));IconButton(onClick={edit(s)},enabled=!busy){Icon(Icons.Default.Edit,stringResource(R.string.ui_edit))};IconButton(onClick={deleting=s},enabled=!busy&&!active){Icon(Icons.Default.Delete,stringResource(R.string.ui_remove))} }
        }}
    }
    deleting?.let{s->Confirm(R.string.ui_remove_sub_confirm,{deleting=null}){model.deleteSubscription(s.id);deleting=null}}
}
@Composable private fun Confirm(message:Int,dismiss:()->Unit,confirm:()->Unit){AlertDialog(onDismissRequest=dismiss,text={Text(stringResource(message))},confirmButton={TextButton(onClick=confirm){Text(stringResource(R.string.ui_remove),color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick=dismiss){Text(stringResource(R.string.ui_cancel))}})}
@Composable private fun Settings(model:FoundationViewModel,prefs:UiPrefs,busy:Boolean,language:(String)->Unit){
    val minutes by model.minutes.collectAsStateWithLifecycle();val onOpen by model.onOpen.collectAsStateWithLifecycle();var intervalOpen by remember{mutableStateOf(false)};var languageOpen by remember{mutableStateOf(false)}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        Panel{Section(R.string.ui_appearance); ThemeChoice.entries.forEach{t->Row(Modifier.fillMaxWidth().clickable(enabled=!busy){model.theme(t)},verticalAlignment=Alignment.CenterVertically){RadioButton(t==prefs.theme,{model.theme(t)},enabled=!busy);Text(stringResource(when(t){ThemeChoice.SYSTEM->R.string.ui_system;ThemeChoice.LIGHT->R.string.ui_light;ThemeChoice.DARK->R.string.ui_dark}))}}}
        Panel{Section(R.string.ui_language);val tag=AppCompatDelegate.getApplicationLocales().toLanguageTags();Box{OutlinedButton(onClick={languageOpen=true},modifier=Modifier.fillMaxWidth()){Text(stringResource(if(tag.startsWith("fa"))R.string.ui_persian else if(tag.startsWith("en"))R.string.ui_english else R.string.ui_system))};DropdownMenu(languageOpen,{languageOpen=false}){listOf("" to R.string.ui_system,"fa" to R.string.ui_persian,"en" to R.string.ui_english).forEach{(tag,id)->DropdownMenuItem(text={Text(stringResource(id))},onClick={languageOpen=false;language(tag)})}}}}
        Panel{Section(R.string.ui_auto_refresh);Row(verticalAlignment=Alignment.CenterVertically){Text(stringResource(R.string.ui_on_open),modifier=Modifier.weight(1f));Switch(onOpen,{model.configure(minutes,it)},enabled=!busy)};Muted(stringResource(R.string.ui_interval));Box{OutlinedButton(onClick={intervalOpen=true},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(intervalLabel(minutes))};DropdownMenu(intervalOpen,{intervalOpen=false}){listOf(0L,15L,60L,180L,360L,720L,1440L,10080L).forEach{m->DropdownMenuItem(text={Text(intervalLabel(m))},onClick={intervalOpen=false;model.configure(m,onOpen)})}}}}
        AdvancedSettings(model, busy)
        Panel { Section(R.string.vpn_system_settings); val ctx = LocalContext.current; OutlinedButton(onClick={runCatching{ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_VPN_SETTINGS))}}){Text(stringResource(R.string.vpn_system_settings))}; OutlinedButton(onClick={runCatching{ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))}}){Text(stringResource(R.string.vpn_battery))}; OutlinedButton(onClick={runCatching{ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+ctx.packageName)))}}){Text(stringResource(R.string.vpn_app_settings))}; Muted(stringResource(R.string.vpn_system_notice)) }
        Panel{Section(R.string.ui_about);Text("Azin VPN · 1.0.0");Muted(stringResource(R.string.ui_build_notice));Muted("GPL-3.0 · sing-box 1.12.0 · Vazirmatn OFL 1.1")}
    }
}
@Composable private fun intervalLabel(m:Long)=if(m==0L)stringResource(R.string.disabled)else if(m%60L==0L)stringResource(R.string.ui_hours,m/60)else stringResource(R.string.ui_minutes,m)
@Composable private fun SubscriptionDialog(existing:SubscriptionEntity?,busy:Boolean,dismiss:()->Unit,save:(String,String)->Unit){
    var name by remember(existing?.id){mutableStateOf(existing?.name.orEmpty())};var url by remember(existing?.id){mutableStateOf("")}
    AlertDialog(onDismissRequest={if(!busy)dismiss()},title={Text(stringResource(if(existing==null)R.string.ui_add_sub else R.string.ui_edit_sub))},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){OutlinedTextField(name,{name=it.take(160)},label={Text(stringResource(R.string.ui_name))},singleLine=true);SecretField(url,{url=it.take(16384)},if(existing==null)R.string.ui_url else R.string.ui_new_url)}},confirmButton={Button(onClick={save(name,url)},enabled=!busy&&name.isNotBlank()&&(existing!=null||url.isNotBlank())){Text(stringResource(R.string.ui_save))}},dismissButton={TextButton(onClick=dismiss,enabled=!busy){Text(stringResource(R.string.ui_cancel))}})
}

@Composable private fun LoadingSkeleton() {
    val transition=rememberInfiniteTransition(label="loading")
    val alpha by transition.animateFloat(.35f,.85f,infiniteRepeatable(tween(900),RepeatMode.Reverse),label="loadingAlpha")
    val color=MaterialTheme.colorScheme.surfaceVariant.copy(alpha=alpha)
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
        Box(Modifier.width(180.dp).height(32.dp).clip(RoundedCornerShape(10.dp)).background(color))
        Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(24.dp)).background(color),contentAlignment=Alignment.Center){CircularProgressIndicator()}
        repeat(2){Box(Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(20.dp)).background(color))}
    }
}
