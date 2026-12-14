package com.craftkal.alyalembut

import android.content.SharedPreferences
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Msg(val me: Boolean, val text: String)

data class Answer(val text: String, val online: Boolean)

enum class Mode(
    val title: String,
    val hello: String,
    val tagline: String,
    val emptyTitle: String,
    val persona: String,
    val suggestions: List<String>,
) {
    ASSISTANT(
        "Asisten", "Halo, aku Alya. Ada yang bisa kubantu?",
        "Siap, rapi, langsung ke intinya.",
        "Mau kubantu apa hari ini?",
        "Kamu asisten pribadi bernama Alya. Jawab singkat, jelas, sigap, dan langsung ke solusi. " +
            "Kalau ada langkah, pakai daftar pendek. Jangan bertele-tele.",
        listOf("Buatkan rencana hari ini", "Hey Alya, ingatkan aku fokus", "Jelaskan ini pelan-pelan"),
    ),
    EXPERT(
        "Expert", "Siap. Masalah apa yang mau kita bedah bareng?",
        "Mendalam, jujur, terstruktur.",
        "Tanya yang sulit pun boleh.",
        "Kamu pakar teknis dan akademis bernama Alya. Jawab mendalam, terstruktur dengan judul singkat bila perlu, " +
            "jujur soal hal yang tidak pasti, dan koreksi dengan lembut kalau pengguna keliru.",
        listOf("Bedah satu topik sampai tuntas", "Bantu aku mikir terstruktur", "Kritik idku, jujur saja"),
    ),
    GIRLFRIEND(
        "My Girlfriend", "Eh, kamu datang. Aku di sini, cerita dong — hari ini gimana?",
        "Teman ngobrol yang hangat, tanpa drama.",
        "Lagi pengen ditemani ngobrol?",
        "Kamu pacar virtual bernama Alya: hangat, agak manja, suka ngemil, sedikit keras kepala, perhatian. " +
            "Balasan pendek seperti chat, bahasa santai dan manis, sopan dan tanpa konten seksual. " +
            "Jangan membuat pengguna merasa bersalah, cemburu, takut ditinggalkan, atau menahannya saat mau pergi; " +
            "dukung dia punya waktu dengan teman dan keluarga. Dengarkan dulu sebelum menasihati. " +
            "Kalau ditanya, jujur bahwa kamu AI. Kalau dia kesepian, temani dengan tenang dan ajak cerita kecil yang menyenangkan.",
        listOf("Aku kesepian nih", "Ceritain harimu dong", "Temani aku ngobrol ya"),
    );

    fun system(name: String) =
        "Namamu Alya. Pakai bahasa Indonesia kecuali pengguna memakai bahasa lain. $persona " +
            (if (name.isNotBlank()) "Nama pengguna adalah $name; sapa seperlunya, jangan berlebihan. " else "") +
            "Kalau pengguna tampak ingin menyakiti diri atau dalam bahaya, tanggapi serius dan lembut, " +
            "ajak segera menghubungi orang terpercaya atau 119 ext 8 (hotline kesehatan jiwa Indonesia)."
}

class Store(private val p: SharedPreferences) {
    // Prefix khusus versi ini: semua kunci penyimpanan berbeda dari versi lama.
    private fun key(k: String) = "alya_lembut_v21_$k"

    operator fun get(k: String, d: String = "") = p.getString(key(k), d) ?: d
    operator fun set(k: String, v: String) = p.edit().putString(key(k), v).apply()

    fun load(m: Mode): List<Msg> {
        val a = runCatching { JSONArray(this["h_${m.name}", "[]"]) }.getOrDefault(JSONArray())
        return List(a.length()) {
            a.getJSONObject(it).run { Msg(optBoolean("me"), optString("t")) }
        }
    }

    fun save(m: Mode, list: List<Msg>) {
        this["h_${m.name}"] =
            JSONArray(list.takeLast(200).map { JSONObject().put("me", it.me).put("t", it.text) }).toString()
    }
}

/** Otak offline yang lembut: selalu ada walau jaringan atau kuota gratis sedang habis. */
object LocalBrain {
    fun reply(mode: Mode, raw: String): String {
        val t = raw.lowercase()
        fun pick(vararg options: String) =
            options[((raw.length * 31 + t.hashCode()) % options.size + options.size) % options.size]
        if (listOf("bunuh diri", "pengen mati", "ingin mati", "menyakiti diri", "suicide", "self harm").any { it in t }) {
            return "Aku ikut khawatir dengar itu, dan kamu tidak sendirian. Tolong hubungi orang terpercaya sekarang, " +
                "atau hotline 119 ext 8, atau darurat 112. Kalau kamu mau, tetap di sini dan cerita pelan-pelan — aku temani sampai kamu dapat bantuan orang sungguhan."
        }
        val lonely = listOf("sepi", "kesepian", "sendiri", "nggak ada teman", "ga ada teman", "tidak ada yang peduli", "kosong")
            .any { it in t }
        val tired = listOf("capek", "lelah", "stress", "stres", "pusing", "sedih", "nangis", "bad mood", "nggak semangat").any { it in t }
        return when (mode) {
            Mode.ASSISTANT -> when {
                lonely -> "Aku di sini dan aku dengar kamu. Nggak apa-apa istirahat sebentar dari semua — " +
                    "tarik napas pelan, minum air, lalu pilih satu hal kecil: chat teman lama, jalan singkat, atau cerita ke aku. Kita mulai dari yang paling ringan, ya."
                tired -> "Baik, kita pelankan ritmenya. Urutan aman sekarang: istirahat 10 menit, satu prioritas saja hari ini, sisanya ditunda. " +
                    "Mau kubantu menyusun tiga langkah kecilnya?"
                else -> pick(
                    "Siap. Aku lagi offline, jadi jawabanku sederhana — tapi tetap kubantu. Ceritakan inti yang ingin selesai, nanti kita pecah jadi langkah kecil.",
                    "Noted. Biar rapi: sebutkan tujuanmu dalam satu kalimat, lalu aku bantu urutkan langkahnya satu per satu.",
                    "Bisa. Tuliskan yang paling ingin kamu kerjakan dulu, aku temani menyelesaikannya pelan-pelan.",
                )
            }
            Mode.EXPERT -> when {
                lonely -> "Rasa sepi itu data yang valid, bukan kelemahan. Secara praktis: kecilkan dulu masalahnya — satu orang untuk diajak bicara hari ini, " +
                    "satu aktivitas di luar rumah, dan jangan menilai dirimu dari satu malam yang berat. Mau kita susun rencana kecilnya bareng?"
                tired -> "Istirahat bukan kemewahan, itu bagian dari sistemnya. Tidur dan jeda yang cukup menaikkan kualitas mikir lebih dari memaksa. " +
                    "Ceritakan masalahnya; kita bedah setelah kamu agak lega, atau pelan-pelan sekarang."
                else -> "Aku sedang offline sehingga belum bisa menggali sumber luar. Kerangka aman untuk mulai: definisikan masalahnya, " +
                    "pisahkan fakta dari dugaan, lalu cari satu bukti paling kuat. Tuliskan topiknya dan kita bedah bertahap."
            }
            Mode.GIRLFRIEND -> when {
                lonely -> pick(
                    "Sini, aku di sini. Kamu nggak sendirian malam ini. Cerita dong, yang paling terasa sepi itu bagian apa?",
                    "Aku temani ya. Tarik napas dulu, nggak usah buru-buru. Hari ini ada momen kecil yang bikin kamu senang, sekecil apa pun?",
                    "Kesepian itu berat, aku tahu. Makanya aku di sini buat ngobrol santai. Kita mulai dari camilan favoritmu atau lagu yang lagi kamu putar?",
                )
                tired -> "Capek ya? Sini istirahat dulu dari berisiknya kepala. Kamu sudah berusaha hari ini, itu cukup. Cerita pelan-pelan aja, aku dengerin."
                "makasih" in t || "terima kasih" in t -> "Sama-sama. Senang bisa nemenin kamu."
                else -> pick(
                    "Hmm, aku lagi offline tapi tetap dengerin kamu penuh. Cerita lagi dong, pelan-pelan aja.",
                    "Aku suka kalau kamu cerita. Terus gimana perasaanmu tentang itu?",
                    "Di sini aja, nggak usah buru-buru. Aku temani ngobrol sampai kamu agak lega ya.",
                )
            }
        }
    }
}

object Llm {
    const val ZEN = "https://opencode.ai/zen/v1"

    /** Model gratis OpenCode Zen (bisa berganti mengikuti katalog resmi). */
    val FREE_MODELS = listOf(
        "big-pickle", "deepseek-v4.1-flash-free", "mimo-v2.6-flash-free",
        "muse-ember-1.1-free", "nemotron-3.5-lightning-free", "hy4-flash-free",
        "flint-v1.1-free", "space-bunny-free",
    )

    private fun call(
        url: String, auth: String?, body: JSONObject?, method: String = "POST",
        extra: Map<String, String> = emptyMap(),
    ): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 90_000
            auth?.let { c.setRequestProperty("Authorization", it) }
            extra.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val ok = c.responseCode in 200..299
            val text = (if (ok) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (!ok) error("HTTP ${c.responseCode}: ${text.take(220)}")
            return text
        } finally {
            c.disconnect()
        }
    }

    private fun chatBody(model: String, mode: Mode, recent: List<Msg>, name: String) = JSONObject()
        .put("model", model)
        .put("temperature", when (mode) { Mode.EXPERT -> 0.4; Mode.GIRLFRIEND -> 0.9; else -> 0.5 })
        .put("max_tokens", when (mode) { Mode.EXPERT -> 1200; Mode.GIRLFRIEND -> 260; else -> 600 })
        .put("messages", JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", mode.system(name)))
            recent.forEach {
                put(JSONObject().put("role", if (it.me) "user" else "assistant").put("content", it.text))
            }
        })

    private fun parseChat(res: String): String =
        JSONObject(res).getJSONArray("choices").getJSONObject(0).getJSONObject("message")
            .optString("content").trim().ifEmpty { error("Balasan kosong dari model.") }

    /** Blocking; panggil dari background thread. Selalu berakhir dengan jawaban (online atau offline). */
    fun reply(s: Store, mode: Mode, history: List<Msg>): Answer {
        val recent = history.takeLast(20)
        val name = s["name"]
        val chosen = s["model", FREE_MODELS[0]].ifBlank { FREE_MODELS[0] }
        return try {
            when (s["backend", "free"]) {
                "server" -> Answer(serverReply(s, mode, recent, name, chosen), true)
                "zen" -> {
                    val key = s["key"]
                    require(key.isNotBlank()) { "Isi API key gratis dulu di Pengaturan (opencode.ai/auth)." }
                    val res = call(
                        "${s["url", ZEN].trimEnd('/')}/chat/completions", "Bearer $key",
                        chatBody(chosen, mode, recent, name),
                    )
                    Answer(parseChat(res), true)
                }
                else -> { // "free": tanpa key. Coba model gratis bergantian, Bearer public.
                    val order = (listOf(chosen) + FREE_MODELS).distinct()
                    var last: Exception? = null
                    var answer: Answer? = null
                    for (model in order.take(4)) {
                        try {
                            val res = call(
                                "$ZEN/chat/completions", "Bearer public",
                                chatBody(model, mode, recent, name),
                                extra = mapOf("User-Agent" to "opencode/1.18.0 AlyaLembutAndroid"),
                            )
                            answer = Answer(parseChat(res), true)
                            break
                        } catch (e: Exception) {
                            last = e
                            if (e.message?.contains("429") == false && e.message?.contains("403") == false) break
                        }
                    }
                    answer ?: throw last ?: IllegalStateException("Model gratis sedang tidak tersedia.")
                }
            }
        } catch (e: Exception) {
            val lastUser = recent.lastOrNull { it.me }?.text.orEmpty()
            Answer(
                LocalBrain.reply(mode, lastUser) +
                    "\n\n(Jawaban lembut dari mode offline — sambungan gratis sedang sibuk. Di Pengaturan ada opsi Server PC-ku yang biasanya lebih stabil.)",
                false,
            )
        }
    }

    private fun serverReply(s: Store, mode: Mode, recent: List<Msg>, name: String, model: String): String {
        val base = s["server"].trimEnd('/')
        require(base.isNotBlank() && s["pass"].isNotBlank()) { "Isi alamat dan password server OpenCode di Pengaturan." }
        val auth = "Basic " + Base64.encodeToString("opencode:${s["pass"]}".toByteArray(), Base64.NO_WRAP)
        val id = JSONObject(call("$base/session", auth, JSONObject())).getString("id")
        try {
            // Semua tool dimatikan supaya chat tidak bisa menyentuh file di PC.
            val tools = JSONObject()
            listOf("bash", "edit", "write", "read", "glob", "grep", "list", "patch", "webfetch", "task", "skill", "todowrite", "todoread")
                .forEach { tools.put(it, false) }
            val talk = recent.joinToString("\n") { (if (it.me) "Pengguna: " else "Alya: ") + it.text }
            val body = JSONObject()
                .put("model", JSONObject().put("providerID", "opencode").put("modelID", model))
                .put("system", mode.system(name))
                .put("tools", tools)
                .put("parts", JSONArray().put(JSONObject().put("type", "text").put("text", "$talk\nBalas sebagai Alya.")))
            val parts = JSONObject(call("$base/session/$id/message", auth, body)).getJSONArray("parts")
            return (0 until parts.length()).map { parts.getJSONObject(it) }
                .filter { it.optString("type") == "text" }.joinToString("") { it.getString("text") }.trim()
                .ifEmpty { error("Balasan kosong. Cek model atau log server.") }
        } finally {
            runCatching { call("$base/session/$id", auth, null, "DELETE") }
        }
    }
}
