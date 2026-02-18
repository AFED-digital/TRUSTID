package com.afeddigital.trustid.sample

import android.app.Application
import timber.log.Timber

class TrustIDSampleApp : Application() {
    override fun onCreate() {
        super.onCreate()

        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
    }
}
