package com.gitplay.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeStorage : SpaceStorage {
    val map = HashMap<String, String>()
    override fun get(key: String): String? = map[key]
    override fun put(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
}

class SpaceStoreLogicTest {
    private fun orgs(vararg logins: String) = logins.map { SpaceOrg(it, role = "member") }

    @Test fun startsPersonalAndSavesPerAccount() {
        val fake = FakeStorage()
        val store = SpaceStore(fake, "Bob")
        assertEquals(Space.Personal, store.current.value)
        store.enter(Space.Org("acme"))
        assertEquals("acme", fake.map["space@bob"])
        assertEquals("", fake.map["space_prev@bob"])
        // A new process reads it back.
        assertEquals(Space.Org("acme"), SpaceStore(fake, "bob").current.value)
    }

    @Test fun switchingAccountLoadsTheOtherAccountsSpace() {
        val fake = FakeStorage()
        val store = SpaceStore(fake, "bob")
        store.onOrgsLoaded(orgs("acme"))
        store.enter(Space.Org("acme"))
        store.onAccountChanged("amy")
        assertEquals(Space.Personal, store.current.value)
        assertTrue(store.orgs.value.orgs.isEmpty()) // the previous account's list is gone at once
        store.enter(Space.Org("zeta"))
        store.onAccountChanged("bob")
        assertEquals(Space.Org("acme"), store.current.value)
        assertEquals("acme", store.orgs.value.orgs.first().login) // from the saved copy
        assertEquals(OrgsStatus.LOADING, store.orgs.value.status)
    }

    @Test fun signOutDeletesOnlyThatAccountsKeys() {
        val fake = FakeStorage()
        val store = SpaceStore(fake, "bob")
        store.onOrgsLoaded(orgs("acme"))
        store.enter(Space.Org("acme"))
        store.onAccountChanged("amy")
        store.enter(Space.Org("zeta"))
        store.onAccountChanged("bob")
        store.clearAccount("bob")
        assertTrue(fake.map.keys.none { it.endsWith("@bob") })
        assertEquals("zeta", fake.map["space@amy"])
        assertEquals(Space.Personal, store.current.value)
    }

    @Test fun swapBackReturnsToThePreviousSpaceAndSwapsThePair() {
        val store = SpaceStore(FakeStorage(), "bob")
        store.enter(Space.Org("acme"))
        store.swapBack()
        assertEquals(Space.Personal, store.current.value)
        assertEquals(Space.Org("acme"), store.previous.value)
        store.swapBack()
        assertEquals(Space.Org("acme"), store.current.value)
        assertEquals(Space.Personal, store.previous.value)
    }

    @Test fun swapBackWithNothingBeforeDoesNothing() {
        val store = SpaceStore(FakeStorage(), "bob")
        store.swapBack()
        assertEquals(Space.Personal, store.current.value)
        assertNull(store.previous.value)
    }

    @Test fun anOrgThatIsGoneFallsBackToPersonalOnlyOnceTheListLoaded() {
        val fake = FakeStorage()
        val store = SpaceStore(fake, "bob")
        store.enter(Space.Org("acme"))
        store.onOrgsFailed()
        assertEquals(Space.Org("acme"), store.current.value) // a failed load never flips
        assertEquals(OrgsStatus.FAILED, store.orgs.value.status)
        store.onOrgsLoaded(orgs("other"))
        assertEquals(Space.Personal, store.current.value)
        assertEquals("", fake.map["space@bob"])
        assertNull(store.previous.value)
    }

    @Test fun leavingTheOrgYouViewReturnsToPersonal() {
        val store = SpaceStore(FakeStorage(), "bob")
        store.onOrgsLoaded(orgs("acme", "beta"))
        store.enter(Space.Org("acme"))
        store.onLeft("Acme")
        assertEquals(Space.Personal, store.current.value)
        assertEquals(listOf("beta"), store.orgs.value.orgs.map { it.login })
    }

    @Test fun recentsKeepTheFiveNewestWithoutDuplicates() {
        val store = SpaceStore(FakeStorage(), "bob")
        listOf("a", "b", "c", "d", "e", "f", "a").forEach { store.enter(Space.Org(it)) }
        assertEquals(listOf("a", "f", "e", "d", "c"), store.recents.value)
    }

    @Test fun nobodySignedInSavesNothing() {
        val fake = FakeStorage()
        val store = SpaceStore(fake, null)
        store.enter(Space.Org("acme"))
        assertTrue(fake.map.isEmpty())
    }

    @Test fun requestsAreHeldUntilConsumed() {
        val store = SpaceStore(FakeStorage(), "bob")
        store.request(SpaceRequest(SpaceTarget.PEOPLE, "teams"))
        assertEquals(SpaceTarget.PEOPLE, store.request.value?.target)
        store.consumeRequest()
        assertNull(store.request.value)
    }
}
