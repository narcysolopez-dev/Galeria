package com.galeria.plus

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs

// Observar primero, consumir solo después de confirmar un arrastre vertical descendente.
// Los movimientos horizontales, los toques y los pellizcos quedan para sus detectores.
// Una vez activo, la foto sigue el dedo en ambos ejes: onDrag recibe (dx, dy) en píxeles.
// onRelease recibe la velocidad vertical (px/s) y si el gesto se canceló (segundo dedo, etc.).
internal fun Modifier.swipeDownDismiss(
    enabled:()->Boolean,onDrag:(Float,Float)->Unit,onRelease:(Float,Boolean)->Unit
):Modifier=pointerInput(Unit) {
    awaitEachGesture {
        val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
        if(!enabled())return@awaitEachGesture
        val tracker=VelocityTracker()
        tracker.addPosition(down.uptimeMillis,down.position)
        var total=Offset.Zero
        var active=false
        var handled=false
        try {
            while(true) {
                val event=awaitPointerEvent(PointerEventPass.Initial)
                val change=event.changes.firstOrNull{it.id==down.id} ?: break
                if(event.changes.count{it.pressed || it.previousPressed}>1)break
                if(!active && !enabled())break
                tracker.addPosition(change.uptimeMillis,change.position)
                val delta=change.position-change.previousPosition
                if(!active) {
                    if(change.isConsumed || !change.pressed)break
                    total+=delta
                    if(abs(total.x)>viewConfiguration.touchSlop && abs(total.x)>=abs(total.y))break
                    if(total.y < -viewConfiguration.touchSlop)break
                    if(total.y>viewConfiguration.touchSlop && total.y>abs(total.x)*1.25f) {
                        active=true
                        change.consume()
                        onDrag(total.x,total.y-viewConfiguration.touchSlop)
                    }
                } else {
                    change.consume()
                    onDrag(delta.x,delta.y)
                    if(!change.pressed) {
                        val speed=tracker.calculateVelocity().y
                        handled=true
                        onRelease(speed,false)
                        break
                    }
                }
            }
        } finally {
            if(active && !handled)onRelease(0f,true)
        }
    }
}
