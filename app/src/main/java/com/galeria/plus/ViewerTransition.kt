package com.galeria.plus

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

// Posición y tamaño (en coordenadas de la raíz) de cada miniatura visible de la cuadrícula.
// Se actualiza en cada diseño y se limpia cuando la miniatura sale de la composición.
// Solo se accede desde el hilo principal.
internal class ThumbBounds {
    val map = HashMap<String, Rect>()
}

internal class ViewerFrame(val scale: Float, val tx: Float, val ty: Float, val clip: Rect)

// Progreso del arrastre hacia abajo: 0 en reposo y 1 cuando la foto ya ocupa su tamaño mínimo.
internal fun dismissProgress(offsetY: Float, height: Float): Float =
    (offsetY.coerceAtLeast(0f) / (height * 0.45f).coerceAtLeast(1f)).coerceIn(0f, 1f)

// Escala de la foto durante el arrastre: 1f en reposo hasta 0.55f.
internal fun dismissScale(progress: Float): Float = 1f - 0.45f * progress

private fun mix(a: Float, b: Float, f: Float): Float = a + (b - a) * f
private fun mix(a: Rect, b: Rect, f: Float): Rect =
    Rect(mix(a.left, b.left, f), mix(a.top, b.top, f), mix(a.right, b.right, f), mix(a.bottom, b.bottom, f))

// reveal=1f: foto en su estado de arrastre (pantalla completa si no hay arrastre).
// reveal=0f: foto encajada sobre su miniatura, recortada al cuadrado de la miniatura.
// Los valores intermedios sirven tanto para abrir como para cerrar el visor.
internal fun viewerFrame(
    reveal: Float, dragScale: Float, dragX: Float, dragY: Float,
    width: Float, height: Float, thumb: Rect?, aspect: Float
): ViewerFrame {
    val cx = width / 2f
    val cy = height / 2f
    val screenAspect = width / height
    val photoAspect = if (aspect > 0f) aspect else screenAspect
    val dragRect = Rect(
        cx + dragX - width * dragScale / 2f, cy + dragY - height * dragScale / 2f,
        cx + dragX + width * dragScale / 2f, cy + dragY + height * dragScale / 2f
    )
    val thumbScale: Float
    val thumbX: Float
    val thumbY: Float
    val thumbClip: Rect
    if (thumb != null && thumb.width > 0f && thumb.height > 0f) {
        // Rectángulo que ocupa la foto dentro de la pantalla (ContentScale.Fit).
        val fitW = if (photoAspect > screenAspect) width else height * photoAspect
        val fitH = if (photoAspect > screenAspect) width / photoAspect else height
        thumbScale = maxOf(thumb.width / fitW, thumb.height / fitH)
        thumbX = thumb.center.x - cx
        thumbY = thumb.center.y - cy
        thumbClip = thumb
    } else {
        // Sin miniatura visible: reducción suave hacia el centro.
        thumbScale = 0.9f
        thumbX = 0f
        thumbY = 0f
        thumbClip = Rect(cx - width * 0.45f, cy - height * 0.45f, cx + width * 0.45f, cy + height * 0.45f)
    }
    val scale = mix(thumbScale, dragScale, reveal).coerceAtLeast(0.01f)
    val tx = mix(thumbX, dragX, reveal)
    val ty = mix(thumbY, dragY, reveal)
    val screenClip = mix(thumbClip, dragRect, reveal)
    // El recorte se aplica dentro de la capa: se convierte a coordenadas locales (antes de escala y traslación).
    val local = Rect(
        cx + (screenClip.left - cx - tx) / scale, cy + (screenClip.top - cy - ty) / scale,
        cx + (screenClip.right - cx - tx) / scale, cy + (screenClip.bottom - cy - ty) / scale
    )
    return ViewerFrame(scale, tx, ty, local)
}

internal class LocalClip(private val rect: Rect) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rectangle(rect)
}
