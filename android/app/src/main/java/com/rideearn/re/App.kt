package com.rideearn.re

import android.app.Application
import androidx.glance.appwidget.updateAll
import com.rideearn.re.data.Repo
import com.rideearn.re.notify.Reminders
import com.rideearn.re.widget.GoalWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

class App : Application() {
    companion object { lateinit var instance: App; private set }

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val repo by lazy { Repo(this) }

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        instance = this
        Reminders.createChannels(this)
        scope.launch {
            repo.settings.distinctUntilChangedBy { listOf(it.preShift, it.postShift, it.weekly) }.collect { Reminders.scheduleAll(this@App, it) }
        }
        scope.launch { repo.stats().debounce(1_200).collect { GoalWidget().updateAll(this@App) } }
    }
}
