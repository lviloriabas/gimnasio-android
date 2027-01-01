package pa.gimnasio

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable internal fun OrderButton(names:List<String>,session:Boolean=false,reset:(()->Unit)?=null,save:(List<String>)->Unit) {
    if(names.size<2) return
    val ui=LocalUi.current
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton({open=true}) {
        Icon(Icons.Rounded.Reorder,ui("Reordenar ejercicios","Reorder exercises"),tint=colors.primary)
    }
    if(open) key(names) {
        OrderEditor(names,session,reset,{open=false}) { save(it);open=false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun OrderEditor(names:List<String>,session:Boolean,reset:(()->Unit)?,close:()->Unit,save:(List<String>)->Unit) {
    val ui=LocalUi.current
    var order by rememberSaveable { mutableStateOf(names.toList()) }
    val list=rememberLazyListState()
    val scope=rememberCoroutineScope()
    var dragging by remember { mutableStateOf<String?>(null) }
    fun move(name:String,delta:Int) {
        val from=order.indexOf(name)
        val to=from+delta
        if(to !in order.indices || from<0) return
        order=order.moved(from,to)
        val visible=list.layoutInfo.visibleItemsInfo
        if(visible.none { it.index==to }) scope.launch { list.scrollToItem((to-1).coerceAtLeast(0)) }
    }
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(edge.fillMaxWidth().padding(bottom=14.dp)) {
            Heading(ui("Reordenar ejercicios","Reorder exercises"))
            Caption(if(session) ui("Solo para esta sesión","Only for this workout") else ui("Orden de este día de rutina","Order for this routine day"))
            Gap(8)
            LazyColumn(Modifier.weight(1f,fill=false),state=list) {
                itemsIndexed(order,key={_,name->name}) { index,name ->
                    Surface(shape=MaterialTheme.shapes.small,color=if(dragging==name) colors.secondaryContainer else colors.surfaceContainerLow) {
                        Row(Modifier.fillMaxWidth().height(72.dp),verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.size(48.dp).pointerInput(name) {
                                var distance=0f
                                detectDragGestures(onDragStart={ dragging=name;distance=0f },
                                    onDragCancel={dragging=null},onDragEnd={dragging=null}) { change,amount ->
                                    change.consume()
                                    distance+=amount.y
                                    val height=72.dp.toPx()
                                    while(kotlin.math.abs(distance)>=height*.65f) {
                                        val direction=if(distance>0) 1 else -1
                                        move(name,direction)
                                        distance-=height*direction
                                    }
                                }
                            },contentAlignment=Alignment.Center) { Icon(Icons.Rounded.DragHandle,null) }
                            Text(name,Modifier.weight(1f),style=fonts.bodyMedium,maxLines=3,overflow=TextOverflow.Ellipsis)
                            IconButton({move(name,-1)},enabled=index>0) {
                                Icon(Icons.Rounded.KeyboardArrowUp,ui("Subir $name","Move $name up"))
                            }
                            IconButton({move(name,1)},enabled=index<order.lastIndex) {
                                Icon(Icons.Rounded.KeyboardArrowDown,ui("Bajar $name","Move $name down"))
                            }
                        }
                    }
                }
            }
            if(reset!=null) TextButton({reset();close()}) {
                Text(ui("Restablecer orden","Reset order"))
            }
            Gap(10)
            Action(ui("Guardar orden","Save order")) { save(order.toList()) }
        }
    }
}
