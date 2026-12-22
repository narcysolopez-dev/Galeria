package com.galeria.plus

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import kotlin.math.abs

// Observar primero, consumir solo después de confirmar un arrastre vertical descendente.
// Los movimientos horizontales, los toques y los pellizcos quedan para sus detectores.
internal fun Modifier.swipeDownDismiss(
    enabled:()->Boolean,onDrag:(Float)->Unit,onRelease:(Boolean)->Unit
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
                        onDrag(total.y-viewConfiguration.touchSlop)
                    }
                } else {
                    change.consume()
                    onDrag(delta.y)
                    if(!change.pressed) {
                        val speed=tracker.calculateVelocity().y
                        val distance=change.position.y-down.position.y
                        handled=true
                        onRelease(distance>140.dp.toPx() || (distance>24.dp.toPx() && speed>1000.dp.toPx()))
                        break
                    }
                }
            }
        } finally {
            if(active && !handled)onRelease(false)
        }
    }
}
