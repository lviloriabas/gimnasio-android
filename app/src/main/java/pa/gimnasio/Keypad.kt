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
    val radius by animateDpAsState(if(down) 6.dp else 10.dp,androidx.compose.animation.core.tween(125),label="Pulsación")
    val haptic=LocalHapticFeedback.current
    Surface(onClick={haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove);action()},modifier=modifier,
        interactionSource=source,shape=RoundedCornerShape(radius),
        color=when { down->colors.primary;special->colors.tertiaryContainer;else->colors.surfaceContainerHigh }) {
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

@Composable fun NumberPad(
    initialKg:String,initialReps:String?=null,step:Double=0.1,limit:Double?=null,assisted:Boolean=false,
    submit:String,save:(Double,Int?)->Unit
) {
    val ui=LocalUi.current
    val body=initialReps==null
    var kg by rememberSaveable { mutableStateOf(initialKg) }
    var reps by rememberSaveable { mutableStateOf(initialReps.orEmpty()) }
    var editingKg by rememberSaveable { mutableStateOf(body || kg.isEmpty()) }
    var replace by rememberSaveable { mutableStateOf(true) }
    val weight=validKg(kg,body)
    val count=validReps(reps)
    val current=if(editingKg) kg else reps
    val short=LocalWindowInfo.current.containerSize.height < with(LocalDensity.current) { 730.dp.toPx() }
    val height=if(short) 50.dp else 60.dp
    val message=when {
        kg.isNotBlank() && !kg.endsWith(".") && weight==null -> if(body) ui("Usa entre 1 y 600 kg","Enter 1 to 600 kg") else ui("Usa entre 0 y 2000 kg","Enter 0 to 2000 kg")
        weight!=null && limit!=null && weight>limit -> ui("Máximo del equipo  ","Equipment limit  ")+ui.kg(limit)+" kg"
        !body && reps.isNotEmpty() && count==null -> ui("Mínimo una repetición","Enter at least one rep")
        else -> null
    }
    fun press(key:String) {
        val value=when(key) {
            "+","-" -> {
                val jump=if(editingKg) step.takeIf { it>0 } ?: 1.0 else 1.0
                val n=(decimal(current)?:0.0)+(if(key=="+") jump else -jump)
                n.coerceIn(0.0,if(editingKg) 2000.0 else 999.0).fmt()
            }
            else -> digit(current,key,replace,!editingKg)
        }
        replace=false
        if(editingKg) kg=value else reps=value
    }
    @Composable fun Readout(value:String,label:String,isKg:Boolean,modifier:Modifier) {
        val active=isKg==editingKg
        val tint by animateColorAsState(if(active && !body) colors.onPrimaryContainer else colors.onSurface,label="Dato activo")
        val fill by animateColorAsState(if(active && !body) colors.primaryContainer else Color.Transparent,label="Input focus")
        Column(modifier.clip(axContainer).background(fill).semantics {
            selected=active
        }.clickable { editingKg=isKg;replace=true }.padding(horizontal=6.dp,vertical=6.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            val typed=if(ui.english) value else value.replace('.',',')
            val padded=if(isKg && value.isNotEmpty()) decimal(value)?.let(ui::kg) ?: typed else typed.ifEmpty { "—" }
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
            Text(label,style=fonts.labelLarge,color=tint)
            Gap(4)
            Box(Modifier.width(38.dp).height(3.dp).background(if(active) tint else Color.Transparent,CircleShape))
        }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Readout(kg,if(assisted) ui("Asistencia (kg)","Assistance (kg)") else ui("Kilogramos","Kilograms"),true,Modifier.weight(1f))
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
            if(editingKg) Key(ui(",","."),Modifier.weight(1f).height(height)) { press(",") }
            Key("0",Modifier.weight(if(editingKg) 1f else 2f).height(height)) { press("0") }
            val next=!body && editingKg && count==null
            Button({
                if(next) { editingKg=false;replace=true } else save(weight!!,count)
            },Modifier.weight(2f).height(height),shape=axControl,contentPadding=PaddingValues(4.dp),
                enabled=message==null && weight!=null && (body || count!=null || next)) {
                Text(if(next) ui("Repeticiones","Reps") else submit,style=fonts.titleSmall)
            }
        }
    }
}
