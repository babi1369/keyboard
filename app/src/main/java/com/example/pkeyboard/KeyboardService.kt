package com.example.pkeyboard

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
    private var shift = 0            // 0 خاموش، 1 یک‌بار، 2 قفل
    private var lastShiftAt = 0L
    private var pickingTheme = false
    private var suggestOn = true
    private var learning = true
    private var suggestions: List<String> = emptyList()

    private val theme: KbTheme get() = Themes.all[themeIdx]

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    // ---------------------------------------------------------------- lifecycle

    override fun onCreate() {
        super.onCreate()
        store = WordStore(this)
        prefs = getSharedPreferences("kb", MODE_PRIVATE)
        themeIdx = prefs.getInt("theme", 0).coerceIn(0, Themes.all.size - 1)
        lang = prefs.getString("lang", "fa") ?: "fa"
    }

    override fun onDestroy() {
        store.close()
        super.onDestroy()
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
        suggestOn = !(isPassword || isAddress)
        learning = suggestOn

        page = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE) "num" else "abc"
        shift = 0
        pickingTheme = false
        render()
        refreshSuggestions()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        popup?.dismiss()
        handler.removeCallbacksAndMessages(null)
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
        r.addView(buildBar(t))
        if (page != "sym") r.addView(digitsRow(t))
        when (page) {
            "abc" -> buildLetters(r, t)
            "num" -> buildNum(r, t)
            else -> buildSym(r, t)
        }
    }

    private fun rebuildBar() {
        val r = root ?: return
        if (r.childCount == 0) return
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
        h: Int = 44,
        desc: String? = null
    ): TextView {
        val tv = TextView(this)
        tv.text = label
        tv.gravity = Gravity.CENTER
        tv.textSize = size
        tv.maxLines = 1
        tv.setTextColor(fg)
        tv.background = keyBg(bg)
        tv.isClickable = true
        if (desc != null) tv.contentDescription = desc
        val lp = LinearLayout.LayoutParams(0, dp(h), weight)
        lp.setMargins(dp(2), dp(3), dp(2), dp(3))
        tv.layoutParams = lp
        return tv
    }

    private fun tap(tv: TextView, action: () -> Unit) {
        tv.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            action()
        }
    }

    // ---- suggestion bar

    private fun buildBar(t: KbTheme): View {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.layoutDirection = View.LAYOUT_DIRECTION_LTR
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40))

        val pal = TextView(this)
        pal.text = "◐"
        pal.textSize = 20f
        pal.gravity = Gravity.CENTER
        pal.setTextColor(t.muted)
        pal.contentDescription = "تغییر تم"
        pal.layoutParams = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT)
        pal.setOnClickListener {
            pickingTheme = !pickingTheme
            rebuildBar()
        }
        bar.addView(pal)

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
        tv.textSize = 15f
        tv.maxLines = 1
        tv.ellipsize = TextUtils.TruncateAt.END
        tv.setTextColor(if (main) t.accent else t.text)
        if (main) tv.typeface = Typeface.DEFAULT_BOLD
        tv.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        if (w.isNotEmpty()) tv.setOnClickListener { pickSuggestion(w) }
        return tv
    }

    // ---- number row (follows language)

    private fun digitsRow(t: KbTheme): View {
        val row = newRow()
        val main = if (lang == "fa") Layouts.faDigits else Layouts.enDigits
        val alt = if (lang == "fa") Layouts.enDigits else Layouts.faDigits
        for (i in main.indices) {
            val k = key(main[i].toString(), 1f, t.fn, t.muted, 14f, 34)
            tap(k) { typeChar(main[i].toString()) }
            // نگه داشتن عدد: نسخه‌ی زبان دیگر
            k.setOnLongClickListener {
                typeChar(alt[i].toString())
                true
            }
            row.addView(k)
        }
        return row
    }

    // ---- pages

    private fun buildLetters(r: LinearLayout, t: KbTheme) {
        val rows = if (lang == "fa") Layouts.faRows else Layouts.enRows
        r.addView(letterRow(rows[0], t, false))
        r.addView(letterRow(rows[1], t, lang != "fa"))

        val row3 = newRow()
        val shBg = when (shift) {
            2 -> t.accent
            1 -> blend(t.fn, t.accent, 0.5f)
            else -> t.fn
        }
        val sh = key("⇧", 1.4f, shBg, if (shift == 2) t.bg else t.muted, 16f, desc = "شیفت")
        tap(sh) { onShift() }
        row3.addView(sh)
        rows[2].forEach { row3.addView(letterKey(it, t)) }
        row3.addView(backspaceKey(t))
        r.addView(row3)

        val b = newRow()
        val k123 = key(if (lang == "fa") "۱۲۳" else "123", 1.4f, t.fn, t.muted, 13f, desc = "اعداد و علائم")
        tap(k123) { page = "num"; render() }
        b.addView(k123)

        val kl = key(if (lang == "fa") "EN" else "فا", 1f, t.fn, t.muted, 13f, desc = "تغییر زبان")
        tap(kl) { switchLang() }
        b.addView(kl)

        if (lang == "fa") {
            val z = key("نیم\u200cفاصله", 1.6f, t.fn, t.muted, 11f, desc = "نیم‌فاصله")
            tap(z) { typeChar("\u200c") }
            b.addView(z)
        } else {
            val c = key(",", 1f, t.fn, t.muted, 15f)
            tap(c) { typeChar(",") }
            b.addView(c)
        }
        b.addView(spaceKey(t))
        if (lang != "fa") {
            val d = key(".", 1f, t.fn, t.muted, 15f)
            tap(d) { typeChar(".") }
            b.addView(d)
        }
        b.addView(enterKey(t))
        r.addView(b)
    }

    private fun buildNum(r: LinearLayout, t: KbTheme) {
        r.addView(charRow(Layouts.faPunct1, t))
        r.addView(charRow(Layouts.faPunct2, t))
        val b = newRow()
        val abc = key(if (lang == "fa") "ابج" else "ABC", 1.4f, t.fn, t.muted, 13f, desc = "حروف")
        tap(abc) { page = "abc"; render() }
        b.addView(abc)
        val sym = key("#+=", 1.4f, t.fn, t.muted, 13f, desc = "هشتگ و نمادها")
        tap(sym) { page = "sym"; render() }
        b.addView(sym)
        b.addView(spaceKey(t))
        b.addView(backspaceKey(t))
        b.addView(enterKey(t))
        r.addView(b)
    }

    private fun buildSym(r: LinearLayout, t: KbTheme) {
        r.addView(charRow(Layouts.sym1, t))
        r.addView(charRow(Layouts.sym2, t))
        r.addView(charRow(Layouts.sym3, t))
        val b = newRow()
        val abc = key(if (lang == "fa") "ابج" else "ABC", 1.4f, t.fn, t.muted, 13f, desc = "حروف")
        tap(abc) { page = "abc"; render() }
        b.addView(abc)
        val num = key(if (lang == "fa") "۱۲۳" else "123", 1.4f, t.fn, t.muted, 13f, desc = "اعداد و علائم")
        tap(num) { page = "num"; render() }
        b.addView(num)
        b.addView(spaceKey(t))
        b.addView(backspaceKey(t))
        b.addView(enterKey(t))
        r.addView(b)
    }

    private fun charRow(s: String, t: KbTheme): LinearLayout {
        val row = newRow()
        s.forEach { c ->
            val k = key(c.toString(), 1f, t.key, t.text, 17f)
            tap(k) { typeChar(c.toString()) }
            row.addView(k)
        }
        return row
    }

    private fun letterRow(s: String, t: KbTheme, pad: Boolean): LinearLayout {
        val row = newRow()
        if (pad) row.addView(spacer())
        s.forEach { row.addView(letterKey(it, t)) }
        if (pad) row.addView(spacer())
        return row
    }

    private fun outChar(c: Char): String {
        if (shift == 0) return c.toString()
        return if (lang == "fa") (Layouts.faShift[c] ?: c).toString() else c.uppercaseChar().toString()
    }

    private fun letterKey(c: Char, t: KbTheme): TextView {
        val out = outChar(c)
        val k = key(out, 1f, t.key, t.text, 17f)
        tap(k) {
            typeChar(out)
            if (shift == 1) {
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

    private fun spaceKey(t: KbTheme): TextView {
        val k = key(if (lang == "fa") "فارسی" else "English", 4f, t.key, t.muted, 12f, desc = "فاصله")
        tap(k) { onSpace() }
        k.setOnLongClickListener {
            switchLang()
            true
        }
        return k
    }

    private fun enterKey(t: KbTheme): TextView {
        val k = key("↵", 1.4f, t.accent, t.bg, 17f, desc = "ارسال")
        tap(k) { onEnter() }
        return k
    }

    private fun backspaceKey(t: KbTheme): TextView {
        val k = key("⌫", 1.4f, t.fn, t.muted, 16f, desc = "حذف")
        val repeat = object : Runnable {
            override fun run() {
                doBackspace()
                handler.postDelayed(this, 55)
            }
        }
        k.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    doBackspace()
                    handler.postDelayed(repeat, 380)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    handler.removeCallbacks(repeat)
                }
            }
            true
        }
        return k
    }

    // ---- long-press popup (alternates + diacritics)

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
                if (shift == 1) {
                    shift = 0
                    render()
                }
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

    // ---------------------------------------------------------------- typing actions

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

    // ---------------------------------------------------------------- learning & suggestions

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
