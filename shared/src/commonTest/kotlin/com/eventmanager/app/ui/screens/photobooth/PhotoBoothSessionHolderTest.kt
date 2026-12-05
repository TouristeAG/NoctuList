package com.eventmanager.app.ui.screens.photobooth

import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.SessionPhoto
import com.eventmanager.app.photobooth.SessionPhotoStore
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PhotoBoothSessionHolderTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "pb-holder-${System.nanoTime()}")

    @AfterTest fun cleanup() { dir.deleteRecursively() }

    @Test fun keepsOneSessionAndOneTimer() {
        val holder = PhotoBoothSessionHolder(dir)
        assertSame(holder.session, holder.session)
        assertSame(holder.inactivity, holder.inactivity)
    }

    @Test fun purgeLeftoversEmptiesTheSessionFolder() {
        File(dir, SessionPhotoStore.DIR_NAME).apply { mkdirs(); File(this, "old.jpg").writeText("x") }
        PhotoBoothSessionHolder(dir).purgeLeftovers()
        assertTrue(File(dir, SessionPhotoStore.DIR_NAME).listFiles().isNullOrEmpty())
    }

    @Test fun purgeLeftoversOnceNeverDeletesAPhotoOfTheRunningSession() {
        val folder = File(dir, SessionPhotoStore.DIR_NAME).apply { mkdirs() }
        val old = File(folder, "old.jpg").apply { writeText("x") }
        val holder = PhotoBoothSessionHolder(dir)
        holder.purgeLeftoversOnce()
        assertTrue(!old.exists())
        // The root composable runs again after an Android configuration change.
        val current = File(folder, "current.jpg").apply { writeText("y") }
        holder.purgeLeftoversOnce()
        assertTrue(current.exists())
    }

    private var clock = 0L
    private fun timedHolder() = PhotoBoothSessionHolder(dir, clock = { clock })

    private fun PhotoBoothSessionHolder.addPhoto() {
        val (f, t) = store.save("p${session.photos.value.size}", byteArrayOf(1), byteArrayOf(2))!!
        session.add(SessionPhoto("p${session.photos.value.size}", PhotoBoothMode.SINGLE, f, t, 1, 1, 0L))
    }

    @Test fun expiryWithNoFlowEndsTheSessionAndEmptiesTheFolder() {
        val holder = timedHolder()
        holder.addPhoto()
        clock += holder.inactivity.timeoutMs + 1
        holder.checkInactivity()
        assertTrue(holder.session.photos.value.isEmpty())
        assertTrue(File(dir, SessionPhotoStore.DIR_NAME).listFiles().isNullOrEmpty())
    }

    @Test fun expiryWithAFlowAttachedGoesThroughTheFlow() {
        val holder = timedHolder()
        holder.addPhoto()
        var ended = 0
        holder.attachFlow { ended++ }
        clock += holder.inactivity.timeoutMs + 1
        holder.checkInactivity()
        assertEquals(1, ended)
        assertEquals(1, holder.session.photos.value.size)
    }

    @Test fun anEmptySessionNeverExpires() {
        val holder = timedHolder()
        var ended = 0
        holder.attachFlow { ended++ }
        clock += holder.inactivity.timeoutMs * 3
        holder.checkInactivity()
        assertEquals(0, ended)
    }

    @Test fun aBusyFlowPausesTheTimer() {
        val holder = timedHolder()
        holder.addPhoto()
        var ended = 0
        holder.attachFlow { ended++ }
        holder.setBusy(true)
        holder.checkInactivity()
        clock += holder.inactivity.timeoutMs * 2
        holder.checkInactivity()
        assertEquals(0, ended)
        holder.setBusy(false)
        holder.checkInactivity()
        assertEquals(0, ended)
        clock += holder.inactivity.timeoutMs + 1
        holder.checkInactivity()
        assertEquals(1, ended)
    }

    @Test fun theBannerShowsInTheLastMinuteOnly() {
        val holder = timedHolder()
        holder.addPhoto()
        holder.checkInactivity()
        assertNull(holder.bannerSecondsLeft.value)
        clock += holder.inactivity.timeoutMs - 30_000
        holder.checkInactivity()
        assertEquals(30, holder.bannerSecondsLeft.value)
    }

    @Test fun detachingTheFlowFallsBackToEndingTheSessionDirectly() {
        val holder = timedHolder()
        holder.addPhoto()
        val flow: () -> Unit = {}
        holder.attachFlow(flow)
        holder.detachFlow(flow)
        clock += holder.inactivity.timeoutMs + 1
        holder.checkInactivity()
        assertTrue(holder.session.photos.value.isEmpty())
    }
}
