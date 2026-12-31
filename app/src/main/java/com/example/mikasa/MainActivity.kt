package com.example.mikasa

import android.Manifest
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.telephony.SmsManager
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var recognizer: SpeechRecognizer
    private lateinit var tts: TextToSpeech
    private lateinit var statusText: TextView
    private var isAwake = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        statusText = TextView(this).apply {
            text = "Mikasa is ready\nSay: Hello Mikasa"
            textSize = 22f
            setPadding(50, 100, 50, 50)
        }
        setContentView(statusText)
        tts = TextToSpeech(this, this)
        ActivityCompat.requestPermissions(this, arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.SEND_SMS
        ), 1)
        startListening()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts.language = Locale.US
    }

    private fun startListening() {
        if (::recognizer.isInitialized) recognizer.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(
                    SpeechRecognizer.RESULTS_RECOGNITION
                )?.firstOrNull()?.lowercase() ?: ""
                statusText.text = "You said:\n$text"
                if (!isAwake) {
                    if (text.contains("mikasa") || text.contains("me casa") ||
                        text.contains("my casa")) {
                        isAwake = true
                        speak("Yes, I am listening")
                    }
                } else {
                    handleCommand(text)
                    isAwake = false
                }
                startListening()
            }
            override fun onError(error: Int) { startListening() }
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(r: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(e: Int, p: Bundle?) {}
        })
        recognizer.startListening(intent)
    }

    private fun clean(cmd: String, vararg words: String): String {
        var result = cmd
        words.forEach { result = result.replace(it, "") }
        return result.trim()
    }

    private fun handleCommand(cmd: String) {
        when {
            cmd.contains("call") -> {
                val name = clean(cmd, "call", "please", "to")
                callContact(name)
            }
            cmd.startsWith("message") || cmd.startsWith("text") ||
            cmd.startsWith("sms") -> {
                val parts = cmd.split(" ", limit = 3)
                if (parts.size == 3) sendSms(parts[1], parts[2])
                else speak("Please say the name and the message")
            }
            cmd.contains("play") || cmd.contains("youtube") -> {
                val query = clean(cmd, "play", "on youtube", "youtube", "please")
                openUrl("https://www.youtube.com/results?search_query=" +
                    Uri.encode(query))
                speak("Playing $query on YouTube")
            }
            cmd.contains("tiktok") && cmd.contains("search") -> {
                val q = clean(cmd, "search", "on tiktok", "tiktok")
                openUrl("https://www.tiktok.com/search?q=" + Uri.encode(q))
                speak("Searching $q on TikTok")
            }
            cmd.contains("open") -> {
                val app = clean(cmd, "open", "please")
                openApp(app)
            }
            cmd.contains("torch on") || cmd.contains("flashlight on") -> torch(true)
            cmd.contains("torch off") || cmd.contains("flashlight off") -> torch(false)
            cmd.contains("camera") || cmd.contains("take a photo") -> {
                startActivity(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
                speak("Opening camera")
            }
            cmd.contains("settings") -> {
                startActivity(Intent(Settings.ACTION_SETTINGS))
                speak("Opening settings")
            }
            cmd.contains("alarm") -> {
                val hour = cmd.filter { it.isDigit() }.toIntOrNull() ?: 7
                startActivity(Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, 0)
                })
                speak("Alarm set for $hour")
            }
            cmd.contains("time") -> speak("The time is " +
                SimpleDateFormat("h:mm a", Locale.US).format(Date()))
            cmd.contains("date") || cmd.contains("what day") -> speak("Today is " +
                SimpleDateFormat("EEEE, d MMMM yyyy", Locale.US).format(Date()))
            cmd.contains("weather") -> {
                openUrl("https://www.google.com/search?q=weather+today")
                speak("Here is today's weather")
            }
            cmd.startsWith("search") -> {
                val q = clean(cmd, "search", "for")
                openUrl("https://www.google.com/search?q=" + Uri.encode(q))
                speak("Searching for $q")
            }
            cmd.contains("hello") || cmd.contains("hi") ->
                speak("Hello, how are you?")
            cmd.contains("your name") -> speak("My name is Mikasa")
            cmd.contains("how are you") -> speak("I am fine, thank you")
            cmd.contains("joke") ->
                speak("Why did the phone go to school? To improve its contacts")
            cmd.contains("thank") -> speak("You are welcome")
            cmd.contains("who made you") -> speak("You made me")
            else -> {
                openUrl("https://www.google.com/search?q=" + Uri.encode(cmd))
                speak("I am searching that on Google")
            }
        }
    }

    private fun findNumber(name: String): String? {
        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME),
            null, null, null
        )
        cursor?.use {
            while (it.moveToNext()) {
                if (it.getString(1).lowercase().contains(name.lowercase()))
                    return it.getString(0)
            }
        }
        return null
    }

    private fun callContact(name: String) {
        val number = findNumber(name)
        if (number != null) {
            speak("Calling $name")
            startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")))
        } else speak("$name was not found in contacts")
    }

    private fun sendSms(name: String, msg: String) {
        val number = findNumber(name)
        if (number != null) {
            SmsManager.getDefault().sendTextMessage(number, null, msg, null, null)
            speak("Message sent to $name")
        } else speak("$name was not found in contacts")
    }

    private fun openApp(appName: String) {
        val packages = mapOf(
            "youtube" to "com.google.android.youtube",
            "tiktok" to "com.zhiliaoapp.musically",
            "instagram" to "com.instagram.android",
            "facebook" to "com.facebook.katana",
            "chrome" to "com.android.chrome",
            "gallery" to "com.google.android.apps.photos",
            "photos" to "com.google.android.apps.photos",
            "maps" to "com.google.android.apps.maps",
            "gmail" to "com.google.android.gm",
            "whatsapp" to "com.whatsapp"
        )
        val pkg = packages.entries.firstOrNull { appName.contains(it.key) }?.value
        val launch = pkg?.let { packageManager.getLaunchIntentForPackage(it) }
        if (launch != null) {
            speak("Opening $appName")
            startActivity(launch)
        } else speak("$appName was not found on this phone")
    }

    private fun torch(on: Boolean) {
        val manager = getSystemService(CAMERA_SERVICE) as CameraManager
        manager.setTorchMode(manager.cameraIdList[0], on)
        speak(if (on) "Torch on" else "Torch off")
    }

    private fun openUrl(url: String) =
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    private fun speak(text: String) =
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
}
