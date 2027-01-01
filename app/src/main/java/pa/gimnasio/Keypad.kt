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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*


import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.style.TextAlign

// A suggested value is selected. Typing replaces it, while + and - adjust it in place.
fun digit(value:String,key:String,replace:Boolean,integer:Boolean):String {
    val base=if(replace) "" else value
    return when {
        key=="erase" -> value.dropLast(1)
        key=="," && !integer && '.' !in base -> base.ifEmpty { "0" }+"."
        key.length==1 && key[0].isDigit() -> {
            val candidate=(if(base=="0") "" else base)+key
            if(candidate.matches(if(integer) Regex("""\d{1,3}""") else Regex("""\d{1,4}(\.\d{0,1})?"""))) candidate else value
        }
        else -> value
    }
}

@Composable private fun Key(label:String,modifier:Modifier=Modifier,special:Boolean=false,action:()->Unit) {
    val ui=LocalUi.current
    val source=remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    val radius by animateDpAsState(if(down) 18.dp else 46.dp,spring(stiffness=620f),label="Pulsación")
    val haptic=LocalHapticFeedback.current
    Surface(onClick={haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove);action()},modifier=modifier,
        interactionSource=source,shape=RoundedCornerShape(radius),
        color=when { down->colors.primary;special->colors.tertiaryContainer;else->colors.surfaceContainer }) {
        Box(contentAlignment=Alignment.Center) {
            when(label) {
                "erase" -> Icon(Icons.AutoMirrored.Rounded.Backspace,ui("Borrar cifra","Backspace"))
                "+" -> Icon(Icons.Rounded.Add,ui("Aumentar","Increase"))
                "-" -> Icon(Icons.Rounded.Remove,ui("Disminuir","Decrease"))
                else -> Text(label,fontSize=27.sp,fontWeight=FontWeight.Medium)
            }
        }
    }
}

// A previous set can fill both fields only when the keypad accepts it unchanged.
internal fun Lift.canRepeat(limit:Double?):Boolean =
    type!="C" && !missingKg && kg.isFinite() && kg in 0.0..2000.0 &&
        (limit==null || kg<=limit) && (kg.fmt().toDouble()==kg || inputWeight(kg.displayWeight(true).fmt(),true)==kg) &&
        reps in 1.0..999.0 && reps%1==0.0

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun PreviousValue(lift:Lift,canCopy:Boolean,copied:Boolean,copy:()->Unit) {
    val ui=LocalUi.current
    val label=ui("Usar peso y repeticiones anteriores","Use previous weight and reps")
    val action=if(canCopy) Modifier.clip(RoundedCornerShape(16.dp))
        .clickable(role=Role.Button,onClickLabel=label,onClick=copy)
        .heightIn(min=48.dp) else Modifier
    FlowRow(Modifier.then(action).semantics(mergeDescendants=true) {
        if(copied) stateDescription=ui("Valores copiados","Values copied")
    },horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.Center) {
        Text(ui("Anterior","Previous"),style=fonts.bodyMedium,color=colors.onSurfaceVariant)
        Text(if(lift.missingKg) ui("Sin dato","No data") else ui.load(lift),style=fonts.labelLarge)
        Text(ui.reps(lift),style=fonts.labelLarge)
        if(canCopy) Icon(if(copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,null,
            Modifier.size(19.dp),tint=colors.primary)
    }
}

@Composable fun NumberPad(
    initialKg:Double?,initialReps:String?=null,step:Double=0.1,limit:Double?=null,assisted:Boolean=false,
    submit:String,suggested:Boolean=false,reference:Lift?=null,hasNote:Boolean=false,clock:(@Composable ()->Unit)?=null,
    save:(Double,Int?)->Unit
) {
    val ui=LocalUi.current
    val body=initialReps==null
    var lb by rememberSaveable { mutableStateOf(ui.pounds) }
    val units=ui.copy(pounds=lb)
    // Keep the original kg through unit toggles and reps-only edits.
    var exact by rememberSaveable { mutableStateOf(initialKg) }
    var kg by rememberSaveable { mutableStateOf(initialKg?.displayWeight(lb)?.fmt().orEmpty()) }
    var reps by rememberSaveable { mutableStateOf(initialReps.orEmpty()) }
    var editingKg by rememberSaveable { mutableStateOf(body || kg.isEmpty()) }
    var replace by rememberSaveable { mutableStateOf(true) }
    var copied by remember(reference) { mutableStateOf(false) }
    val weight=(exact ?: inputWeight(kg,lb,body))?.takeIf {
        it in (if(body) 1.0 else 0.0)..(if(body) 600.0 else 2000.0)
    }
    val count=validReps(reps)
    val current=if(editingKg) kg else reps
    val windowHeight=with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val short=windowHeight < (if(hasNote) 850.dp else 730.dp)
    val height=if(short && clock!=null) 48.dp else if(short) 50.dp else 60.dp
    val message=when {
        kg.isNotBlank() && !kg.endsWith(".") && weight==null -> units.mass(if(body) 1.0 else 0.0)+" – "+units.mass(if(body) 600.0 else 2000.0)
        weight!=null && limit!=null && weight>limit -> ui("Máximo del equipo  ","Equipment limit  ")+units.mass(limit)
        !body && reps.isNotEmpty() && count==null -> ui("Mínimo una repetición","Enter at least one rep")
        else -> null
    }
    fun press(key:String) {
        copied=false
        if(key=="+" || key=="-") {
            val sign=if(key=="+") 1 else -1
            if(editingKg) {
                val jump=step.takeIf { it>0 } ?: 1.0
                val start=exact ?: (decimal(kg) ?: 0.0)*(if(lb) KG_PER_LB else 1.0)
                val next=java.math.BigDecimal.valueOf(start).add(java.math.BigDecimal.valueOf(sign*jump))
                    .toDouble().coerceIn(0.0,if(body) 600.0 else 2000.0)
                exact=next
                kg=next.displayWeight(lb).fmt()
            } else reps=((reps.toIntOrNull() ?: 0)+sign).coerceIn(0,999).toString()
        } else {
            val value=digit(current,key,replace,!editingKg)
            if(editingKg) {
                if(replace || kg!=value) exact=null
                kg=value
            } else reps=value
        }
        replace=false
    }
    fun switchUnit() {
        val next=!lb
        // A tap after the decimal separator still converts the whole number.
        val amount=weight ?: inputWeight(kg.removeSuffix("."),lb,body)
        if(kg.isEmpty() || amount!=null) {
            exact=amount
            kg=amount?.displayWeight(next)?.fmt().orEmpty()
            replace=true
        }
        lb=next
        editingKg=true
    }

    @Composable fun Readout(value:String,label:String,isKg:Boolean,modifier:Modifier) {
        val active=isKg==editingKg
        val tint by animateColorAsState(if(active && !body) colors.onPrimaryContainer else colors.onSurface,label="Dato activo")
        val fill by animateColorAsState(if(active && !body) colors.primaryContainer else Color.Transparent,label="Input focus")
        Column(modifier.clip(RoundedCornerShape(24.dp)).background(fill).semantics {
            selected=active
        }.clickable { editingKg=isKg;replace=true }.padding(start=6.dp,end=6.dp,top=4.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            val typed=ui.number(value)
            val padded=if(isKg && value.isNotEmpty()) decimal(value)?.let { ui.number(it.kgText()) } ?: typed else typed.ifEmpty { "—" }
            val displayed=androidx.compose.ui.text.buildAnnotatedString {
                append(padded)
                if(isKg && active && !replace && typed.length<padded.length) {
                    addStyle(androidx.compose.ui.text.SpanStyle(color=tint.copy(alpha=.53f)),typed.length,padded.length)
                }
            }
            Box(Modifier.fillMaxWidth().height(if(short) 52.dp else 64.dp),contentAlignment=Alignment.Center) {
                androidx.compose.foundation.text.BasicText(displayed,maxLines=1,
                    style=fonts.displaySmall.copy(color=tint,fontWeight=FontWeight.Bold,fontFeatureSettings="tnum"),
                    autoSize=androidx.compose.foundation.text.TextAutoSize.StepBased(20.sp,if(short) 38.sp else 44.sp,1.sp))
            }
            val switch=if(isKg) {
                val target=if(lb) "kg" else "lb"
                Modifier.clip(RoundedCornerShape(16.dp)).clickable(
                    role=Role.Button,onClickLabel=ui("Cambiar a $target","Switch to $target"),onClick=::switchUnit)
            } else Modifier
            Column(switch.widthIn(min=76.dp).heightIn(min=48.dp).padding(horizontal=6.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    Text(label,Modifier.weight(1f,fill=false),style=fonts.labelLarge,color=tint,textAlign=TextAlign.Center)
                    if(isKg) Icon(Icons.Rounded.SwapHoriz,null,Modifier.size(18.dp),tint=tint)
                }
                Gap(4)
                Box(Modifier.width(38.dp).height(3.dp).background(if(active) tint else Color.Transparent,CircleShape))
            }
        }
    }
    if(clock!=null) {
        val compact=narrowLayout && !short
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                if(reference!=null) {
                    val valid=remember(reference,limit) { reference.canRepeat(limit) }
                    PreviousValue(reference,valid,copied) {
                        exact=reference.kg
                        kg=reference.kg.displayWeight(lb).fmt()
                        reps=reference.reps.toInt().toString()
                        editingKg=false
                        replace=true
                        copied=true
                    }
                }
            }
            if(!compact || reference==null) clock()
        }
        if(compact && reference!=null) Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.CenterEnd) { clock() }
    }
    if(suggested) {
        val changed=listOfNotNull(
            initialKg?.takeIf { it.displayWeight(lb).fmt()!=kg }?.let { units.mass(it) },
            initialReps?.takeIf { it.isNotEmpty() && it!=reps }?.let { "$it reps" })
        if(changed.isNotEmpty()) Caption(ui("Sugerido  ","Suggested  ")+changed.joinToString("   "))
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Readout(kg,if(assisted) ui("Ayuda","Assistance")+" ("+units.unit+")" else units.unit,true,Modifier.weight(1f))
        if(!body) {
            Spacer(Modifier.width(12.dp))
            Readout(reps,ui("Repeticiones","Reps"),false,Modifier.weight(1f))
        }
    }
    if(message!=null) Text(message,color=colors.error,modifier=Modifier.fillMaxWidth(),textAlign=TextAlign.Center)
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
        listOf(listOf("1","2","3","erase"),listOf("4","5","6","+"),listOf("7","8","9","-")).forEach { keys->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                keys.forEachIndexed { i,k->Key(k,Modifier.weight(1f).height(height),i==3) { press(k) } }
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            if(editingKg) Key(ui.number("."),Modifier.weight(1f).height(height)) { press(",") }
            Key("0",Modifier.weight(if(editingKg) 1f else 2f).height(height)) { press("0") }
            val next=!body && editingKg && count==null
            Button({
                if(next) { editingKg=false;replace=true } else save(weight!!,count)
            },Modifier.weight(2f).height(height),contentPadding=PaddingValues(4.dp),
                enabled=message==null && weight!=null && (body || count!=null || next)) {
                Text(if(next) ui("Repeticiones","Reps") else submit,style=fonts.titleMedium)
            }
        }
    }
}
