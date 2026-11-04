// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.source.portrait

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.tinkernorth.trivia.core.model.Focus
import com.tinkernorth.trivia.core.portrait.MODEL_CHANNELS
import com.tinkernorth.trivia.core.portrait.ModelSides
import com.tinkernorth.trivia.core.portrait.SquareArea
import com.tinkernorth.trivia.core.portrait.applyAlpha
import com.tinkernorth.trivia.core.portrait.cutOutAlphaOf
import com.tinkernorth.trivia.core.portrait.keepOnlyAlpha
import com.tinkernorth.trivia.core.portrait.modelInputOf
import com.tinkernorth.trivia.core.portrait.modelSidesOf
import com.tinkernorth.trivia.core.portrait.passesQualityGate
import com.tinkernorth.trivia.core.portrait.resizedMask
import com.tinkernorth.trivia.core.portrait.solidPixelsIn
import com.tinkernorth.trivia.core.portrait.squareCropAround
import com.tinkernorth.trivia.core.portrait.squarePixelsOf
import com.tinkernorth.trivia.di.IoDispatcher
import com.tinkernorth.trivia.di.SegmentationDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cuts mystery stars out of ordinary photos on the device: LiteRT runs MediaPipe's selfie segmentation
 * model, bundled in the app's assets, over the square around the face (core/portrait/CutOutMath.kt), and
 * the shape it finds is cleaned up and held to the quality gate (MaskMath.kt) before the cut-out and its
 * mask are written. Photos are decoded no larger than 1024 pixels a side. One interpreter, on the CPU,
 * serves a whole preparation on the segmentation thread and is closed when the preparation ends.
 * Whatever the runtime throws (a processor it has no code for, too little memory, a damaged model) fails
 * only that portrait, which then falls back to the placeholder, as does a cut-out that misses the gate.
 */
@Singleton
class LiteRtSegmentationGateway
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:SegmentationDispatcher private val segmentation: CoroutineDispatcher,
        @param:IoDispatcher private val io: CoroutineDispatcher,
    ) : SegmentationGateway {
        private val lock = Any()

        // Guarded by lock: the model while a preparation uses it, and whether it failed to load during
        // this preparation, which then does not try again.
        private var model: SegmentationModel? = null
        private var unavailable = false

        // The interpreter while it runs, so a preparation cancelled meanwhile can stop it from another thread.
        @Volatile
        private var running: Interpreter? = null

        override suspend fun cutOut(
            original: File,
            focus: Focus,
            target: PortraitFiles,
        ): Boolean =
            coroutineScope {
                // Native code never sees a coroutine's cancellation, so a watcher passes it on.
                val watcher =
                    launch(io) {
                        try {
                            awaitCancellation()
                        } finally {
                            running?.setCancelled(true)
                        }
                    }
                try {
                    withContext(segmentation) {
                        ensureActive()
                        val made = runCatching { cutOutNow(original, focus, target) }
                        // A preparation cancelled meanwhile ends here, whatever became of the cut-out.
                        ensureActive()
                        made.getOrElse { failure ->
                            Log.w(TAG, "${target.cutout.name} could not be cut out", failure)
                            target.cutout.delete()
                            target.mask.delete()
                            false
                        }
                    }
                } finally {
                    watcher.cancel()
                }
            }

        override fun release() {
            synchronized(lock) {
                model?.close()
                model = null
                unavailable = false
            }
        }

        // On the segmentation thread. Times each step for the log, where a slow device shows up.
        private fun cutOutNow(
            original: File,
            focus: Focus,
            target: PortraitFiles,
        ): Boolean {
            val startedMs = SystemClock.elapsedRealtime()
            val square = faceSquareOf(original, focus) ?: return false
            val decodedMs = SystemClock.elapsedRealtime()
            val confidence = synchronized(lock) { confidenceOf(square) } ?: return false
            val segmentedMs = SystemClock.elapsedRealtime()
            val pixels = square.pixels
            val shape = cutOutAlphaOf(resizedMask(confidence.values, confidence.side, square.side), square.side, square.picture)
            applyAlpha(pixels, shape.alpha)
            val solid = percentOf(solidPixelsIn(pixels).toDouble() / pixels.size)
            val largestPiece = percentOf(shape.largestPieceShare)
            if (!passesQualityGate(pixels, shape.largestPieceShare)) {
                Log.w(TAG, "${target.cutout.name} misses the quality gate: $solid% solid, largest piece $largestPiece%")
                return false
            }
            val shapedMs = SystemClock.elapsedRealtime()
            if (!writeCutOutAndMask(pixels, square.side, target)) return false
            val doneMs = SystemClock.elapsedRealtime()
            Log.i(
                TAG,
                "${target.cutout.name}: ${square.side} px square cut out in ${doneMs - startedMs} ms (decode " +
                    "${decodedMs - startedMs}, model ${segmentedMs - decodedMs}, shape ${shapedMs - segmentedMs}, " +
                    "write ${doneMs - shapedMs}); $solid% solid, largest piece $largestPiece%",
            )
            return true
        }

        // The square around the face, from the photo decoded no larger than 1024 pixels a side; the whole
        // photo's pixels are let go as soon as the square is copied out.
        private fun faceSquareOf(
            original: File,
            focus: Focus,
        ): FaceSquare? {
            val bitmap = decodePortraitPicture(original, mutable = false, tag = TAG) ?: return null
            val width = bitmap.width
            val height = bitmap.height
            val pixels = IntArray(width * height)
            try {
                bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            } finally {
                bitmap.recycle()
            }
            val crop = squareCropAround(width, height, focus)
            return FaceSquare(squarePixelsOf(pixels, width, height, crop), crop.side, crop.pictureAreaIn(width, height))
        }

        // Under lock: the model's confidence over its output grid that each value shows the person, or
        // null when the model cannot run on this device.
        private fun confidenceOf(square: FaceSquare): Grid? {
            val loaded = model ?: loadModel() ?: return null
            val input = modelInputOf(square.pixels, square.side, loaded.sides.inputSide)
            // Cleared before the interpreter is published, so a cancellation from here on is never undone.
            loaded.interpreter.setCancelled(false)
            running = loaded.interpreter
            val values =
                try {
                    loaded.run(input)
                } finally {
                    running = null
                }
            return Grid(values, loaded.sides.outputSide)
        }

        // Under lock, once per preparation at most.
        private fun loadModel(): SegmentationModel? {
            if (unavailable) return null
            val startedMs = SystemClock.elapsedRealtime()
            val loaded =
                runCatching { SegmentationModel.from(mappedModel()) }
                    .getOrElse { failure ->
                        Log.w(TAG, "on-device segmentation is not available on this device", failure)
                        null
                    }
            if (loaded == null) {
                unavailable = true
            } else {
                Log.i(TAG, "model loaded in ${SystemClock.elapsedRealtime() - startedMs} ms: ${loaded.sides}")
            }
            model = loaded
            return loaded
        }

        // The model mapped straight out of the APK, which works because it is stored uncompressed.
        private fun mappedModel(): MappedByteBuffer =
            context.assets.openFd(MODEL_ASSET).use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).use { stream ->
                    stream.channel.map(FileChannel.MapMode.READ_ONLY, descriptor.startOffset, descriptor.declaredLength)
                }
            }

        // The cut-out from [pixels], then its mask from the same pixels turned black: both, or neither.
        private fun writeCutOutAndMask(
            pixels: IntArray,
            side: Int,
            target: PortraitFiles,
        ): Boolean {
            if (!writeSquare(pixels, side, target.cutout)) return false
            keepOnlyAlpha(pixels)
            if (writeSquare(pixels, side, target.mask)) return true
            target.cutout.delete()
            return false
        }

        private fun writeSquare(
            pixels: IntArray,
            side: Int,
            target: File,
        ): Boolean {
            val bitmap = Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
            try {
                return writePortraitPng(bitmap, target, TAG)
            } finally {
                bitmap.recycle()
            }
        }
    }

// A photo's square around the face: its pixels row by row, its side, and the part of it on the photo.
private class FaceSquare(
    val pixels: IntArray,
    val side: Int,
    val picture: SquareArea,
)

// A square grid of values, row by row.
private class Grid(
    val values: FloatArray,
    val side: Int,
)

// The interpreter and the buffers it reads its input from and writes its output to, made once per
// preparation. Not thread-safe: the gateway uses it under its lock.
private class SegmentationModel(
    val interpreter: Interpreter,
    val sides: ModelSides,
) {
    private val input = directBuffer(sides.inputSide * sides.inputSide * MODEL_CHANNELS)
    private val output = directBuffer(sides.outputSide * sides.outputSide)

    // The model's output grid for [values], its input grid.
    fun run(values: FloatArray): FloatArray {
        input.rewind()
        input.asFloatBuffer().put(values)
        output.rewind()
        interpreter.run(input, output)
        val confidence = FloatArray(sides.outputSide * sides.outputSide)
        output.rewind()
        output.asFloatBuffer().get(confidence)
        return confidence
    }

    fun close() {
        runCatching { interpreter.close() }.onFailure { Log.w(TAG, "the interpreter did not close cleanly", it) }
    }

    companion object {
        // The model in [buffer] on an interpreter of its own, or null, with the interpreter closed again,
        // when its input and output are not the square picture in and confidence out that this code uses.
        fun from(buffer: ByteBuffer): SegmentationModel? {
            val options = Interpreter.Options().setNumThreads(THREADS).setCancellable(true)
            val interpreter = Interpreter(buffer, options)
            val sides = sidesOf(interpreter)
            if (sides == null) {
                Log.w(TAG, "the bundled model is not the selfie segmentation model this code expects")
                interpreter.close()
                return null
            }
            return SegmentationModel(interpreter, sides)
        }

        private fun sidesOf(interpreter: Interpreter): ModelSides? {
            if (interpreter.inputTensorCount != 1 || interpreter.outputTensorCount != 1) return null
            val input = interpreter.getInputTensor(0)
            val output = interpreter.getOutputTensor(0)
            if (input.dataType() != DataType.FLOAT32 || output.dataType() != DataType.FLOAT32) return null
            return modelSidesOf(input.shape(), output.shape())
        }

        private fun directBuffer(floats: Int): ByteBuffer =
            ByteBuffer
                .allocateDirect(floats * Float.SIZE_BYTES)
                .order(ByteOrder.nativeOrder())
    }
}

private fun percentOf(share: Double): Int = (share * PERCENT).toInt()

private const val TAG = "LiteRtSegmentation"

/** Where the selfie segmentation model lives in the app's assets. */
internal const val MODEL_ASSET = "models/selfie_segmenter.tflite"

// Two threads keep a cut-out quick on a TV's few cores without starving the music and the screen.
private const val THREADS = 2
private const val PERCENT = 100
