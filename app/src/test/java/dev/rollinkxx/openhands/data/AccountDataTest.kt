package dev.rollinkxx.openhands.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountDataTest {
    @Test
    fun accountsRoundTripWithoutDroppingEncryptedKeys() {
        val input = listOf(
            StoredAccount("a1", "Pribadi", "https://app.all-hands.dev", "enc-1"),
            StoredAccount("a2", "Kantor", "https://cloud.example.com", null),
        )
        val decoded = decodeAccounts(encodeAccounts(input))
        assertEquals(input, decoded)
    }

    @Test
    fun corruptAccountsGiveAnEmptyListInsteadOfThrowing() {
        assertTrue(decodeAccounts("{bukan json").isEmpty())
        assertTrue(decodeAccounts("").isEmpty())
        assertTrue(decodeAccounts(null).isEmpty())
        // Entries without id or server are skipped, duplicates keep the first.
        val raw = """[{"id":"","base_url":"https://x"},{"id":"a","base_url":""},{"id":"a","base_url":"https://x","label":"L"},{"id":"a","base_url":"https://y","label":"Dup"}]"""
        val decoded = decodeAccounts(raw)
        assertEquals(1, decoded.size)
        assertEquals("https://x", decoded[0].baseUrl)
    }

    @Test
    fun shortcutsAreDeduplicatedCappedAndTrimmed() {
        val many = (1..MAX_SHORTCUTS + 3).map { "  prompt $it  " }
        val decoded = decodeShortcuts(encodeShortcuts(listOf("satu", " satu ", "") + many))!!
        assertTrue(decoded.size <= MAX_SHORTCUTS)
        assertEquals(decoded.size, decoded.distinct().size)
        assertFalse("" in decoded)
        assertTrue(decoded.all { it == it.trim() })
    }

    @Test
    fun aStoredEmptyShortcutListStaysEmptyButMissingFallsBack() {
        assertEquals(emptyList<String>(), decodeShortcuts("[]"))
        assertNull(decodeShortcuts(null))
        val long = decodeShortcuts(encodeShortcuts(listOf("x".repeat(MAX_SHORTCUT_CHARS + 50))))!!
        assertEquals(MAX_SHORTCUT_CHARS, long.single().length)
    }

    @Test
    fun lastOptionsRoundTripAndCorruptValueFallsBackToDefaults() {
        val value = NewConversationDefaults(
            repository = "rollinkxx/openhands-android",
            branch = "main",
            llmProfileId = "p1",
            agentProfileId = "a1",
            llmModel = "gpt-5",
            sandboxSpecId = "s1",
            budget = "2.50",
        )
        assertEquals(value, decodeNewConversationDefaults(encodeNewConversationDefaults(value)))
        assertEquals(NewConversationDefaults(), decodeNewConversationDefaults("rusak"))
        assertEquals(NewConversationDefaults(), decodeNewConversationDefaults(null))
    }

    @Test
    fun labelUsesEmailThenGitNameThenHost() {
        assertEquals("a@b.c", accountLabelFor(UserAccount("a@b.c", "nama"), "https://x.dev"))
        assertEquals("nama", accountLabelFor(UserAccount(null, "nama"), "https://x.dev"))
        assertEquals("cloud.example.com", accountLabelFor(null, "https://www.cloud.example.com/"))
    }
}
