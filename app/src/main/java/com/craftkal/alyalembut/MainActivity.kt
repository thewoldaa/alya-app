package com.craftkal.alyalembut

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import java.util.Locale

private val Ink = Color(0xFF40365C)
private val Muted = Color(0xFF8A7FA3)
private val Plum = Color(0xFF7D5FB2)
private val PlumDeep = Color(0xFF5E4396)
private val Rose = Color(0xFFE8A2B8)
private val Peach = Color(0xFFFFD9C0)
private val Cream = Color(0xFFFFF8F2)
private val Lilac = Color(0xFFF1E9FA)
private val Line = Color(0xFFE9DEF5)

class MainActivity : ComponentActivity() {
    private lateinit var store: Store
    private var mode by mutableStateOf(Mode.ASSISTANT)
    private val chat = mutableStateListOf<Msg>()
    private var busy by mutableStateOf(false)
    private var listening by mutableStateOf(false) // wake "Hey Alya" (khusus Asisten)
    private var dictating by mutableStateOf(false) // mic sekali tekan
    private var visible = false
    private var mic: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private val ui = Handler(Looper.getMainLooper())
    private val wake = Regex("\\b(hai|hay|hey|hei|halo|hi)[ ,]+al(ya|ia)\\b", RegexOption.IGNORE_CASE)
    private val wakeLead = Regex("^\\s*(hai|hay|hey|hei|halo|hi)[ ,]+al(ya|ia)\\b[,\\s]*", RegexOption.IGNORE_CASE)
    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) startWake() }
    private val askMicDictate = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) startDictate() }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        store = Store(getSharedPreferences("alya_lembut_v21", MODE_PRIVATE))
        tts = TextToSpeech(this) {
            if (it == TextToSpeech.SUCCESS) tts?.language = Locale("id", "ID")
        }
        switch(runCatching { Mode.valueOf(store["mode", Mode.ASSISTANT.name]) }.getOrDefault(Mode.ASSISTANT))
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Plum, secondary = Rose, background = Cream,
                    surface = Color.White, onSurface = Ink, onPrimary = Color.White,
                ),
            ) { Screen() }
        }
    }

    override fun onStart() { super.onStart(); visible = true; if (mode == Mode.ASSISTANT && listening) listenWake() }
    override fun onStop() { visible = false; stopWake(); stopDictate(); super.onStop() }
    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }

    private fun switch(m: Mode) {
        if (m != Mode.ASSISTANT) stopWake()
        mode = m
        store["mode"] = m.name
        chat.clear()
        chat.addAll(store.load(m))
    }

    private fun speakOn() = store["voice", "1"] == "1"

    private fun send(raw: String, fromVoice: Boolean = false) {
        var text = raw.trim()
        if (text.isEmpty() || busy) return
        // "Hey Alya, ..." -> buang kata panggilnya, sisanya jadi pertanyaan.
        val stripped = wakeLead.replace(text, "").trim()
        if (stripped.isEmpty() && wakeLead.containsMatchIn(text)) text = ""
        else if (stripped.isNotEmpty()) text = stripped
        val m = mode
        fun done(answer: String, keep: Boolean) {
            if (keep) store.save(m, store.load(m) + Msg(false, answer))
            busy = false
            if (mode == m) chat.add(Msg(false, answer))
            if (fromVoice || speakOn()) tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "alya-lembut")
        }
        if (text.isEmpty()) { // sapaan saja: dijawab langsung, tanpa jaringan
            chat.add(Msg(true, raw.trim()))
            store.save(m, store.load(m) + Msg(true, raw.trim()))
            return done(m.hello, true)
        }
        val history = store.load(m) + Msg(true, text)
        store.save(m, history)
        chat.add(Msg(true, text))
        busy = true
        Thread {
            val r = runCatching { Llm.reply(store, m, history) }
            val a = r.getOrNull()
            ui.post {
                done(
                    a?.text ?: "Aku belum bisa tersambung sebentar. ${r.exceptionOrNull()?.message.orEmpty()}",
                    a != null,
                )
            }
        }.start()
    }

    // --- "Hey Alya": hanya aktif di mode Asisten, hanya saat app terbuka (batasan SpeechRecognizer) ---
    private fun startWake() {
        if (mode != Mode.ASSISTANT) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            return askMic.launch(Manifest.permission.RECORD_AUDIO)
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        listening = true
        ui.removeCallbacksAndMessages("mic")
        listenWake()
    }

    private fun stopWake() {
        if (!listening) return
        listening = false
        ui.removeCallbacksAndMessages("mic")
        mic?.destroy(); mic = null
    }

    private fun againWake() {
        ui.removeCallbacksAndMessages("mic")
        ui.postAtTime({ listenWake() }, "mic", SystemClock.uptimeMillis() + 700)
    }

    private fun recognizerIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")

    private fun listenWake() {
        if (!listening || !visible || mode != Mode.ASSISTANT) return
        if (busy || dictating || tts?.isSpeaking == true) return againWake()
        mic?.destroy()
        mic = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(r: Bundle) {
                    val said = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (wake.containsMatchIn(said)) send(said, fromVoice = true)
                    againWake()
                }
                override fun onError(e: Int) {
                    if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                        || e == SpeechRecognizer.ERROR_CLIENT) stopWake() else againWake()
                }
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(p: Bundle?) {}
                override fun onEvent(t: Int, p: Bundle?) {}
            })
            startListening(recognizerIntent())
        }
    }

    // --- Mic sekali tekan: bicara, langsung terkirim (semua mode) ---
    private fun startDictate() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            return askMicDictate.launch(Manifest.permission.RECORD_AUDIO)
        if (!SpeechRecognizer.isRecognitionAvailable(this) || busy) return
        stopWake()
        dictating = true
        mic?.destroy()
        mic = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(r: Bundle) {
                    dictating = false
                    val said = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (said.isNotBlank()) send(said, fromVoice = true)
                }
                override fun onError(e: Int) { dictating = false }
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(p: Bundle?) {
                    val said = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!said.isNullOrBlank() && wakeLead.containsMatchIn(said)) dictating = true
                }
                override fun onEvent(t: Int, p: Bundle?) {}
            })
            startListening(recognizerIntent())
        }
    }

    private fun stopDictate() { dictating = false; if (!listening) { mic?.destroy(); mic = null } }

    private fun greetingWord(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 4..10 -> "Selamat pagi"; in 11..14 -> "Selamat siang"
        in 15..18 -> "Selamat sore"; else -> "Selamat malam"
    }

    /** Wajah Alya: orb gradasi yang bernapas, pipi merona, senyum kecil. */
    @Composable
    private fun Orb(size: Dp, active: Boolean) {
        val pulse by rememberInfiniteTransition(label = "orb").animateFloat(
            0.94f, 1f, infiniteRepeatable(tween(if (active) 700 else 2600), RepeatMode.Reverse), label = "pulse",
        )
        Canvas(Modifier.size(size)) {
            val r = this.size.minDimension / 2f
            val c = center
            drawCircle(Rose.copy(alpha = .20f), r * 1.05f * pulse, c)
            drawCircle(Plum.copy(alpha = .12f), r * 0.92f * pulse, c)
            drawCircle(Brush.linearGradient(listOf(Peach, Rose, Plum), c - Offset(r, r), c + Offset(r, r)), r * .72f * pulse, c)
            // pipi
            drawCircle(Color(0xFFFF8FA3).copy(alpha = .55f), r * .13f, c + Offset(-r * .34f, r * .18f))
            drawCircle(Color(0xFFFF8FA3).copy(alpha = .55f), r * .13f, c + Offset(r * .34f, r * .18f))
            // mata
            drawCircle(Ink, r * .07f, c + Offset(-r * .24f, -r * .05f))
            drawCircle(Ink, r * .07f, c + Offset(r * .24f, -r * .05f))
            // senyum
            val smile = Path().apply {
                moveTo(c.x - r * .26f, c.y + r * .14f)
                quadraticTo(c.x, c.y + r * .42f, c.x + r * .26f, c.y + r * .14f)
            }
            drawPath(smile, Ink.copy(alpha = .8f), style = Stroke(width = r * .09f, cap = StrokeCap.Round))
        }
    }

    @Composable
    private fun TypingDots() {
        val tr = rememberInfiniteTransition(label = "dots")
        Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(3) { i ->
                val a by tr.animateFloat(
                    0.25f, 1f,
                    infiniteRepeatable(tween(600, delayMillis = i * 180), RepeatMode.Reverse), label = "dot$i",
                )
                Box(Modifier.size(8.dp).clip(CircleShape).background(Plum.copy(alpha = a)))
            }
        }
    }

    @Composable
    private fun Screen() {
        var input by remember { mutableStateOf("") }
        var settings by remember { mutableStateOf(false) }
        var name by remember { mutableStateOf(store["name"]) }
        val scroll = rememberLazyListState()
        LaunchedEffect(chat.size, busy) { if (chat.isNotEmpty()) scroll.animateScrollToItem(chat.size) }
        val status = when {
            busy -> "lagi mikir…"
            dictating -> "aku dengerin kamu…"
            listening -> "bilang “Hey Alya” aja"
            else -> "di sini, kapan pun kamu butuh"
        }

        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Cream, Color(0xFFFBF1F7), Lilac)))
                .safeDrawingPadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            // Kepala: orb + sapaan waktu
            Surface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = Color.White.copy(alpha = .72f),
                tonalElevation = 2.dp, shadowElevation = 3.dp,
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Orb(58.dp, busy || listening || dictating)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(
                            greetingWord() + if (name.isNotBlank()) ", $name" else "",
                            color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        )
                        Text(status, color = Muted, fontSize = 13.sp)
                    }
                    if (mode == Mode.ASSISTANT) {
                        Box(
                            Modifier.clip(CircleShape)
                                .background(if (listening) Plum else Lilac)
                                .clickable { if (listening) stopWake() else startWake() }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                if (listening) "Hey Alya: ON" else "Hey Alya",
                                color = if (listening) Color.White else PlumDeep,
                                fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(Lilac)
                            .clickable { settings = true },
                        contentAlignment = Alignment.Center,
                    ) { Text("Atur", color = PlumDeep, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                }
            }

            Spacer(Modifier.height(12.dp))
            // Pemilih mode
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = .8f))
                    .border(1.dp, Line, RoundedCornerShape(24.dp)).padding(4.dp),
            ) {
                Mode.entries.forEach { m ->
                    val selected = m == mode
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                            .background(if (selected) Brush.linearGradient(listOf(Plum, Rose)) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                            .clickable { switch(m) }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            m.title, color = if (selected) Color.White else Ink,
                            fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center, maxLines = 1,
                        )
                    }
                }
            }
            Text(mode.tagline, Modifier.padding(start = 6.dp, top = 8.dp), color = Muted, fontSize = 12.sp)

            // Chat
            LazyColumn(
                Modifier.weight(1f).padding(top = 10.dp),
                state = scroll, verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Column {
                        Bubble(Msg(false, mode.hello))
                        if (chat.isEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            Text(mode.emptyTitle, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(start = 4.dp))
                            Spacer(Modifier.height(10.dp))
                            mode.suggestions.forEach { s ->
                                Box(
                                    Modifier.padding(bottom = 8.dp).clip(RoundedCornerShape(20.dp))
                                        .background(Color.White.copy(alpha = .85f))
                                        .border(1.dp, Line, RoundedCornerShape(20.dp))
                                        .clickable { send(s) }.padding(horizontal = 16.dp, vertical = 11.dp),
                                ) { Text(s, color = PlumDeep, fontSize = 14.sp) }
                            }
                            Text(
                                "Semua chat tersimpan hanya di HP ini, per mode.",
                                color = Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                            )
                        }
                    }
                }
                items(chat) { Bubble(it) }
                if (busy) item { TypingBubble() }
            }

            // Input
            Surface(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                shape = RoundedCornerShape(30.dp), color = Color.White,
                shadowElevation = 6.dp, tonalElevation = 2.dp,
            ) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.Bottom) {
                    TextField(
                        input, { input = it }, Modifier.weight(1f), maxLines = 4,
                        placeholder = { Text("Tulis ke Alya…", color = Muted, fontSize = 15.sp) },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        ),
                    )
                    TextButton({ if (dictating) stopDictate() else startDictate() }) {
                        Text(if (dictating) "Berhenti" else "Suara", color = PlumDeep, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    val canSend = !busy && input.isNotBlank()
                    Box(
                        Modifier.size(48.dp).clip(CircleShape)
                            .background(if (canSend) Brush.linearGradient(listOf(Plum, Rose)) else Brush.linearGradient(listOf(Muted.copy(alpha = .35f), Muted.copy(alpha = .35f))))
                            .clickable(enabled = canSend) { send(input); input = "" },
                        contentAlignment = Alignment.Center,
                    ) { Text("↑", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                }
            }
            Text(
                when {
                    listening -> "Lagi mendengarkan “Hey Alya”… hanya saat app terbuka."
                    mode == Mode.ASSISTANT -> "Tip: nyalakan “Hey Alya”, lalu bilang “Hey Alya, …”."
                    mode == Mode.GIRLFRIEND -> "Aku di sini. Cerita apa pun boleh, pelan-pelan aja."
                    else -> "Tanya yang sulit pun boleh — kita bedah bareng."
                },
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center,
            )
        }
        if (settings) Settings(onClose = { settings = false; name = store["name"] })
    }

    @Composable
    private fun Bubble(m: Msg) {
        Box(Modifier.fillMaxWidth(), if (m.me) Alignment.CenterEnd else Alignment.CenterStart) {
            if (!m.me) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Orb(30.dp, false)
                    Spacer(Modifier.width(7.dp))
                    BubbleShape(m, Modifier.widthIn(max = 290.dp))
                }
            } else {
                BubbleShape(m, Modifier.widthIn(max = 300.dp))
            }
        }
    }

    @Composable
    private fun BubbleShape(m: Msg, mod: Modifier) {
        val shape = RoundedCornerShape(22.dp, 22.dp, if (m.me) 7.dp else 22.dp, if (m.me) 22.dp else 7.dp)
        Surface(
            mod.clip(shape)
                .then(if (m.me) Modifier else Modifier.border(1.dp, Line, shape)),
            shape = shape,
            color = if (m.me) Color.Transparent else Color.White,
            shadowElevation = if (m.me) 3.dp else 1.dp,
        ) {
            Box(Modifier.background(if (m.me) Brush.linearGradient(listOf(Plum, PlumDeep)) else Brush.linearGradient(listOf(Color.White, Color.White)))) {
                SelectionContainer {
                    Text(
                        m.text, Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        color = if (m.me) Color.White else Ink, fontSize = 15.sp, lineHeight = 22.sp,
                    )
                }
            }
        }
    }

    @Composable
    private fun TypingBubble() {
        Row(verticalAlignment = Alignment.Bottom) {
            Orb(30.dp, true)
            Spacer(Modifier.width(7.dp))
            Surface(
                shape = RoundedCornerShape(22.dp, 22.dp, 22.dp, 7.dp),
                color = Color.White, shadowElevation = 1.dp,
                modifier = Modifier.border(1.dp, Line, RoundedCornerShape(22.dp, 22.dp, 22.dp, 7.dp)),
            ) { Box(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) { TypingDots() } }
        }
    }

    @Composable
    private fun Settings(onClose: () -> Unit) {
        var backend by remember { mutableStateOf(store["backend", "free"]) }
        var voice by remember { mutableStateOf(speakOn()) }
        val fields = remember {
            mutableStateMapOf(
                "name" to store["name"], "key" to store["key"], "url" to store["url", Llm.ZEN],
                "server" to store["server"], "pass" to store["pass"],
                "model" to store["model", Llm.FREE_MODELS[0]],
            )
        }
        @Composable
        fun field(k: String, label: String, secret: Boolean = false) = OutlinedTextField(
            fields[k].orEmpty(), { fields[k] = it.trim() }, Modifier.fillMaxWidth().padding(bottom = 10.dp),
            label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(16.dp),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        )
        AlertDialog(
            onDismissRequest = onClose,
            shape = RoundedCornerShape(28.dp), containerColor = Cream,
            title = { Text("Atur Alya", color = Ink, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    field("name", "Nama kamu (opsional)")
                    Text("Sambungan otak Alya", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        FilterChip(backend == "free", { backend = "free" }, { Text("Tanpa key (Gratis)") })
                        Spacer(Modifier.width(8.dp))
                        FilterChip(backend == "zen", { backend = "zen" }, { Text("Key gratis") })
                        Spacer(Modifier.width(8.dp))
                        FilterChip(backend == "server", { backend = "server" }, { Text("Server PC-ku") })
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        when (backend) {
                            "zen" -> "Pakai API key gratis dari opencode.ai/auth. Paling stabil untuk model berbayar/gratis dari Zen."
                            "server" -> "Paling stabil tanpa key di HP: jalankan OpenCode di PC satu WiFi (lihat README), isi alamatnya di sini."
                            else -> "Tanpa key: Alya mencoba model gratis OpenCode secara bergantian. Kuota gratis bisa habis sewaktu-waktu — kalau itu terjadi, Alya tetap menjawab lembut dari mode offline di HP."
                        },
                        color = Muted, fontSize = 13.sp, lineHeight = 19.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    when (backend) {
                        "zen" -> { field("key", "API key", true); field("url", "Base URL") }
                        "server" -> { field("server", "http://192.168.x.x:4096"); field("pass", "Password server", true) }
                        else -> Text("Tidak perlu mengisi apa pun. Langsung pakai.", color = Muted, fontSize = 13.sp)
                    }
                    field("model", "Model")
                    if (backend != "server") {
                        Text("Model gratis:", color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Llm.FREE_MODELS.chunked(2).forEach { row ->
                            Row(Modifier.padding(bottom = 8.dp)) {
                                row.forEach { fm ->
                                    FilterChip(fields["model"] == fm, { fields["model"] = fm }, { Text(fm, fontSize = 11.sp) })
                                    Spacer(Modifier.width(8.dp))
                                }
                            }
                            Spacer(Modifier.height(0.dp))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Suara Alya", Modifier.weight(1f), color = Ink, fontSize = 14.sp)
                        Switch(voice, { voice = it })
                    }
                    Text("Kalau aktif, balasan dibacakan (bahasa Indonesia).", color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    TextButton({ store.save(mode, emptyList()); chat.clear(); onClose() }) {
                        Text("Hapus chat mode ini", color = Color(0xFFB3261E))
                    }
                }
            },
            confirmButton = {
                Button(
                    {
                        fields.forEach { (k, v) -> store[k] = v }
                        store["backend"] = backend
                        store["voice"] = if (voice) "1" else "0"
                        onClose()
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Plum),
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClose) { Text("Batal", color = PlumDeep) } },
        )
    }
}
