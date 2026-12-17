package com.alifinance.paymaster

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.alifinance.paymaster.data.AppInitializer
import com.alifinance.paymaster.di.AppScope
import com.alifinance.paymaster.work.Notifier
import com.alifinance.paymaster.work.ScheduleWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class PaymasterApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var notifier: Notifier
    @Inject lateinit var initializer: AppInitializer
    @Inject @AppScope lateinit var scope: CoroutineScope

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        notifier.createChannels()
        scope.launch {
            initializer.initialize()
            ScheduleWorker.enqueue(this@PaymasterApp)
        }
    }
}
