package dev.rollinkxx.openhands.ui

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The mechanism behind the red instrumented tests
 * `ChatScrollTest.pesanYangTumbuhDiTempatIkutMengikutiKeBawah` and the file-changes card case.
 *
 * Everything here runs through the production [buildEntries] and the production [latestRowKey]; no
 * copy of the key formula lives in this file, so a change in `ChatLogic` cannot leave the test green
 * against a formula nobody uses any more.
 *
 * The two rows that grow in place are the ones the pre-fix follow effect could not see
 * (`LaunchedEffect(entries.size, entries.lastOrNull()?.id)`): a streaming answer keeps the same event
 * id and row count, and a file-changes card keeps the same id with an empty text. Both change only
 * content that key did not include.
 */
class ChatScrollKeysTest {

    private fun message(id: String, role: String, text: String): JSONObject = JSONObject()
        .put("id", id)
        .put("kind", "MessageEvent")
        .put("llm_message", JSONObject()
            .put("role", role)
            .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text))))

    private fun fileWrite(id: String, command: String, path: String): JSONObject = JSONObject()
        .put("id", id)
        .put("kind", "ActionEvent")
        .put("tool_name", "file_editor")
        .put("action", JSONObject().put("command", command).put("path", path))

    private fun key(entries: List<ChatEntry>): String =
        latestRowKey(entries, outgoingLastId = null, showTyping = false)

    @Test
    fun growingAnswerChangesTheKeyOnlyBecauseOfTheText() {
        val short = buildEntries(
            listOf(message("m1", "user", "Halo"), message("m2", "assistant", "Jawaban sedang mengalir.")),
        )
        val grown = buildEntries(
            listOf(
                message("m1", "user", "Halo"),
                message("m2", "assistant", (1..40).joinToString("\n") { "baris $it dari 40" }),
            ),
        )

        // The two keys of the pre-fix effect are unchanged: that is why it never ran again.
        assertEquals("jumlah baris tidak berubah", short.size, grown.size)
        assertEquals("id baris terbaru tidak berubah", short.last().id, grown.last().id)

        assertNotEquals("kunci produksi harus berubah saat teks tumbuh", key(short), key(grown))
    }

    /**
     * The file-changes card collects every write of one agent turn into a single row with a stable id
     * and an empty text, so only `files` can tell the key that the card grew. Proven through
     * [buildEntries] instead of a hand-built row: the merge in `addToGroup` is what keeps the id
     * stable.
     */
    @Test
    fun fileChangesCardGrowthChangesTheKey() {
        val oneFile = buildEntries(
            listOf(message("m1", "user", "Tulis berkas"), fileWrite("a1", "create", "satu.kt")),
        )
        val twoFiles = buildEntries(
            listOf(
                message("m1", "user", "Tulis berkas"),
                fileWrite("a1", "create", "satu.kt"),
                fileWrite("a2", "create", "dua.kt"),
            ),
        )

        val cardBefore = oneFile.last()
        val cardAfter = twoFiles.last()
        assertEquals("baris terakhir harus kartu berkas", EntryKind.FILE_CHANGES, cardAfter.kind)
        assertEquals("id kartu tidak berubah", cardBefore.id, cardAfter.id)
        assertEquals("teks kartu tetap kosong", cardBefore.text.length, cardAfter.text.length)
        assertEquals("kartu pertama satu berkas", 1, cardBefore.files.size)
        assertEquals("kartu kedua dua berkas", 2, cardAfter.files.size)

        assertNotEquals(
            "kunci produksi harus berubah saat kartu berkas bertambah",
            key(oneFile),
            key(twoFiles),
        )
    }

    @Test
    fun aNewRowChangesTheKey() {
        val before = buildEntries(listOf(message("m1", "user", "Halo")))
        val after = buildEntries(listOf(message("m1", "user", "Halo"), message("m2", "assistant", "Selesai.")))

        assertTrue("baris bertambah", after.size > before.size)
        assertNotEquals("kunci produksi harus berubah saat baris baru datang", key(before), key(after))
    }

    /** Loading older rows prepends content, so the key must not change or the list would jump. */
    @Test
    fun olderRowsDoNotChangeTheKey() {
        val page = buildEntries(listOf(message("m2", "user", "Halo"), message("m3", "assistant", "Selesai.")))
        val withOlder = buildEntries(
            listOf(
                message("m0", "user", "Lebih lama"),
                message("m1", "assistant", "Lama"),
                message("m2", "user", "Halo"),
                message("m3", "assistant", "Selesai."),
            ),
        )

        assertTrue("baris bertambah di depan", withOlder.size > page.size)
        assertEquals("kunci produksi tidak boleh berubah saat memuat pesan lama", key(page), key(withOlder))
    }
}
