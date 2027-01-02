package dev.rollinkxx.openhands.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MissionDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: MissionDao

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        dao = db.missionDao()
    }

    @After fun tearDown() {
        db.close()
    }

    @Test fun missionAndWorkersRoundTripPerAccount() = runBlocking {
        val m = Mission("m1", "acc1", "src1", "Judul", "sb1", "Tujuan", "RUNNING", null, 1L, 1L)
        dao.upsertMission(m)
        assertEquals(m, dao.mission("m1", "acc1"))
        assertNull(dao.mission("m1", "acc2"))
        assertEquals(m, dao.latestForSource("src1", "acc1"))

        val w1 = MissionWorker("w1", "acc1", "m1", 0, "kode", "Modul", "Buat modul", "new", null, "STARTING", null, 1L)
        val w2 = MissionWorker("w2", "acc1", "m1", 1, "uji", "Uji", "Tulis uji", "same", "c2", "RUNNING", null, 1L)
        dao.upsertWorkers(listOf(w2, w1))
        assertEquals(listOf("w1", "w2"), dao.workers("m1", "acc1").map { it.id })
        assertEquals(listOf("new", "same"), dao.workers("m1", "acc1").map { it.workspace })
        dao.deleteWorkers("m1", "acc1")
        assertEquals(emptyList<MissionWorker>(), dao.workers("m1", "acc1"))
    }
}
