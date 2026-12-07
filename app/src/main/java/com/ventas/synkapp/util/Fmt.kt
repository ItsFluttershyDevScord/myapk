package com.ventas.synkapp.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Fmt {
    private val locale: Locale = Locale.forLanguageTag("es-CL")

    /** 1500 -> "$1.500" */
    fun money(value: Long): String {
        val f = NumberFormat.getCurrencyInstance(locale)
        f.maximumFractionDigits = 0
        return f.format(value)
    }

    fun date(timestamp: Long): String =
        SimpleDateFormat("dd-MM-yyyy HH:mm", locale).format(Date(timestamp))
}
