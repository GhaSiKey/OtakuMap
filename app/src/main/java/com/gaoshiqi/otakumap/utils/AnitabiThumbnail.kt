package com.gaoshiqi.otakumap.utils

// Anitabi sometimes appends its first plan parameter with '&' to a WebP path.
// Only match the two observed point paths; never rewrite existing queries or signed URLs.
private val brokenThumbnail = Regex(
    """https://image\.anitabi\.cn/(?:points/[0-9]+|user/[0-9]+/bangumi/[0-9]+/points)/[A-Za-z0-9_-]+\.webp&plan=h160"""
)

internal fun normalizeAnitabiThumbnail(url: String): String =
    if (url.endsWith(".webp&plan=h160") && brokenThumbnail.matches(url)) {
        url.substringBeforeLast('&') + "?plan=h160"
    } else {
        url
    }
