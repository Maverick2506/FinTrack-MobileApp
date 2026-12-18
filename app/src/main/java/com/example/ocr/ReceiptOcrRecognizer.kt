package com.example.ocr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * On-device ML Kit Text Recognition wrapper tailored for multi-column thermal receipts.
 * Reconstructs horizontal rows from bounding boxes so left-aligned labels ("TOTAL")
 * stay paired with right-aligned dollar values ("$24.99").
 */
class ReceiptOcrRecognizer {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognizeFromBitmap(bitmap: Bitmap, rotationDegrees: Int = 0): Result<String> {
        val image = InputImage.fromBitmap(bitmap, rotationDegrees)
        return runRecognition(image)
    }

    suspend fun recognizeFromUri(context: Context, uri: Uri): Result<String> {
        val image = runCatching { InputImage.fromFilePath(context, uri) }
            .getOrElse { return Result.failure(it) }
        return runRecognition(image)
    }

    fun close() {
        runCatching { recognizer.close() }
    }

    private suspend fun runRecognition(image: InputImage): Result<String> =
        suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    if (continuation.isActive) {
                        continuation.resume(Result.success(reconstructReceiptRows(visionText)))
                    }
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) {
                        continuation.resume(Result.failure(error))
                    }
                }
        }

    /**
     * Groups ML Kit Text.Line segments that share roughly the same vertical row (Y center)
     * and orders them left-to-right, preserving natural receipt row structure.
     */
    private fun reconstructReceiptRows(visionText: Text): String {
        val allLines = visionText.textBlocks.flatMap { it.lines }
        if (allLines.isEmpty()) return visionText.text

        val withBoxes = allLines.mapNotNull { line ->
            val box = line.boundingBox ?: return@mapNotNull null
            Triple(line.text.trim(), box, box.centerY())
        }.filter { it.first.isNotEmpty() }

        if (withBoxes.isEmpty()) return visionText.text

        val sortedByY = withBoxes.sortedBy { it.third }
        val rows = mutableListOf<MutableList<Triple<String, android.graphics.Rect, Int>>>()

        for (item in sortedByY) {
            val height = item.second.height().coerceAtLeast(12)
            val tolerance = (height * 0.65f).toInt().coerceAtLeast(10)
            val matchingRow = rows.lastOrNull { row ->
                val rowCenterY = row.map { it.third }.average()
                abs(item.third - rowCenterY) <= tolerance
            }
            if (matchingRow != null) {
                matchingRow.add(item)
            } else {
                rows.add(mutableListOf(item))
            }
        }

        return rows.joinToString("\n") { row ->
            row.sortedBy { it.second.left }
                .joinToString("  ") { it.first }
        }
    }
}
