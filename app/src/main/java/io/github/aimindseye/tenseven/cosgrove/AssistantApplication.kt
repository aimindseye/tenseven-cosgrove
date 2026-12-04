package io.github.aimindseye.tenseven.cosgrove

import android.app.Application
import io.github.aimindseye.tenseven.cosgrove.core.AssistantText

/** Binds the app's text to the string resources, so the phone's language is used. */
class AssistantApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AssistantText.t.bindTo(this)
    }
}
