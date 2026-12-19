package com.eventmanager.app.onboarding

import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.google.OnboardingHttp

/** Canned Google answers by exact url; an unknown url answers 404. Records every url asked for. */
class FakeOnboardingHttp(val replies: MutableMap<String, HttpReply> = mutableMapOf()) : OnboardingHttp {
    val requested: MutableList<String> = mutableListOf()

    override suspend fun get(url: String): HttpReply {
        requested += url
        return replies[url] ?: HttpReply(404, """{"error":{"code":404,"status":"NOT_FOUND"}}""")
    }
}
