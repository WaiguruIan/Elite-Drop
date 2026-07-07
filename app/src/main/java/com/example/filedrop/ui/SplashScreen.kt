package com.example.filedrop.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.VibrationEffect
import android.os.Vibrator
import android.content.Context
import com.example.filedrop.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

// Using the locally bundled font file
private val FredokaFontFamily = FontFamily(
    Font(resId = R.font.fredoka_bold, weight = FontWeight.Bold)
)

@Composable
fun SplashScreen(onAnimationComplete: () -> Unit) {
    val context = LocalContext.current
    val vibrator = remember { context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator }
    
    // Animation states
    val dropProgress = remember { Animatable(0f) }
    val waterLevel = remember { Animatable(1.1f) }
    val logoRiseProgress = remember { Animatable(0f) }
    val splashScale = remember { Animatable(0f) }
    val splashAlpha = remember { Animatable(0f) }
    var isBackgroundWhite by remember { mutableStateOf(false) }

    // Bubbles trail state
    val bubbles = remember { mutableStateListOf<Bubble>() }

    LaunchedEffect(Unit) {
        try {
            delay(300)

            // 1. E starts dropping
            launch {
                dropProgress.animateTo(1f, tween(1000, easing = LinearOutSlowInEasing))
            }

            // 2. Water surges
            launch {
                delay(200)
                waterLevel.animateTo(0f, tween(1500, easing = FastOutSlowInEasing))
                isBackgroundWhite = true

                // 3. Water recedes and Logo rises
                launch {
                    waterLevel.animateTo(0.75f, tween(1500, easing = FastOutSlowInEasing))
                }

                launch {
                    delay(200)
                    logoRiseProgress.animateTo(1f, tween(1800, easing = FastOutSlowInEasing))
                }
            }

            // 4. Splash Effect & Haptics
            launch {
                delay(850)
                if (vibrator?.hasVibrator() == true) {
                    vibrator.vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE))
                }
                splashAlpha.snapTo(1f)
                splashScale.animateTo(2f, tween(500, easing = LinearOutSlowInEasing))
                splashAlpha.animateTo(0f, tween(300))
            }

            // 5. Generate Bubbles during drop
            launch {
                repeat(15) {
                    if (dropProgress.value < 1f) {
                        bubbles.add(Bubble(
                            xOffset = Random.nextFloat() * 40f - 20f,
                            yOffset = 0f,
                            alpha = 0.8f,
                            scale = Random.nextFloat() * 0.5f + 0.5f
                        ))
                    }
                    delay(60)
                }
            }
            
            // 6. Signal completion
            delay(4200)
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            onAnimationComplete()
        }
    }

    SplashScreenContent(
        dropProgress = dropProgress.value,
        waterLevel = waterLevel.value,
        logoRiseProgress = logoRiseProgress.value,
        splashScale = splashScale.value,
        splashAlpha = splashAlpha.value,
        isBackgroundWhite = isBackgroundWhite,
        bubbles = bubbles
    )
}

@OptIn(ExperimentalTextApi::class)
@Composable
fun SplashScreenContent(
    dropProgress: Float,
    waterLevel: Float,
    logoRiseProgress: Float,
    splashScale: Float,
    splashAlpha: Float,
    isBackgroundWhite: Boolean,
    bubbles: List<Bubble>
) {
    val tealColor = Color(0xFF289178)
    val whiteColor = Color.White
    val textMeasurer = rememberTextMeasurer()
    val textStyle = remember {
        TextStyle(
            fontSize = 72.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FredokaFontFamily,
            letterSpacing = 1.sp
        )
    }

    val fullLogoLayout = remember(textStyle) { textMeasurer.measure("Elite Drop", style = textStyle) }
    val eLayout = remember(textStyle) { textMeasurer.measure("E", style = textStyle) }

    Canvas(modifier = Modifier.fillMaxSize().background(if (isBackgroundWhite) whiteColor else tealColor)) {
        val width = size.width
        val height = size.height
        val centerX = width / 2
        val centerY = height / 2

        val fullWidth = fullLogoLayout.size.width.toFloat()
        val fullHeight = fullLogoLayout.size.height.toFloat()
        val finalLogoY = centerY - fullHeight / 2

        // --- Layer 1: The Dropping E (White) ---
        if (!isBackgroundWhite) {
            val eWidth = eLayout.size.width.toFloat()
            val eStartX = centerX - eWidth / 2
            val eInitialY = -200.dp.toPx()
            val eDeepY = centerY + 150.dp.toPx()
            val currentEY = eInitialY + (eDeepY - eInitialY) * dropProgress

            bubbles.forEachIndexed { index, bubble ->
                val bubbleY = currentEY + 40.dp.toPx() + (index * 10).dp.toPx()
                if (bubbleY < height * waterLevel) {
                    drawCircle(
                        color = whiteColor,
                        radius = 4.dp.toPx() * bubble.scale,
                        center = Offset(centerX + bubble.xOffset.dp.toPx(), bubbleY),
                        alpha = bubble.alpha * (1f - dropProgress)
                    )
                }
            }

            drawText(textLayoutResult = eLayout, color = whiteColor, topLeft = Offset(eStartX, currentEY))
        }

        // --- Layer 2: The Emerging Full Logo (Teal) ---
        if (isBackgroundWhite && logoRiseProgress > 0f) {
            val submergedYOffset = 250.dp.toPx()
            val currentRiseProgress = logoRiseProgress
            val logoStartX = centerX - fullWidth / 2
            val currentLogoY = finalLogoY + (submergedYOffset * (1f - currentRiseProgress))
            val alpha = currentRiseProgress.coerceIn(0f, 1f)

            drawText(textLayoutResult = fullLogoLayout, color = tealColor.copy(alpha = alpha), topLeft = Offset(logoStartX, currentLogoY))
        }

        // --- Layer 3: The Surging Water (White) ---
        val waterPath = Path().apply {
            val level = height * waterLevel
            moveTo(0f, level)
            val waveAmplitude = 20.dp.toPx()
            val waveWidth = width / 2
            for (i in 0 until 4) {
                val x = i * (waveWidth / 2)
                quadraticBezierTo(x + waveWidth / 4, level + (if (i % 2 == 0) -waveAmplitude else waveAmplitude), x + waveWidth / 2, level)
            }
            lineTo(width, height); lineTo(0f, height); close()
        }
        drawPath(waterPath, color = whiteColor)

        // --- Layer 4: Splash Effect ---
        if (splashAlpha > 0f) {
            val splashCenter = Offset(centerX, height * waterLevel)
            for (i in 0 until 12) {
                val angle = (i * 30).toDouble() * Math.PI / 180
                val off = Offset((90 * Math.cos(angle)).toFloat(), (60 * Math.sin(angle)).toFloat())
                drawCircle(whiteColor, 10.dp.toPx() * (1f - splashScale / 2.5f), Offset(splashCenter.x + off.x * splashScale, splashCenter.y + off.y * splashScale), splashAlpha)
            }
        }
    }
}

data class Bubble(
    val xOffset: Float,
    val yOffset: Float,
    val alpha: Float,
    val scale: Float
)
