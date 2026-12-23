package com.example.pkeyboard

object Layouts {
    // اعداد همیشه انگلیسی
    const val digits = "1234567890"

    val faRows = listOf("ضصثقفغعهخحجچ", "شسیبلاتنمکگ", "ظطزرذدپو")
    val enRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

    // صفحه‌ی هشتگ و نمادها
    const val sym1 = "#@\$%&*+=^~"
    const val sym2 = "[]{}<>|\\/`"
    const val sym3 = "!?:;\"'()_-"
    const val sym4 = "«»٪٫…؛؟،,."

    // با نگه داشتن کلیدهای نقطه و ویرگول باز می‌شود
    const val dotAlts = "!:؛…«»\"'()"

    // فتحه، کسره، ضمه، تشدید، تنوین فتح، تنوین کسر، تنوین ضم
    val marks: List<Char> = listOf(
        '\u064E', '\u0650', '\u064F', '\u0651', '\u064B', '\u064D', '\u064C'
    )

    // حروف جایگزین هنگام نگه داشتن کلید
    val faAlts: Map<Char, String> = mapOf(
        'ا' to "آءأ",
        'و' to "ؤ",
        'ی' to "ئي",
        'ه' to "ةۀ",
        'ک' to "ك",
        'ز' to "ژ"
    )
}
