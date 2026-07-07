package com.example.filedrop.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filedrop.ui.theme.LocalIsDarkMode

// Colors from the second reference image
private val BLUE = Color(0xFF289178)
private val BLUE_LIGHT = Color(0xFFE0F6FC)
private val BLUE_DARK = Color(0xFF289178)
private val OFF_WHITE = Color(0xFFF7F6F2)

@Composable
fun IntroScreen(onGetStarted: () -> Unit) {
    val isDarkMode = LocalIsDarkMode.current
    val backgroundColor = if (isDarkMode) Color(0xFF0D0D0D) else OFF_WHITE
    val textColor = if (isDarkMode) Color.White else Color(0xFF1A1A2E)
    
    val infiniteTransition = rememberInfiniteTransition(label = "IntroAnimation")
    
    Box(modifier = Modifier.fillMaxSize().background(backgroundColor)) {
        // Top Accent Line
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Brush.horizontalGradient(listOf(Color.Transparent, BLUE, Color.Transparent)))
        )

        Column(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header Badge
            Spacer(modifier = Modifier.height(28.dp))
            Surface(
                color = if (isDarkMode) BLUE.copy(alpha = 0.1f) else BLUE_LIGHT,
                shape = CircleShape,
                border = androidx.compose.foundation.BorderStroke(1.dp, BLUE.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(BLUE))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Wireless · Instant · Secure",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDarkMode) BLUE else BLUE_DARK,
                        letterSpacing = 0.5.sp
                    )
                }
            }

            // Illustration Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                TransferIllustration(infiniteTransition)
            }

            // Text Block
            Column(
                modifier = Modifier.padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = buildAnnotatedString {
                        append("Welcome to ")
                        withStyle(style = SpanStyle(
                            brush = Brush.linearGradient(listOf(BLUE_DARK, BLUE)),
                            fontWeight = FontWeight.ExtraBold
                        )) {
                            append("Elite Drop")
                        }
                    },
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = textColor,
                    textAlign = TextAlign.Center,
                    lineHeight = 40.sp
                )
                
                Spacer(modifier = Modifier.height(10.dp))
                
                Text(
                    text = "Your ultimate file sharing app",
                    fontSize = 14.sp,
                    color = BLUE_DARK,
                    fontWeight = FontWeight.Bold
                )
                
                Spacer(modifier = Modifier.height(12.dp))
                
                Text(
                    text = "Transfer files between phones and PCs instantly — no cables, no limits.",
                    fontSize = 14.sp,
                    color = if (isDarkMode) Color.White.copy(alpha = 0.6f) else Color(0xFF718096),
                    textAlign = TextAlign.Center,
                    lineHeight = 22.sp
                )
            }

            // Pagination Dots
            Spacer(modifier = Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.size(24.dp, 8.dp).clip(CircleShape).background(BLUE))
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFD1D5DB)))
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFD1D5DB)))
            }

            // CTA Button
            Spacer(modifier = Modifier.height(32.dp))
            Button(
                onClick = onGetStarted,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp)
                    .height(60.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BLUE,
                    contentColor = Color.White
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp)
            ) {
                Text(
                    text = "Get Started",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
fun TransferIllustration(infiniteTransition: InfiniteTransition) {
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "FileProgress"
    )

    val deviceFloat by infiniteTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(2500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "DeviceFloat"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        
        // Device positions based on a 340x270 aspect ratio
        val canvasScale = w / 340f
        
        val sx = 54f * canvasScale
        val sy = h / 2
        val lx = 288f * canvasScale
        val ly = h * 0.25f
        val rx2 = 288f * canvasScale
        val ry2 = h * 0.75f

        // --- Stream Tubes ---
        val path1 = Path().apply {
            moveTo(sx + 26f * canvasScale, sy)
            cubicTo(165f * canvasScale, sy, 195f * canvasScale, ly, lx - 44f * canvasScale, ly)
        }
        val path2 = Path().apply {
            moveTo(sx + 26f * canvasScale, sy)
            cubicTo(165f * canvasScale, sy, 195f * canvasScale, ry2, rx2 - 44f * canvasScale, ry2)
        }

        // Outer Glows
        drawPath(path1, color = BLUE, alpha = 0.07f, style = Stroke(width = 36f * canvasScale, cap = StrokeCap.Round))
        drawPath(path1, color = BLUE, alpha = 0.14f, style = Stroke(width = 26f * canvasScale, cap = StrokeCap.Round))
        drawPath(path1, color = Color.White, alpha = 0.2f, style = Stroke(width = 6f * canvasScale, cap = StrokeCap.Round))

        drawPath(path2, color = BLUE, alpha = 0.07f, style = Stroke(width = 36f * canvasScale, cap = StrokeCap.Round))
        drawPath(path2, color = BLUE, alpha = 0.14f, style = Stroke(width = 26f * canvasScale, cap = StrokeCap.Round))
        drawPath(path2, color = Color.White, alpha = 0.2f, style = Stroke(width = 6f * canvasScale, cap = StrokeCap.Round))

        // Arrowheads
        drawArrowhead(Offset(lx - 22f * canvasScale, ly), BLUE, canvasScale)
        drawArrowhead(Offset(rx2 - 22f * canvasScale, ry2), BLUE, canvasScale)

        // --- Animated Icons ---
        drawIconOnPath(sx + 26f * canvasScale, sy, 165f * canvasScale, sy, 195f * canvasScale, ly, lx - 44f * canvasScale, ly, progress, "music", canvasScale)
        drawIconOnPath(sx + 26f * canvasScale, sy, 165f * canvasScale, sy, 195f * canvasScale, ly, lx - 44f * canvasScale, ly, (progress + 0.4f) % 1f, "doc", canvasScale)
        drawIconOnPath(sx + 26f * canvasScale, sy, 165f * canvasScale, sy, 195f * canvasScale, ry2, rx2 - 44f * canvasScale, ry2, (progress + 0.2f) % 1f, "zip", canvasScale)
        drawIconOnPath(sx + 26f * canvasScale, sy, 165f * canvasScale, sy, 195f * canvasScale, ry2, rx2 - 44f * canvasScale, ry2, (progress + 0.6f) % 1f, "folder", canvasScale)

        // --- Devices ---
        drawSenderPhone(Offset(sx, sy + deviceFloat * canvasScale), canvasScale)
        drawLaptop(Offset(lx, ly - deviceFloat * 0.7f * canvasScale), canvasScale)
        drawReceiverPhone(Offset(rx2, ry2 + deviceFloat * canvasScale), canvasScale)
    }
}

private fun DrawScope.drawArrowhead(pos: Offset, color: Color, scale: Float) {
    val path = Path().apply {
        moveTo(pos.x - 22f * scale, pos.y - 15f * scale)
        lineTo(pos.x - 22f * scale, pos.y + 15f * scale)
        lineTo(pos.x, pos.y)
        close()
    }
    drawPath(path, color = color, alpha = 0.88f)
}

private fun DrawScope.drawSenderPhone(center: Offset, scale: Float) {
    val w = 54f * scale
    val h = 100f * scale
    val left = center.x - w / 2
    val top = center.y - h / 2
    
    drawRoundRect(color = Color.White, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(10f * scale), style = Fill)
    drawRoundRect(color = BLUE, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(10f * scale), style = Stroke(width = 2f * scale))
    drawRoundRect(color = BLUE_LIGHT, topLeft = Offset(left + 6f * scale, top + 7f * scale), size = Size(42f * scale, 72f * scale), cornerRadius = CornerRadius(5f * scale))
}

private fun DrawScope.drawLaptop(center: Offset, scale: Float) {
    val sw = 84f * scale
    val sh = 58f * scale
    val left = center.x - sw / 2
    val top = center.y - sh / 2
    
    drawRoundRect(color = Color.White, topLeft = Offset(left, top - 10f * scale), size = Size(sw, sh), cornerRadius = CornerRadius(5f * scale))
    drawRoundRect(color = BLUE, topLeft = Offset(left, top - 10f * scale), size = Size(sw, sh), cornerRadius = CornerRadius(5f * scale), style = Stroke(width = 2f * scale))
    drawRoundRect(color = BLUE_LIGHT, topLeft = Offset(left + 6f * scale, top - 5f * scale), size = Size(72f * scale, 46f * scale), cornerRadius = CornerRadius(3f * scale))
    
    drawRoundRect(color = Color.White, topLeft = Offset(left - 6f * scale, top + 48f * scale), size = Size(96f * scale, 12f * scale), cornerRadius = CornerRadius(4f * scale))
    drawRoundRect(color = BLUE, topLeft = Offset(left - 6f * scale, top + 48f * scale), size = Size(96f * scale, 12f * scale), cornerRadius = CornerRadius(4f * scale), style = Stroke(width = 1.8f * scale))
}

private fun DrawScope.drawReceiverPhone(center: Offset, scale: Float) {
    val w = 54f * scale
    val h = 100f * scale
    val left = center.x - w / 2
    val top = center.y - h / 2
    
    drawRoundRect(color = Color.White, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(10f * scale), style = Fill)
    drawRoundRect(color = BLUE, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(10f * scale), style = Stroke(width = 2f * scale))
    drawRoundRect(color = BLUE_LIGHT, topLeft = Offset(left + 6f * scale, top + 7f * scale), size = Size(42f * scale, 72f * scale), cornerRadius = CornerRadius(5f * scale))
}

private fun DrawScope.drawIconOnPath(
    sx: Float, sy: Float,
    c1x: Float, c1y: Float,
    c2x: Float, c2y: Float,
    ex: Float, ey: Float,
    t: Float,
    type: String,
    scale: Float
) {
    // Cubic Bezier interpolation
    val mt = 1 - t
    val x = mt * mt * mt * sx + 3 * mt * mt * t * c1x + 3 * mt * t * t * c2x + t * t * t * ex
    val y = mt * mt * mt * sy + 3 * mt * mt * t * c1y + 3 * mt * t * t * c2y + t * t * t * ey
    
    withTransform({
        translate(x, y)
        scale(scale, scale, Offset.Zero)
    }) {
        when (type) {
            "music" -> drawMusicIcon()
            "zip" -> drawZipIcon()
            "doc" -> drawDocIcon()
            "folder" -> drawFolderIcon()
            "image" -> drawImageIcon()
            "video" -> drawVideoIcon()
        }
    }
}

private fun DrawScope.drawDocIcon() {
    val w = 20f
    val h = 24f
    val left = -w / 2
    val top = -h / 2
    
    drawRoundRect(color = Color.White, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(3f), style = Fill)
    drawRoundRect(color = BLUE, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(3f), style = Stroke(width = 1.4f))
    
    drawLine(color = BLUE, start = Offset(left + 4f, top + 8f), end = Offset(left + 16f, top + 8f), strokeWidth = 1.2f, cap = StrokeCap.Round)
    drawLine(color = BLUE, start = Offset(left + 4f, top + 12f), end = Offset(left + 16f, top + 12f), strokeWidth = 1.2f, cap = StrokeCap.Round)
    drawLine(color = BLUE, start = Offset(left + 4f, top + 16f), end = Offset(left + 12f, top + 16f), strokeWidth = 1.2f, cap = StrokeCap.Round)
    
    drawRoundRect(color = BLUE_LIGHT, topLeft = Offset(left + 14f, top), size = Size(6f, 6f), cornerRadius = CornerRadius(1f))
    drawRoundRect(color = BLUE, topLeft = Offset(left + 14f, top), size = Size(6f, 6f), cornerRadius = CornerRadius(1f), style = Stroke(width = 1f))
}

private fun DrawScope.drawMusicIcon() {
    drawCircle(color = BLUE_LIGHT, radius = 11f, center = Offset.Zero)
    drawCircle(color = BLUE, radius = 11f, center = Offset.Zero, style = Stroke(width = 1.4f))
    // Note symbol approximation
    drawCircle(color = BLUE, radius = 3f, center = Offset(-2f, 4f))
    drawLine(color = BLUE, start = Offset(1f, 4f), end = Offset(1f, -4f), strokeWidth = 2f)
    drawLine(color = BLUE, start = Offset(1f, -4f), end = Offset(5f, -2f), strokeWidth = 2f)
}

private fun DrawScope.drawImageIcon() {
    val w = 22f
    val h = 20f
    val left = -w / 2
    val top = -h / 2
    
    drawRoundRect(color = Color.White, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(3f))
    drawRoundRect(color = BLUE, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(3f), style = Stroke(width = 1.4f))
    
    drawCircle(color = BLUE, radius = 3f, center = Offset(left + 6f, top + 6f), alpha = 0.45f)
    
    val path = Path().apply {
        moveTo(left + 1f, top + 16f)
        lineTo(left + 7f, top + 9f)
        lineTo(left + 12f, top + 14f)
        lineTo(left + 16f, top + 11f)
        lineTo(left + 21f, top + 16f)
    }
    drawPath(path, color = BLUE, style = Stroke(width = 1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawVideoIcon() {
    val w = 22f
    val h = 16f
    val left = -w / 2
    val top = -h / 2
    
    drawRoundRect(color = Color.White, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(3f))
    drawRoundRect(color = BLUE, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(3f), style = Stroke(width = 1.4f))
    
    val triangle = Path().apply {
        moveTo(-3f, -5f)
        lineTo(-3f, 5f)
        lineTo(8f, 0f)
        close()
    }
    drawPath(triangle, color = BLUE, alpha = 0.75f)
}

private fun DrawScope.drawFolderIcon() {
    val w = 22f
    val h = 13f
    val left = -w / 2
    val top = -h / 2
    
    drawRoundRect(color = Color.White, topLeft = Offset(left, top + 4f), size = Size(w, h), cornerRadius = CornerRadius(2.5f))
    drawRoundRect(color = BLUE, topLeft = Offset(left, top + 4f), size = Size(w, h), cornerRadius = CornerRadius(2.5f), style = Stroke(width = 1.4f))
    
    val path = Path().apply {
        moveTo(left, top + 4f)
        lineTo(left, top)
        quadraticBezierTo(left, top - 3f, left + 3f, top - 3f)
        lineTo(left + 9f, top - 3f)
        quadraticBezierTo(left + 11f, top - 3f, left + 12.5f, top - 0.5f)
        lineTo(left + 14f, top + 2f)
        lineTo(left + 14f, top + 4f)
        close()
    }
    drawPath(path, color = BLUE_LIGHT)
    drawPath(path, color = BLUE, style = Stroke(width = 1.4f, join = StrokeJoin.Round))
}

private fun DrawScope.drawZipIcon() {
    val w = 20f
    val h = 24f
    val left = -w / 2
    val top = -h / 2
    
    drawRoundRect(color = BLUE_LIGHT, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(3f))
    drawRoundRect(color = BLUE, topLeft = Offset(left, top), size = Size(w, h), cornerRadius = CornerRadius(3f), style = Stroke(width = 1.4f))
    
    // Simplification for "ZIP" text on canvas
    drawRect(color = BLUE, topLeft = Offset(left + 5f, top + 8f), size = Size(10f, 2f))
    drawRect(color = BLUE, topLeft = Offset(left + 5f, top + 12f), size = Size(10f, 2f))
    drawRect(color = BLUE, topLeft = Offset(left + 5f, top + 16f), size = Size(10f, 2f))
}
