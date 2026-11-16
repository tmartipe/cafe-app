package mana.mobile.app.data.local

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import mana.mobile.app.support.InMemorySecureStore

class LocalStorageTest {

    private val uuid = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")

    @Test
    fun installationIdIsGeneratedOnceAndPersisted() {
        val store = InMemorySecureStore()

        val first = InstallationIdProvider(store).get()
        val again = InstallationIdProvider(store).get() // otra instancia: simula reabrir la app

        assertTrue(uuid.matches(first), "UUID aleatorio (v4): $first")
        assertEquals(first, again)
        assertEquals(first, store.values[InstallationIdProvider.KEY])
    }

    @Test
    fun eachInstallationGetsItsOwnId() {
        assertNotEquals(InstallationIdProvider(InMemorySecureStore()).get(), InstallationIdProvider(InMemorySecureStore()).get())
    }

    @Test
    fun sessionRoundTrips() {
        val store = SessionStore(InMemorySecureStore())
        val session = StoredSession("eyJ.a.b", "rt_1", "MEMBERSECRET", SessionUser("0193", 10234, "Ana", false))

        store.save(session)

        assertEquals(session, store.load())
        store.clear()
        assertNull(store.load())
    }

    @Test
    fun corruptSessionIsDiscarded() {
        val secure = InMemorySecureStore().apply { put(SessionStore.KEY, "{no es json") }

        assertNull(SessionStore(secure).load())
        assertNull(secure.get(SessionStore.KEY))
    }

    @Test
    fun sessionNeverPrintsTokens() {
        val session = StoredSession("eyJ.a.b", "rt_secreto", "MEMBERSECRET", SessionUser("0193", 10234, "Ana", false))

        assertTrue("rt_secreto" !in session.toString() && "MEMBERSECRET" !in session.toString())
    }
}
