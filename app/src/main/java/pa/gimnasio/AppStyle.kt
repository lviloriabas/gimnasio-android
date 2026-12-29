package pa.gimnasio

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

// Keep Material's scalable type sizes, line heights and tracking. System sans
// supplies platform fallback glyphs and tabular figures keep columns steady.
private fun TextStyle.appStyle(weight:FontWeight?=fontWeight)=copy(
    fontFamily=FontFamily.SansSerif,fontWeight=weight,fontFeatureSettings="tnum"
)
internal val gymTypography=Typography().run {
    copy(
        displaySmall=displaySmall.appStyle(FontWeight.Bold),
        headlineMedium=headlineMedium.appStyle(FontWeight.Bold),
        headlineSmall=headlineSmall.appStyle(FontWeight.Bold),
        titleLarge=titleLarge.appStyle(FontWeight.SemiBold),
        titleMedium=titleMedium.appStyle(FontWeight.SemiBold),
        titleSmall=titleSmall.appStyle(),
        bodyLarge=bodyLarge.appStyle(),bodyMedium=bodyMedium.appStyle(),bodySmall=bodySmall.appStyle(),
        labelLarge=labelLarge.appStyle(),labelMedium=labelMedium.appStyle(),labelSmall=labelSmall.appStyle()
    )
}
