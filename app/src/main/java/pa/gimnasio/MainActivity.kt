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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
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
        lifecycleScope.launch {
            val db=withContext(Dispatchers.IO) { Store.get(applicationContext) }
            db.enqueue()
            launch { syncWeights(db) }
            setContent {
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
                    dark -> darkColorScheme(primary=Color(0xFF91EDC4),onPrimary=Color(0xFF003829),
                        primaryContainer=Color(0xFF184C3C),onPrimaryContainer=Color(0xFFAEF7D4),
                        secondaryContainer=Color(0xFF26453C),onSecondaryContainer=Color(0xFFD0F9E7),
                        surface=Color(0xFF101513),background=Color(0xFF101513),
                        surfaceContainer=Color(0xFF1C2421),surfaceContainerHigh=Color(0xFF26312D))
                    else -> lightColorScheme(primary=Color(0xFF006B51),onPrimary=Color.White,
                        primaryContainer=Color(0xFFBAF4D9),onPrimaryContainer=Color(0xFF053B2C),
                        secondaryContainer=Color(0xFFD1EADF),onSecondaryContainer=Color(0xFF14382B),
                        background=Color(0xFFF8FBF8),surface=Color(0xFFF8FBF8),
                        surfaceContainer=Color(0xFFECF3EF),surfaceContainerHigh=Color(0xFFE2EDE7))
                }
                MaterialTheme(colorScheme=scheme,shapes=Shapes(small=RoundedCornerShape(20.dp),medium=RoundedCornerShape(24.dp),large=RoundedCornerShape(30.dp))) { App(db,s) }
            }
        }
    }
}
val colors @Composable get()=MaterialTheme.colorScheme
val fonts @Composable get()=MaterialTheme.typography
val edge=Modifier.padding(horizontal=20.dp)
@Composable fun Caption(text:String,modifier:Modifier=Modifier)=Text(text,modifier,color=colors.onSurfaceVariant,style=fonts.bodyMedium)
@Composable fun Heading(text:String,modifier:Modifier=Modifier)=Text(text,modifier,style=fonts.titleMedium,fontWeight=FontWeight.SemiBold)
@Composable fun Gap(n:Int=12)=Spacer(Modifier.height(n.dp))
@Composable fun Action(text:String,enabled:Boolean=true,click:()->Unit)=Button(click,Modifier.fillMaxWidth().heightIn(min=54.dp),enabled=enabled) {
    Text(text,style=fonts.titleMedium)
}
@Composable fun Confirm(title:String,body:String,label:String,close:()->Unit,yes:()->Unit) {
    Sheet(close) {
        Text(title,style=fonts.titleLarge)
        Text(body)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            TextButton(close,Modifier.weight(1f).heightIn(min=50.dp)) { Text("Cancelar") }
            Button({close();yes()},Modifier.weight(1f).heightIn(min=50.dp)) { Text(label) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Catalog(title:String,choices:List<Exercise>,close:()->Unit,select:(Exercise)->Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val results=choices.filter { it.name.contains(q.trim(),true) || it.group.contains(q.trim(),true) }
    val list=rememberLazyListState()
    LaunchedEffect(q) { list.scrollToItem(0) }
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(edge.fillMaxWidth().fillMaxHeight(.82f)) {
            Text(title,style=fonts.titleLarge,fontWeight=FontWeight.SemiBold)
            Gap()
            SearchInput(q,"Ejercicio o músculo") {q=it}
            Gap()
            if(results.isEmpty()) Caption("Sin ejercicios para esta búsqueda.")
            LazyColumn(Modifier.weight(1f),state=list) {
                items(results,key={it.name}) { ex ->
                    Column(Modifier.fillMaxWidth().clickable { select(ex) }.padding(vertical=13.dp)) {
                        Text(ex.name,style=fonts.bodyLarge,fontWeight=FontWeight.Medium)
                        if(ex.name!=ex.group) Caption(ex.group)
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
@Composable fun SearchInput(value:String,label:String,change:(String)->Unit) {
    TextField(value,change,Modifier.fillMaxWidth(),singleLine=true,placeholder={ Text(label) },
        shape=CircleShape,colors=TextFieldDefaults.colors(
            focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent,
            focusedContainerColor=colors.surfaceContainerHigh,unfocusedContainerColor=colors.surfaceContainer))
}
@Composable fun App(db:Store,s:State) {
    val pages=listOf("Entrenar","Historial","Progreso","Peso")
    val icons=listOf(Icons.Rounded.FitnessCenter,Icons.Rounded.History,Icons.AutoMirrored.Rounded.ShowChart,Icons.Rounded.MonitorWeight)
    var page by rememberSaveable { mutableIntStateOf(0) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var finish by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    val draft=s.local.draft
    val count=s.local.pending.size
    val bars=remember { SnackbarHostState() }
    val scope=rememberCoroutineScope()
    BackHandler(settings || page!=0) { if(settings) settings=false else page=0 }
    Scaffold(
        snackbarHost={ SnackbarHost(bars) },
        topBar={
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start=20.dp,end=8.dp).heightIn(min=64.dp),
                verticalAlignment=Alignment.CenterVertically) {
                if(settings) IconButton({settings=false}) { Icon(Icons.AutoMirrored.Rounded.ArrowBack,"Volver") }
                Text(if(settings) "Ajustes" else pages[page],Modifier.weight(1f),style=fonts.headlineSmall,fontWeight=FontWeight.Bold)
                if(!settings) {
                    if(page==0 && draft!=null) IconButton({discard=true}) { Icon(Icons.Rounded.DeleteOutline,"Descartar sesión") }
                    TextButton({settings=true}) {
                        Icon(if(count>0) Icons.Rounded.CloudUpload else if(s.local.email.isBlank() || s.local.status.isNotEmpty())
                            Icons.Rounded.CloudOff else Icons.Rounded.CloudDone,null,Modifier.size(19.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if(count>0) "$count en cola" else if(s.local.email.isBlank()) "Local" else "Sheets")
                    }
                    IconButton({settings=true}) { Icon(Icons.Rounded.Settings,"Ajustes") }
                }
            }
        },bottomBar={
            if(!settings) Column {
                if(page==0 && draft!=null) SessionBar(draft,s) { finish=true }
                NavigationBar {
                    pages.forEachIndexed { i,t ->
                        NavigationBarItem(page==i,{page=i},{Icon(icons[i],null)},label={Text(t)})
                    }
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),contentAlignment=Alignment.TopCenter) {
            Box(Modifier.widthIn(max=650.dp).fillMaxSize()) {
                Crossfade(if(settings) 4 else page,label="Sección") { target ->
                    when(target) {
                        0 -> Training(s,db)
                        1 -> History(s)
                        2 -> Progress(s)
                        3 -> BodyWeight(s,db)
                        else -> Settings(s,db)
                    }
                }
            }
        }
    }
    if(finish && draft!=null) Confirm("¿Guardar entrenamiento?",
        seriesLabel(draft.count)+". Solo se guardarán los ejercicios con series registradas.",
        "Guardar",{finish=false}) {
        db.save { it.copy(draft=null,pending=it.pending+Change(session=draft.complete())) }
        page=1
        scope.launch { bars.showSnackbar("Sesión guardada en este teléfono") }
    }
    if(discard) Confirm("¿Descartar esta sesión?","Se borrarán las series de la sesión en curso.","Descartar",{discard=false}) {
        db.edit { it.copy(draft=null) }
    }
}
