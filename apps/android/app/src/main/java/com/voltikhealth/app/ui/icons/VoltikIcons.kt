package com.voltikhealth.app.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector

// Line icons of the Android prototype (docs/_Documentação/Protótipo), 24 x 24, 2 px stroke with
// round ends. Generated from the prototype's SVG paths: circles and rectangles were turned into
// path data. Decorative: the text next to each icon says what it means.

object VoltikIcons {
    val Home: ImageVector by lazy { lineIcon("Home", listOf("M3 11l9-7 9 7", "M5 10v10h14V10")) }
    val Chart: ImageVector by lazy { lineIcon("Chart", listOf("M4 20V10M10 20V4M16 20v-7M22 20H2")) }
    val User: ImageVector by lazy { lineIcon("User", listOf("M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0", "M4 21a8 8 0 0 1 16 0")) }
    val Users: ImageVector by lazy { lineIcon("Users", listOf("M5.5 8a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0", "M2.5 20a6.5 6.5 0 0 1 13 0", "M16 4.5a3.5 3.5 0 0 1 0 7M21.5 20a6.5 6.5 0 0 0-4-6")) }
    val Bell: ImageVector by lazy { lineIcon("Bell", listOf("M6 16V11a6 6 0 0 1 12 0v5l2 2H4z", "M10 20a2 2 0 0 0 4 0")) }
    val Plus: ImageVector by lazy { lineIcon("Plus", listOf("M12 5v14M5 12h14")) }
    val Chev: ImageVector by lazy { lineIcon("Chev", listOf("M9 6l6 6-6 6")) }
    val Back: ImageVector by lazy { lineIcon("Back", listOf("M15 6l-6 6 6 6")) }
    val Wifi: ImageVector by lazy { lineIcon("Wifi", listOf("M2 9a15 15 0 0 1 20 0M5 12.5a10 10 0 0 1 14 0M8.5 16a5 5 0 0 1 7 0"), fill = listOf("M11 19a1 1 0 1 0 2 0a1 1 0 1 0 -2 0")) }
    val Wifioff: ImageVector by lazy { lineIcon("Wifioff", listOf("M2 9a15 15 0 0 1 5-3M22 9a15 15 0 0 0-11-3.9M5 12.5a10 10 0 0 1 3-2M19 12.5a10 10 0 0 0-4-2.3M8.5 16a5 5 0 0 1 7 0M3 3l18 18")) }
    val Warn: ImageVector by lazy { lineIcon("Warn", listOf("M12 3l10 18H2z", "M12 10v5M12 18v.5")) }
    val Check: ImageVector by lazy { lineIcon("Check", listOf("M4 12l5 5L20 6")) }
    val Target: ImageVector by lazy { lineIcon("Target", listOf("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M7 12a5 5 0 1 0 10 0a5 5 0 1 0 -10 0"), fill = listOf("M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0")) }
    val Sensor: ImageVector by lazy { lineIcon("Sensor", listOf("M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0")) }
    val Watch: ImageVector by lazy { lineIcon("Watch", listOf("M10 6h4a3 3 0 0 1 3 3v6a3 3 0 0 1 -3 3h-4a3 3 0 0 1 -3 -3v-6a3 3 0 0 1 3 -3z", "M9 6l1-3h4l1 3M9 18l1 3h4l1-3")) }
    val Logout: ImageVector by lazy { lineIcon("Logout", listOf("M15 4h4v16h-4M10 8l-4 4 4 4M6 12h10")) }
    val Shield: ImageVector by lazy { lineIcon("Shield", listOf("M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z")) }
    val Lock: ImageVector by lazy { lineIcon("Lock", listOf("M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6a2 2 0 0 1 2 -2z", "M8 11V7a4 4 0 0 1 8 0v4")) }
    val Doc: ImageVector by lazy { lineIcon("Doc", listOf("M6 3h8l4 4v14H6z", "M14 3v4h4M9 12h6M9 16h6")) }
    val Heart: ImageVector by lazy { lineIcon("Heart", listOf("M12 20s-8-5-8-11a4.5 4.5 0 0 1 8-3 4.5 4.5 0 0 1 8 3c0 6-8 11-8 11z")) }
    val Edit: ImageVector by lazy { lineIcon("Edit", listOf("M4 20h4L19 9l-4-4L4 16z")) }
    val Cal: ImageVector by lazy { lineIcon("Cal", listOf("M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2z", "M3 10h18M8 3v4M16 3v4")) }
    val ArrowDown: ImageVector by lazy { lineIcon("ArrowDown", listOf("M12 5v12M6 12l6 6 6-6")) }
    val ArrowDR: ImageVector by lazy { lineIcon("ArrowDR", listOf("M7 7l10 10M17 9v8H9")) }
    val ArrowUp: ImageVector by lazy { lineIcon("ArrowUp", listOf("M12 19V7M6 12l6-6 6 6")) }
    val ArrowRight: ImageVector by lazy { lineIcon("ArrowRight", listOf("M5 12h13M12 6l6 6-6 6")) }
    val ArrowUR: ImageVector by lazy { lineIcon("ArrowUR", listOf("M7 17L17 7M9 7h8v8")) }
    val Sun: ImageVector by lazy { lineIcon("Sun", listOf("M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0", "M12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.5 1.5M17.5 17.5L19 19M5 19l1.5-1.5M17.5 6.5L19 5")) }
    val Moon: ImageVector by lazy { lineIcon("Moon", listOf("M20 14A8 8 0 0 1 10 4a8 8 0 1 0 10 10z")) }
    val Refresh: ImageVector by lazy { lineIcon("Refresh", listOf("M4 12a8 8 0 0 1 14-5.3M20 4v5h-5M20 12a8 8 0 0 1-14 5.3M4 20v-5h5")) }
    val Trash: ImageVector by lazy { lineIcon("Trash", listOf("M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3")) }
    val Globe: ImageVector by lazy { lineIcon("Globe", listOf("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M3 12h18M12 3a14 14 0 0 1 0 18M12 3a14 14 0 0 0 0 18")) }
    val Info: ImageVector by lazy { lineIcon("Info", listOf("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M12 11v6M12 7.5v.5")) }
    val Close: ImageVector by lazy { lineIcon("Close", listOf("M6 6l12 12M18 6L6 18")) }
    val Drop: ImageVector by lazy { lineIcon("Drop", listOf("M12 3s7 7.5 7 12a7 7 0 0 1-14 0c0-4.5 7-12 7-12z")) }
    val Bt: ImageVector by lazy { lineIcon("Bt", listOf("M7 7l10 10-5 4V3l5 4L7 17")) }
    val Iris: ImageVector by lazy { lineIcon("Iris", listOf("M17 4.6A9 9 0 1 0 20.2 8"), fill = listOf("M17.9 5.4a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0")) }
}
