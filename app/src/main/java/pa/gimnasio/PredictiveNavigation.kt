package pa.gimnasio

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// Navigation context is captured before the gesture. Only a completed gesture can pop it.
internal data class GymRoute(
    val tab:Int=0, val panel:Int=0, val viaSettings:Boolean=false,
    val day:Long?=null, val session:String?=null, val program:String?=null
) : java.io.Serializable {
    fun parent():GymRoute?=when {
        session!=null -> copy(session=null)
        program!=null -> copy(program=null)
        panel>1 && viaSettings -> copy(panel=1,viaSettings=false)
        panel!=0 -> copy(panel=0,viaSettings=false)
        tab==1 && day!=null -> copy(day=null)
        tab!=0 -> copy(tab=0)
        else -> null
    }

    // A panel and its parent are composed simultaneously while dragging.
    val stateKey get()=when {
        session!=null -> "session"
        program!=null -> "program"
        panel!=0 -> "panel-$panel"
        tab==1 && day!=null -> "history-day"
        else -> "tab-$tab"
    }
}

// System owns back-to-home. ModalBottomSheet and the IME have their own dispatchers.
// Keep the active screen alive on cancellation instead of navigating and undoing it.
@Composable internal fun PredictiveNavigation(
    route:GymRoute, navigate:(GymRoute)->Unit, content:@Composable (GymRoute)->Unit
) {
    val state=remember { SeekableTransitionState(route) }
    val transition=rememberTransition(state,label="Gym navigation")
    val current by rememberUpdatedState(route)
    val scope=rememberCoroutineScope()
    var direction by remember { mutableIntStateOf(0) }
    val parent=route.parent()
    LaunchedEffect(route) {
        state.animateTo(route)
        direction=0
    }
    PredictiveBackHandler(enabled=parent!=null) { events ->
        val start=route
        val destination=parent
        try {
            events.collect { event ->
                if(destination!=null && current==start) {
                    direction=if(event.swipeEdge==BackEventCompat.EDGE_RIGHT) -1 else 1
                    state.seekTo(event.progress.coerceIn(0f,1f)*.72f,destination)
                }
            }
            if(destination!=null && current==start) navigate(destination)
        } catch(cancel:CancellationException) {
            if(current==start && direction!=0) scope.launch {
                state.animateTo(start,tween(150))
                direction=0
            }
            throw cancel
        }
    }
    transition.AnimatedContent(
        modifier=Modifier.fillMaxSize(),
        contentKey={ it.stateKey },
        transitionSpec={
            val edge=direction
            if(edge==0) {
                fadeIn(tween(145)) togetherWith fadeOut(tween(120))
            } else {
                // Keep the outgoing surface within the display, including its far edge.
                val enter=fadeIn(tween(240,easing=LinearEasing),initialAlpha=.52f)
                val exit=slideOutHorizontally(tween(240,easing=LinearEasing)) { width -> edge*width/8 } +
                    scaleOut(tween(240,easing=LinearEasing),targetScale=.68f) +
                    fadeOut(tween(70,delayMillis=170))
                (enter togetherWith exit).apply { targetContentZIndex=-1f }
            }.using(null)
        }
    ) { screen ->
        val surface=if(direction!=0 && screen==state.currentState)
            Modifier.clip(RoundedCornerShape(24.dp)) else Modifier
        Box(if(screen==route) surface else surface.clearAndSetSemantics {}) { content(screen) }
    }
}
