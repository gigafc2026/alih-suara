package com.example.notifvoice.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val NotifVoiceTypography: Typography = Typography().run {
    copy(
        titleLarge = titleLarge.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp,
        ),
        titleSmall = titleSmall.copy(
            fontWeight = FontWeight.SemiBold,
            lineHeight = 20.sp,
        ),
        bodySmall = bodySmall.copy(
            lineHeight = 17.sp,
        ),
        labelMedium = labelMedium.copy(
            fontWeight = FontWeight.Medium,
        ),
    )
}
