package vn.kozu.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

tailrec fun Context.hostActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.hostActivity()
        else -> null
    }
