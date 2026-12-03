package com.example.sublegends.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sublegends.game.Direction
import com.example.sublegends.game.PlayerId

fun playerAccentColor(playerId: PlayerId): Color = when (playerId) {
    PlayerId.PLAYER_1 -> SubPalette.Player1Color
    PlayerId.PLAYER_2 -> SubPalette.Player2Color
}

@Composable
fun SubmarineGlyph(
    direction: Direction,
    hullColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        rotate(degrees = direction.degrees, pivot = center) {
            val hullWidth = w * 0.36f
            val hullHeight = h * 0.68f
            val hullLeft = center.x - hullWidth / 2f
            val hullTop = center.y - hullHeight / 2f

            drawRoundRect(
                color = hullColor,
                topLeft = Offset(hullLeft, hullTop),
                size = Size(hullWidth, hullHeight),
                cornerRadius = CornerRadius(hullWidth / 2f, hullWidth / 2f),
            )

            // Conning tower
            val towerW = hullWidth * 0.56f
            val towerH = hullHeight * 0.28f
            drawRoundRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = Offset(center.x - towerW / 2f, center.y - towerH / 2f),
                size = Size(towerW, towerH),
                cornerRadius = CornerRadius(towerW / 2f, towerW / 2f),
            )

            // Forward bow pointer
            val pointer = Path().apply {
                moveTo(center.x, hullTop - h * 0.10f)
                lineTo(center.x - hullWidth * 0.45f, hullTop + hullHeight * 0.14f)
                lineTo(center.x + hullWidth * 0.45f, hullTop + hullHeight * 0.14f)
                close()
            }
            drawPath(path = pointer, color = Color.White)
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = accent,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .background(accent.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}
