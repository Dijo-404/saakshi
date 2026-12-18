package saakshi.rider.role

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoleTest {
    @Test
    fun riderAndLenderAreSeparate() {
        assertTrue(Role.RIDER.can(Perm.RIDE))
        assertFalse(Role.RIDER.can(Perm.VERIFY))
        assertFalse(Role.RIDER.can(Perm.SIMULATE))
        assertTrue(Role.LENDER.can(Perm.VERIFY))
        assertFalse(Role.LENDER.can(Perm.RIDE))
        assertFalse(Role.LENDER.can(Perm.SIMULATE))
        assertTrue(Perm.entries.all(Role.TESTER::can))
    }

    @Test
    fun testerOnlyInToolBuilds() {
        assertEquals(listOf(Role.RIDER, Role.LENDER), Role.offered(tools = false))
        assertEquals(Role.entries, Role.offered(tools = true))
        assertNull(Role.of("TESTER", tools = false))
        assertEquals(Role.TESTER, Role.of("TESTER", tools = true))
        assertEquals(Role.LENDER, Role.of("LENDER", tools = false))
        assertNull(Role.of(null))
        assertNull(Role.of("ADMIN"))
    }
}
