package com.example.pkeyboard

import android.content.Context
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * ذخیره‌ی یادگیری کیبورد؛ همه‌چیز فقط روی خود گوشی (آفلاین).
 * uni: تعداد دفعات هر کلمه، bi: کلمه‌ی بعدی بعد از کلمه‌ی قبلی.
 */
class WordStore(ctx: Context) : SQLiteOpenHelper(ctx, "words.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE uni(lang TEXT NOT NULL, w TEXT NOT NULL, c INTEGER NOT NULL, PRIMARY KEY(lang, w))")
        db.execSQL("CREATE TABLE bi(lang TEXT NOT NULL, p TEXT NOT NULL, w TEXT NOT NULL, c INTEGER NOT NULL, PRIMARY KEY(lang, p, w))")
        seed(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    private fun seed(db: SQLiteDatabase) {
        db.beginTransaction()
        try {
            SeedData.fa.split(" ").filter { it.isNotBlank() }.forEach { addSeedWord(db, "fa", it) }
            SeedData.en.split(" ").filter { it.isNotBlank() }.forEach { addSeedWord(db, "en", it.lowercase()) }
            SeedData.faPairs.forEach { addSeedPair(db, "fa", it.first, it.second) }
            SeedData.enPairs.forEach { addSeedPair(db, "en", it.first, it.second) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun addSeedWord(db: SQLiteDatabase, lang: String, w: String) {
        db.execSQL("INSERT OR IGNORE INTO uni(lang, w, c) VALUES(?, ?, 1)", arrayOf<Any>(lang, w))
    }

    private fun addSeedPair(db: SQLiteDatabase, lang: String, p: String, w: String) {
        db.execSQL("INSERT OR IGNORE INTO bi(lang, p, w, c) VALUES(?, ?, ?, 1)", arrayOf<Any>(lang, p, w))
    }

    private fun bump(db: SQLiteDatabase, update: String, insert: String, args: Array<Any>) {
        db.execSQL(update, args)
        if (DatabaseUtils.longForQuery(db, "SELECT changes()", null) == 0L) {
            db.execSQL(insert, args)
        }
    }

    fun learn(lang: String, prev: String, w: String) {
        val db = writableDatabase
        bump(
            db,
            "UPDATE uni SET c = c + 2 WHERE lang = ? AND w = ?",
            "INSERT INTO uni(lang, w, c) VALUES(?, ?, 2)",
            arrayOf(lang, w)
        )
        if (prev.isNotEmpty()) {
            bump(
                db,
                "UPDATE bi SET c = c + 1 WHERE lang = ? AND p = ? AND w = ?",
                "INSERT INTO bi(lang, p, w, c) VALUES(?, ?, ?, 1)",
                arrayOf(lang, prev, w)
            )
        }
    }

    private fun list(sql: String, args: Array<String>): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    fun complete(lang: String, prefix: String, limit: Int): List<String> =
        list(
            "SELECT w FROM uni WHERE lang = ? AND substr(w, 1, ${prefix.length}) = ? ORDER BY c DESC LIMIT $limit",
            arrayOf(lang, prefix)
        )

    fun next(lang: String, prev: String, limit: Int): List<String> =
        list(
            "SELECT w FROM bi WHERE lang = ? AND p = ? ORDER BY c DESC LIMIT $limit",
            arrayOf(lang, prev)
        )

    fun top(lang: String, limit: Int): List<String> =
        list("SELECT w FROM uni WHERE lang = ? ORDER BY c DESC LIMIT $limit", arrayOf(lang))

    fun clearLearned() {
        val db = writableDatabase
        db.execSQL("DELETE FROM uni")
        db.execSQL("DELETE FROM bi")
        seed(db)
    }
}
