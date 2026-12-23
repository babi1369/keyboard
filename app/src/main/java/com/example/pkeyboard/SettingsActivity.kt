package com.example.pkeyboard

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {

    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("kb", MODE_PRIVATE)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.setPadding(pad, pad, pad, pad)

        fun label(text: String, size: Float, bold: Boolean = false): TextView {
            val tv = TextView(this)
            tv.text = text
            tv.textSize = size
            if (bold) tv.setTypeface(tv.typeface, android.graphics.Typeface.BOLD)
            tv.setPadding(0, pad / 2, 0, pad / 4)
            return tv
        }

        fun button(text: String, action: () -> Unit): Button {
            val b = Button(this)
            b.text = text
            b.setOnClickListener { action() }
            return b
        }

        fun radios(options: List<String>, current: Int, onPick: (Int) -> Unit): RadioGroup {
            val g = RadioGroup(this)
            options.forEachIndexed { i, s ->
                val rb = RadioButton(this)
                rb.id = View.generateViewId()
                rb.text = s
                rb.textSize = 16f
                g.addView(rb)
                if (i == current) rb.isChecked = true
            }
            g.setOnCheckedChangeListener { grp, id ->
                val idx = grp.indexOfChild(grp.findViewById(id))
                if (idx >= 0) onPick(idx)
            }
            return g
        }

        fun toggle(text: String, key: String, def: Boolean): Switch {
            val s = Switch(this)
            s.text = text
            s.textSize = 16f
            s.setPadding(0, pad / 3, 0, pad / 3)
            s.isChecked = prefs.getBoolean(key, def)
            s.setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(key, checked).apply()
            }
            return s
        }

        root.addView(label("کیبورد فارسی", 24f, true))

        // ---- راه‌اندازی
        root.addView(label("راه‌اندازی", 18f, true))
        root.addView(label("۱. اول کیبورد را در تنظیمات فعال کن.", 15f))
        root.addView(button("فعال‌سازی کیبورد") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        root.addView(label("۲. بعد آن را به‌عنوان کیبورد فعلی انتخاب کن.", 15f))
        root.addView(button("انتخاب کیبورد") {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })
        root.addView(label("۳. اینجا امتحانش کن:", 15f))
        val test = EditText(this)
        test.hint = "اینجا تایپ کن"
        root.addView(test)

        // ---- ظاهر
        root.addView(label("ظاهر", 18f, true))
        root.addView(label("رنگ‌بندی", 15f))
        root.addView(
            radios(Themes.all.map { it.name }, prefs.getInt("theme", 0)) {
                prefs.edit().putInt("theme", it).apply()
            }
        )
        root.addView(label("اندازه‌ی حروف", 15f))
        root.addView(
            radios(listOf("کوچک", "متوسط", "بزرگ"), prefs.getInt("size", 1)) {
                prefs.edit().putInt("size", it).apply()
            }
        )
        root.addView(toggle("نمایش ردیف عدد بالای حروف", "digits_row", true))

        // ---- رفتار
        root.addView(label("رفتار", 18f, true))
        root.addView(toggle("لرزش هنگام لمس کلیدها", "haptic", true))
        root.addView(toggle("پیشنهاد کلمه", "suggest", true))
        root.addView(toggle("یادگیری از تایپ من", "learn", true))
        root.addView(label("یادگیری فقط روی همین گوشی و آفلاین انجام می‌شود.", 13f))
        root.addView(button("پاک کردن داده‌های یادگیری") {
            val s = WordStore(this)
            s.clearLearned()
            s.close()
            Toast.makeText(this, "پاک شد", Toast.LENGTH_SHORT).show()
        })
        root.addView(label("تغییرات از دفعه‌ی بعد که کیبورد باز می‌شود اعمال می‌شود.", 13f))

        val sv = ScrollView(this)
        sv.addView(root)
        setContentView(sv)
    }
}
