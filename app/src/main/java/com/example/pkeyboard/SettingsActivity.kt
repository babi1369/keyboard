package com.example.pkeyboard

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.setPadding(pad, pad, pad, pad)

        fun label(text: String, size: Float): TextView {
            val tv = TextView(this)
            tv.text = text
            tv.textSize = size
            tv.setPadding(0, pad / 2, 0, pad / 2)
            return tv
        }

        fun button(text: String, action: () -> Unit): Button {
            val b = Button(this)
            b.text = text
            b.setOnClickListener { action() }
            return b
        }

        root.addView(label("کیبورد فارسی", 24f))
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
        root.addView(label("یادگیری فقط روی همین گوشی و آفلاین انجام می‌شود.", 13f))
        root.addView(button("پاک کردن داده‌های یادگیری") {
            val s = WordStore(this)
            s.clearLearned()
            s.close()
            Toast.makeText(this, "پاک شد", Toast.LENGTH_SHORT).show()
        })

        val sv = ScrollView(this)
        sv.addView(root)
        setContentView(sv)
    }
}
