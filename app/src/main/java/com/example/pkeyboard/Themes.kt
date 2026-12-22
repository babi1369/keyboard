package com.example.pkeyboard

import android.graphics.Color

data class KbTheme(
    val name: String,
    val bg: Int,
    val key: Int,
    val fn: Int,
    val text: Int,
    val muted: Int,
    val accent: Int
)

object Themes {
    val all: List<KbTheme> = listOf(
        KbTheme(
            "شب نرم",
            Color.parseColor("#1B1D1F"),
            Color.parseColor("#2A2D31"),
            Color.parseColor("#232528"),
            Color.parseColor("#D6CFC2"),
            Color.parseColor("#8F8A80"),
            Color.parseColor("#C9A66B")
        ),
        KbTheme(
            "کهربایی گرم",
            Color.parseColor("#1A1512"),
            Color.parseColor("#2B231E"),
            Color.parseColor("#221B17"),
            Color.parseColor("#E0C9A6"),
            Color.parseColor("#8C7A63"),
            Color.parseColor("#D08A4E")
        ),
        KbTheme(
            "کاغذی کم‌نور",
            Color.parseColor("#D3CAB6"),
            Color.parseColor("#E3DAC4"),
            Color.parseColor("#C4BAA4"),
            Color.parseColor("#3E382E"),
            Color.parseColor("#6E6657"),
            Color.parseColor("#8A5A2B")
        )
    )
}
