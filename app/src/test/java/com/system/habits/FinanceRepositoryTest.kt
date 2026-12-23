package com.system.habits

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.system.habits.data.AppDatabase
import com.system.habits.data.FinanceLogic
import com.system.habits.data.HabitRepository
import com.system.habits.data.PrefsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FinanceRepositoryTest {
    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: HabitRepository
    private val todayEd: Long = LocalDate.of(2026, 12, 23).toEpochDay()

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val file = File(context.cacheDir, "fin-test-${System.nanoTime()}.preferences_pb"); file.delete()
        val prefs = PrefsRepository(PreferenceDataStoreFactory.create(produceFile = { file }))
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = HabitRepository(db, prefs)
        runBlocking { repo.ensureInitialized() }
    }
    @After fun tearDown() { db.close() }

    private fun setup() = runBlocking {
        repo.completeFinanceSetup(mapOf(
            FinanceLogic.BANK1_ID to 100_000L,
            FinanceLogic.BANK2_ID to 50_000L,
            FinanceLogic.FAMPAY_ID to 0L,
            FinanceLogic.CASH_ID to 20_000L
        ))
    }
    private fun accounts() = runBlocking { repo.financeAccountsOnce() }
    private fun txs() = runBlocking { repo.financeTransactionsOnce() }
    private fun bal(id: String) = FinanceLogic.balanceFor(id, accounts(), txs())
    private fun total() = FinanceLogic.totalBalance(accounts(), txs())

    @Test fun setupRequiresAllFourOpeningsAndRejectsSecondSetup() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repo.completeFinanceSetup(mapOf(FinanceLogic.BANK1_ID to 0L)) }
        }
        setup()
        assertEquals(4, accounts().size)
        assertEquals(170_000L, total())
        assertThrows(IllegalArgumentException::class.java) { setup() }
    }

    @Test fun incomeExpenseOnlySelectedAndTopLeftTotalMatchesSum() {
        setup()
        runBlocking {
            repo.addFinanceIncome(25_000L, FinanceLogic.BANK1_ID, "Salary", todayEd, "pay")
            repo.addFinanceExpense(10_000L, FinanceLogic.CASH_ID, "Food", todayEd, "lunch")
        }
        assertEquals(125_000L, bal(FinanceLogic.BANK1_ID))
        assertEquals(50_000L, bal(FinanceLogic.BANK2_ID))
        assertEquals(10_000L, bal(FinanceLogic.CASH_ID))
        assertEquals(185_000L, total())
        assertEquals(accounts().sumOf { bal(it.id) }, total())
        // flows agree with once reads
        assertEquals(185_000L, FinanceLogic.totalBalance(runBlocking { repo.financeAccountsFlow.first() }, runBlocking { repo.financeTransactionsFlow.first() }))
    }

    @Test fun transferLinkedBothSidesCombinedUnchangedEditAndDelete() {
        setup()
        val before = total()
        val tid = runBlocking { repo.addFinanceTransfer(FinanceLogic.BANK1_ID, FinanceLogic.FAMPAY_ID, 30_000L, todayEd, "move") }
        assertEquals(70_000L, bal(FinanceLogic.BANK1_ID))
        assertEquals(30_000L, bal(FinanceLogic.FAMPAY_ID))
        assertEquals(before, total())
        assertEquals(1, txs().count { it.id == tid })
        // Edit amount 30k -> 40k: both sides update
        val tx = txs().first { it.id == tid }
        runBlocking { repo.saveFinanceTransaction(tx.copy(amountPaise = 40_000L, description = "move2")) }
        assertEquals(60_000L, bal(FinanceLogic.BANK1_ID))
        assertEquals(40_000L, bal(FinanceLogic.FAMPAY_ID))
        assertEquals(before, total())
        // Delete restores both
        runBlocking { repo.deleteFinanceTransaction(tid) }
        assertEquals(100_000L, bal(FinanceLogic.BANK1_ID))
        assertEquals(0L, bal(FinanceLogic.FAMPAY_ID))
        assertEquals(before, total())
        assertEquals(0, txs().size)
    }

    @Test fun transferRejectsSameAccountAndInsufficientFunds() {
        setup()
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repo.addFinanceTransfer(FinanceLogic.BANK1_ID, FinanceLogic.BANK1_ID, 1_000L, todayEd, "") }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repo.addFinanceTransfer(FinanceLogic.FAMPAY_ID, FinanceLogic.CASH_ID, 1L, todayEd, "") }
        }
        assertEquals(0, txs().size)
    }

    @Test fun editIncomeAmountAndCategorySanitizedAndDelete() {
        setup()
        val id = runBlocking { repo.addFinanceIncome(10_000L, FinanceLogic.BANK1_ID, "BogusCategory", todayEd, "x") }
        assertEquals("Other", txs().first { it.id == id }.category)
        val tx = txs().first { it.id == id }
        runBlocking { repo.saveFinanceTransaction(tx.copy(amountPaise = 15_000L, category = "Salary")) }
        assertEquals(115_000L, bal(FinanceLogic.BANK1_ID))
        assertEquals("Salary", txs().first { it.id == id }.category)
        assertEquals(tx.createdAt, txs().first { it.id == id }.createdAt)
        runBlocking { repo.deleteFinanceTransaction(id) }
        assertEquals(100_000L, bal(FinanceLogic.BANK1_ID))
    }

    @Test fun renameAndOpeningBalanceEditRecompute() {
        setup()
        runBlocking { repo.renameFinanceAccount(FinanceLogic.BANK1_ID, "HDFC Main") }
        assertEquals("HDFC Main", accounts().first { it.id == FinanceLogic.BANK1_ID }.name)
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.renameFinanceAccount(FinanceLogic.BANK1_ID, "  ") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.updateFinanceOpeningBalance(FinanceLogic.BANK1_ID, -1L) } }
        runBlocking { repo.updateFinanceOpeningBalance(FinanceLogic.BANK1_ID, 120_000L) }
        assertEquals(120_000L, bal(FinanceLogic.BANK1_ID))
        assertEquals(190_000L, total())
    }

    @Test fun invalidAmountsRejected() {
        setup()
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.addFinanceIncome(0L, FinanceLogic.BANK1_ID, "Salary", todayEd, "") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.addFinanceExpense(-5L, FinanceLogic.BANK1_ID, "Food", todayEd, "") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.addFinanceIncome(100L, "missing", "Salary", todayEd, "") } }
        assertTrue(txs().isEmpty())
    }

    @Test fun backupRoundTripPreservesFinanceRows() {
        setup()
        runBlocking {
            repo.addFinanceIncome(25_000L, FinanceLogic.BANK1_ID, "Salary", todayEd, "pay")
            repo.addFinanceTransfer(FinanceLogic.BANK1_ID, FinanceLogic.CASH_ID, 10_000L, todayEd, "cash out")
            repo.renameFinanceAccount(FinanceLogic.BANK2_ID, "SBI Savings")
        }
        val snap = runBlocking { repo.snapshot() }
        assertEquals(4, snap.financeAccounts.size)
        assertEquals(2, snap.financeTransactions.size)
        val json = com.system.habits.data.Backup.exportJson(snap)
        assertTrue(json.contains("\"financeAccounts\""))
        val restored = com.system.habits.data.Backup.importJson(json)
        assertEquals("SBI Savings", restored.financeAccounts.first { it.id == FinanceLogic.BANK2_ID }.name)
        assertEquals(2, restored.financeTransactions.size)
        assertEquals(195_000L, FinanceLogic.totalBalance(restored.financeAccounts, restored.financeTransactions)) // 170k openings + 25k income; transfer is internal
    }
}
