package pa.gimnasio

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.io.IOException

private const val DIRECTORY="exercise-art"
private object ArtCache {
    // One entry is shared by every screen, language, theme and exercise variant.
    val images=object:LruCache<String,Bitmap>(1024*1024) {
        override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
    }
    @Volatile var index:ArtLibrary?=null
        private set
    @Synchronized fun load(assets:AssetManager)=index ?: assets.open("$DIRECTORY/index.txt")
        .bufferedReader().use { ArtLibrary(it.readLines()) }.also { index=it }
    private val workers=Dispatchers.IO.limitedParallelism(2)
    suspend fun bitmap(assets:AssetManager,id:String)=withContext(workers) {
        images.get(id) ?: try {
            assets.open("$DIRECTORY/$id.png").use { stream ->
                // Keep one byte of coverage per pixel. RGB comes from the theme.
                BitmapFactory.decodeStream(stream)?.let { source ->
                    try { source.extractAlpha() } finally { source.recycle() }
                }?.also {
                    it.prepareToDraw()
                    images.put(id,it)
                }
            }
        } catch(_:IOException) { null }
    }
}

private class ArtState(val library:ArtLibrary,val choices:Map<String,String>,val known:Map<String,Exercise>,val save:(String,String?)->Unit) {
    fun selected(name:String)=library.resolve(name,choices[artKey(name)])
}
private val LocalArt=compositionLocalOf<ArtState?> { null }

@Composable internal fun exerciseLibrary()=LocalArt.current?.library

@Composable internal fun WithExerciseArt(db:Store,choices:Map<String,String>,catalog:Map<String,Exercise>,content:@Composable ()->Unit) {
    val assets=LocalContext.current.assets
    val index by produceState(ArtCache.index,assets) {
        if(value==null) value=withContext(Dispatchers.IO) { ArtCache.load(assets) }
    }
    val state=remember(index,choices,db,catalog) {
        index?.let { library ->
            ArtState(library,choices,catalog) { name,id ->
                val key=artKey(name)
                if(key.isNotEmpty() && choices[key]!=id) {
                    db.configure { current ->
                        val next=if(id==null) current.exerciseArt-key else current.exerciseArt+(key to id)
                        current.copy(exerciseArt=next)
                    }
                }
            }
        }
    }
    CompositionLocalProvider(LocalArt provides state,content=content)
}

@Composable private fun Illustration(item:Drawing,modifier:Modifier=Modifier,small:Boolean=false) {
    val assets=LocalContext.current.assets
    key(item.id) {
        val cached=remember { ArtCache.images.get(item.id) }
        val bitmap=cached ?: produceState<Bitmap?>(null) { value=ArtCache.bitmap(assets,item.id) }.value
        val tint=colors.primary
        val filter=remember(tint,small) {
            // Boost subpixel coverage when the original contour is under one pixel.
            if(!small) ColorFilter.tint(tint) else ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
                0f,0f,0f,0f,tint.red*255f,
                0f,0f,0f,0f,tint.green*255f,
                0f,0f,0f,0f,tint.blue*255f,
                0f,0f,0f,1.8f,0f
            )))
        }
        if(bitmap!=null) Image(remember(bitmap) { bitmap.asImageBitmap() },null,modifier,
            contentScale=ContentScale.Fit,colorFilter=filter)
        else Spacer(modifier)
    }
}

@Composable internal fun ExerciseThumbnail(name:String,editable:Boolean=false) {
    val ui=LocalUi.current
    val art=LocalArt.current
    val item=remember(art,name) { art?.selected(name) }
    var picking by rememberSaveable(name) { mutableStateOf(false) }
    if(art!=null && item==null && !editable) return
    Box(Modifier.size(50.dp).then(if(editable) Modifier.clip(RoundedCornerShape(12.dp))
        .clickable(onClickLabel=ui("Elegir dibujo","Choose illustration")) { picking=true }
        .semantics { contentDescription=ui("Dibujo de ","Illustration for ")+name } else Modifier),
        contentAlignment=Alignment.Center) {
        if(item!=null) Illustration(item,Modifier.size(46.dp),small=true)
        else if(art!=null && editable) Icon(Icons.Rounded.AddPhotoAlternate,ui("Elegir dibujo","Choose illustration"),tint=colors.primary)
    }
    Spacer(Modifier.width(10.dp))
    if(picking) IllustrationPicker(name) { picking=false }
}

@Composable internal fun DraftIllustration(name:String,selection:String?,choose:(String?)->Unit) {
    val source=LocalArt.current ?: return
    val key=artKey(name)
    val choices=if(selection==null) source.choices-key else source.choices+(key to selection)
    val draft=remember(source,name,selection) { ArtState(source.library,choices,source.known) { _,id -> choose(id) } }
    CompositionLocalProvider(LocalArt provides draft) { PrepareIllustration(name) }
}

@Composable private fun PrepareIllustration(name:String) {
    val ui=LocalUi.current
    val art=LocalArt.current ?: return
    val key=remember(name) { artKey(name) }
    val known=remember(art.known,key) { art.known.keys.firstOrNull { artKey(it)==key } }
    val drawing=remember(art,name) { art.selected(name) }
    var picking by rememberSaveable(name) { mutableStateOf(false) }
    val action=when {
        drawing==null -> ui("Elegir dibujo","Choose illustration")
        key in art.choices -> ui("Dibujo elegido","Selected illustration")
        else -> ui("Dibujo sugerido","Suggested illustration")
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { picking=true }
        .padding(vertical=12.dp,horizontal=8.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        if(drawing!=null) Illustration(drawing,Modifier.size(74.dp))
        else Icon(Icons.Rounded.AddPhotoAlternate,null,Modifier.size(36.dp),tint=colors.primary)
        Column(Modifier.weight(1f)) {
            Heading(action)
            if(known!=null) Caption(known)
        }
        Icon(Icons.Rounded.Edit,ui("Cambiar dibujo","Change illustration"),Modifier.size(20.dp),tint=colors.primary)
    }
    if(picking) IllustrationPicker(known ?: name) { picking=false }
}

@Composable internal fun MovementAndMuscles(ex:Exercise) {
    val ui=LocalUi.current
    val art=LocalArt.current
    val drawing=remember(art,ex.name) { art?.selected(ex.name) }
    var picking by rememberSaveable(ex.name) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        if(drawing!=null) Box(Modifier.weight(1f).height(158.dp).clip(RoundedCornerShape(20.dp))
            .clickable { picking=true },contentAlignment=Alignment.Center) {
            Illustration(drawing,Modifier.fillMaxSize().padding(8.dp))
            Icon(Icons.Rounded.Edit,ui("Cambiar dibujo","Change illustration"),Modifier.align(Alignment.BottomEnd)
                .background(colors.surfaceContainerHigh,CircleShape).padding(7.dp).size(17.dp),tint=colors.onSurfaceVariant)
        }
        Anatomy(ex.muscles,Modifier.weight(1f).height(158.dp))
    }
    if(art!=null && drawing==null) {
        TextButton({picking=true}) { Text(ui("Elegir dibujo","Choose illustration")) }
    }
    Heading(ui.name(ex.group))
    val other=ex.muscles.keys.filter { it!=ex.group }
    if(other.isNotEmpty()) Caption(ui("También trabaja ","Also works ")+other.joinToString(", ") { ui.name(it).lowercase() })
    if(picking) IllustrationPicker(ex.name) { picking=false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun IllustrationPicker(name:String,close:()->Unit) {
    val ui=LocalUi.current
    val art=LocalArt.current ?: return
    var query by rememberSaveable(name) { mutableStateOf("") }
    val selected=remember(art,name) { art.selected(name) }
    val ranked=remember(art.library,name,selected) { art.library.rank(name,selected) }
    val options=remember(ranked,query) { art.library.search(ranked,query) }
    val grid=rememberLazyGridState()
    LaunchedEffect(query) { grid.scrollToItem(0) }
    val custom=artKey(name) in art.choices
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(edge.fillMaxWidth().fillMaxHeight(.86f)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                IconButton(close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack,ui("Volver","Back")) }
                Column(Modifier.weight(1f)) {
                    Heading(ui("Elegir dibujo","Choose illustration"))
                    Caption(name)
                }
            }
            Gap()
            SearchInput(query,ui("Buscar dibujos","Search illustrations")) { query=it }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                if(custom) TextButton({art.save(name,null);close()}) { Text(ui("Restablecer","Reset")) }
                if(selected!=null) TextButton({art.save(name,NO_ART);close()}) { Text(ui("Sin dibujo","No illustration")) }
            }
            if(!custom && selected==null) Gap()
            if(options.isEmpty()) Caption(ui("Sin coincidencias","No matches"))
            LazyVerticalGrid(columns=GridCells.Adaptive(if(narrowLayout) 128.dp else 104.dp),state=grid,
                modifier=Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(8.dp),
                verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=20.dp)) {
                items(options,key={it.id}) { item ->
                    val active=selected===item
                    Column(Modifier.clip(RoundedCornerShape(18.dp)).clickable {
                        art.save(name,item.id)
                        close()
                    }.semantics { this.selected=active }.padding(bottom=6.dp),
                        horizontalAlignment=Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(
                            if(active) colors.primaryContainer else colors.surfaceContainerHigh,RoundedCornerShape(18.dp))) {
                            Illustration(item,Modifier.fillMaxSize().padding(10.dp))
                            if(active) Icon(Icons.Rounded.CheckCircle,null,Modifier.align(Alignment.TopEnd)
                                .padding(4.dp).background(colors.surface,CircleShape).size(20.dp),tint=colors.primary)
                        }
                        Gap(5)
                        Text(item.title(ui),style=fonts.labelMedium,textAlign=TextAlign.Center)
                    }
                }
            }
        }
    }
}
