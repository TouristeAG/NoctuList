package com.eventmanager.app.data.drive

import com.google.api.client.auth.oauth2.StoredCredential
import com.google.api.client.util.store.FileDataStoreFactory
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The Workspace's own Google credential goes on sign-out and on an organisation switch; the sign-in one stays. */
class WorkspaceCredentialForgetTest {
    @Test
    fun onlyTheWorkspaceCredentialIsRemoved() {
        val dir = Files.createTempDirectory("workspace-credential").toFile()
        try {
            val store = StoredCredential.getDefaultDataStore(FileDataStoreFactory(dir))
            store.set("workspace-directory", StoredCredential().setAccessToken("a").setRefreshToken("r"))
            store.set("firebase-user", StoredCredential().setAccessToken("b").setRefreshToken("s"))

            forgetStoredCredential(dir, "workspace-directory")

            val after = StoredCredential.getDefaultDataStore(FileDataStoreFactory(dir))
            assertNull(after.get("workspace-directory"))
            assertNotNull(after.get("firebase-user"))
            // Nothing stored: no error either.
            forgetStoredCredential(dir, "workspace-directory")
        } finally {
            dir.deleteRecursively()
        }
    }
}
