package com.wifimapper.model

import androidx.compose.ui.graphics.Color

data class DbmThresholds(
    val excellentMin: Int = -50,
    val goodMin: Int = -60,
    val fairMin: Int = -70,
    val weakMin: Int = -80,
) {
    fun classify(dbm: Int): SignalGrade {
        return when {
            dbm >= excellentMin -> SignalGrade.EXCELLENT
            dbm >= goodMin -> SignalGrade.GOOD
            dbm >= fairMin -> SignalGrade.FAIR
            dbm >= weakMin -> SignalGrade.WEAK
            else -> SignalGrade.VERY_WEAK
        }
    }

    fun getColor(dbm: Int): Color {
        return classify(dbm).composeColor
    }

    fun getArgbColor(dbm: Int, alpha: Int = 200): Int {
        val grade = classify(dbm)
        return android.graphics.Color.argb(
            alpha,
            grade.red,
            grade.green,
            grade.blue,
        )
    }

    /**
     * Retorna uma intensidade normalizada entre 0.1f (sinal muito fraco) e 1.0f (sinal excelente).
     */
    fun normalizeSignalIntensity(dbm: Int): Float {
        // Mapeia de -90 dBm (0.0) a -30 dBm (1.0)
        val clamped = dbm.coerceIn(-90, -30)
        return (clamped + 90f) / 60f
    }
}

enum class SignalGrade(
    val label: String,
    val rangeDescription: String,
    val composeColor: Color,
    val red: Int,
    val green: Int,
    val blue: Int,
) {
    EXCELLENT("Excelente", "-30 a -50 dBm", Color(0xFF2E7D32), 46, 125, 50),
    GOOD("Bom", "-50 a -60 dBm", Color(0xFF4CAF50), 76, 175, 80),
    FAIR("Regular", "-60 a -70 dBm", Color(0xFFF57C00), 245, 124, 0),
    WEAK("Fraco", "-70 a -80 dBm", Color(0xFFE65100), 230, 81, 0),
    VERY_WEAK("Muito fraco", "< -80 dBm", Color(0xFFD32F2F), 211, 47, 47);
}
