
package com.awsmom

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.*
import android.media.audiofx.*
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import kotlin.math.abs

class MainActivity : Activity() {

    private var recorder: AudioRecord? = null
    private var player: AudioTrack? = null
    private var audioThread: Thread? = null

    private var bass: BassBoost? = null
    private var equalizer: Equalizer? = null
    private var reverb: PresetReverb? = null
    private var echo: EnvironmentalReverb? = null
    private var virtualizer: Virtualizer? = null

    @Volatile private var running = false
    @Volatile private var micGain = 1.5f
    @Volatile private var compressorPower = 0f

    @Volatile private var bassPower = 50
    @Volatile private var treblePower = 50
    @Volatile private var reverbPower = 50
    @Volatile private var echoPower = 50
    @Volatile private var virtualPower = 50

    @Volatile private var bassOn = false
    @Volatile private var trebleOn = false
    @Volatile private var reverbOn = false
    @Volatile private var echoOn = false
    @Volatile private var virtualOn = false
    @Volatile private var compressorOn = false
    @Volatile private var noiseOn = false

    private lateinit var status: TextView
    private lateinit var startButton: Button
    private lateinit var gainLabel: TextView

    private val background = Color.rgb(14, 17, 32)
    private val panelColor = Color.rgb(30, 35, 57)
    private val purple = Color.rgb(143, 105, 255)
    private val white = Color.WHITE

    private val prefs by lazy {
        getSharedPreferences("ab_dhaigm_settings", MODE_PRIVATE)
    }

    private var subscribed = false

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun gradient(
        color1: Int,
        color2: Int,
        radius: Int = 20
    ): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(color1, color2)
        ).apply {
            cornerRadius = dp(radius).toFloat()
        }
    }

    private fun makeText(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }
    }

    private fun addSpace(parent: LinearLayout, height: Int) {
        parent.addView(View(this), LinearLayout.LayoutParams(1, dp(height)))
    }

    private fun makeCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = gradient(panelColor, Color.rgb(35, 39, 65))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = background
        window.navigationBarColor = background

        subscribed = prefs.getBoolean("subscribed", false)

        if (subscribed) {
            buildMainUI()
        } else {
            showSubscription()
        }
    }

    // شاشة الاشتراك

    private fun showSubscription() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(25), dp(30), dp(25), dp(30))
            setBackgroundColor(background)
        }

        layout.addView(
            makeText("مكسر أبو ضيغم", 30f, white, true)
        )

        addSpace(layout, 30)

        layout.addView(
            makeText("🔒 التطبيق مقفول", 24f, purple, true)
        )

        addSpace(layout, 15)

        layout.addView(
            makeText(
                "اشترك بقناتنا حتى تتمكن من استخدام التطبيق",
                16f,
                white
            )
        )

        addSpace(layout, 25)

        val join = Button(this).apply {
            text = "✈️ الاشتراك بالقناة"
            setOnClickListener {
                try {
                    startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://t.me/ab_1ew")
                        )
                    )
                } catch (_: Exception) {
                    Toast.makeText(
                        this@MainActivity,
                        "تعذر فتح تيليجرام",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        layout.addView(
            join,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(55)
            )
        )

        addSpace(layout, 15)

        val verify = Button(this).apply {
            text = "تحققت من الاشتراك"
            setOnClickListener {
                subscribed = true
                prefs.edit().putBoolean("subscribed", true).apply()
                buildMainUI()
            }
        }

        layout.addView(
            verify,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(55)
            )
        )

        addSpace(layout, 25)

        layout.addView(
            makeText(
                "قناة أبو ضيغم الرسمية",
                14f,
                Color.LTGRAY
            )
        )

        setContentView(layout)
    }

    // الواجهة الرئيسية

    private fun buildMainUI() {

        val scroll = ScrollView(this).apply {
            setBackgroundColor(background)
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(30), dp(18), dp(30))
        }

        root.addView(
            makeText("مكسر أبو ضيغم", 30f, white, true)
        )

        root.addView(
            makeText("استوديو الصوت المباشر", 15f, purple, true)
        )

        addSpace(root, 25)

        // بطاقة المايكروفون

        val micCard = makeCard()

        micCard.addView(
            makeText("🎙️ المايكروفون", 22f, white, true)
        )

        addSpace(micCard, 12)

        status = makeText("● متوقف", 17f, Color.LTGRAY, true)
        micCard.addView(status)

        addSpace(micCard, 20)

        startButton = Button(this).apply {
            text = "تشغيل المايكروفون"
            textSize = 16f
            setTextColor(white)
            background = gradient(purple, Color.rgb(105, 75, 210))

            setOnClickListener {
                if (running) stopAudio() else checkPermission()
            }
        }

        micCard.addView(
            startButton,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(55)
            )
        )

        root.addView(
            micCard,
            matchParams()
        )

        addSpace(root, 18)

        // قوة المايك

        val gainCard = makeCard()

        gainCard.addView(
            makeText("🎚️ قوة صوت المايك", 19f, white, true)
        )

        gainLabel = makeText("150%", 25f, purple, true)
        gainCard.addView(gainLabel)

        val gainSlider = SeekBar(this).apply {
            max = 250
            progress = 150

            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(
                        seekBar: SeekBar?,
                        progress: Int,
                        fromUser: Boolean
                    ) {
                        micGain = progress / 100f
                        gainLabel.text = "$progress%"
                    }

                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                    override fun onStopTrackingTouch(seekBar: SeekBar?) {}
                }
            )
        }

        gainCard.addView(gainSlider)
        root.addView(gainCard, matchParams())

        addSpace(root, 22)

        root.addView(
            makeText("🎛️ المؤثرات الصوتية", 23f, white, true)
        )

        addSpace(root, 15)

        // Bass Boost

        addEffectCard(
            root,
            "🔊 Bass Boost",
            "تقوية الترددات المنخفضة",
            bassOn,
            bassPower,
            { bassOn = it; updateEffects() },
            { bassPower = it; updateEffects() }
        )

        // Treble

        addEffectCard(
            root,
            "🎵 Treble",
            "رفع الترددات العالية",
            trebleOn,
            treblePower,
            { trebleOn = it; updateEffects() },
            { treblePower = it; updateEffects() }
        )

        // Reverb

        addEffectCard(
            root,
            "🏛️ Reverb",
            "إضافة صدى القاعة",
            reverbOn,
            reverbPower,
            { reverbOn = it; updateEffects() },
            { reverbPower = it; updateEffects() }
        )

        // Echo

        addEffectCard(
            root,
            "🔁 Echo",
            "تأثير صدى متأخر",
            echoOn,
            echoPower,
            { echoOn = it; updateEffects() },
            { echoPower = it; updateEffects() }
        )

        // 3D Audio

        addEffectCard(
            root,
            "🌐 3D Audio",
            "تأثير الصوت المحيطي",
            virtualOn,
            virtualPower,
            { virtualOn = it; updateEffects() },
            { virtualPower = it; updateEffects() }
        )

        // Compressor

        addEffectCard(
            root,
            "🎚️ Compressor",
            "التحكم بارتفاعات الصوت",
            compressorOn,
            compressorPower.toInt(),
            { compressorOn = it },
            { compressorPower = it.toFloat() }
        )

        // Noise Reduction

        val noiseCard = makeCard()

        noiseCard.addView(
            makeText("🧹 Noise Reduction", 19f, white, true)
        )

        addSpace(noiseCard, 8)

        noiseCard.addView(
            makeText(
                "استخدام مصدر صوت مخصص للتعرف على الكلام وتقليل الضوضاء حسب دعم الجهاز",
                13f,
                Color.LTGRAY
            )
        )

        addSpace(noiseCard, 10)

        val noiseSwitch = Switch(this).apply {
            text = "تشغيل تقليل الضوضاء"
            setTextColor(white)
            isChecked = noiseOn

            setOnCheckedChangeListener { _, checked ->
                noiseOn = checked

                Toast.makeText(
                    this@MainActivity,
                    "أوقف المايك ثم شغله لتطبيق تغيير مصدر الصوت",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        noiseCard.addView(noiseSwitch)
        root.addView(noiseCard, matchParams())

        addSpace(root, 20)

        // معلومات المحرك

        val engineCard = makeCard()

        engineCard.addView(
            makeText("⚙️ محرك الصوت", 20f, white, true)
        )

        addSpace(engineCard, 12)

        engineCard.addView(
            makeText(
                "معدل الصوت: 48000 Hz\n" +
                "القناة: Mono\n" +
                "المحرك: AudioRecord / AudioTrack",
                14f,
                Color.LTGRAY
            )
        )

        root.addView(engineCard, matchParams())

        addSpace(root, 20)

        // الحقوق

        val rightsCard = makeCard()

        rightsCard.addView(
            makeText("© 2026 أبو ضيغم", 20f, purple, true)
        )

        addSpace(rightsCard, 8)

        rightsCard.addView(
            makeText("جميع الحقوق محفوظة", 14f, white)
        )

        rightsCard.addView(
            makeText("تصميم وبرمجة: أبو ضيغم", 14f, white)
        )

        root.addView(rightsCard, matchParams())

        addSpace(root, 20)

        root.addView(
            makeText(
                "صنع بحب لعشاق الصوت 🎧",
                13f,
                Color.GRAY
            )
        )

        scroll.addView(root)
        setContentView(scroll)
    }

    private fun matchParams(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    // بطاقة المؤثر

    private fun addEffectCard(
        root: LinearLayout,
        title: String,
        description: String,
        initialOn: Boolean,
        initialPower: Int,
        onToggle: (Boolean) -> Unit,
        onPower: (Int) -> Unit
    ) {
        val card = makeCard()

        card.addView(
            makeText(title, 19f, white, true)
        )

        addSpace(card, 5)

        card.addView(
            makeText(description, 13f, Color.LTGRAY)
        )

        addSpace(card, 10)

        val switch = Switch(this).apply {
            text = "تشغيل المؤثر"
            setTextColor(white)
            isChecked = initialOn

            setOnCheckedChangeListener { _, checked ->
                onToggle(checked)
            }
        }

        card.addView(switch)

        addSpace(card, 8)

        val label = makeText(
            "القوة: $initialPower%",
            15f,
            purple,
            true
        )

        card.addView(label)

        val slider = SeekBar(this).apply {
            max = 100
            progress = initialPower

            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(
                        seekBar: SeekBar?,
                        progress: Int,
                        fromUser: Boolean
                    ) {
                        label.text = "القوة: $progress%"
                        onPower(progress)
                    }

                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                    override fun onStopTrackingTouch(seekBar: SeekBar?) {}
                }
            )
        }

        card.addView(slider)

        addSpace(root, 12)
        root.addView(card, matchParams())
    }

    // صلاحية المايك

    private fun checkPermission() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startAudio()
        } else {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                100
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        )

        if (requestCode == 100 &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            startAudio()
        }
    }

    // تشغيل محرك الصوت

    private fun startAudio() {
        if (running) return

        try {
            val rate = 48000

            val minBuffer = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )

            if (minBuffer <= 0) {
                throw IllegalStateException("حجم الصوت غير مدعوم")
            }

            val bufferSize = maxOf(minBuffer * 2, 4096)

            val source = if (noiseOn) {
                MediaRecorder.AudioSource.VOICE_RECOGNITION
            } else {
                MediaRecorder.AudioSource.MIC
            }

            recorder = AudioRecord(
                source,
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )

            player = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(
                            AudioAttributes.USAGE_MEDIA
                        )
                        .setContentType(
                            AudioAttributes.CONTENT_TYPE_MUSIC
                        )
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(rate)
                        .setEncoding(
                            AudioFormat.ENCODING_PCM_16BIT
                        )
                        .setChannelMask(
                            AudioFormat.CHANNEL_OUT_MONO
                        )
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            if (recorder?.state != AudioRecord.STATE_INITIALIZED ||
                player?.state != AudioTrack.STATE_INITIALIZED
            ) {
                throw IllegalStateException("فشل تهيئة محرك الصوت")
            }

            createEffects(player!!.audioSessionId)

            recorder?.startRecording()
            player?.play()

            running = true

            status.text = "● يعمل الآن"
            status.setTextColor(Color.rgb(80, 220, 160))
            startButton.text = "إيقاف المايكروفون"

            audioThread = Thread {
                val data = ShortArray(bufferSize / 2)

                while (running) {
                    val count = recorder?.read(
                        data, 0, data.size
                    ) ?: -1

                    if (count > 0 && running) {
                        for (i in 0 until count) {
                            val input = data[i] / 32768f
                            var output = input * micGain

                            // Compressor برمجي بسيط

                            if (compressorOn) {
                                val amount = compressorPower / 100f
                                output /= (
                                    1f + abs(output) * amount * 3f
                                )
                            }

                            output = output.coerceIn(-1f, 1f)

                            data[i] = (
                                output * 32767f
                            ).toInt().toShort()
                        }

                        player?.write(data, 0, count)
                    }
                }
            }

            audioThread?.start()

        } catch (e: Exception) {
            stopAudio()

            Toast.makeText(
                this,
                "خطأ بالصوت: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // إنشاء المؤثرات

    private fun createEffects(sessionId: Int) {

        try {
            bass = BassBoost(0, sessionId)
        } catch (_: Exception) {
            bass = null
        }

        try {
            equalizer = Equalizer(0, sessionId)
        } catch (_: Exception) {
            equalizer = null
        }

        try {
            reverb = PresetReverb(0, sessionId)
        } catch (_: Exception) {
            reverb = null
        }

        try {
            echo = EnvironmentalReverb(0, sessionId)
        } catch (_: Exception) {
            echo = null
        }

        try {
            virtualizer = Virtualizer(0, sessionId)
        } catch (_: Exception) {
            virtualizer = null
        }

        updateEffects()
    }

    // تحديث المؤثرات

    private fun updateEffects() {

        try {
            bass?.setStrength(
                (bassPower * 10).toShort()
            )
            bass?.enabled = bassOn
        } catch (_: Exception) {}

        try {
            val eq = equalizer

            if (eq != null) {
                val bands = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange

                for (i in 0 until bands) {
                    val band = i.toShort()
                    val frequency = eq.getCenterFreq(band) / 1000

                    if (frequency >= 3000) {
                        val level = (
                            range[0] +
                            (range[1] - range[0]) *
                            treblePower / 100
                        ).toShort()

                        eq.setBandLevel(band, level)
                    }
                }

                eq.enabled = trebleOn
            }
        } catch (_: Exception) {}

        try {
            reverb?.setPreset(
                when {
                    reverbPower < 25 ->
                        PresetReverb.PRESET_SMALLROOM
                    reverbPower < 50 ->
                        PresetReverb.PRESET_MEDIUMROOM
                    reverbPower < 75 ->
                        PresetReverb.PRESET_LARGEROOM
                    else ->
                        PresetReverb.PRESET_LARGEHALL
                }
            )
            reverb?.enabled = reverbOn
        } catch (_: Exception) {}

        try {
            echo?.reverbDelay = (echoPower * 10).toInt()
            echo?.reverbLevel = (-9000 + echoPower * 90).toShort()
            echo?.enabled = echoOn
        } catch (_: Exception) {}

        try {
            virtualizer?.setStrength(
                (virtualPower * 10).toShort()
            )
            virtualizer?.enabled = virtualOn
        } catch (_: Exception) {}
    }

    // إيقاف الصوت

    private fun stopAudio() {
        running = false

        try { recorder?.stop() } catch (_: Exception) {}

        try { audioThread?.join(700) } catch (_: Exception) {}

        try { player?.pause() } catch (_: Exception) {}
        try { player?.flush() } catch (_: Exception) {}

        try { bass?.release() } catch (_: Exception) {}
        try { equalizer?.release() } catch (_: Exception) {}
        try { reverb?.release() } catch (_: Exception) {}
        try { echo?.release() } catch (_: Exception) {}
        try { virtualizer?.release() } catch (_: Exception) {}

        try { recorder?.release() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}

        bass = null
        equalizer = null
        reverb = null
        echo = null
        virtualizer = null

        recorder = null
        player = null
        audioThread = null

        if (::status.isInitialized) {
            status.text = "● متوقف"
            status.setTextColor(Color.LTGRAY)
            startButton.text = "تشغيل المايكروفون"
        }
    }

    override fun onDestroy() {
        stopAudio()
        super.onDestroy()
    }
}
