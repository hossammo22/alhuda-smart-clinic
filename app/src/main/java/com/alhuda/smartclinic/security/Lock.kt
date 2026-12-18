package com.alhuda.smartclinic.security

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest

/**
 * قفل الإجماليات: إخفاء عرض فقط. الكود يُخزّن كـ PBKDF2 hash + salt ولا يدخل أي تصدير.
 */
object Lock {
    private const val PREFS = "lock"
    const val AUTO_LOCK_MS = 10 * 60 * 1000L
    const val MAX_ATTEMPTS = 5

    var unlocked by mutableStateOf(false)
        private set
    private var unlockedAt = 0L

    sealed class Result {
        data object Ok : Result()
        data class Wrong(val left: Int) : Result()
        data class Blocked(val seconds: Long) : Result()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun hasPin(ctx: Context) = prefs(ctx).contains("hash")

    fun setPin(ctx: Context, pin: String) {
        val salt = Crypto.randomSalt()
        prefs(ctx).edit()
            .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("hash", Base64.encodeToString(Crypto.hashPin(pin, salt), Base64.NO_WRAP))
            .putInt("fails", 0).putLong("blockedUntil", 0).apply()
        unlocked = true; unlockedAt = System.currentTimeMillis()
    }

    fun removePin(ctx: Context) {
        prefs(ctx).edit().clear().apply()
        unlocked = false
    }

    fun verify(ctx: Context, pin: String): Result {
        val p = prefs(ctx)
        val now = System.currentTimeMillis()
        val until = p.getLong("blockedUntil", 0)
        if (until > now) return Result.Blocked((until - now) / 1000 + 1)
        val salt = Base64.decode(p.getString("salt", "") ?: "", Base64.NO_WRAP)
        val hash = Base64.decode(p.getString("hash", "") ?: "", Base64.NO_WRAP)
        val ok = MessageDigest.isEqual(Crypto.hashPin(pin, salt), hash)
        return if (ok) {
            p.edit().putInt("fails", 0).putLong("blockedUntil", 0).apply()
            unlocked = true; unlockedAt = now
            Result.Ok
        } else {
            val fails = p.getInt("fails", 0) + 1
            if (fails >= MAX_ATTEMPTS) {
                val extra = (fails - MAX_ATTEMPTS).coerceAtMost(6)
                val secs = 30L shl extra   // 30ث، 60ث، 2د ... حتى 32 دقيقة
                p.edit().putInt("fails", fails).putLong("blockedUntil", now + secs * 1000).apply()
                Result.Blocked(secs)
            } else {
                p.edit().putInt("fails", fails).apply()
                Result.Wrong(MAX_ATTEMPTS - fails)
            }
        }
    }

    fun lock() { unlocked = false }

    fun tick() {
        if (unlocked && System.currentTimeMillis() - unlockedAt > AUTO_LOCK_MS) unlocked = false
    }
}
