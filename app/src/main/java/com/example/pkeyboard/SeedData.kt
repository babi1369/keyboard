package com.example.pkeyboard

object SeedData {
    val fa: String =
        "سلام خوبی چطوری ممنون مرسی لطفا بله نه آره خیلی خوب بد امروز فردا دیروز دیشب الان بعد قبل " +
        "کجا کی چی چرا چطور چند کدام کار خانه خونه ماشین پول وقت روز شب صبح ظهر عصر هفته ماه سال " +
        "دوست خانواده مامان بابا برادر خواهر بچه می\u200cخوام می\u200cخواهم می\u200cرم می\u200cروم " +
        "می\u200cدونم می\u200cدانم نمی\u200cدونم نمی\u200cدانم هستم هستی هست هستیم هستن باید شاید حتما " +
        "اگه اگر ولی اما و یا که این آن اون من تو او ما شما ایشان همه هیچ هر یه یک دو سه چهار پنج " +
        "برای با از در به تا روی زیر بین مثل مثلا فقط هم دیگه دیگر باز هنوز همیشه گاهی کم زیاد " +
        "بیشتر کمتر بزرگ کوچک جدید قدیمی تمام شد کرد کنم کنی بود بودم نیست نبود دارم داری داره " +
        "داریم دارن شده میشه می\u200cشود تشکر خداحافظ شب\u200cبخیر صبح\u200cبخیر عزیزم جان قربان " +
        "ببخشید معذرت علیکم کجایی چطوره حالت حال خوبم ممنونم سلامت باشی فعلا پیام زنگ بزن بیا برو"

    val en: String =
        "the be to of and a in that have I it for not on with he as you do at this but his by from " +
        "they we say her she or an will my one all would there their what so up out if about who " +
        "get which go me when make can like time no just him know take people into year your good " +
        "some could them see other than then now look only come its over think also back after use " +
        "two how our work first well way even new want because any these give day most us hello " +
        "thanks please sorry okay yes where today tomorrow tonight"

    // جفت‌های اولیه برای پیشنهاد کلمه بعدی (قبلی به بعدی)
    val faPairs: List<Pair<String, String>> = listOf(
        "سلام" to "خوبی",
        "چطوری" to "خوبی",
        "خیلی" to "ممنون",
        "ممنون" to "از",
        "ببخشید" to "من",
        "صبح" to "بخیر",
        "امروز" to "چطوری",
        "دیشب" to "کجا",
        "می\u200cخوام" to "برم",
        "حالت" to "چطوره",
        "خدا" to "حافظ"
    )

    val enPairs: List<Pair<String, String>> = listOf(
        "thank" to "you",
        "how" to "are",
        "see" to "you",
        "good" to "morning",
        "i" to "am",
        "what" to "is"
    )
}
