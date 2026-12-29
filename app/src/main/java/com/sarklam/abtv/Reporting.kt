package com.sarklam.abtv

import android.app.Application
import io.sentry.SentryEvent
import io.sentry.android.core.SentryAndroid
import io.sentry.protocol.SentryException
import io.sentry.protocol.SentryStackFrame
import io.sentry.protocol.SentryStackTrace

class AbtvApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG || BuildConfig.SENTRY_DSN.isBlank()) return
        runCatching {
            SentryAndroid.init(this) { options ->
                options.dsn = BuildConfig.SENTRY_DSN
                options.setSendDefaultPii(false)
                options.setEnableAutoSessionTracking(false)
                options.setEnableScopePersistence(false)
                options.setAttachScreenshot(false)
                options.setAttachViewHierarchy(false)
                options.setAttachAnrThreadDump(false)
                options.setAttachThreads(false)
                options.setSendClientReports(false)
                options.setBeforeBreadcrumb { _, _ -> null }
                options.setBeforeSendTransaction { _, _ -> null }
                options.setBeforeSend { event, _ -> safeCrash(event) }
            }
        }
    }
}

// Construct a new event instead of trying to redact arbitrary strings from SDK integrations.
internal fun safeCrash(event: SentryEvent): SentryEvent? {
    val exceptions = event.exceptions.orEmpty().map { cause ->
        SentryException().apply {
            type = cause.type
            module = cause.module
            stacktrace = SentryStackTrace(cause.stacktrace?.frames.orEmpty().map { frame ->
                SentryStackFrame().apply {
                    module = frame.module
                    function = frame.function
                    lineno = frame.lineno
                }
            })
        }
    }
    if (exceptions.isEmpty()) return null
    return SentryEvent(event.timestamp).apply {
        eventId = event.eventId
        level = event.level
        platform = "java"
        release = "${BuildConfig.APPLICATION_ID}@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}"
        environment = "production"
        setExceptions(exceptions)
    }
}
