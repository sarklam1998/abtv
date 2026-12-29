package com.sarklam.abtv

import io.sentry.SentryEvent
import io.sentry.protocol.*
import org.junit.Assert.*
import org.junit.Test

class ReportingTest {
    @Test fun dropsMessageOnlyEvents() {
        assertNull(safeCrash(SentryEvent().apply { message = Message().apply { message = "private text" } }))
    }
    @Test fun keepsCodeLocationWithoutRequestOrRuntimeValues() {
        val frame = SentryStackFrame().apply {
            module = "com.sarklam.abtv.MainActivity"
            function = "onCreate"
            lineno = 30
            contextLine = "synthetic private text"
        }
        val original = SentryEvent().apply {
            request = Request().apply { cookies = "synthetic"; url = "https://example.invalid/?session=test" }
            user = User().apply { username = "synthetic" }
            setExtra("account", "synthetic")
            setExceptions(listOf(SentryException().apply {
                type = "IllegalArgumentException"
                value = "synthetic private text"
                stacktrace = SentryStackTrace(listOf(frame))
            }))
        }
        val clean = requireNotNull(safeCrash(original))
        assertNull(clean.request)
        assertNull(clean.user)
        assertTrue(clean.extras.isNullOrEmpty())
        val error = clean.exceptions!!.single()
        assertEquals("IllegalArgumentException", error.type)
        assertNull(error.value)
        val position = error.stacktrace!!.frames!!.single()
        assertEquals("onCreate", position.function)
        assertEquals(30, position.lineno)
        assertNull(position.contextLine)
    }
}
