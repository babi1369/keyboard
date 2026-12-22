package com.example.pkeyboard

object Layouts {
    const val faDigits = "۱۲۳۴۵۶۷۸۹۰"
    const val enDigits = "1234567890"

    val faRows = listOf("ضصثقفغعهخحجچ", "شسیبلاتنمکگ", "ظطزرذدپو")
    val enRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

    const val faPunct1 = "،؛؟!:«»٪٫…"
    const val faPunct2 = ".,-_()/\"'"

    const val sym1 = "#@\$%&*+=^~"
    const val sym2 = "[]{}<>|\\/`"
    const val sym3 = "_-()!?:;\"'"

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

    // خروجی کلید شیفت در حالت فارسی
    val faShift: Map<Char, Char> = mapOf(
        'ا' to 'آ',
        'و' to 'ؤ',
        'ی' to 'ئ',
        'ه' to 'ة',
        'ز' to 'ژ',
        'ک' to 'ك'
    )
}
