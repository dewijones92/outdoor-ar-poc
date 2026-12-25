package com.dewijones.outdoorar.ar.capability

enum class InstallAdvice(
    val id: String,
    val text: String,
) {
    NONE(id = "none", text = ""),
    OFFER(
        id = "offer",
        text = "Install Outdoor AR to open it full screen from your home screen. It then works without internet too.",
    ),
    APPLE_STEPS(
        id = "apple-steps",
        text =
            "To open Outdoor AR full screen, like an app: tap Share in Safari, then Add to Home Screen. " +
                "If you can't see Share, look behind the button with three dots. It then works without internet too.",
    ),
    ;

    companion object {
        fun forBrowser(
            canOffer: Boolean,
            isInstalled: Boolean,
            isApplePhone: Boolean,
            wasDismissed: Boolean,
        ): InstallAdvice =
            when {
                isInstalled || wasDismissed -> NONE
                canOffer -> OFFER
                isApplePhone -> APPLE_STEPS
                else -> NONE
            }
    }
}
