package com.senzaproject.launcher

import android.content.Context
import android.content.SharedPreferences
import kotlin.reflect.KProperty

object Prefs {
    lateinit var sp: SharedPreferences
    @Volatile var dirty = false

    fun init(ctx: Context) {
        if (!::sp.isInitialized) {
            sp = ctx.applicationContext.getSharedPreferences("senza_launcher", Context.MODE_PRIVATE)
        }
    }

    class SP(private val k: String, private val d: String) {
        operator fun getValue(t: Any?, p: KProperty<*>): String = Prefs.sp.getString(k, d) ?: d
        operator fun setValue(t: Any?, p: KProperty<*>, v: String) {
            Prefs.sp.edit().putString(k, v).apply(); Prefs.dirty = true
        }
    }

    class IP(private val k: String, private val d: Int) {
        operator fun getValue(t: Any?, p: KProperty<*>): Int = Prefs.sp.getInt(k, d)
        operator fun setValue(t: Any?, p: KProperty<*>, v: Int) {
            Prefs.sp.edit().putInt(k, v).apply(); Prefs.dirty = true
        }
    }

    class BP(private val k: String, private val d: Boolean) {
        operator fun getValue(t: Any?, p: KProperty<*>): Boolean = Prefs.sp.getBoolean(k, d)
        operator fun setValue(t: Any?, p: KProperty<*>, v: Boolean) {
            Prefs.sp.edit().putBoolean(k, v).apply(); Prefs.dirty = true
        }
    }

    // Ikon
    var iconPack by SP("iconPack", "")
    var iconOverrides by SP("iconOverrides", "{}")

    // Warna dinamis: wallpaper | system | manual
    var colorMode by SP("colorMode", "wallpaper")
    var manualColor by IP("manualColor", 0xFF7C6CFF.toInt())

    // Kaca & blur
    var glass by BP("glass", true)
    var glassBlur by IP("glassBlur", 40)
    var glassAlpha by IP("glassAlpha", 45)

    // Teks label
    var font by SP("font", "sans-serif")
    var labelSize by IP("labelSize", 12)
    var labelShadow by BP("labelShadow", true)
    var showLabels by BP("showLabels", true)

    // Laci aplikasi
    var drawerMode by SP("drawerMode", "az")        // az | category
    var drawerView by SP("drawerView", "grid")      // grid | list
    var sidebar by BP("sidebar", true)

    // Gestur
    var gSwipeUp by SP("gSwipeUp", "drawer")
    var gSwipeDown by SP("gSwipeDown", "search")
    var gDoubleTap by SP("gDoubleTap", "lock")
    var gPinch by SP("gPinch", "settings")
    var gTwoFinger by SP("gTwoFinger", "none")

    // Animasi
    var animPreset by SP("animPreset", "standard")
    var animDuration by IP("animDuration", 320)
    var launchScale by BP("launchScale", true)

    // Badge
    var badgeStyle by SP("badgeStyle", "number")    // number | dot | off
    var badgePos by SP("badgePos", "tr")            // tr | tl | br
    var badgeColor by IP("badgeColor", 0xFFFF3B30.toInt())

    // Widget
    var wClock by BP("wClock", true)
    var wWeather by BP("wWeather", false)
    var wBattery by BP("wBattery", true)
    var wStyle by SP("wStyle", "glass")             // glass | minimal | big
    var clock24 by BP("clock24", true)
    var weatherLat by SP("weatherLat", "")
    var weatherLon by SP("weatherLon", "")

    // Pencarian
    var searchProvider by SP("searchProvider", "google")
    var searchContacts by BP("searchContacts", false)

    // Layout
    var homeItems by SP("homeItems", "[]")
    var dockItems by SP("dockItems", "[]")
    var initDone by BP("initDone", false)

    // Layar utama (gaya Transsion)
    var homePages by SP("homePages", "[]")
    var layoutStyle by SP("layoutStyle", "standard")   // standard | honey
    var gridCols by IP("gridCols", 4)
    var gridRows by IP("gridRows", 6)
    var lockLayout by BP("lockLayout", false)
    var autoAdd by BP("autoAdd", false)
    var showSearch by BP("showSearch", false)
    var sparkle by BP("sparkle", true)
    var theme by SP("theme", "system")                  // system | light | dark
    var iconShape by SP("iconShape", "orig")            // orig | circle | squircle | rounded
    var iconSize by IP("iconSize", 56)
    var textColor by SP("textColor", "auto")            // auto | white | black
    var pageEffect by SP("pageEffect", "slide")         // slide | cube | card | zoom
    var frequent by BP("frequent", true)
    var hiddenApps by SP("hiddenApps", "[]")
}
