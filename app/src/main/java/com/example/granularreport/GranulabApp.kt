package com.example.granularreport

import android.app.Application
import com.example.granularreport.analytics.AnalyticsTracker
import com.example.granularreport.billing.BillingManager
import com.google.firebase.crashlytics.ktx.crashlytics
import com.google.firebase.ktx.Firebase

class GranulabApp : Application() {

    lateinit var billingManager: BillingManager
        private set

    override fun onCreate() {
        super.onCreate()

        // Initialize Firebase Crashlytics
        try {
            Firebase.crashlytics.setCrashlyticsCollectionEnabled(true)
        } catch (_: Exception) {
            // google-services.json not yet configured
        }

        // Initialize Analytics
        AnalyticsTracker.initialize(this)

        // Initialize Billing
        billingManager = BillingManager(this)
        billingManager.initialize()
    }

    override fun onTerminate() {
        super.onTerminate()
        billingManager.destroy()
    }
}
