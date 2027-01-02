package pa.gimnasio

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

import android.os.*
import androidx.activity.*
import androidx.activity.compose.*
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity:ComponentActivity() {
    private var request by mutableLongStateOf(0L)
    override fun onNewIntent(intent:android.content.Intent) {
        super.onNewIntent(intent)
        request=intent.getLongExtra("opened",0)
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        if(savedInstanceState==null) request=intent.getLongExtra("opened",0)
        enableEdgeToEdge()
        var loadingPreferences by mutableStateOf<Local?>(null)
        var loaded by mutableStateOf<Store?>(null)
        lifecycleScope.launch {
            val store=withContext(Dispatchers.IO) {
                Store.get(applicationContext) { loadingPreferences=it }
            }
            loaded=store
            loadingPreferences=null
            store.enqueue()
            launch { syncWeights(store) }
        }
        setContent {
            val db=loaded
            val s=db?.state?.collectAsStateWithLifecycle()?.value
            val local=s?.local ?: loadingPreferences ?: return@setContent
            val dark=when(local.theme) { 1->false; 2->true; else->isSystemInDarkTheme() }
            DisposableEffect(dark) {
                val bars=if(dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0,0)
                enableEdgeToEdge(bars,bars)
                if(Build.VERSION.SDK_INT>=29) window.isNavigationBarContrastEnforced=false
                onDispose { }
            }
            val scheme=when {
                Build.VERSION.SDK_INT>=31 && local.dynamic ->
                    if(dark) dynamicDarkColorScheme(this@MainActivity) else dynamicLightColorScheme(this@MainActivity)
                else -> accentScheme(local.accent,dark)
            }
            MaterialTheme(colorScheme=scheme,typography=gymTypography,shapes=Shapes(small=RoundedCornerShape(20.dp),medium=RoundedCornerShape(24.dp),large=RoundedCornerShape(30.dp))) {
                if(db==null || s==null) {
                    Surface(Modifier.fillMaxSize()) {
                        Box(contentAlignment=Alignment.Center) { CircularProgressIndicator(color=colors.primary) }
                    }
                } else {
                    val ui=remember(s.local.english,s.local.monthFirst,s.local.sundayFirst,s.local.pounds,s.local.decimalPoint) {
                        s.local.displayUi()
                    }
                    CompositionLocalProvider(LocalUi provides ui, LocalAlpha provides s.local.alpha) {
                        WithExerciseArt(db,s.local.exerciseArt,s.catalog) { App(db,s,request) { request=0 } }
                    }
                }
            }
        }
    }
}
val LocalAlpha=staticCompositionLocalOf { true }
val colors @Composable get()=MaterialTheme.colorScheme
val fonts @Composable get()=MaterialTheme.typography
val edge=Modifier.padding(horizontal=20.dp)
@Composable fun Caption(text:String,modifier:Modifier=Modifier)=Text(text,modifier,color=colors.onSurfaceVariant,style=fonts.bodyMedium)
@Composable fun Heading(text:String,modifier:Modifier=Modifier)=Text(text,modifier.semantics { heading() },style=fonts.titleMedium,fontWeight=FontWeight.SemiBold)
@Composable fun Gap(n:Int=12)=Spacer(Modifier.height(n.dp))
@Composable fun Action(text:String,enabled:Boolean=true,click:()->Unit)=Button(click,Modifier.fillMaxWidth().heightIn(min=54.dp),enabled=enabled) {
    Text(text,style=fonts.titleMedium)
}
@Composable fun Confirm(title:String,body:String,label:String,close:()->Unit,dismiss:String?=null,yes:()->Unit) {
    val ui=LocalUi.current
    Sheet(close) {
        Text(title,style=fonts.titleLarge)
        Text(body)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            TextButton(close,Modifier.weight(1f).heightIn(min=50.dp)) { Text(dismiss ?: ui("Cancelar","Cancel")) }
            Button({close();yes()},Modifier.weight(1f).heightIn(min=50.dp)) { Text(label) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Catalog(title:String,choices:List<Exercise>,close:()->Unit,editingArt:Boolean=false,create:((String)->Unit)?=null,select:(Exercise)->Unit) {
    val ui=LocalUi.current
    val alpha=LocalAlpha.current
    var q by rememberSaveable { mutableStateOf("") }
    val ordered=remember(choices,ui,alpha) { ui.ordered(choices,alpha) { it.name } }
    val artIndex=exerciseLibrary()
    val index=remember(choices,artIndex) {
        lazy { ExerciseSearch(choices.flatMap { listOf(it.name,it.group)+it.muscles.keys },artIndex) }
    }
    val keys=remember(q,index) { if(q.isBlank()) null else index.value.matches(q) }
    val results=remember(ordered,keys) {
        if(keys==null) ordered else ordered.filter { it.matchesCatalog(keys) }
    }
    val list=rememberLazyListState()
    LaunchedEffect(q) { list.scrollToItem(0) }
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(edge.fillMaxWidth().fillMaxHeight(.82f)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(title,Modifier.weight(1f),style=fonts.titleLarge,fontWeight=FontWeight.SemiBold)
                if(create!=null) FilledTonalButton({create(q.trim())}) {
                    Icon(Icons.Rounded.Add,null,Modifier.size(18.dp))
                    Text(ui("Nuevo","New"))
                }
            }
            Gap()
            SearchInput(q,ui("Ejercicio o músculo","Exercise or muscle")) {q=it}
            Gap()
            LazyColumn(Modifier.weight(1f),state=list) {
                if(results.isEmpty()) item {
                    if(create!=null) TextButton({create(q.trim())}) { Text(ui("Crear ejercicio","Create exercise")) }
                    else Caption(ui("Sin coincidencias","No matches"))
                }
                items(results,key={it.name}) { ex ->
                    Row(Modifier.fillMaxWidth().clickable { select(ex) }.padding(vertical=9.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        ExerciseThumbnail(ex.name,editable=!editingArt)
                        Column(Modifier.weight(1f)) {
                            Text(ex.name,style=fonts.bodyLarge,fontWeight=FontWeight.Medium)
                            val others=if(keys==null) emptyList() else ex.muscles.keys.filter { it!=ex.group && it in keys }
                            if(others.isNotEmpty()) Caption((listOf(ex.group)+others).joinToString(", ") { ui.name(it) })
                            else if(ex.name!=ex.group) Caption(ui.name(ex.group))
                        }
                        if(editingArt) Icon(Icons.Rounded.Edit,ui("Editar ejercicio","Edit exercise"),Modifier.size(19.dp),tint=colors.primary)
                    }
                    Gap(8)
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Sheet(close:()->Unit,compact:Boolean=false,content:@Composable ColumnScope.()->Unit) {
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        dragHandle=if(compact) null else ({ BottomSheetDefaults.DragHandle() })) {
        Column(edge.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(top=if(compact) 10.dp else 0.dp,bottom=if(compact) 8.dp else 22.dp),
            verticalArrangement=Arrangement.spacedBy(if(compact) 4.dp else 12.dp),content=content)
    }
}
@Composable fun SearchInput(value:String,label:String,link:Boolean=false,change:(String)->Unit) {
    val ui=LocalUi.current
    val focus=androidx.compose.ui.platform.LocalFocusManager.current
    TextField(value,change,Modifier.fillMaxWidth(),singleLine=true,placeholder={ Text(label) },
        leadingIcon={ Icon(if(link) Icons.Rounded.Link else Icons.Rounded.Search,null) },
        trailingIcon=if(value.isEmpty()) null else ({ IconButton({change("")}) { Icon(Icons.Rounded.Close,ui("Limpiar","Clear")) } }),
        keyboardOptions=KeyboardOptions(imeAction=androidx.compose.ui.text.input.ImeAction.Done),
        keyboardActions=androidx.compose.foundation.text.KeyboardActions(onDone={focus.clearFocus()}),
        shape=CircleShape,colors=TextFieldDefaults.colors(
            focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent,
            focusedContainerColor=colors.surfaceContainerHigh,unfocusedContainerColor=colors.surfaceContainer))
}
internal data class SyncIndicator(val icon:ImageVector,val status:String,val showText:Boolean=false)

internal fun Local.syncIndicator(ui:Ui):SyncIndicator {
    val count=pending.size
    return when {
        count>0 -> SyncIndicator(if(email.isBlank()) Icons.Rounded.CloudOff else Icons.Rounded.CloudUpload,
            ui("$count en cola","$count queued"),email.isNotBlank())
        email.isBlank() -> SyncIndicator(Icons.Rounded.CloudOff,ui("Guardado local","Saved locally"))
        status=="Sincronizando con Google" || status=="Esperando conexión" ->
            SyncIndicator(Icons.Rounded.Sync,ui.status(status))
        status.isNotBlank() -> SyncIndicator(Icons.Rounded.SyncProblem,ui("Revisar","Review"),true)
        else -> SyncIndicator(Icons.Rounded.CloudDone,ui("Al día","Up to date"))
    }
}

@Composable private fun SyncButton(local:Local,open:()->Unit) {
    val ui=LocalUi.current
    val indicator=remember(local,ui) { local.syncIndicator(ui) }
    val label=Modifier.semantics {
        contentDescription=ui("Sincronización","Sync")
        stateDescription=indicator.status
    }
    if(indicator.showText && !narrowLayout) {
        TextButton(open,label) {
            Icon(indicator.icon,null,Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(indicator.status,Modifier.clearAndSetSemantics {})
        }
    } else IconButton(open,label) {
        Icon(indicator.icon,null,tint=if(indicator.showText) colors.primary else colors.onSurfaceVariant)
    }
}

@Composable fun App(db:Store,s:State,request:Long,consume:()->Unit) {
    val ui=LocalUi.current
    val pages=listOf(ui("Entrenar","Train"),ui("Historial","History"),ui("Progreso","Progress"),ui("Peso","Weight"))
    val icons=listOf(Icons.Rounded.FitnessCenter,Icons.Rounded.History,Icons.AutoMirrored.Rounded.ShowChart,Icons.Rounded.MonitorWeight)
    var route by rememberSaveable { mutableStateOf(GymRoute()) }
    val checkUpdates = rememberUpdateCheck()
    val savedPages=rememberSaveableStateHolder()
    val day=route.day.takeIf { route.tab==1 && route.panel==0 && route.session==null }
    LaunchedEffect(day,s.history) {
        if(day!=null && s.history.none { it.day.toEpochDay()==day }) route=route.copy(day=null)
    }
    var finish by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    val draft=s.local.draft
    ReminderPermission(db,s.local)
    var reopen by remember { mutableLongStateOf(0L) }
    LaunchedEffect(request) {
        if(request>0 && request==draft?.pendingSet?.opened) {
            finish=false
            discard=false
            route=GymRoute()
            reopen=request
        }
        consume()
    }
    val bars=remember { SnackbarHostState() }
    val scope=rememberCoroutineScope()
    val removed=s.local.trash.firstOrNull()
    LaunchedEffect(removed?.id) {
        val delayLeft=s.local.undoDelay()
        if(removed!=null && delayLeft>0) {
            bars.currentSnackbarData?.dismiss()
            val answer=withTimeoutOrNull(delayLeft) {
                bars.showSnackbar(if(removed.weight!=null) ui("Pesaje eliminado","Weigh-in deleted")
                    else ui("Sesión actualizada","Workout updated"),ui("Deshacer","Undo"),duration=SnackbarDuration.Indefinite)
            }
            if(answer==SnackbarResult.ActionPerformed) {
                try { db.recover(removed.id) }
                catch(e:Conflict) { bars.showSnackbar(ui.status(e.message.orEmpty())) }
            }
        }
    }
    PredictiveNavigation(route,{ route=it }) { screen ->
        if(screen.session!=null || screen.program!=null) {
            Box(Modifier.fillMaxSize().background(colors.surface).safeDrawingPadding(),contentAlignment=Alignment.TopCenter) {
                Surface(Modifier.widthIn(max=650.dp),color=colors.surface,contentColor=colors.onSurface) {
                    if(screen.session!=null) {
                        SessionEditor(screen.session,s,db,screen==route) { saved ->
                            route=screen.copy(session=null)
                            if(saved && db.state.value.local.undoDelay()==0L) {
                                scope.launch { bars.showSnackbar(ui("Sesión actualizada","Workout updated")) }
                            }
                        }
                    } else {
                        ProgramEditor(s,db,screen.program.orEmpty(),screen==route) { route=screen.copy(program=null) }
                    }
                }
            }
            return@PredictiveNavigation
        }
        val page=screen.tab
        val panel=screen.panel
        val settings=panel!=0
        val title=when(panel) {
            1 -> ui("Ajustes","Settings")
            2 -> ui("Sincronización","Sync")
            3 -> ui("Copias y archivos","Backups and files")
            4 -> ui("Papelera","Trash")
            7 -> "Health Connect"
            else -> pages[page]
        }
        Scaffold(
            snackbarHost={ if(screen==route) SnackbarHost(bars) { Snackbar(it,actionColor=colors.inverseOnSurface) } },
            topBar={
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start=if(settings) 6.dp else 20.dp,end=8.dp).heightIn(min=60.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    if(settings) IconButton({ screen.parent()?.let { route=it } }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack,ui("Volver","Back"))
                    }
                    Text(title,Modifier.weight(1f),style=fonts.headlineSmall,fontWeight=FontWeight.Bold)
                    if(!settings) {
                        SyncButton(s.local) { route=screen.copy(panel=2) }
                        IconButton({route=screen.copy(panel=1)}) { Icon(Icons.Rounded.Settings,ui("Ajustes","Settings")) }
                    }
                }
            },bottomBar={
                if(!settings) Column {
                    if(page==0 && draft!=null) SessionBar(draft,s,db,{discard=true}) { finish=true }
                    NavigationBar {
                        pages.forEachIndexed { i,t ->
                            NavigationBarItem(page==i,{route=screen.copy(tab=i)},{Icon(icons[i],null)},label={
                                FittedLabel(t,fonts.labelMedium.copy(color=LocalContentColor.current))
                            })
                        }
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),contentAlignment=Alignment.TopCenter) {
                Box(Modifier.widthIn(max=650.dp).fillMaxSize()) {
                    savedPages.SaveableStateProvider(screen.stateKey) {
                        when {
                            panel==4 -> TrashScreen(s,db,bars)
                            settings -> Settings(s,db,panel,checkUpdates) { route=screen.copy(panel=it,viaSettings=true) }
                            page==0 -> Training(s,db,screen==route,reopen,{reopen=0}) { route=screen.copy(program=it) }
                            page==1 -> History(s,db,screen.day,{ route=screen.copy(day=it) },{
                                savedPages.removeState(GymRoute().stateKey)
                                route=GymRoute()
                            }) {
                                route=screen.copy(session=codec.encodeToString(it.rows))
                            }
                            page==2 -> Progress(s,db)
                            page==3 -> BodyWeight(s,db) { route=screen.copy(panel=4) }
                        }
                    }
                }
            }
        }
    }
    if(finish && draft!=null && draft.pendingSet==null && draft.paused.isNotEmpty()) {
        LaunchedEffect(draft) { db.edit { it.resumeSet(draft.paused.keys.first()) } }
    } else if(finish && draft?.pendingSet!=null) {
        PendingDecision(s,db,{finish=false},{finish=false;reopen=draft.pendingSet.opened}) {
            finish=db.state.value.local.draft?.let { it.count>0 || it.paused.isNotEmpty() }==true
        }
    } else if(finish && draft!=null) {
        val records=remember(draft,s.history,s.catalog) {
            draft.rows.filter { it.work.isNotEmpty() }.flatMap { row ->
                personalBests(s.history,row,s.catalog[row.name]?.assisted==true)
            }
        }
        val summary=if(records.isEmpty()) "" else "\n\n"+ui("Nuevos récords personales","New personal records")+"\n"+
            records.recordSummary(ui)
        Confirm(ui("¿Guardar entrenamiento?","Save workout?"),
        ui.sets(draft.count)+"    "+elapsed((draft.last-(draft.first ?: draft.last))/1000)+"\n"+
            ui("Solo se guardarán los ejercicios con series.","Only exercises with logged sets will be saved.")+summary,
        ui("Guardar","Save"),{finish=false}) {
        db.finish()
        savedPages.removeState(GymRoute(tab=1).stateKey)
        route=GymRoute(tab=1)
        scope.launch {
            bars.showSnackbar(if(records.isEmpty()) ui("Sesión guardada en este teléfono","Workout saved on this phone")
                else if(records.size==1) ui("Sesión guardada. Nuevo récord personal","Workout saved. New personal record")
                else ui("Sesión guardada. ${records.size} nuevos récords","Workout saved. ${records.size} new records"))
        }
        }
    }
    if(discard && draft!=null) Confirm(
        ui("¿Cancelar entrenamiento?","Cancel workout?"),
        ui("Se descartarán los ejercicios y las series de esta sesión. Tu historial y tu racha se mantienen.",
            "This workout and its sets will be discarded. Your history and streak will stay the same."),
        ui("Salir sin guardar","Exit without saving"),{discard=false},ui("Seguir entrenando","Keep training")) {
        db.configure { it.cancelWorkout() }
        scope.launch { bars.showSnackbar(ui("Entrenamiento cancelado","Workout canceled")) }
    }
}
