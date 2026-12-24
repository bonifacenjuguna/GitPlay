package com.gitplay.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GitHubLinksTest {
    @Test
    fun readsTheUsualForms() {
        val repo = DeepLink.Repo("octo", "hello")
        assertEquals(repo, GitHubLinks.parse("https://github.com/octo/hello"))
        assertEquals(repo, GitHubLinks.parse("github.com/octo/hello.git"))
        assertEquals(repo, GitHubLinks.parse("git@github.com:octo/hello.git"))
        assertEquals(DeepLink.Thread("octo", "hello", 7), GitHubLinks.parse("https://github.com/octo/hello/pull/7/files"))
    }

    @Test
    fun ignoresEverythingElse() {
        assertNull(GitHubLinks.parse("octo/hello"))
        assertNull(GitHubLinks.parse("https://example.com/github.com/a/b"))
        assertNull(GitHubLinks.parse("https://github.com/settings"))
    }
}
