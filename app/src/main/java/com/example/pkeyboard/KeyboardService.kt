package com.example.pkeyboard

import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView

class KeyboardService : InputMethodService() {

    private lateinit var store: WordStore
    private lateinit var prefs: SharedPreferences
    private var root: LinearLayout? = null
    private var popup: PopupWindow? = null
    private val handler = Handler(Looper.getMainLooper())

    private var themeIdx = 0
    private var lang = "fa"          // fa | en
    private var page = "abc"         // abc | num | sym
    private var shift = 0            // فقط انگلیسی: 0 خاموش، 1 یک‌بار، 2 قفل
    private var lastShiftAt = 0L
    private var pickingTheme = false
    private var suggestOn = true
    private var learning = true
    private var suggestions: List<String> = emptyList()

    // تنظیمات
    private var showDigits = true
    private var haptic = true
    private var prefSuggest = true
    private var prefLearn = true
    private var letterSp = 26f
    private var keyH = 50

    private val theme: KbTheme get() = Themes.all[themeIdx]

    private val backspaceRepeat = object : Runnable {
        override fun run() {
            doBackspace()
            handler.postDelayed(this, 55)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    // ---------------------------------------------------------------- lifecycle

    override fun onCreate() {
        super.onCreate()
        store = WordStore(this)
        prefs = getSharedPreferences("kb", MODE_PRIVATE)
        loadPrefs()
        VoiceBridge.listener = {
            handler.postDelayed({ applyPendingVoice() }, 700)
        }
    }

    override fun onDestroy() {
        VoiceBridge.listener = null
        store.close()
        super.onDestroy()
    }

    private fun loadPrefs() {
        themeIdx = prefs.getInt("theme", 0).coerceIn(0, Themes.all.size - 1)
        lang = prefs.getString("lang", "fa") ?: "fa"
        showDigits = prefs.getBoolean("digits_row", true)
        haptic = prefs.getBoolean("haptic", true)
        prefSuggest = prefs.getBoolean("suggest", true)
        prefLearn = prefs.getBoolean("learn", true)
        when (prefs.getInt("size", 1)) {
            0 -> { letterSp = 22f; keyH = 46 }
            1 -> { letterSp = 26f; keyH = 50 }
            else -> { letterSp = 30f; keyH = 54 }
        }
    }

    override fun onCreateInputView(): View {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.VERTICAL
        r.layoutDirection = View.LAYOUT_DIRECTION_LTR
        root = r
        render()
        return r
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        loadPrefs()

        val type = info?.inputType ?: 0
        val cls = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION

        val isPassword =
            (cls == InputType.TYPE_CLASS_TEXT && (
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)) ||
                (cls == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)

        val isAddress =
            cls == InputType.TYPE_CLASS_TEXT && (
                variation == InputType.TYPE_TEXT_VARIATION_URI ||
                    variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)

        // در فیلد رمز، ایمیل و آدرس نه پیشنهاد می‌دیم نه یاد می‌گیریم
        val blocked = isPassword || isAddress
        suggestOn = prefSuggest && !blocked
        learning = prefLearn && !blocked

        page = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE) "num" else "abc"
        shift = 0
        pickingTheme = false
        render()
        refreshSuggestions()
        handler.postDelayed({ applyPendingVoice() }, 250)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        popup?.dismiss()
        handler.removeCallbacks(backspaceRepeat)
        super.onFinishInputView(finishingInput)
    }

    // ---------------------------------------------------------------- rendering

    private fun render() {
        val r = root ?: return
        popup?.dismiss()
        val t = theme
        r.removeAllViews()
        r.setBackgroundColor(t.bg)
        r.setPadding(dp(4), dp(6), dp(4), dp(8))
        if (page != "num") r.addView(buildBar(t))
        if (page == "abc" && showDigits) r.addView(digitsRow(t))
        when (page) {
            "abc" -> buildLetters(r, t)
            "num" -> buildNumpad(r, t)
            else -> buildSym(r, t)
        }
    }

    private fun rebuildBar() {
        val r = root ?: return
        if (r.childCount == 0 || r.getChildAt(0).tag != "bar") return
        r.removeViewAt(0)
        r.addView(buildBar(theme), 0)
    }

    private fun rounded(c: Int, radius: Int = dp(6)): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(c)
        g.cornerRadius = radius.toFloat()
        return g
    }

    private fun blend(a: Int, b: Int, f: Float): Int {
        val i = 1f - f
        return Color.rgb(
            (Color.red(a) * i + Color.red(b) * f).toInt(),
            (Color.green(a) * i + Color.green(b) * f).toInt(),
            (Color.blue(a) * i + Color.blue(b) * f).toInt()
        )
    }

    private fun keyBg(c: Int): StateListDrawable {
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_pressed), rounded(blend(c, theme.accent, 0.35f)))
        s.addState(intArrayOf(), rounded(c))
        return s
    }

    private fun newRow(): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.layoutDirection = View.LAYOUT_DIRECTION_LTR
        r.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        return r
    }

    private fun spacer(): View {
        val v = View(this)
        v.layoutParams = LinearLayout.LayoutParams(0, 1, 0.5f)
        return v
    }

    private fun key(
        label: String,
        weight: Float,
        bg: Int,
        fg: Int,
        size: Float,
        h: Int = keyH,
        desc: String? = null
    ): TextView {
        val tv = TextView(this)
        tv.text = label
        tv.gravity = Gravity.CENTER
        tv.textSize = size
        tv.maxLines = if (label.contains('\n')) 2 else 1
        tv.setTextColor(fg)
        tv.background = keyBg(bg)
        tv.isClickable = true
        if (desc != null) tv.contentDescription = desc
        val lp = LinearLayout.LayoutParams(0, dp(h), weight)
        lp.setMargins(dp(2), dp(3), dp(2), dp(3))
        tv.layoutParams = lp
        return tv
    }

    private fun buzz(v: View) {
        if (haptic) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    private fun tap(tv: TextView, action: () -> Unit) {
        tv.setOnClickListener {
            buzz(it)
            action()
        }
    }

    // ---- نوار بالا: تنظیمات، تم، پیشنهادها

    private fun barButton(glyph: String, desc: String, t: KbTheme, action: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = glyph
        tv.textSize = 19f
        tv.gravity = Gravity.CENTER
        tv.setTextColor(t.muted)
        tv.contentDescription = desc
        tv.layoutParams = LinearLayout.LayoutParams(dp(38), ViewGroup.LayoutParams.MATCH_PARENT)
        tv.setOnClickListener { action() }
        return tv
    }

    private fun buildBar(t: KbTheme): View {
        val bar = LinearLayout(this)
        bar.tag = "bar"
        bar.orientation = LinearLayout.HORIZONTAL
        bar.layoutDirection = View.LAYOUT_DIRECTION_LTR
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40))

        bar.addView(barButton("⚙", "تنظیمات", t) { openSettings() })
        bar.addView(barButton("◐", "تغییر تم", t) {
            pickingTheme = !pickingTheme
            rebuildBar()
        })

        if (pickingTheme) {
            Themes.all.forEachIndexed { i, th ->
                val c = TextView(this)
                c.text = th.name
                c.gravity = Gravity.CENTER
                c.textSize = 13f
                c.maxLines = 1
                c.setTextColor(t.text)
                val g = rounded(if (i == themeIdx) t.key else Color.TRANSPARENT)
                g.setStroke(dp(1), if (i == themeIdx) t.accent else t.fn)
                c.background = g
                val lp = LinearLayout.LayoutParams(0, dp(34), 1f)
                lp.setMargins(dp(2), 0, dp(2), 0)
                c.layoutParams = lp
                c.setOnClickListener {
                    themeIdx = i
                    prefs.edit().putInt("theme", i).apply()
                    pickingTheme = false
                    render()
                }
                bar.addView(c)
            }
        } else {
            val list = (suggestions + listOf("", "", "")).take(3)
            val ordered = if (lang == "fa") list.reversed() else list
            ordered.forEach { w ->
                bar.addView(sugView(w, w.isNotEmpty() && w == list[0], t))
            }
        }
        return bar
    }

    private fun sugView(w: String, main: Boolean, t: KbTheme): TextView {
        val tv = TextView(this)
        tv.text = w
        tv.gravity = Gravity.CENTER
        tv.textSize = 16f
        tv.maxLines = 1
        tv.ellipsize = TextUtils.TruncateAt.END
        tv.setTextColor(if (main) t.accent else t.text)
        if (main) tv.typeface = Typeface.DEFAULT_BOLD
        tv.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        if (w.isNotEmpty()) tv.setOnClickListener { pickSuggestion(w) }
        return tv
    }

    // ---- ردیف عدد (همیشه انگلیسی)

    private fun digitsRow(t: KbTheme): View {
        val row = newRow()
        Layouts.digits.forEach { d ->
            val k = key(d.toString(), 1f, t.fn, t.text, 16f, 36)
            tap(k) { typeChar(d.toString()) }
            row.addView(k)
        }
        return row
    }

    // ---- صفحه‌ی اول: حروف

    private fun buildLetters(r: LinearLayout, t: KbTheme) {
        val rows = if (lang == "fa") Layouts.faRows else Layouts.enRows
        r.addView(letterRow(rows[0], t, false))
        r.addView(letterRow(rows[1], t, lang != "fa"))

        val row3 = newRow()
        if (lang == "fa") {
            val z = key("نیم\u200c\nفاصله", 1.4f, t.fn, t.muted, 10f, desc = "نیم‌فاصله")
            tap(z) { typeChar("\u200c") }
            row3.addView(z)
        } else {
            val shBg = when (shift) {
                2 -> t.accent
                1 -> blend(t.fn, t.accent, 0.5f)
                else -> t.fn
            }
            val sh = key("⇧", 1.4f, shBg, if (shift == 2) t.bg else t.muted, 18f, desc = "شیفت")
            tap(sh) { onShift() }
            row3.addView(sh)
        }
        rows[2].forEach { row3.addView(letterKey(it, t)) }
        row3.addView(backspaceKey(t))
        r.addView(row3)

        // ردیف پایین: اعداد، زبان، میکروفون، ویرگول، فاصله، نقطه، علامت سؤال، ارسال
        val b = newRow()
        val k123 = key("123", 1.3f, t.fn, t.muted, 14f, desc = "اعداد")
        tap(k123) { page = "num"; render() }
        b.addView(k123)

        val kl = key(if (lang == "fa") "EN" else "فا", 1f, t.fn, t.muted, 14f, desc = "تغییر زبان")
        tap(kl) { switchLang() }
        b.addView(kl)

        val mic = key("🎤", 1f, t.fn, t.muted, 18f, desc = "تبدیل گفتار به نوشتار")
        tap(mic) { startVoice() }
        b.addView(mic)

        b.addView(punctKey(if (lang == "fa") "،" else ",", t))
        b.addView(spaceKey(t, 3.2f))
        b.addView(punctKey(".", t))
        b.addView(punctKey(if (lang == "fa") "؟" else "?", t))
        b.addView(enterKey(t))
        r.addView(b)
    }

    private fun punctKey(c: String, t: KbTheme): TextView {
        val k = key(c, 1f, t.key, t.text, 22f)
        tap(k) { typeChar(c) }
        // نگه داشتن: علائم نگارشی بیشتر
        k.setOnLongClickListener {
            showPopup(k, Layouts.dotAlts.map { it.toString() to it.toString() })
            true
        }
        return k
    }

    // ---- صفحه‌ی اعداد: فقط اعداد بزرگ، بدون حروف

    private fun buildNumpad(r: LinearLayout, t: KbTheme) {
        val big = 62
        val grid = listOf("123", "456", "789")
        grid.forEachIndexed { i, s ->
            val row = newRow()
            s.forEach { ch ->
                val k = key(ch.toString(), 1f, t.key, t.text, 32f, big)
                tap(k) { typeChar(ch.toString()) }
                row.addView(k)
            }
            when (i) {
                0 -> row.addView(backspaceKey(t, 1f, big))
                1 -> {
                    val d = key(".", 1f, t.fn, t.text, 28f, big)
                    tap(d) { typeChar(".") }
                    row.addView(d)
                }
                else -> {
                    val sy = key("#+=", 1f, t.fn, t.muted, 16f, big, "هشتگ و نمادها")
                    tap(sy) { page = "sym"; render() }
                    row.addView(sy)
                }
            }
            r.addView(row)
        }
        val last = newRow()
        val abc = key(if (lang == "fa") "ابج" else "ABC", 1f, t.fn, t.muted, 16f, big, "حروف")
        tap(abc) { page = "abc"; render() }
        last.addView(abc)
        val zero = key("0", 1f, t.key, t.text, 32f, big)
        tap(zero) { typeChar("0") }
        last.addView(zero)
        last.addView(spaceKey(t, 1f, big))
        last.addView(enterKey(t, 1f, big))
        r.addView(last)
    }

    // ---- صفحه‌ی هشتگ و نمادها

    private fun buildSym(r: LinearLayout, t: KbTheme) {
        r.addView(charRow(Layouts.sym1, t))
        r.addView(charRow(Layouts.sym2, t))
        r.addView(charRow(Layouts.sym3, t))
        r.addView(charRow(Layouts.sym4, t))
        val b = newRow()
        val abc = key(if (lang == "fa") "ابج" else "ABC", 1.4f, t.fn, t.muted, 14f, 46, "حروف")
        tap(abc) { page = "abc"; render() }
        b.addView(abc)
        val num = key("123", 1.4f, t.fn, t.muted, 14f, 46, "اعداد")
        tap(num) { page = "num"; render() }
        b.addView(num)
        b.addView(spaceKey(t, 4f, 46))
        b.addView(backspaceKey(t, 1.4f, 46))
        b.addView(enterKey(t, 1.4f, 46))
        r.addView(b)
    }

    private fun charRow(s: String, t: KbTheme): LinearLayout {
        val row = newRow()
        s.forEach { c ->
            val k = key(c.toString(), 1f, t.key, t.text, 22f, 46)
            tap(k) { typeChar(c.toString()) }
            row.addView(k)
        }
        return row
    }

    // ---- کلیدها

    private fun letterRow(s: String, t: KbTheme, pad: Boolean): LinearLayout {
        val row = newRow()
        if (pad) row.addView(spacer())
        s.forEach { row.addView(letterKey(it, t)) }
        if (pad) row.addView(spacer())
        return row
    }

    private fun outChar(c: Char): String {
        if (lang == "fa" || shift == 0) return c.toString()
        return c.uppercaseChar().toString()
    }

    private fun letterKey(c: Char, t: KbTheme): TextView {
        val out = outChar(c)
        val k = key(out, 1f, t.key, t.text, letterSp)
        tap(k) {
            typeChar(out)
            if (lang == "en" && shift == 1) {
                shift = 0
                render()
            }
        }
        if (lang == "fa") {
            k.setOnLongClickListener {
                showAlts(k, c)
                true
            }
        }
        return k
    }

    private fun spaceKey(t: KbTheme, weight: Float, h: Int = keyH): TextView {
        val k = key(if (lang == "fa") "فارسی" else "English", weight, t.key, t.muted, 13f, h, "فاصله")
        tap(k) { onSpace() }
        k.setOnLongClickListener {
            switchLang()
            true
        }
        return k
    }

    private fun enterKey(t: KbTheme, weight: Float = 1.3f, h: Int = keyH): TextView {
        val k = key("↵", weight, t.accent, t.bg, 22f, h, "ارسال")
        tap(k) { onEnter() }
        return k
    }

    private fun backspaceKey(t: KbTheme, weight: Float = 1.4f, h: Int = keyH): TextView {
        val k = key("⌫", weight, t.fn, t.muted, 20f, h, "حذف")
        k.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    buzz(v)
                    doBackspace()
                    handler.postDelayed(backspaceRepeat, 380)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    handler.removeCallbacks(backspaceRepeat)
                }
            }
            true
        }
        return k
    }

    // ---- منوی نگه داشتن (حروف جایگزین + حرکات + علائم)

    private fun showAlts(anchor: View, c: Char) {
        val items = ArrayList<Pair<String, String>>()
        (Layouts.faAlts[c] ?: "").forEach { items.add(it.toString() to it.toString()) }
        Layouts.marks.forEach { items.add("\u0640$it" to it.toString()) }
        showPopup(anchor, items)
    }

    private fun showPopup(anchor: View, items: List<Pair<String, String>>) {
        popup?.dismiss()
        val t = theme
        val cell = dp(32)
        val w = items.size * cell + dp(8)

        val box = LinearLayout(this)
        box.orientation = LinearLayout.HORIZONTAL
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR
        box.setPadding(dp(4), dp(4), dp(4), dp(4))
        val bg = rounded(t.fn, dp(10))
        bg.setStroke(dp(1), t.accent)
        box.background = bg

        val pw = PopupWindow(box, w, dp(48), false)
        pw.isOutsideTouchable = true

        items.forEach { (shown, out) ->
            val tv = TextView(this)
            tv.text = shown
            tv.gravity = Gravity.CENTER
            tv.textSize = 20f
            tv.setTextColor(t.text)
            tv.layoutParams = LinearLayout.LayoutParams(cell, ViewGroup.LayoutParams.MATCH_PARENT)
            tv.setOnClickListener {
                typeChar(out)
                pw.dismiss()
            }
            box.addView(tv)
        }

        val loc = IntArray(2)
        anchor.getLocationOnScreen(loc)
        val screenW = resources.displayMetrics.widthPixels
        var x = loc[0] + anchor.width / 2 - w / 2
        x = x.coerceIn(0, maxOf(0, screenW - w))
        val y = loc[1] - dp(52)
        pw.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y)
        popup = pw
    }

    // ---------------------------------------------------------------- actions

    private fun openSettings() {
        val i = Intent(this, SettingsActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
    }

    private fun startVoice() {
        val i = Intent(this, VoiceActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        i.putExtra("lang", if (lang == "fa") "fa-IR" else "en-US")
        startActivity(i)
    }

    private fun applyPendingVoice() {
        val text = VoiceBridge.pending ?: return
        val ic = currentInputConnection ?: return
        if (ic.commitText("$text ", 1)) {
            VoiceBridge.pending = null
            refreshSuggestions()
        }
    }

    private fun onShift() {
        val now = System.currentTimeMillis()
        shift = if (shift == 0) 1 else if (shift == 1 && now - lastShiftAt < 400) 2 else 0
        lastShiftAt = now
        render()
    }

    private fun switchLang() {
        lang = if (lang == "fa") "en" else "fa"
        prefs.edit().putString("lang", lang).apply()
        shift = 0
        page = "abc"
        render()
        refreshSuggestions()
    }

    private fun typeChar(s: String) {
        val ic = currentInputConnection ?: return
        if (s.isNotEmpty() && !isWordChar(s[0]) && !s[0].isDigit()) learnCurrent()
        ic.commitText(s, 1)
        refreshSuggestions()
    }

    private fun onSpace() {
        val ic = currentInputConnection ?: return
        learnCurrent()
        ic.commitText(" ", 1)
        refreshSuggestions()
    }

    private fun doBackspace() {
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        refreshSuggestions()
    }

    private fun onEnter() {
        val ic = currentInputConnection ?: return
        learnCurrent()
        val opts = currentInputEditorInfo?.imeOptions ?: 0
        val action = opts and EditorInfo.IME_MASK_ACTION
        val noEnterAction = (opts and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (noEnterAction || action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        } else {
            ic.performEditorAction(action)
        }
        refreshSuggestions()
    }

    // ---------------------------------------------------------------- یادگیری و پیشنهاد

    private fun isWordChar(c: Char): Boolean =
        c.isLetter() || c == '\u200c' || Character.getType(c) == Character.NON_SPACING_MARK.toInt()

    private fun norm(s: String): String = if (lang == "en") s.lowercase() else s

    /** (کلمه‌ی قبلی، کلمه‌ای که الان در حال تایپه) */
    private fun wordContext(): Pair<String, String> {
        val ic = currentInputConnection ?: return "" to ""
        val before = ic.getTextBeforeCursor(60, 0)?.toString() ?: return "" to ""
        var i = before.length
        while (i > 0 && isWordChar(before[i - 1])) i--
        val cur = before.substring(i)
        val rest = before.substring(0, i)
        var prev = ""
        if (rest.isNotEmpty() && rest.last().isWhitespace()) {
            val r2 = rest.trimEnd()
            var j = r2.length
            while (j > 0 && isWordChar(r2[j - 1])) j--
            prev = r2.substring(j)
        }
        return prev to cur
    }

    private fun learnCurrent() {
        if (!learning) return
        val (prev, cur) = wordContext()
        if (cur.length < 2 || cur.length > 30) return
        store.learn(lang, norm(prev), norm(cur))
    }

    private fun refreshSuggestions() {
        if (!suggestOn) {
            suggestions = emptyList()
            rebuildBar()
            return
        }
        val (prev, cur) = wordContext()
        suggestions = if (cur.isEmpty()) {
            val n = if (prev.isNotEmpty()) store.next(lang, norm(prev), 3) else emptyList()
            (n + store.top(lang, 6)).distinct().take(3)
        } else {
            val c = store.complete(lang, norm(cur), 3)
            if (c.isEmpty()) listOf(cur) else c
        }
        rebuildBar()
    }

    private fun pickSuggestion(w: String) {
        val ic = currentInputConnection ?: return
        val (prev, cur) = wordContext()
        if (cur.isNotEmpty()) ic.deleteSurroundingText(cur.length, 0)
        ic.commitText("$w ", 1)
        if (learning) store.learn(lang, norm(prev), norm(w))
        refreshSuggestions()
    }
}
