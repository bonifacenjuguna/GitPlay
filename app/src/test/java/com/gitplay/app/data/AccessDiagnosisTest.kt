package com.gitplay.app.data

import com.gitplay.app.data.model.GhInstallation
import com.gitplay.app.data.model.GhOwner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessDiagnosisTest {
    private fun install(login: String, selection: String = "all", vararg perms: Pair<String, String>) =
        GhInstallation(id = 1, account = GhOwner(login), repositorySelection = selection, permissions = perms.toMap())

    private fun explain(code: Int, path: String, installs: List<GhInstallation>?, headers: Map<String, String> = emptyMap()) =
        AccessDiagnosis.explain(code, path, null, { headers[it.lowercase()] }, installs)

    @Test fun notInstalledIsAboutRepositories() {
        val d = explain(404, "/repos/octo/hello", listOf(install("me")))!!
        assertEquals(DenialKind.NOT_INSTALLED, d.kind)
        assertTrue(d.message.contains("@octo"))
    }

    @Test fun selectedRepositoriesOn404() {
        val d = explain(404, "/repos/me/secret", listOf(install("me", "selected", "contents" to "write")))!!
        assertEquals(DenialKind.REPO_NOT_SHARED, d.kind)
    }

    @Test fun missingPermissionIsNamed() {
        val d = explain(
            403, "/repos/me/app/contents/a.txt", listOf(install("me", "all", "contents" to "read")),
            mapOf("x-accepted-github-permissions" to "contents=write"),
        )!!
        assertEquals(DenialKind.PERMISSION, d.kind)
        assertTrue(d.message.contains("Contents"))
        assertTrue(d.message.contains("read and write"))
    }

    @Test fun bothWhenSelectedAndPermissionMissing() {
        val d = explain(
            404, "/repos/me/app/contents/a.txt", listOf(install("me", "selected", "contents" to "read")),
            mapOf("x-accepted-github-permissions" to "contents=write"),
        )!!
        assertEquals(DenialKind.BOTH, d.kind)
    }

    @Test fun anyAcceptedPermissionIsEnough() {
        val d = explain(
            403, "/repos/me/app/issues", listOf(install("me", "all", "pull_requests" to "read")),
            mapOf("x-accepted-github-permissions" to "issues=read; pull_requests=read"),
        )!!
        assertEquals(DenialKind.NO_ACCESS, d.kind) // GitPlay is fine; the account itself can't
    }

    @Test fun ssoAndRateLimit() {
        assertEquals(DenialKind.SSO, explain(403, "/repos/o/r", null, mapOf("x-github-sso" to "required; url=x"))!!.kind)
        assertEquals(DenialKind.RATE_LIMIT, explain(403, "/repos/o/r", null, mapOf("x-ratelimit-remaining" to "0"))!!.kind)
    }

    @Test fun otherCodesAreNotOurs() {
        assertNull(explain(422, "/repos/o/r", null))
        assertEquals(DenialKind.SESSION, explain(401, "/user", null)!!.kind)
    }
}
