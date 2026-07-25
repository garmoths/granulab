package com.example.granularreport.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.R
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.ui.RandomDistribution
import com.example.granularreport.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.*
import kotlin.random.Random

// ─────────────────────────────────────────────────────────────────────────────
// VERİ MODELİ
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Ekranda düşen bir görsel grain parçacığı.
 * C++ motorundaki ses grain'iyle karıştırılmamalıdır — yalnızca UI katmanıdır.
 */
data class VisualJitterGrain(
    val id: Int,
    val yFrac: Float,       // 0..1 — ekrandaki dikey konum (merkez = 0.5)
    val lifetimeMs: Long,   // grain toplam ömrü
    var elapsedMs: Long = 0,
    val hue: Float,         // renk
    val heightPx: Float = 12f + Random.nextFloat() * 18f
) {
    val progress get() = (elapsedMs.toFloat() / lifetimeMs).coerceIn(0f, 1f)
    val alpha    get() = (1f - progress * progress).coerceIn(0f, 1f)
    val xFrac    get() = progress * 0.95f + 0.05f  // Soldan sağa hareket (%5 -> %100)
    val isAlive  get() = elapsedMs < lifetimeMs
}

// ─────────────────────────────────────────────────────────────────────────────
// DSP MATEMATİĞİ
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Box-Muller Dönüşümü:
 * İki uniform (0,1) girdi → standart normal dağılım (mean=0, std=1)
 *
 *   z = √(−2 · ln u₁) · cos(2π · u₂)
 *
 * Sonuç ±3σ'ya kırpılır ve [-1,+1]'e normalize edilir,
 * böylece örneklerin %99,7'si görünür alanda kalır.
 */
private fun gaussianRandom(): Float {
    var u1: Float
    do { u1 = Random.nextFloat() } while (u1 <= 1e-10f)
    val u2 = Random.nextFloat()
    val z  = sqrt(-2f * ln(u1)) * cos(2f * PI.toFloat() * u2)
    return (z / 3f).coerceIn(-1f, 1f)
}

/** Uniform [-1, +1] */
private fun uniformRandom() = Random.nextFloat() * 2f - 1f

/** Dağılıma göre [-1,+1] normalize örnek üret */
private fun samplePosition(dist: RandomDistribution) =
    if (dist == RandomDistribution.GAUSSIAN) gaussianRandom() else uniformRandom()

// Örneklerin uzaklığına göre renk (yeşil → sarı → kırmızı)
private fun hueForDistance(distance: Float): Float = lerp(140f, 0f, distance)
private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t.coerceIn(0f, 1f)

// ─────────────────────────────────────────────────────────────────────────────
// ANA EKRAN
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun JitterVisualizerScreen(viewModel: GranularViewModel) {

    val spray    by viewModel.spray.collectAsState()      // 0..10 → jitter miktarı
    val density  by viewModel.density.collectAsState()    // grains/s
    val grainMs  by viewModel.grainSizeMs.collectAsState()

    val distribution by viewModel.randomDistribution.collectAsState()

    // Histogram bin'leri (40 adet)
    val histBins  = remember { mutableStateListOf(*Array(40) { 0f }) }
    var histMax   by remember { mutableFloatStateOf(1f) }
    var totalSpawned by remember { mutableIntStateOf(0) }

    // Aktif grain listesi (Compose state içinde, audio thread'den BAĞIMSIZ)
    val grains = remember { mutableStateListOf<VisualJitterGrain>() }
    var grainIdCounter by remember { mutableIntStateOf(0) }

    // ── Spawn + Animasyon döngüsü ─────────────────────────────────────────
    LaunchedEffect(density, spray, distribution, grainMs) {
        var lastSpawnMs = System.currentTimeMillis()
        var lastFrameMs = System.currentTimeMillis()

        while (true) {
            val now      = System.currentTimeMillis()
            val frameDt  = now - lastFrameMs
            lastFrameMs  = now

            // Grain'leri güncelle ve ölenleri temizle
            val iter = grains.iterator()
            while (iter.hasNext()) {
                val g = iter.next()
                g.elapsedMs += frameDt
                if (!g.isAlive) iter.remove()
            }

            // Yeni grain spawn: density (grain/s) → ms cinsinden interval
            val spawnInterval = (1000f / density.coerceAtLeast(0.5f)).toLong()
            if (now - lastSpawnMs >= spawnInterval && grains.size < 64) {
                lastSpawnMs = now

                val jitterNorm = (spray / 10f).coerceIn(0f, 1f)   // 0..1
                // merkez = 0.5, sapma = jitter * 0.5
                val raw   = samplePosition(distribution)
                val yFrac = (0.5f + raw * jitterNorm * 0.5f).coerceIn(0f, 1f)
                val dist  = abs(yFrac - 0.5f) * 2f                // 0..1

                // Histogram güncelle
                val bin = (yFrac * 40).toInt().coerceIn(0, 39)
                histBins[bin] = histBins[bin] + 1f
                histMax = histBins.maxOrNull()?.coerceAtLeast(1f) ?: 1f
                totalSpawned++

                grains.add(VisualJitterGrain(
                    id         = grainIdCounter++,
                    yFrac      = yFrac,
                    lifetimeMs = grainMs.toLong().coerceAtLeast(200L),
                    hue        = hueForDistance(dist)
                ))
            }

            delay(16L) // ~60 fps
        }
    }

    // ── UI Layout ─────────────────────────────────────────────────────────
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepBlack)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {

        // ── Dağılım Seçici ────────────────────────────────────────────────
        DistributionSelector(
            selected    = distribution,
            onSelect = {
                viewModel.setRandomDistribution(it)
                histBins.fill(0f); histMax = 1f; totalSpawned = 0
            }
        )

        // ── Ana Grain Canvas ──────────────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(SurfaceDark, RoundedCornerShape(12.dp))
                .border(1.dp, BorderColor, RoundedCornerShape(12.dp))
        ) {
            GrainCanvas(
                grains       = grains,
                jitterNorm   = (spray / 10f).coerceIn(0f, 1f),
                modifier     = Modifier.fillMaxSize()
            )

            // Overlay: üst-sağ grain sayacı
            Column(
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "${grains.size} " + stringResource(R.string.jitter_active),
                    color = NeonCyan.copy(alpha = 0.8f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.5.sp
                )
                Text(
                    text = "$totalSpawned " + stringResource(R.string.jitter_total),
                    color = TextMuted,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp
                )
            }
        }

        // ── Histogram ────────────────────────────────────────────────────
        HistogramCanvas(
            bins         = histBins,
            histMax      = histMax,
            jitterNorm   = (spray / 10f).coerceIn(0f, 1f),
            distribution = distribution,
            modifier     = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(SurfaceDark, RoundedCornerShape(10.dp))
                .border(1.dp, BorderColor, RoundedCornerShape(10.dp))
        )

        // ── İstatistik Satırı ─────────────────────────────────────────────
        StatRow(spray, distribution)

    }
}

// ─────────────────────────────────────────────────────────────────────────────
// DAĞILIM SEÇİCİ
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun DistributionSelector(
    selected: RandomDistribution,
    onSelect: (RandomDistribution) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RandomDistribution.values().forEach { dist ->
            val isActive = dist == selected
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
                    .clickable { onSelect(dist) },
                shape = RoundedCornerShape(10.dp),
                color = if (isActive) NeonPurple.copy(alpha = 0.7f) else SurfaceDark,
                border = if (isActive)
                    androidx.compose.foundation.BorderStroke(1.dp, NeonCyan)
                else
                    androidx.compose.foundation.BorderStroke(1.dp, BorderColor)
            ) {
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement   = Arrangement.Center,
                    horizontalAlignment   = Alignment.CenterHorizontally
                ) {
                    // Küçük görsel simge: düz çizgi = Uniform, çan = Gaussian
                    Canvas(modifier = Modifier.size(28.dp, 16.dp)) {
                        if (dist == RandomDistribution.UNIFORM) {
                            // Düz dikdörtgen kutu
                            drawRect(
                                color = if (isActive) NeonCyan else TextMuted,
                                topLeft = Offset(0f, size.height * 0.2f),
                                size = Size(size.width, size.height * 0.6f),
                                style = Stroke(width = 1.5f)
                            )
                        } else {
                            // Gaussian çan eğrisi
                            val path = Path()
                            val pts  = 50
                            for (i in 0..pts) {
                                val t = i.toFloat() / pts
                                val z = (t - 0.5f) * 6f
                                val y = size.height - exp(-0.5f * z * z) * size.height * 0.9f
                                if (i == 0) path.moveTo(t * size.width, y)
                                else        path.lineTo(t * size.width, y)
                            }
                            drawPath(
                                path  = path,
                                color = if (isActive) NeonCyan else TextMuted,
                                style = Stroke(width = 1.5f, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text      = if (dist == RandomDistribution.UNIFORM) stringResource(R.string.dist_uniform) else stringResource(R.string.dist_gaussian),
                        color     = if (isActive) NeonCyan else TextMuted,
                        fontSize  = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.5.sp
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ANA CANVAS — DÜŞEN GRAIN'LER
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun GrainCanvas(
    grains:       List<VisualJitterGrain>,
    jitterNorm:   Float,
    modifier:     Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val W = size.width
        val H = size.height

        // ── Izgara (çok soluk) ────────────────────────────────────────────
        val gridColor = Color(0xFF1E1E2E).copy(alpha = 0.8f)
        for (col in 1..3) {
            val x = col * W / 4f
            drawLine(gridColor, Offset(x, 0f), Offset(x, H), strokeWidth = 1f)
        }
        for (row in 1..4) {
            val y = row * H / 5f
            drawLine(gridColor, Offset(0f, y), Offset(W, y), strokeWidth = 1f)
        }

        // ── Jitter aralık gölgesi ─────────────────────────────────────────
        val halfRange = jitterNorm * 0.5f
        val lx = (0.5f - halfRange) * W
        val rx = (0.5f + halfRange) * W
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(
                    NeonCyanDim.copy(alpha = 0f),
                    NeonCyanDim.copy(alpha = 0.15f),
                    NeonCyanDim.copy(alpha = 0.1f),
                    NeonCyanDim.copy(alpha = 0f)
                ),
                startX = lx, endX = rx
            ),
            topLeft = Offset(lx, 0f),
            size    = Size(rx - lx, H)
        )
        // Kenar çizgileri
        if (jitterNorm > 0.01f) {
            val edgeColor = NeonCyan.copy(alpha = 0.4f)
            drawDashedLine(Offset(lx, 0f), Offset(lx, H), edgeColor, 4f, 8f)
            drawDashedLine(Offset(rx, 0f), Offset(rx, H), edgeColor, 4f, 8f)
        }

        // ── Merkez çizgisi ────────────────────────────────────────────────
        val cx = W * 0.5f
        drawLine(
            color       = SuccessGreen.copy(alpha = 0.85f),
            start       = Offset(cx, 0f),
            end         = Offset(cx, H),
            strokeWidth = 1.5f
        )
        // Merkez nokta üst işareti
        drawCircle(SuccessGreen.copy(alpha = 0.9f), 3f, Offset(cx, 8f))

        // ── Sentetik waveform ─────────────────────────────────────────────
        drawSyntheticWaveform(W, H)

        // ── Grain parçacıkları (Rüzgar ve Parabolik Düşüş) ────────────────────────────────────────────
        val timeSec = System.currentTimeMillis() / 1000f
        
        grains.forEach { g ->
            val gx     = g.xFrac * W
            val baseGy = g.yFrac * H
            
            // Dalgalanma fiziği: 
            // Soldan sağa giderken (xFrac) yukarı/aşağı hafif sinüzoidal salınım yapar. Jitter arttıkça dalgalanma artar.
            val windOffset = sin(g.id.toFloat() + gx * 0.02f + timeSec * 2f) * (jitterNorm * 40f + 5f)
            val gy = baseGy + windOffset
            
            val alpha = g.alpha

            // Grain rengi (yeşil → sarı → kırmızı)
            val grainColor = Color.hsv(g.hue, 0.8f, 0.9f).copy(alpha = alpha * 0.9f)
            val glowColor  = Color.hsv(g.hue, 0.6f, 1.0f).copy(alpha = alpha * 0.4f)
            val dotColor   = Color.White.copy(alpha = alpha * 0.9f)

            val gw = 4f
            val gh = g.heightPx * (1f - g.progress * 0.3f)

            // Glow halo
            drawRoundRect(
                color       = glowColor,
                topLeft     = Offset(gx - gw * 2f, gy - gh * 0.8f),
                size        = Size(gw * 4f, gh * 1.6f),
                cornerRadius = CornerRadius(gw * 2f)
            )
            // Ana gövde
            drawRoundRect(
                color       = grainColor,
                topLeft     = Offset(gx - gw / 2f, gy - gh / 2f),
                size        = Size(gw, gh),
                cornerRadius = CornerRadius(gw / 2f)
            )
            // Merkez nokta
            drawCircle(dotColor, 2f, Offset(gx, gy))
        }

        // ── Jitter aralık etiketleri ──────────────────────────────────────
        // (Canvas içinde drawText kullanamıyoruz direkt — bu sadece görsel çizim)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// HISTOGRAM CANVAS (Neon Vumetre)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun HistogramCanvas(
    bins:         List<Float>,
    histMax:      Float,
    jitterNorm:   Float,
    distribution: RandomDistribution,
    modifier:     Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val W   = size.width
        val H   = size.height
        val bw  = W / bins.size

        // Gaussian bell curve overlay (Sinematik Kesik Çizgili Lazer Path)
        if (distribution == RandomDistribution.GAUSSIAN && jitterNorm > 0.01f) {
            val sigma  = jitterNorm * 0.5f / 3f
            
            var lastPoint: Offset? = null
            for (i in 0..100) {
                val xFrac = i / 100f
                val z     = (xFrac - 0.5f) / (sigma + 0.001f)
                val bell  = exp(-0.5f * z * z)
                val x     = xFrac * W
                val y     = H - bell * H * 0.85f
                
                val currentPoint = Offset(x, y)
                if (lastPoint != null) {
                    drawDashedLine(lastPoint, currentPoint, NeonCyan.copy(alpha = 0.6f), 6f, 4f)
                }
                lastPoint = currentPoint
            }
        }

        // Bin çubukları (Neon Parlamalı Bar Grafik)
        bins.forEachIndexed { i, v ->
            val barH    = if (histMax > 0) (v / histMax) * H * 0.9f else 0f
            if (barH > 1f) {
                val xFrac   = (i + 0.5f) / bins.size
                val dist    = abs(xFrac - 0.5f) * 2f
                val hue     = hueForDistance(dist)
                val barColor = Color.hsv(hue, 0.75f, 0.8f).copy(alpha = 0.8f)
                
                // Arka planda glow (parlama)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, barColor.copy(alpha = 0.3f)),
                        startY = H - barH * 1.5f,
                        endY = H
                    ),
                    topLeft = Offset(i * bw + 0.5f, H - barH * 1.5f),
                    size    = Size(bw - 1f, barH * 1.5f)
                )

                // Ana parlak çubuk
                drawRect(
                    color   = barColor,
                    topLeft = Offset(i * bw + 1f, H - barH),
                    size    = Size(bw - 2f, barH)
                )
                
                // Çubuğun en tepesindeki parlak çizgi (peak indicator)
                drawLine(
                    color = Color.White.copy(alpha = 0.9f),
                    start = Offset(i * bw + 1f, H - barH),
                    end = Offset(i * bw + bw - 1f, H - barH),
                    strokeWidth = 2f
                )
            }
        }

        // Merkez çizgisi
        val cx = W * 0.5f
        drawLine(SuccessGreen.copy(alpha = 0.5f), Offset(cx, 0f), Offset(cx, H), 1.5f)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// İSTATİSTİK SATIRI
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun StatRow(spray: Float, distribution: RandomDistribution) {
    val jitterNorm = (spray / 10f).coerceIn(0f, 1f)
    val halfRange  = jitterNorm * 50f
    // Teorik std dev: Uniform = range/√3, Gaussian ≈ range/3
    val stdDev = if (distribution == RandomDistribution.GAUSSIAN)
        halfRange / 3f else halfRange / sqrt(3f)

    val distLabel = stringResource(R.string.jitter_distribution)
    val rangeLabel = stringResource(R.string.jitter_range)
    val stdDevLabel = stringResource(R.string.jitter_std_dev)
    val algoLabel = stringResource(R.string.jitter_algorithm)
    val boxMullerLabel = stringResource(R.string.jitter_box_muller)
    val uniformRngLabel = stringResource(R.string.jitter_uniform_rng)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(
            distLabel to distribution.name,
            rangeLabel to "±${halfRange.toInt()}%",
            stdDevLabel  to "${stdDev.toInt()}%",
            algoLabel    to if (distribution == RandomDistribution.GAUSSIAN) boxMullerLabel else uniformRngLabel
        ).forEach { (label, value) ->
            Surface(
                modifier = Modifier.weight(1f),
                color    = SurfaceDark,
                shape    = RoundedCornerShape(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(label, color = TextSecondary, fontSize = 10.sp, letterSpacing = .5.sp)
                    Text(
                        value,
                        color      = if (label == algoLabel) NeonCyan else TextPrimary,
                        fontSize   = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// YARDIMCI ÇİZİM FONKSİYONLARI
// ─────────────────────────────────────────────────────────────────────────────

private fun DrawScope.drawSyntheticWaveform(W: Float, H: Float) {
    val midY  = H * 0.52f
    val amp   = H * 0.13f
    val path  = Path()
    val steps = W.toInt()

    for (x in 0..steps) {
        val t = x.toFloat() / steps
        val envelope = sin(t * PI.toFloat()).pow(0.3f)
        val y = midY - (
            sin(t * PI.toFloat() * 14f) * amp * 0.55f
          + sin(t * PI.toFloat() * 5f + 1.3f) * amp * 0.3f
          + sin(t * PI.toFloat() * 33f + 0.7f) * amp * 0.1f
          + sin(t * PI.toFloat() * 2.5f) * amp * 0.18f
        ) * envelope
        if (x == 0) path.moveTo(0f, y) else path.lineTo(x.toFloat(), y)
    }
    drawPath(path, NeonCyan.copy(alpha = 0.7f), style = Stroke(width = 1.8f, cap = StrokeCap.Round))

    // Alt yansıma
    val pathMirror = Path()
    for (x in 0..steps) {
        val t = x.toFloat() / steps
        val envelope = sin(t * PI.toFloat()).pow(0.3f)
        val dy = (
            sin(t * PI.toFloat() * 14f) * amp * 0.55f
          + sin(t * PI.toFloat() * 5f + 1.3f) * amp * 0.3f
          + sin(t * PI.toFloat() * 2.5f) * amp * 0.18f
        ) * envelope
        val y = midY + dy * 0.5f
        if (x == 0) pathMirror.moveTo(0f, y) else pathMirror.lineTo(x.toFloat(), y)
    }
    drawPath(pathMirror, NeonCyan.copy(alpha = 0.2f), style = Stroke(1f))
}

private fun DrawScope.drawDashedLine(
    start: Offset, end: Offset, color: Color, dashLen: Float, gapLen: Float
) {
    val dx    = end.x - start.x
    val dy    = end.y - start.y
    val total = sqrt(dx * dx + dy * dy)
    val ux    = dx / total
    val uy    = dy / total
    var dist  = 0f
    var drawing = true
    while (dist < total) {
        val segLen = if (drawing) dashLen else gapLen
        val next   = minOf(dist + segLen, total)
        if (drawing) {
            drawLine(
                color, Offset(start.x + ux * dist, start.y + uy * dist),
                Offset(start.x + ux * next, start.y + uy * next), strokeWidth = 1f
            )
        }
        dist += segLen
        drawing = !drawing
    }
}

// Float.pow extension (kolaylık için)
private fun Float.pow(e: Float) = this.toDouble().pow(e.toDouble()).toFloat()
