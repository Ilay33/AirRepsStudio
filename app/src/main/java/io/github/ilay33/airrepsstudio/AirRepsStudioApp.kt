package io.github.ilay33.airrepsstudio

import android.app.Application
import android.os.Build
import androidx.core.content.edit
import androidx.glance.appwidget.GlanceAppWidgetManager
import io.github.ilay33.airrepsstudio.widget.AirRepsStudioWidgetReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Holds the one [AppModel] of the process: the screens, the widget and the Quick Settings tile share it. */
class AirRepsStudioApp : Application() {
    companion object {
        /** For drawing code without a context (the app mark in QR codes and posters). */
        lateinit var instance: AirRepsStudioApp
            private set
    }

    /** Created on first use, so the activity can switch on the demo mode (debug builds) before. */
    val model: AppModel by lazy { AppModel(this) }

    /** In-app updates from the GitHub releases. */
    val updater: io.github.ilay33.airrepsstudio.update.Updater by lazy { io.github.ilay33.airrepsstudio.update.Updater(this) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        publishWidgetPreview()
    }

    /** The widget picker shows a rendered preview from Android 15 on. Published once per app version (rate-limited). */
    private fun publishWidgetPreview() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val prefs = getSharedPreferences("widget", 0)
        if (prefs.getInt("previewVersion", 0) == BuildConfig.VERSION_CODE) return
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            val ok = runCatching { GlanceAppWidgetManager(this@AirRepsStudioApp).setWidgetPreviews(AirRepsStudioWidgetReceiver::class) }.isSuccess
            if (ok) prefs.edit { putInt("previewVersion", BuildConfig.VERSION_CODE) }
        }
    }
}

val android.content.Context.studio: AppModel get() = (applicationContext as AirRepsStudioApp).model
val android.content.Context.studioUpdater: io.github.ilay33.airrepsstudio.update.Updater get() = (applicationContext as AirRepsStudioApp).updater
