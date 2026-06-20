package com.afeddigital.trustid.core

import android.util.Log

/**
 * Customizable logger interface for the TrustID SDK.
 * 
 * By default, it logs to Android Logcat. Integrators can provide their own
 * implementation to capture SDK logs into their reporting systems.
 */
interface TrustIDLogger {
    fun d(tag: String, message: String)
    fun i(tag: String, message: String)
    fun w(tag: String, message: String)
    fun e(tag: String, message: String, throwable: Throwable? = null)

    companion object {
        /**
         * Default implementation using standard Android Log
         */
        val Default = object : TrustIDLogger {
            override fun d(tag: String, message: String) {
                Log.d(tag, message)
            }

            override fun i(tag: String, message: String) {
                Log.i(tag, message)
            }

            override fun w(tag: String, message: String) {
                Log.w(tag, message)
            }

            override fun e(tag: String, message: String, throwable: Throwable?) {
                Log.e(tag, message, throwable)
            }
        }
    }
}

/**
 * Global public logger instance used throughout the SDK.
 */
object SDKLogger : TrustIDLogger {
    private var delegate: TrustIDLogger = TrustIDLogger.Default

    fun set(logger: TrustIDLogger) {
        delegate = logger
    }

    override fun d(tag: String, message: String) = delegate.d(tag, message)
    override fun i(tag: String, message: String) = delegate.i(tag, message)
    override fun w(tag: String, message: String) = delegate.w(tag, message)
    override fun e(tag: String, message: String, throwable: Throwable?) = delegate.e(tag, message, throwable)
}

/**
 * Helper to get a consistent tag for SDK logs
 */
fun Any.sdkTag(): String = "TrustID-${this::class.simpleName}"
