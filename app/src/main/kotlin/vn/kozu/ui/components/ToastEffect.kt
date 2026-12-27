package vn.kozu.ui.components

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext

@Composable
fun ToastEffect(message: String?) {
    val context = LocalContext.current.applicationContext
    LaunchedEffect(message) {
        if (!message.isNullOrBlank()) Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}
