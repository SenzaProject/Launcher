package com.senzaproject.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.os.BatteryManager
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Widget bawaan: jam, baterai, cuaca (Open-Meteo) dengan tiga gaya: glass, minimal, big. */
class WidgetPanel(ctx: Context) : LinearLayout(ctx) {
    private var batt: TextView? = null
    private var weather: TextView? = null
    private var registered = false

    private val battReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { updateBatt(i) }
    }

    init { build() }

    fun build() {
        removeAllViews()
        batt = null; weather = null
        orientation = VERTICAL
        if (!(Prefs.wClock || Prefs.wWeather || Prefs.wBattery)) { visibility = GONE; return }
        visibility = VISIBLE
        val ctx = context
        val style = Prefs.wStyle
        val big = style == "big"
        val card = LinearLayout(ctx).apply {
            orientation = VERTICAL
            gravity = if (big) Gravity.CENTER_HORIZONTAL else Gravity.START
            val p = Ui.dpi(ctx, if (style == "minimal") 4 else 16)
            setPadding(p, p, p, p)
            if (style == "glass") background = Ui.glass(ctx, 24f)
        }
        if (Prefs.wClock) {
            val f = if (Prefs.clock24) "HH:mm" else "h:mm"
            card.addView(TextClock(ctx).apply {
                format12Hour = f; format24Hour = f
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                textSize = if (big) 76f else 46f
                setShadowLayer(8f, 0f, 2f, 0x66000000)
            })
            card.addView(TextClock(ctx).apply {
                format12Hour = "EEEE, d MMMM"; format24Hour = "EEEE, d MMMM"
                setTextColor(Ui.accentLight(ctx)); textSize = 14f
                typeface = Ui.typeface()
            })
        }
        if (Prefs.wBattery || Prefs.wWeather) {
            val row = LinearLayout(ctx).apply {
                orientation = HORIZONTAL
                gravity = if (big) Gravity.CENTER_HORIZONTAL else Gravity.START
                setPadding(0, Ui.dpi(ctx, 6), 0, 0)
            }
            if (Prefs.wBattery) {
                batt = TextView(ctx).apply { setTextColor(Color.WHITE); textSize = 14f; typeface = Ui.typeface() }
                row.addView(batt)
            }
            if (Prefs.wWeather) {
                weather = TextView(ctx).apply {
                    setTextColor(Color.WHITE); textSize = 14f; typeface = Ui.typeface()
                    if (Prefs.wBattery) setPadding(Ui.dpi(ctx, 16), 0, 0, 0)
                }
                row.addView(weather)
            }
            card.addView(row)
        }
        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        try { context.registerReceiver(battReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)); registered = true } catch (e: Exception) { }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (registered) { try { context.unregisterReceiver(battReceiver) } catch (e: Exception) { }; registered = false }
    }

    fun refresh() {
        updateBatt(context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        loadWeather()
    }

    private fun updateBatt(i: Intent?) {
        val b = batt ?: return
        val intent = i ?: return
        val lvl = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val sc = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val st = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        if (lvl >= 0 && sc > 0) b.text = (if (charging) "⚡ " else "🔋 ") + (lvl * 100 / sc) + "%"
    }

    private fun loadWeather() {
        val w = weather ?: return
        val lat = Prefs.weatherLat.trim().toDoubleOrNull()
        val lon = Prefs.weatherLon.trim().toDoubleOrNull()
        if (lat == null || lon == null) { w.text = "Atur lokasi cuaca di Pengaturan"; return }
        val ts = Prefs.sp.getLong("w_ts", 0L)
        val txt = Prefs.sp.getString("w_txt", "") ?: ""
        if (txt.isNotEmpty()) w.text = txt
        if (txt.isNotEmpty() && System.currentTimeMillis() - ts < 30 * 60 * 1000L) return
        Thread {
            try {
                val u = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code")
                val c = u.openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000
                val body = c.inputStream.bufferedReader().use { it.readText() }
                val cur = JSONObject(body).getJSONObject("current")
                val t = Math.round(cur.getDouble("temperature_2m")).toInt()
                val s = "$t°C · " + desc(cur.getInt("weather_code"))
                Prefs.sp.edit().putLong("w_ts", System.currentTimeMillis()).putString("w_txt", s).apply()
                w.post { w.text = s }
            } catch (e: Exception) {
                w.post { if (txt.isEmpty()) w.text = "Cuaca tidak tersedia" }
            }
        }.start()
    }

    private fun desc(code: Int): String = when (code) {
        0 -> "Cerah"
        1, 2, 3 -> "Berawan"
        45, 48 -> "Berkabut"
        in 51..57 -> "Gerimis"
        in 61..67 -> "Hujan"
        in 71..77 -> "Salju"
        in 80..82 -> "Hujan lebat"
        in 95..99 -> "Badai petir"
        else -> "-"
    }
}
