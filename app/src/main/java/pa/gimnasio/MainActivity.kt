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
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        var loaded by mutableStateOf<Store?>(null)
        lifecycleScope.launch {
            val store=withContext(Dispatchers.IO) { Store.get(applicationContext) }
            loaded=store
            store.enqueue()
            launch { syncWeights(store) }
        }
        setContent {
            val db=loaded
            if(db==null) {
                val theme=if(isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
                MaterialTheme(colorScheme=theme) {
                    Surface(Modifier.fillMaxSize()) {
                        Box(contentAlignment=Alignment.Center) { CircularProgressIndicator() }
                    }
                }
            } else {
                val s by db.state.collectAsStateWithLifecycle()
                val dark=when(s.local.theme) { 1->false; 2->true; else->isSystemInDarkTheme() }
                DisposableEffect(dark) {
                    val bars=if(dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0,0)
                    enableEdgeToEdge(bars,bars)
                    if(Build.VERSION.SDK_INT>=29) window.isNavigationBarContrastEnforced=false
                    onDispose { }
                }
                val scheme=when {
                    Build.VERSION.SDK_INT>=31 && s.local.dynamic ->
                        if(dark) dynamicDarkColorScheme(this@MainActivity) else dynamicLightColorScheme(this@MainActivity)
                    else -> accentScheme(s.local.accent,dark)
                }
                MaterialTheme(colorScheme=scheme,typography=gymTypography,shapes=Shapes(small=RoundedCornerShape(20.dp),medium=RoundedCornerShape(24.dp),large=RoundedCornerShape(30.dp))) {
                    val ui=remember(s.local.english,s.local.monthFirst) { Ui(s.local.english,s.local.monthFirst) }
                    CompositionLocalProvider(LocalUi provides ui, LocalAlpha provides s.local.alpha) {
                        WithExerciseArt(db,s.local.exerciseArt,s.catalog) { App(db,s) }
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
        lazy { ExerciseSearch(choices.flatMap { listOf(it.name,it.group) },artIndex) }
    }
    val results=remember(ordered,q,index) {
        if(q.isBlank()) ordered else {
            val keys=index.value.matches(q)
            ordered.filter { it.name in keys || it.group in keys }
        }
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
                            if(ex.name!=ex.group) Caption(ui.name(ex.group))
                        }
                        if(editingArt) Icon(Icons.Rounded.Edit,ui("Editar ejercicio","Edit exercise"),Modifier.size(19.dp),tint=colors.primary)
                    }
                    HorizontalDivider(color=colors.outlineVariant.copy(alpha=.5f))
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Sheet(close:()->Unit,content:@Composable ColumnScope.()->Unit) {
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(edge.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom=22.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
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

@Composable fun App(db:Store,s:State) {
    val ui=LocalUi.current
    val pages=listOf(ui("Entrenar","Train"),ui("Historial","History"),ui("Progreso","Progress"),ui("Peso","Weight"))
    val icons=listOf(Icons.Rounded.FitnessCenter,Icons.Rounded.History,Icons.AutoMirrored.Rounded.ShowChart,Icons.Rounded.MonitorWeight)
    var page by rememberSaveable { mutableIntStateOf(0) }
    val savedPages=rememberSaveableStateHolder()
    var panel by rememberSaveable { mutableIntStateOf(0) }
    val settings=panel!=0
    var viaSettings by rememberSaveable { mutableStateOf(false) }
    fun back() {
        if(panel>1 && viaSettings) panel=1 else if(settings) panel=0 else page=0
    }
    val title=when(panel) {
        1 -> ui("Ajustes","Settings")
        2 -> ui("Sincronización","Sync")
        3 -> ui("Copias y archivos","Backups and files")
        4 -> ui("Papelera","Trash")
        else -> pages[page]
    }
    var finish by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    val draft=s.local.draft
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
    var session by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedSession=session
    if(selectedSession!=null) {
        Box(Modifier.fillMaxSize().background(colors.surface).safeDrawingPadding(),contentAlignment=Alignment.TopCenter) {
            Surface(Modifier.widthIn(max=650.dp),color=colors.surface,contentColor=colors.onSurface) {
                SessionEditor(selectedSession,s,db) { saved ->
                    session=null
                    if(saved && db.state.value.local.undoDelay()==0L) {
                        scope.launch { bars.showSnackbar(ui("Sesión actualizada","Workout updated")) }
                    }
                }
            }
        }
        return
    }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    if(editing!=null) {
        Box(Modifier.fillMaxSize().background(colors.surface).safeDrawingPadding(),contentAlignment=Alignment.TopCenter) {
            Surface(Modifier.widthIn(max=650.dp),color=colors.surface,contentColor=colors.onSurface) { ProgramEditor(s,db,editing.orEmpty()) { editing=null } }
        }
        return
    }
    BackHandler(settings || page!=0) { back() }
    Scaffold(
        snackbarHost={ SnackbarHost(bars) { Snackbar(it,actionColor=colors.inverseOnSurface) } },
        topBar={
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start=if(settings) 6.dp else 20.dp,end=8.dp).heightIn(min=60.dp),
                verticalAlignment=Alignment.CenterVertically) {
                if(settings) IconButton({back()}) { Icon(Icons.AutoMirrored.Rounded.ArrowBack,ui("Volver","Back")) }
                Text(title,Modifier.weight(1f),style=fonts.headlineSmall,fontWeight=FontWeight.Bold)
                if(!settings) {
                    SyncButton(s.local) { viaSettings=false;panel=2 }
                    IconButton({viaSettings=true;panel=1}) { Icon(Icons.Rounded.Settings,ui("Ajustes","Settings")) }
                }
            }
        },bottomBar={
            if(!settings) Column {
                if(page==0 && draft!=null) SessionBar(draft,s,{discard=true}) { finish=true }
                NavigationBar {
                    pages.forEachIndexed { i,t ->
                        NavigationBarItem(page==i,{page=i},{Icon(icons[i],null)},label={
                            FittedLabel(t,fonts.labelMedium.copy(color=LocalContentColor.current))
                        })
                    }
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),contentAlignment=Alignment.TopCenter) {
            Box(Modifier.widthIn(max=650.dp).fillMaxSize()) {
                Crossfade(if(settings) 4 else page,label="Sección") { target ->
                    savedPages.SaveableStateProvider(target) {
                        when(target) {
                            0 -> Training(s,db) { editing=it }
                            1 -> History(s,db) { session=codec.encodeToString(it.rows) }
                            2 -> Progress(s,db)
                            3 -> BodyWeight(s,db) { viaSettings=false;panel=4 }
                            else -> if(panel==4) TrashScreen(s,db,bars) else Settings(s,db,panel) { panel=it }
                        }
                    }
                }
            }
        }
    }
    if(finish && draft!=null) Confirm(ui("¿Guardar entrenamiento?","Save workout?"),
        ui.sets(draft.count)+"    "+elapsed((draft.last-(draft.first ?: draft.last))/1000)+"\n"+
            ui("Solo se guardarán los ejercicios con series.","Only exercises with logged sets will be saved."),
        ui("Guardar","Save"),{finish=false}) {
        db.finish()
        savedPages.removeState(1)
        page=1
        scope.launch { bars.showSnackbar(ui("Sesión guardada en este teléfono","Workout saved on this phone")) }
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
