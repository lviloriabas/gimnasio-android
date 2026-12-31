package pa.gimnasio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

// Native mapping of Neutral 0.7.36. Local font, no network or web runtime.
internal val axControl=RoundedCornerShape(10.dp)
internal val axContainer=RoundedCornerShape(12.dp)
internal val axShapes=Shapes(extraSmall=RoundedCornerShape(6.dp),small=axControl,
    medium=axContainer,large=axContainer,extraLarge=RoundedCornerShape(28.dp))

internal fun neutralScheme(dark:Boolean):ColorScheme {
    fun pair(light:Long,night:Long)=Color(if(dark) night else light)
    val base=pair(0xfff1f1f1,0xff1b1b1b)
    val panel=pair(0xffffffff,0xff262626)
    val muted=pair(0xffe2e2e2,0xff303030)
    val text=pair(0xff000000,0xffffffff)
    val secondary=pair(0xff474747,0xff9e9e9e)
    val accent=pair(0xff1b1b1b,0xfff1f1f1)
    val inverse=pair(0xffffffff,0xff111111)
    val scheme=if(dark) darkColorScheme() else lightColorScheme()
    return scheme.copy(
        background=base,onBackground=text,surface=base,onSurface=text,
        surfaceVariant=muted,onSurfaceVariant=secondary,surfaceTint=Color.Transparent,
        surfaceContainerLowest=base,surfaceContainerLow=panel,surfaceContainer=panel,
        surfaceContainerHigh=muted,surfaceContainerHighest=pair(0xffd4d4d4,0xff3b3b3b),
        primary=accent,onPrimary=inverse,secondary=accent,onSecondary=inverse,
        primaryContainer=accent,onPrimaryContainer=inverse,
        secondaryContainer=muted,onSecondaryContainer=text,
        tertiary=accent,onTertiary=inverse,tertiaryContainer=pair(0xffd4d4d4,0xff474747),onTertiaryContainer=text,
        inverseSurface=accent,inverseOnSurface=inverse,inversePrimary=inverse,
        outline=pair(0xff848484,0xff777777),outlineVariant=pair(0xffd4d4d4,0xff3b3b3b))
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun figtree(weight:FontWeight)=Font(R.font.figtree,weight,
    variationSettings=FontVariation.Settings(FontVariation.weight(weight.weight)))

internal val astryxType by lazy {
    val family=FontFamily(figtree(FontWeight.Normal),figtree(FontWeight.Medium),
        figtree(FontWeight.SemiBold),figtree(FontWeight.Bold))
    fun type(size:Int,line:Int,weight:FontWeight=FontWeight.Normal,spacing:Float=0f)=
        TextStyle(fontFamily=family,fontSize=size.sp,lineHeight=line.sp,fontWeight=weight,
            letterSpacing=spacing.sp,fontFeatureSettings="tnum")
    val bold=FontWeight.Bold
    val semi=FontWeight.SemiBold
    Typography(
        displayLarge=type(48,55,bold,-1f),displayMedium=type(42,48,bold,-.9f),displaySmall=type(36,42,bold,-.7f),
        headlineLarge=type(36,42,bold,-.7f),headlineMedium=type(30,36,bold,-.5f),headlineSmall=type(26,32,bold,-.4f),
        titleLarge=type(22,28,bold,-.3f),titleMedium=type(19,24,semi,-.2f),titleSmall=type(16,22,semi),
        bodyLarge=type(16,21),bodyMedium=type(14,19),bodySmall=type(13,18),
        labelLarge=type(15,20,semi),labelMedium=type(13,17,semi),labelSmall=type(12,16,semi))
}

@Composable internal fun AstryxTabs(pages:List<String>,icons:List<ImageVector>,page:Int,select:(Int)->Unit) {
    HorizontalDivider(color=colors.outlineVariant)
    Row(Modifier.background(colors.surfaceContainer).navigationBarsPadding().fillMaxWidth().selectableGroup()) {
        pages.forEachIndexed { i,title ->
            val selected=i==page
            val tint by animateColorAsState(if(selected) colors.onSurface else colors.onSurfaceVariant,tween(125),label="Tab")
            Column(Modifier.weight(1f).selectable(selected,role=Role.Tab) {select(i)}
                .heightIn(min=66.dp).padding(bottom=8.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Box(Modifier.width(36.dp).height(3.dp).background(if(selected) tint else Color.Transparent,axControl))
                Spacer(Modifier.height(8.dp))
                Icon(icons[i],null,tint=tint,modifier=Modifier.size(23.dp))
                Spacer(Modifier.height(3.dp))
                FittedLabel(title,astryxType.labelMedium.copy(color=tint,textAlign=TextAlign.Center,
                    fontWeight=if(selected) FontWeight.Bold else FontWeight.Medium))
            }
        }
    }
}
