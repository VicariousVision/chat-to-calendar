package com.vicariousvision.chattocalendar.data.ocr

import android.content.Context
import androidx.core.net.toUri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.vicariousvision.chattocalendar.domain.parser.MessageCleaner
import com.vicariousvision.chattocalendar.domain.repository.ImageTextReader
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads text from a screenshot with ML Kit Text Recognition (Latin script).
 * The bundled model ships inside the APK, so this works offline and without Play Services.
 * Chat noise (send times, "Today", status bar) is removed before the text reaches the parser.
 */
@Singleton
class MlKitImageTextReader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val io: CoroutineDispatcher,
) : ImageTextReader {

    override suspend fun read(uri: String): String = withContext(io) {
        val image = InputImage.fromFilePath(context, uri.toUri())
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            MessageCleaner.cleanScreenshot(recognizer.process(image).await().text)
        } finally {
            recognizer.close()
        }
    }
}
