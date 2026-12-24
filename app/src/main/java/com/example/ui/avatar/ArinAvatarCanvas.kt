package com.example.ui.avatar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ArinExpression
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import android.content.ComponentCallbacks2
import com.example.server.LocalPerformanceProfile
import kotlin.math.sin
import kotlin.random.Random

/**
 * Process-wide bounded cache for decoded HD anime sprites so blinking,
 * lip-syncing, and expression swaps execute with zero flicker or re-decode hitch.
 */
private object ArinSpriteCache {
    @Volatile
    private var maxCacheKb: Int = 32 * 1024

    private val cache = object : LruCache<Long, BitmapEntry>(maxCacheKb) {
        override fun sizeOf(key: Long, value: BitmapEntry): Int =
            (value.bitmap.allocationByteCount / 1024).coerceAtLeast(1)
    }

    data class BitmapEntry(
        val bitmap: Bitmap,
        val painter: BitmapPainter
    )

    fun configureLimitKb(limitKb: Int) {
        val safe = limitKb.coerceIn(8 * 1024, 48 * 1024)
        if (safe != maxCacheKb) {
            maxCacheKb = safe
            cache.resize(safe)
        }
    }

    fun trimForPressure(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> cache.evictAll()
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
                level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> cache.trimToSize(maxCacheKb / 2)
        }
    }

    fun clear() {
        cache.evictAll()
    }

    private fun keyFor(resId: Int, sampleSize: Int, useRgb565: Boolean): Long =
        (resId.toLong() shl 10) or (sampleSize.coerceIn(1, 16).toLong() shl 1) or if (useRgb565) 1L else 0L

    fun getOrDecode(
        context: Context,
        @DrawableRes resId: Int,
        sampleSize: Int,
        useRgb565: Boolean = true
    ): BitmapPainter? {
        val key = keyFor(resId, sampleSize, useRgb565)
        cache.get(key)?.let { return it.painter }
        return runCatching {
            val opts = BitmapFactory.Options().apply {
                inScaled = false
                inSampleSize = sampleSize.coerceAtLeast(1)
                // RGB_565 cuts decoded bitmap RAM in HALF while keeping crisp anime colors on mobile screens
                inPreferredConfig = if (useRgb565 || sampleSize > 1) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeResource(context.applicationContext.resources, resId, opts)
                ?: return@runCatching null
            val painter = BitmapPainter(
                image = bitmap.asImageBitmap(),
                filterQuality = FilterQuality.High
            )
            cache.put(key, BitmapEntry(bitmap, painter))
            painter
        }.getOrNull()
    }
}

object ArinAvatarMemory {
    fun trimForPressure(level: Int) = ArinSpriteCache.trimForPressure(level)
    fun clear() = ArinSpriteCache.clear()
}

private val CORE_ESSENTIAL_FACE_RES_IDS = listOf(
    R.drawable.arin_face_open,
    R.drawable.arin_face_blink,
    R.drawable.arin_face_talk,
    R.drawable.arin_face_talk_mid
)

private val CORE_FACE_RES_IDS = listOf(
    R.drawable.arin_face_open,
    R.drawable.arin_face_blink,
    R.drawable.arin_face_talk,
    R.drawable.arin_face_talk_mid,
    R.drawable.arin_face_happy,
    R.drawable.arin_face_sayang,
    R.drawable.arin_face_malu,
    R.drawable.arin_face_salting,
    R.drawable.arin_face_kagum,
    R.drawable.arin_face_sedih,
    R.drawable.arin_face_kaget,
    R.drawable.arin_face_berpikir,
    R.drawable.arin_face_mengantuk
)

val LocalLightweightAvatar = staticCompositionLocalOf { false }

@Composable
fun ArinAvatarCanvas(
    expression: ArinExpression,
    isSpeaking: Boolean,
    isListening: Boolean,
    isThinking: Boolean,
    mouthOpenness: Float,
    modifier: Modifier = Modifier,
    showAuraAndEffects: Boolean = true,
    showHeroUpperBody: Boolean = false,
    lifeVitality: Float = 1f,
    isVirtualResting: Boolean = false,
    onAvatarTap: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val perf = LocalPerformanceProfile.current
    val isLightweight = LocalLightweightAvatar.current || perf.isUltraLight
    val renderAura = showAuraAndEffects && !isLightweight
    val useRgb565 = perf.useRgb565Sprites || isLightweight
    val spriteSampleSize = when {
        isLightweight -> 2
        showAuraAndEffects || showHeroUpperBody -> perf.spriteSampleSize
        else -> 4
    }

    // Resize sprite LRU cache according to detected/selected RAM profile (12 MB for 4GB, 32 MB for 8GB)
    LaunchedEffect(perf.spriteCacheMaxKb) {
        ArinSpriteCache.configureLimitKb(perf.spriteCacheMaxKb)
    }

    // Pre-warm all 13 face frames for the dedicated hero portrait so expression & lip-sync blends never hitch.
    LaunchedEffect(renderAura, showHeroUpperBody, perf.skipPrewarm, perf.prewarmCoreOnly, spriteSampleSize, useRgb565) {
        if (!isLightweight && (showHeroUpperBody || (renderAura && !perf.skipPrewarm))) {
            withContext(Dispatchers.IO) {
                val list = if (showHeroUpperBody || !perf.prewarmCoreOnly) CORE_FACE_RES_IDS else CORE_ESSENTIAL_FACE_RES_IDS
                for (resId in list) {
                    ArinSpriteCache.getOrDecode(context, resId, spriteSampleSize, useRgb565)
                }
            }
        }
    }

    // Single continuous C-infinity harmonic clock: every frequency uses an integer multiple of 2*PI
    // so looping NEVER pops or jumps, and hero portraits stay gracefully alive even in cool/light modes.
    val runMotionLoop = showHeroUpperBody || (renderAura && (perf.enableIdleSway || isSpeaking || isListening || isThinking))
    val organicPhase: Float = if (runMotionLoop) {
        val infiniteTransition = rememberInfiniteTransition(label = "arin_organic_loop")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 6.2831855f,
            animationSpec = infiniteRepeatable(
                animation = tween(18_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "organic_phase"
        ).value
    } else {
        0f
    }

    // Natural phase-shifted breathing & gentle non-robotic sway derived from the single continuous clock
    val breathWave = sin(organicPhase * 3f)
    val chestBreathWave = sin(organicPhase * 3f - 0.55f)
    val headSwayPhase = organicPhase * 2f
    val particlePhase = organicPhase * 4f
    val vitality = lifeVitality.coerceIn(0.35f, 1.0f)
    val restDamp = if (isVirtualResting) 0.62f else 1.0f
    val floatY = (breathWave * 4.2f + sin(organicPhase * 2f + 0.8f) * 1.4f) * (0.65f + 0.35f * vitality) * restDamp
    val breatheScale = 1.0f + (chestBreathWave * 0.5f + 0.5f) * (if (isVirtualResting) 0.028f else 0.022f)

    // Smooth mode blend weights so starting/stopping speech, listening, or thinking eases in & out smoothly
    val effectiveExpression = when {
        isThinking -> ArinExpression.BERPIKIR
        isVirtualResting && !isSpeaking && !isListening && expression == ArinExpression.SENANG -> ArinExpression.MENGANTUK
        else -> expression
    }
    val smoothEase = remember { CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f) }
    val speakBlend by animateFloatAsState(
        targetValue = if (isSpeaking) 1f else 0f,
        animationSpec = tween(durationMillis = if (isSpeaking) 220 else 360, easing = smoothEase),
        label = "speak_blend"
    )
    val listenBlend by animateFloatAsState(
        targetValue = if (isListening) 1f else 0f,
        animationSpec = tween(durationMillis = 280, easing = smoothEase),
        label = "listen_blend"
    )
    val thinkBlend by animateFloatAsState(
        targetValue = if (isThinking) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = smoothEase),
        label = "think_blend"
    )

    // Spring-damped base posture for each emotion so switching expressions glides like Live2D instead of snapping
    val poseSpec = remember { spring<Float>(stiffness = 62f, dampingRatio = 0.78f) }
    val targetBaseRotZ = when (effectiveExpression) {
        ArinExpression.PERCAYA_DIRI -> -1.6f
        ArinExpression.BERPIKIR -> -2.8f
        ArinExpression.MENGANTUK -> 2.4f
        ArinExpression.MALU -> -1.2f
        ArinExpression.SAYANG -> 0.8f
        else -> 0f
    }
    val targetBaseRotY = when (effectiveExpression) {
        ArinExpression.BERPIKIR -> 3.6f
        ArinExpression.MALU -> -3.2f
        ArinExpression.PERCAYA_DIRI -> -1.8f
        else -> 0f
    }
    val targetBaseRotX = when (effectiveExpression) {
        ArinExpression.MENGANTUK -> -2.6f
        ArinExpression.SEDIH, ArinExpression.KECEWA -> -2.2f
        ArinExpression.KAGUM -> 1.5f
        else -> 0f
    }
    val targetBaseScale = when (effectiveExpression) {
        ArinExpression.KAGUM -> 1.028f
        ArinExpression.SAYANG -> 1.015f
        else -> 1.0f
    }
    val poseRotZ by animateFloatAsState(targetValue = targetBaseRotZ, animationSpec = poseSpec, label = "pose_rot_z")
    val poseRotY by animateFloatAsState(targetValue = targetBaseRotY, animationSpec = poseSpec, label = "pose_rot_y")
    val poseRotX by animateFloatAsState(targetValue = targetBaseRotX, animationSpec = poseSpec, label = "pose_rot_x")
    val poseBoostScale by animateFloatAsState(targetValue = targetBaseScale, animationSpec = poseSpec, label = "pose_scale")

    // Soft tap bounce & affectionate tilt follow-through when the user taps Arin's face
    val tapBounceY = remember { Animatable(0f) }
    val tapTiltZ = remember { Animatable(0f) }
    val handleAvatarTap: (() -> Unit)? = if (onAvatarTap != null) {
        {
            scope.launch {
                launch {
                    tapBounceY.animateTo(-9f, tween(95, easing = smoothEase))
                    tapBounceY.animateTo(0f, spring(stiffness = 220f, dampingRatio = 0.52f))
                }
                launch {
                    val dir = if (sin(organicPhase * 3f) >= 0f) 1f else -1f
                    tapTiltZ.animateTo(dir * 3.0f, tween(110, easing = smoothEase))
                    tapTiltZ.animateTo(0f, spring(stiffness = 140f, dampingRatio = 0.58f))
                }
            }
            onAvatarTap()
        }
    } else null

    // Natural eye-blink cycle (single blink + occasional cute double blink!)
    var isBlinking by remember { mutableStateOf(false) }
    var isHappySmileBurst by remember { mutableStateOf(false) }

    // Startled pop jump whenever expression switches to KAGET or KAGUM
    val jumpOffsetY = remember { Animatable(0f) }
    LaunchedEffect(effectiveExpression) {
        if (effectiveExpression == ArinExpression.KAGET) {
            jumpOffsetY.animateTo(-14f, animationSpec = tween(95, easing = smoothEase))
            jumpOffsetY.animateTo(0f, animationSpec = spring(stiffness = 260f, dampingRatio = 0.58f))
        } else if (effectiveExpression == ArinExpression.KAGUM) {
            jumpOffsetY.animateTo(-8f, animationSpec = tween(120, easing = smoothEase))
            jumpOffsetY.animateTo(0f, animationSpec = spring(stiffness = 220f, dampingRatio = 0.64f))
        } else {
            jumpOffsetY.animateTo(0f, animationSpec = spring(stiffness = 180f, dampingRatio = 0.80f))
        }
    }

    LaunchedEffect(effectiveExpression, showAuraAndEffects, showHeroUpperBody) {
        if (!showAuraAndEffects && !showHeroUpperBody) return@LaunchedEffect
        while (true) {
            val waitMs = when (effectiveExpression) {
                ArinExpression.MENGANTUK -> Random.nextLong(2100L, 3400L)
                ArinExpression.KAGET -> Random.nextLong(3800L, 5800L)
                else -> Random.nextLong(2400L, 4500L)
            }
            delay(waitMs)
            val roll = Random.nextFloat()
            if (effectiveExpression == ArinExpression.SENANG && !isSpeaking && roll < 0.28f) {
                isHappySmileBurst = true
                delay(1350L)
                isHappySmileBurst = false
            } else {
                val shutDuration = if (effectiveExpression == ArinExpression.MENGANTUK) 280L else 145L
                isBlinking = true
                delay(shutDuration)
                isBlinking = false
                if (effectiveExpression != ArinExpression.MENGANTUK && roll > 0.72f) {
                    delay(120L)
                    isBlinking = true
                    delay(130L)
                    isBlinking = false
                }
            }
        }
    }

    // Fluid damped spring on mouth openness eliminates twitchy frame jumps
    val animatedMouth by animateFloatAsState(
        targetValue = if (isSpeaking) mouthOpenness.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(stiffness = 260f, dampingRatio = 0.78f),
        label = "voice_pulse"
    )

    // Hysteresis keeps lip-sync steady instead of strobing rapidly across threshold boundaries
    var stableMouthTier by remember { mutableIntStateOf(0) }
    val effectiveMouthForFrame = remember(isSpeaking, animatedMouth, stableMouthTier) {
        if (!isSpeaking) {
            stableMouthTier = 0
            0f
        } else {
            val nextTier = resolveMouthTierWithHysteresis(
                currentTier = stableMouthTier,
                mouthOpenness = animatedMouth
            )
            stableMouthTier = nextTier
            when (nextTier) {
                2 -> 0.80f
                1 -> 0.40f
                else -> 0.05f
            }
        }
    }

    val targetFaceRes: Int = remember(effectiveExpression, isBlinking, isSpeaking, effectiveMouthForFrame, isHappySmileBurst) {
        selectArinFaceFrame(
            expression = effectiveExpression,
            isBlinking = isBlinking,
            isSpeaking = isSpeaking,
            mouthOpenness = effectiveMouthForFrame,
            isHappySmileBurst = isHappySmileBurst
        )
    }

    val neonCyan = Color(0xFF38BDF8)
    val neonViolet = Color(0xFFA855F7)
    val neonPink = Color(0xFFF472B6)
    val warmGold = Color(0xFFFACC15)

    val frameShape = if (showHeroUpperBody) RoundedCornerShape(22.dp) else CircleShape
    val ringColor = when {
        isListening -> neonPink
        isSpeaking && effectiveExpression !in listOf(
            ArinExpression.SAYANG,
            ArinExpression.MALU,
            ArinExpression.SALTING,
            ArinExpression.KAGUM
        ) -> neonCyan
        effectiveExpression == ArinExpression.SAYANG -> Color(0xFFFB7185)
        effectiveExpression == ArinExpression.MALU -> Color(0xFFFDA4AF)
        effectiveExpression == ArinExpression.SALTING -> Color(0xFFF472B6)
        effectiveExpression == ArinExpression.KAGUM -> warmGold
        effectiveExpression == ArinExpression.SEDIH -> Color(0xFF60A5FA)
        effectiveExpression == ArinExpression.KAGET -> warmGold
        effectiveExpression == ArinExpression.MENGANTUK -> neonViolet.copy(alpha = 0.7f)
        else -> neonCyan
    }

    Box(
        modifier = modifier
            .semantics { contentDescription = "Avatar Arin berekspresi ${effectiveExpression.labelId}" }
            .then(
                if (handleAvatarTap != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = handleAvatarTap
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        // Outer reactive halo / speaking pulse ring
        if (renderAura) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val speakBoost = 1f + speakBlend * animatedMouth * 0.11f + listenBlend * 0.04f
                val r = (minOf(size.width, size.height) * 0.48f) * speakBoost
                val haloAlpha = 0.20f + maxOf(speakBlend, listenBlend) * 0.24f + thinkBlend * 0.08f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ringColor.copy(alpha = haloAlpha),
                            neonViolet.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = r * 1.12f
                    ),
                    radius = r * 1.12f,
                    center = center
                )
            }
        }

        // Main Animated Anime Portrait Container (Live2D-style shoulder-pivoted sway, breathing & smooth bends)
        val imagePadding = if (showAuraAndEffects && !showHeroUpperBody) 4.dp else 0.dp
        val transitionMs = when {
            isBlinking -> 62
            isSpeaking -> 112
            else -> 260
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(imagePadding)
                .graphicsLayer {
                    // Shoulder/neck pivot gives graceful natural sway instead of spinning around the box center
                    transformOrigin = TransformOrigin(0.5f, 0.88f)
                    cameraDistance = 16f * density

                    val organicSway = sin(headSwayPhase) * 0.65f + sin(organicPhase * 3f + 1.15f) * 0.35f
                    val speakNodY = -speakBlend * animatedMouth * 4.8f
                    val speakNodRotX = speakBlend * sin(organicPhase * 6f) * (1.8f + animatedMouth * 2.2f)
                    val listenLeanX = listenBlend * 1.2f * sin(organicPhase * 2f)
                    val excitedHopY = if (effectiveExpression == ArinExpression.KAGUM && runMotionLoop) {
                        -abs(sin(organicPhase * 4f)) * 4.2f
                    } else 0f

                    val motionActive = if (runMotionLoop) 1f else 0f
                    translationX = motionActive * (
                        organicSway * (if (effectiveExpression == ArinExpression.SALTING) 3.4f else 2.4f) +
                            listenLeanX
                        )
                    translationY = motionActive * (floatY + speakNodY + excitedHopY) +
                        jumpOffsetY.value + tapBounceY.value

                    val moodTiltAmp = when (effectiveExpression) {
                        ArinExpression.SALTING -> 2.8f
                        ArinExpression.LUCU, ArinExpression.TERTAWA -> 2.6f
                        ArinExpression.MENGANTUK -> 2.0f
                        ArinExpression.SEDIH, ArinExpression.KECEWA -> 1.1f
                        else -> 1.6f
                    }
                    rotationZ = poseRotZ + tapTiltZ.value + motionActive * (
                        organicSway * moodTiltAmp +
                            speakBlend * sin(organicPhase * 5f + 0.4f) * 1.2f +
                            listenBlend * 0.8f
                        )
                    rotationY = poseRotY + motionActive * (
                        sin(organicPhase * 2f + 0.7f) * 2.6f +
                            cos(organicPhase * 3f) * 0.9f
                        )
                    rotationX = poseRotX + motionActive * (
                        speakNodRotX +
                            cos(headSwayPhase) * 1.1f +
                            listenBlend * 1.4f
                        )

                    val speakZoom = 1f + speakBlend * animatedMouth * 0.020f
                    val breathScaleApplied = if (runMotionLoop) breatheScale else 1f
                    // Gentle overscan prevents edge gaps during Live2D-style tilt/sway
                    val tiltSafetyScale = if (runMotionLoop) 1.055f else 1.0f
                    val finalScale = breathScaleApplied * speakZoom * poseBoostScale * tiltSafetyScale
                    scaleX = finalScale
                    scaleY = finalScale
                }
                .clip(frameShape)
                .then(
                    if (showAuraAndEffects) {
                        Modifier.border(
                            width = if (isSpeaking || isListening) 2.2.dp else 1.4.dp,
                            brush = Brush.linearGradient(listOf(ringColor, neonViolet)),
                            shape = frameShape
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            Crossfade(
                targetState = targetFaceRes,
                animationSpec = tween(durationMillis = transitionMs, easing = smoothEase),
                label = "arin_face_crossfade",
                modifier = Modifier.fillMaxSize()
            ) { resId ->
                Image(
                    painter = rememberHdDrawablePainter(resId = resId, sampleSize = spriteSampleSize),
                    contentDescription = "Wajah Animasi Ai Arin (${effectiveExpression.labelId})",
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Dynamic mood lighting, bottom fade, and live lip-sync equalizer bars
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (showHeroUpperBody) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Transparent,
                                Color(0xFF0A0E2B).copy(alpha = 0.58f)
                            )
                        )
                    )
                }

                when (effectiveExpression) {
                    ArinExpression.MENGANTUK ->
                        drawRect(color = Color(0xFF0F172A).copy(alpha = 0.22f))
                    ArinExpression.SEDIH, ArinExpression.KECEWA ->
                        drawRect(color = Color(0xFF1E3A8A).copy(alpha = 0.16f))
                    ArinExpression.KESAL, ArinExpression.MARAH_TERKONTROL ->
                        drawRect(color = Color(0xFF991B1B).copy(alpha = 0.14f))
                    ArinExpression.PERCAYA_DIRI ->
                        drawRect(color = neonCyan.copy(alpha = 0.10f))
                    ArinExpression.SAYANG -> {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFFFB7185).copy(alpha = 0.16f), Color.Transparent),
                                center = center,
                                radius = size.minDimension * 0.72f
                            )
                        )
                    }
                    ArinExpression.MALU, ArinExpression.SALTING -> {
                        val pulse = 0.85f + 0.15f * sin(particlePhase * 2f)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFFFF6B9D).copy(alpha = 0.14f * pulse), Color.Transparent),
                                center = Offset(size.width * 0.5f, size.height * 0.44f),
                                radius = size.minDimension * 0.58f
                            )
                        )
                    }
                    ArinExpression.KAGUM, ArinExpression.LUCU, ArinExpression.TERTAWA -> {
                        val glow = 0.12f + 0.08f * sin(particlePhase * 3f)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(warmGold.copy(alpha = glow), Color.Transparent),
                                center = Offset(size.width * 0.5f, size.height * 0.36f),
                                radius = size.minDimension * 0.65f
                            )
                        )
                    }
                    else -> Unit
                }

                // Live lip-sync audio wave bars along bottom edge when speaking
                if (isSpeaking && showAuraAndEffects) {
                    val barCount = 7
                    val barAreaW = size.width * 0.40f
                    val startX = (size.width - barAreaW) / 2f
                    val baseY = size.height * 0.91f
                    val spacing = barAreaW / barCount
                    for (i in 0 until barCount) {
                        val wave = (0.25f + 0.75f * abs(sin(particlePhase * 3.5f + i * 0.72f)) * animatedMouth)
                        val barH = size.height * 0.072f * wave.coerceIn(0.18f, 1f)
                        drawLine(
                            color = ringColor,
                            start = Offset(startX + i * spacing + spacing / 2f, baseY - barH / 2f),
                            end = Offset(startX + i * spacing + spacing / 2f, baseY + barH / 2f),
                            strokeWidth = (size.width * 0.020f).coerceAtLeast(3f),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        // Animated Expression Particles Overlay (Hearts, Starlight, Thought Dots, Zzz, !, Teardrop)
        if (renderAura) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val minDim = minOf(size.width, size.height)
                when (effectiveExpression) {
                    ArinExpression.SENANG -> {
                        val p1 = Offset(size.width * 0.13f, size.height * 0.20f + sin(particlePhase) * minDim * 0.022f)
                        val p2 = Offset(size.width * 0.87f, size.height * 0.26f + cos(particlePhase) * minDim * 0.022f)
                        drawSparkleStar(p1, minDim * 0.042f, neonCyan)
                        drawMiniHeart(p2, minDim * 0.032f, neonPink)
                    }
                    ArinExpression.SAYANG -> {
                        val h1 = Offset(size.width * 0.14f, size.height * 0.22f + sin(particlePhase) * minDim * 0.028f)
                        val h2 = Offset(size.width * 0.86f, size.height * 0.20f + cos(particlePhase) * minDim * 0.026f)
                        val h3 = Offset(size.width * 0.82f, size.height * 0.70f - sin(particlePhase) * minDim * 0.022f)
                        drawMiniHeart(h1, minDim * 0.048f, Color(0xFFFB7185))
                        drawMiniHeart(h2, minDim * 0.042f, neonPink)
                        drawMiniHeart(h3, minDim * 0.034f, Color(0xFFFDA4AF))
                    }
                    ArinExpression.MALU -> {
                        val s1 = Offset(size.width * 0.15f, size.height * 0.26f + sin(particlePhase) * minDim * 0.016f)
                        val s2 = Offset(size.width * 0.85f, size.height * 0.22f - sin(particlePhase) * minDim * 0.016f)
                        drawMiniHeart(s1, minDim * 0.032f, Color(0xFFFDA4AF))
                        drawSparkleStar(s2, minDim * 0.044f, Color(0xFFFBCFE8))
                    }
                    ArinExpression.SALTING -> {
                        val w1 = Offset(size.width * 0.15f, size.height * 0.18f + cos(particlePhase * 2f) * minDim * 0.022f)
                        val w2 = Offset(size.width * 0.85f, size.height * 0.24f + sin(particlePhase * 2f) * minDim * 0.024f)
                        drawSparkleStar(w1, minDim * 0.044f, neonPink)
                        drawMiniHeart(w2, minDim * 0.030f, warmGold)
                    }
                    ArinExpression.KAGUM -> {
                        val pulse = 0.85f + 0.28f * sin(particlePhase * 3f)
                        drawSparkleStar(Offset(size.width * 0.13f, size.height * 0.18f), minDim * 0.056f * pulse, warmGold)
                        drawSparkleStar(Offset(size.width * 0.87f, size.height * 0.16f), minDim * 0.052f * pulse, neonCyan)
                        drawSparkleStar(Offset(size.width * 0.88f, size.height * 0.68f), minDim * 0.042f * pulse, neonPink)
                        drawSparkleStar(Offset(size.width * 0.12f, size.height * 0.72f), minDim * 0.040f * pulse, warmGold)
                    }
                    ArinExpression.BERPIKIR -> {
                        val base = Offset(size.width * 0.78f, size.height * 0.18f)
                        for (i in 0..2) {
                            val pulse = 0.55f + 0.45f * sin(particlePhase * 2f - i * 0.9f)
                            drawCircle(
                                color = neonCyan.copy(alpha = pulse),
                                radius = minDim * (0.016f + i * 0.007f),
                                center = Offset(base.x + i * minDim * 0.055f, base.y - i * minDim * 0.045f)
                            )
                        }
                    }
                    ArinExpression.KAGET -> {
                        val exX = size.width * 0.85f
                        val exY = size.height * 0.18f
                        drawLine(
                            color = warmGold,
                            start = Offset(exX, exY - minDim * 0.075f),
                            end = Offset(exX, exY + minDim * 0.010f),
                            strokeWidth = minDim * 0.026f,
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = warmGold,
                            radius = minDim * 0.017f,
                            center = Offset(exX, exY + minDim * 0.046f)
                        )
                    }
                    ArinExpression.MENGANTUK -> {
                        val zBase = Offset(
                            size.width * 0.76f,
                            size.height * 0.18f + sin(particlePhase) * minDim * 0.022f
                        )
                        drawZzzGlyph(zBase, minDim * 0.056f, neonCyan)
                        drawZzzGlyph(
                            Offset(zBase.x + minDim * 0.072f, zBase.y - minDim * 0.072f),
                            minDim * 0.040f,
                            neonViolet
                        )
                    }
                    ArinExpression.SEDIH, ArinExpression.KECEWA -> {
                        val dropOffset = ((particlePhase / 6.28318f) * minDim * 0.06f)
                        drawCircle(
                            color = Color(0xFF60A5FA).copy(alpha = 0.85f),
                            radius = minDim * 0.022f,
                            center = Offset(size.width * 0.22f, size.height * 0.46f + dropOffset)
                        )
                    }
                    ArinExpression.LUCU, ArinExpression.TERTAWA -> {
                        val p1 = Offset(size.width * 0.14f, size.height * 0.18f + sin(particlePhase * 2f) * minDim * 0.024f)
                        val p2 = Offset(size.width * 0.86f, size.height * 0.22f + cos(particlePhase * 2f) * minDim * 0.024f)
                        drawSparkleStar(p1, minDim * 0.048f, warmGold)
                        drawSparkleStar(p2, minDim * 0.042f, neonPink)
                    }
                    ArinExpression.PERCAYA_DIRI -> {
                        drawSparkleStar(Offset(size.width * 0.84f, size.height * 0.20f), minDim * 0.050f, neonCyan)
                    }
                    ArinExpression.KESAL, ArinExpression.MARAH_TERKONTROL -> {
                        val mX = size.width * 0.82f
                        val mY = size.height * 0.20f
                        drawLine(Color(0xFFEF4444), Offset(mX - 8f, mY - 8f), Offset(mX + 8f, mY + 8f), strokeWidth = 4f, cap = StrokeCap.Round)
                        drawLine(Color(0xFFEF4444), Offset(mX + 8f, mY - 8f), Offset(mX - 8f, mY + 8f), strokeWidth = 4f, cap = StrokeCap.Round)
                    }
                }
            }
        }
    }
}

/**
 * Hysteresis filter prevents mouth frames from rapidly strobing across threshold edges.
 * Tiers: 0 = closed, 1 = mid-open, 2 = wide-open.
 */
internal fun resolveMouthTierWithHysteresis(
    currentTier: Int,
    mouthOpenness: Float
): Int {
    val v = mouthOpenness.coerceIn(0f, 1f)
    return when (currentTier) {
        2 -> when {
            v >= 0.46f -> 2
            v >= 0.16f -> 1
            else -> 0
        }
        1 -> when {
            v >= 0.60f -> 2
            v >= 0.16f -> 1
            else -> 0
        }
        else -> when {
            v >= 0.60f -> 2
            v >= 0.24f -> 1
            else -> 0
        }
    }
}

/**
 * Maps Arin's live emotion, blink state, and real-time voice mouthOpenness
 * onto the pixel-aligned HD anime frame set.
 */
@DrawableRes
internal fun selectArinFaceFrame(
    expression: ArinExpression,
    isBlinking: Boolean,
    isSpeaking: Boolean,
    mouthOpenness: Float,
    isHappySmileBurst: Boolean
): Int {
    // Active real-time lip-sync takes priority while Arin speaks
    if (isSpeaking && mouthOpenness >= 0.22f) {
        return when {
            expression == ArinExpression.KAGUM && mouthOpenness >= 0.55f -> R.drawable.arin_face_kagum
            expression == ArinExpression.SENANG && mouthOpenness >= 0.78f -> R.drawable.arin_face_happy
            expression == ArinExpression.SALTING && mouthOpenness >= 0.55f -> R.drawable.arin_face_salting
            mouthOpenness >= 0.55f -> R.drawable.arin_face_talk
            else -> R.drawable.arin_face_talk_mid
        }
    }

    // Natural eye-blink frame between syllables and during idle
    if (isBlinking && expression != ArinExpression.SALTING) {
        return R.drawable.arin_face_blink
    }

    // Expression-specific animated anime faces
    return when (expression) {
        ArinExpression.SENANG -> if (isHappySmileBurst) R.drawable.arin_face_happy else R.drawable.arin_face_open
        ArinExpression.SAYANG -> R.drawable.arin_face_sayang
        ArinExpression.MALU -> R.drawable.arin_face_malu
        ArinExpression.SALTING -> R.drawable.arin_face_salting
        ArinExpression.KAGUM -> R.drawable.arin_face_kagum
        ArinExpression.LUCU, ArinExpression.TERTAWA -> R.drawable.arin_face_happy
        ArinExpression.PERCAYA_DIRI -> R.drawable.arin_face_open
        ArinExpression.SEDIH, ArinExpression.KECEWA -> R.drawable.arin_face_sedih
        ArinExpression.KESAL, ArinExpression.MARAH_TERKONTROL -> R.drawable.arin_face_berpikir
        ArinExpression.KAGET -> R.drawable.arin_face_kaget
        ArinExpression.BERPIKIR -> R.drawable.arin_face_berpikir
        ArinExpression.MENGANTUK -> R.drawable.arin_face_mengantuk
    }
}

private fun DrawScope.drawMiniHeart(center: Offset, size: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y + size * 0.65f)
        cubicTo(
            center.x - size * 1.2f, center.y - size * 0.1f,
            center.x - size * 0.65f, center.y - size * 0.95f,
            center.x, center.y - size * 0.30f
        )
        cubicTo(
            center.x + size * 0.65f, center.y - size * 0.95f,
            center.x + size * 1.2f, center.y - size * 0.1f,
            center.x, center.y + size * 0.65f
        )
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawSparkleStar(center: Offset, size: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - size)
        quadraticTo(center.x, center.y, center.x + size, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + size)
        quadraticTo(center.x, center.y, center.x - size, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - size)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawZzzGlyph(topLeft: Offset, size: Float, color: Color) {
    val path = Path().apply {
        moveTo(topLeft.x, topLeft.y)
        lineTo(topLeft.x + size, topLeft.y)
        lineTo(topLeft.x, topLeft.y + size)
        lineTo(topLeft.x + size, topLeft.y + size)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = size * 0.22f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

/**
 * Decodes nodpi drawable assets with bounded in-memory LRU caching and
 * FilterQuality.High for crisp, artifact-free HD clarity.
 */
@Composable
fun rememberHdDrawablePainter(
    @DrawableRes resId: Int,
    sampleSize: Int = 1
): Painter {
    val context = LocalContext.current
    val perf = LocalPerformanceProfile.current
    val effectiveSample = if (sampleSize == 1 && perf.isUltraLight) 2 else sampleSize
    val useRgb565 = perf.useRgb565Sprites || perf.isUltraLight
    val hdPainter = remember(resId, effectiveSample, useRgb565) {
        ArinSpriteCache.getOrDecode(context, resId, effectiveSample, useRgb565)
    }
    return hdPainter ?: painterResource(id = resId)
}
