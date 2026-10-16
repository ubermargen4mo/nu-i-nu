package dev.myfiles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Компактные вкладки по центру: подпись, снизу полоска у выбранной, под всем — разделитель. */
@Composable
fun CompactTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            labels.forEachIndexed { i, label ->
                val on = i == selected
                Column(
                    Modifier.clickable { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        label,
                        fontSize = 14.sp,
                        letterSpacing = 1.sp,
                        color = if (on) cs.primary else cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    )
                    Box(
                        Modifier.fillMaxWidth().height(3.dp)
                            .background(if (on) cs.primary else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(color = cs.outlineVariant)
    }
}

/** Волнистый нижний край шапки: три полупрозрачных слоя цвета фона поверх цвета шапки. */
@Composable
fun WaveEdge(headerColor: Color, pageColor: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(44.dp).background(headerColor)) {
        val w = size.width
        val h = size.height
        fun layer(alpha: Float, y0: Float, y1: Float, y2: Float) {
            val p = Path().apply {
                moveTo(0f, h * y0)
                cubicTo(w * 0.25f, h * y1, w * 0.55f, h * y2, w, h * y0 + h * 0.05f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(p, pageColor.copy(alpha = alpha))
        }
        layer(0.30f, 0.20f, -0.05f, 0.55f)
        layer(0.55f, 0.45f, 0.25f, 0.80f)
        layer(1.00f, 0.80f, 0.65f, 0.95f)
    }
}
