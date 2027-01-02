package com.cashbalancer.app.scanner

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Stage 1 multi-page overlap deduplicator + Stage 2 RANSAC/Theil-Sen baseline deskew
 * and horizontal non-overlap scanline clustering (ported from `stage1_preprocess.py`
 * and `stage2_ocr_layout.py`).
 */
object ReceiptScanlineLayout {

    data class SkewEstimate(
        val medianAngleRad: Double,
        val interceptRad: Double,
        val slopeRadPerY: Double,
    )

    data class ClusteredScanlines(
        val rows: List<ScanlineRow>,
        val skewAngleDeg: Double,
    )

    data class StitchedScanlines(
        val rows: List<ScanlineRow>,
        val report: StitchReport,
    )

    private data class BaselineSample(
        val yNorm: Double,
        val angleRad: Double,
    )

    private data class ProjectedToken(
        val yCorr: Double,
        val xCorr: Double,
        val token: OcrWordToken,
    )

    fun estimateLocalBaselineSkew(
        tokens: List<OcrWordToken>,
        imgWidth: Int,
        imgHeight: Int,
    ): SkewEstimate {
        val w = imgWidth.coerceAtLeast(1).toDouble()
        val h = imgHeight.coerceAtLeast(1).toDouble()
        val samples = mutableListOf<BaselineSample>()

        for (tok in tokens) {
            if (tok.polygon.size != 4) continue
            val p0 = tok.polygon[0]
            val p1 = tok.polygon[1]
            val p3 = tok.polygon[3]
            val dxPx = (p1.x - p0.x) * w
            val dyPx = (p1.y - p0.y) * h
            val hPx = hypot((p3.x - p0.x) * w, (p3.y - p0.y) * h)
            val wPx = hypot(dxPx, dyPx)
            if (wPx < max(24.0, 1.8 * hPx) || dxPx <= 0.0) continue
            val angle = atan2(dyPx, dxPx)
            if (abs(radToDeg(angle)) <= 12.0) {
                val cyNorm = tok.bbox.y + 0.5 * tok.bbox.height
                samples.add(BaselineSample(yNorm = cyNorm, angleRad = angle))
            }
        }

        if (samples.isEmpty()) return SkewEstimate(0.0, 0.0, 0.0)

        val angles = samples.map { it.angleRad }
        val inlierThresh = degToRad(0.8)
        var bestInliers = emptyList<Double>()
        for (candidate in angles) {
            val inliers = angles.filter { abs(it - candidate) <= inlierThresh }
            if (inliers.size > bestInliers.size) {
                bestInliers = inliers
            }
        }
        val medianAngle = median(if (bestInliers.isNotEmpty()) bestInliers else angles)

        val ySpan = samples.maxOf { it.yNorm } - samples.minOf { it.yNorm }
        if (samples.size >= 6 && ySpan >= 0.25) {
            val pairSlopes = mutableListOf<Double>()
            for (i in samples.indices) {
                val (yi, ai) = samples[i]
                for (j in i + 1 until samples.size) {
                    val (yj, aj) = samples[j]
                    val dy = yj - yi
                    if (abs(dy) >= 0.12) {
                        val s = (aj - ai) / dy
                        if (abs(s) <= degToRad(20.0)) {
                            pairSlopes.add(s)
                        }
                    }
                }
            }
            if (pairSlopes.isNotEmpty()) {
                val slope = median(pairSlopes)
                val intercept = median(samples.map { sample -> sample.angleRad - slope * sample.yNorm })
                val linRes = median(samples.map { sample -> abs(sample.angleRad - (intercept + slope * sample.yNorm)) })
                val constRes = median(samples.map { sample -> abs(sample.angleRad - medianAngle) })
                if (linRes < constRes * 0.85 && abs(slope) >= degToRad(1.5)) {
                    return SkewEstimate(medianAngle, intercept, slope)
                }
            }
        }

        return SkewEstimate(medianAngle, medianAngle, 0.0)
    }

    fun clusterTokensIntoScanlines(
        tokens: List<OcrWordToken>,
        pageIndex: Int,
        imgWidth: Int,
        imgHeight: Int,
        config: ReceiptPipelineConfig,
    ): ClusteredScanlines {
        if (tokens.isEmpty()) return ClusteredScanlines(rows = emptyList(), skewAngleDeg = 0.0)

        val w = imgWidth.coerceAtLeast(1).toDouble()
        val h = imgHeight.coerceAtLeast(1).toDouble()
        val skew = if (config.enableRansacDeskew) {
            estimateLocalBaselineSkew(tokens, imgWidth, imgHeight)
        } else {
            SkewEstimate(0.0, 0.0, 0.0)
        }

        val projected = tokens.map { tok ->
            val cxPx = (tok.bbox.x + 0.5 * tok.bbox.width) * w
            val cyPx = (tok.bbox.y + 0.5 * tok.bbox.height) * h
            val cyNorm = cyPx / h
            val localTheta = skew.interceptRad + skew.slopeRadPerY * cyNorm
            val cosT = cos(localTheta)
            val sinT = sin(localTheta)
            val yCorr = (cyPx * cosT - cxPx * sinT) / h
            val xCorr = (cxPx * cosT + cyPx * sinT) / w
            ProjectedToken(yCorr = yCorr, xCorr = xCorr, token = tok)
        }.sortedBy { it.yCorr }

        val medianH = median(tokens.map { it.bbox.height })
        val clusters = mutableListOf<MutableList<ProjectedToken>>()

        for (pt in projected) {
            var bestClusterIdx: Int? = null
            var bestDy = Double.POSITIVE_INFINITY

            for (idx in clusters.indices) {
                val cluster = clusters[idx]
                // Tokens on the same physical scanline must NOT stack vertically at the same X
                if (cluster.any { horizontalOverlapRatio(pt.token.bbox, it.token.bbox) > 0.35 }) {
                    continue
                }
                val clusterY = cluster.map { it.yCorr }.average()
                val clusterH = cluster.map { it.token.bbox.height }.average()
                val maxDy = 0.55 * min(max(pt.token.bbox.height, 0.5 * medianH), max(clusterH, 0.5 * medianH))
                val dy = abs(pt.yCorr - clusterY)
                if (dy <= maxDy && dy < bestDy) {
                    bestDy = dy
                    bestClusterIdx = idx
                }
            }

            if (bestClusterIdx != null) {
                clusters[bestClusterIdx].add(pt)
            } else {
                clusters.add(mutableListOf(pt))
            }
        }

        clusters.sortBy { c -> c.map { it.yCorr }.average() }

        val rows = clusters.mapIndexed { idx, cluster ->
            val ordered = cluster.sortedBy { it.xCorr }
            val orderedTokens = ordered.map { it.token }

            val rawBuilder = StringBuilder()
            var prevRight: Double? = null
            for (tok in orderedTokens) {
                if (prevRight != null) {
                    val gap = tok.bbox.x - prevRight
                    rawBuilder.append(if (gap > 0.08) "   " else " ")
                }
                rawBuilder.append(tok.text)
                prevRight = tok.bbox.x + tok.bbox.width
            }
            val rawText = rawBuilder.toString().trim()

            val x0 = orderedTokens.minOf { it.bbox.x }
            val y0 = orderedTokens.minOf { it.bbox.y }
            val x1 = orderedTokens.maxOf { it.bbox.x + it.bbox.width }
            val y1 = orderedTokens.maxOf { it.bbox.y + it.bbox.height }
            val unionBbox = BoundingRegion(
                pageIndex = pageIndex,
                x = x0,
                y = y0,
                width = max(1e-4, x1 - x0),
                height = max(1e-4, y1 - y0),
            )
            val meanConf = orderedTokens.map { it.confidence }.average()
            val meanYCorr = ordered.map { it.yCorr }.average()
            val rightmostTok = orderedTokens.last()

            val lineNum = idx + 1
            ScanlineRow(
                lineId = formatLineId(lineNum),
                lineNumber = lineNum,
                pageIndex = pageIndex,
                rawText = rawText,
                ySkewCorrected = roundTo(meanYCorr, 5),
                xMin = roundTo(x0, 4),
                xMax = roundTo(x1, 4),
                confidence = roundTo(meanConf, 4),
                priceConfidence = roundTo(rightmostTok.confidence, 4),
                bbox = unionBbox,
            )
        }

        return ClusteredScanlines(rows = rows, skewAngleDeg = roundTo(radToDeg(skew.medianAngleRad), 3))
    }

    /**
     * Multi-page overlap deduplicator (FM-7): compares the last `K = 12` rows of page `p`
     * against the first `K = 12` rows of page `p+1` and drops the longest contiguous match.
     */
    fun stitchMultipageScanlines(
        perPageRows: List<List<ScanlineRow>>,
        enableStitch: Boolean = true,
    ): StitchedScanlines {
        if (perPageRows.isEmpty()) {
            return StitchedScanlines(rows = emptyList(), report = StitchReport(pagesProcessed = 0))
        }

        if (perPageRows.size == 1 || !enableStitch) {
            val merged = perPageRows.flatten()
            merged.forEachIndexed { idx, row ->
                row.lineNumber = idx + 1
                row.lineId = formatLineId(idx + 1)
            }
            return StitchedScanlines(rows = merged, report = StitchReport(pagesProcessed = perPageRows.size))
        }

        val stitched = perPageRows.first().toMutableList()
        val droppedTexts = mutableListOf<String>()
        val windowK = 12

        for (pageRows in perPageRows.drop(1)) {
            val tail = if (stitched.size > windowK) stitched.takeLast(windowK) else stitched.toList()
            val head = if (pageRows.size > windowK) pageRows.take(windowK) else pageRows
            var bestDropEnd = 0
            var bestLen = 0

            for (j in 0 until min(3, head.size)) {
                for (i in tail.indices) {
                    var matchLen = 0
                    while (i + matchLen < tail.size && j + matchLen < head.size) {
                        if (rowsMatch(tail[i + matchLen], head[j + matchLen])) {
                            matchLen++
                        } else {
                            break
                        }
                    }
                    if (matchLen >= 2 && matchLen > bestLen) {
                        bestLen = matchLen
                        bestDropEnd = j + matchLen
                    } else if (
                        matchLen == 1 &&
                        bestLen == 0 &&
                        head[j].amountCents != null &&
                        rowSlug(head[j].rawText).length >= 6
                    ) {
                        bestLen = 1
                        bestDropEnd = j + 1
                    }
                }
            }

            if (bestDropEnd > 0) {
                for (dropped in pageRows.take(bestDropEnd)) {
                    droppedTexts.add("[P${dropped.pageIndex + 1}] ${dropped.rawText}")
                }
                stitched.addAll(pageRows.drop(bestDropEnd))
            } else {
                stitched.addAll(pageRows)
            }
        }

        stitched.forEachIndexed { idx, row ->
            row.lineNumber = idx + 1
            row.lineId = formatLineId(idx + 1)
        }

        return StitchedScanlines(
            rows = stitched,
            report = StitchReport(
                pagesProcessed = perPageRows.size,
                duplicatesRemoved = droppedTexts.size,
                droppedLineTexts = droppedTexts,
            ),
        )
    }

    fun formatLineId(num: Int): String = "L" + num.toString().padStart(2, '0')

    private val TRAILING_PRICE_STRIP_REGEX =
        Regex("""[-($]*\d{1,5}[.,]\d{2}\)?[-A-Za-z*]*\s*$""")
    private val NON_ALNUM_REGEX = Regex("[^A-Z0-9]+")

    private fun rowSlug(text: String): String {
        val cleaned = TRAILING_PRICE_STRIP_REGEX.replace(text.uppercase(), "")
        return NON_ALNUM_REGEX.replace(cleaned, "")
    }

    private fun rowsMatch(a: ScanlineRow, b: ScanlineRow): Boolean {
        if (a.amountCents != null && b.amountCents != null) {
            if (a.amountCents != b.amountCents) return false
        } else if ((a.amountCents == null) != (b.amountCents == null)) {
            return false
        }
        val slugA = rowSlug(a.rawText)
        val slugB = rowSlug(b.rawText)
        if (slugA.isEmpty() || slugB.isEmpty()) return false
        if (slugA == slugB) return true
        return stringSimilarityRatio(slugA, slugB) >= 0.80
    }

    /**
     * Normalized edit similarity (`1 - editDistance / maxLen`, fallback for Python's `SequenceMatcher`).
     */
    private fun stringSimilarityRatio(a: String, b: String): Double {
        if (a == b) return 1.0
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = levenshteinDistance(a, b)
        return 1.0 - (dist.toDouble() / maxLen.toDouble())
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        var prev = IntArray(n + 1) { it }
        var cur = IntArray(n + 1)
        for (i in 1..m) {
            cur[0] = i
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[n]
    }

    private fun horizontalOverlapRatio(a: BoundingRegion, b: BoundingRegion): Double {
        val overlap = min(a.x + a.width, b.x + b.width) - max(a.x, b.x)
        if (overlap <= 0.0) return 0.0
        val minW = min(a.width, b.width)
        return overlap / max(minW, 1e-6)
    }

    private fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    private fun degToRad(deg: Double): Double = deg * PI / 180.0
    private fun radToDeg(rad: Double): Double = rad * 180.0 / PI

    private fun roundTo(value: Double, decimals: Int): Double {
        var factor = 1.0
        repeat(decimals) { factor *= 10.0 }
        return kotlin.math.round(value * factor) / factor
    }
}
