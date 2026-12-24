package com.gitplay.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AdminRulesTest {
    @Test
    fun onlyPublicKeys() {
        assertNull(AdminRules.publicKeyProblem("ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIabc me@phone"))
        assertNotNull(AdminRules.publicKeyProblem("-----BEGIN OPENSSH PRIVATE KEY-----"))
    }

    @Test
    fun namesAndAddresses() {
        assertNull(AdminRules.topicProblem("jetpack-compose"))
        assertNotNull(AdminRules.topicProblem("Has Space"))
        assertNotNull(AdminRules.variableNameProblem("GITHUB_TOKEN"))
        assertNotNull(AdminRules.webhookProblem("example.com"))
        assertEquals(Role.WRITE, Role.from("write"))
        assertEquals(Role.READ, Role.from("pull"))
    }
}
