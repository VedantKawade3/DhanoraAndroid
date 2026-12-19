package com.vedant.dhanora

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
internal fun Voice(language: String, change: (String) -> Unit, reply: String?, insert: (String) -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf(false) }
    val speaker = remember { TextToSpeech(context.applicationContext) { ready = it == TextToSpeech.SUCCESS } }
    DisposableEffect(speaker) { onDispose { speaker.stop(); speaker.shutdown() } }
    var listener by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var listening by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { listener?.destroy() } }
    val dictate = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (!allowed) status = "Microphone access was denied. Type your question."
        else if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            runCatching {
                listener?.destroy()
                val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                listener = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) { status = "Listening…" }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() { status = "Checking speech…" }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                    override fun onError(error: Int) {
                        listening = false
                        status = "Speech unavailable. Check your offline language pack or type."
                    }
                    override fun onResults(results: Bundle?) {
                        listening = false
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (text.isNullOrBlank()) status = "Try again or type."
                        else { insert(text.take(500)); status = "Check the text before sending." }
                    }
                })
                listening = true
                recognizer.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language + "-IN")
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true))
            }.onFailure { listening = false; status = "No local speech service. Type your question." }
        } else status = "On-device speech requires Android 12 or newer and a speech pack."
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceEvenly) {
        TextButton(onClick = { change(when(language) { "en" -> "hi"; "hi" -> "mr"; else -> "en" }) }) {
            Text(when(language) { "hi" -> "हिन्दी"; "mr" -> "मराठी"; else -> "English" })
        }
        TextButton(onClick = {
            if (listening) {
                listener?.cancel()
                listening = false
                status = ""
            } else if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
                dictate.launch(Manifest.permission.RECORD_AUDIO)
            } else status = "On-device speech unavailable. Type your question."
        }) { Text(if (listening) "Stop" else "Dictate") }
        if (reply != null) TextButton(onClick = {
            val voice = if (ready) speaker.voices?.firstOrNull { !it.isNetworkConnectionRequired && it.locale.language == language } else null
            if (voice == null) status = "Install an offline voice for this language."
            else { status = ""; speaker.voice=voice; speaker.speak(reply, TextToSpeech.QUEUE_FLUSH,null,"answer") }
        }) { Text("Read aloud") }
    }
    if (status.isNotEmpty()) Text(status,modifier = Modifier.padding(horizontal = 14.dp),color = Muted)
}
