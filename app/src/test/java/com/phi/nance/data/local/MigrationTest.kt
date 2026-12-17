package com.phi.nance.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import com.phi.nance.data.local.entity.BudgetEntity
import com.phi.nance.domain.model.Budget
import com.phi.nance.domain.model.Category
import com.phi.nance.domain.model.Money
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Upgrades a real version 4 database (built from the exported `schemas/.../4.json`) and checks
 * nothing already in it is lost.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    private val dbName = "migration-test.db"
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        file = context.getDatabasePath(dbName),
        driver = AndroidSQLiteDriver(),
        databaseClass = AppDatabase::class
    )

    /** A version 4 database with one transaction, one account and one friend in it. */
    private fun createVersion4Database() {
        helper.createDatabase(4).use { db ->
            db.execSQL(
                "INSERT INTO transactions (id, amount, title, category, note, timestamp, type, recurrence, accountId) " +
                    "VALUES (1, 120.5, 'pizza', 'food', 'friday', 1765000000000, 'EXPENSE', 'MONTHLY', 2)"
            )
            db.execSQL("INSERT INTO accounts (id, name, colorIndex, initialBalance) VALUES (2, 'Wallet', 3, 500.0)")
            db.execSQL(
                "INSERT INTO friends (id, name, amountOwed, note, createdAt, settled) " +
                    "VALUES (3, 'Ravi', 250.0, 'lunch', 1765000000000, 0)"
            )
        }
    }

    /** Runs the app's migrations up to 5 and checks the result matches Room's version 5 schema. */
    private fun migrateToVersion5(): SQLiteConnection =
        helper.runMigrationsAndValidate(5, ALL_MIGRATIONS.toList())

    @Test
    fun `4 to 5 keeps every existing row exactly as it was`() {
        createVersion4Database()

        migrateToVersion5().use { db ->
            db.prepare("SELECT id, amount, title, category, note, timestamp, type, recurrence, accountId FROM transactions").use { row ->
                assertTrue(row.step())
                assertEquals(1L, row.getLong(0))
                assertEquals(120.5, row.getDouble(1), 0.0)
                assertEquals("pizza", row.getText(2))
                assertEquals("food", row.getText(3))
                assertEquals("friday", row.getText(4))
                assertEquals(1765000000000L, row.getLong(5))
                assertEquals("EXPENSE", row.getText(6))
                assertEquals("MONTHLY", row.getText(7))
                assertEquals(2L, row.getLong(8))
                assertFalse(row.step())
            }
            db.prepare("SELECT id, name, colorIndex, initialBalance FROM accounts").use { row ->
                assertTrue(row.step())
                assertEquals(2L, row.getLong(0))
                assertEquals("Wallet", row.getText(1))
                assertEquals(3L, row.getLong(2))
                assertEquals(500.0, row.getDouble(3), 0.0)
                assertFalse(row.step())
            }
            db.prepare("SELECT id, name, amountOwed, note, createdAt, settled FROM friends").use { row ->
                assertTrue(row.step())
                assertEquals(3L, row.getLong(0))
                assertEquals("Ravi", row.getText(1))
                assertEquals(250.0, row.getDouble(2), 0.0)
                assertEquals("lunch", row.getText(3))
                assertEquals(1765000000000L, row.getLong(4))
                assertEquals(0L, row.getLong(5))
                assertFalse(row.step())
            }
            db.prepare("SELECT COUNT(*) FROM budgets").use { row ->
                assertTrue(row.step())
                assertEquals(0L, row.getLong(0))
            }
        }
    }

    @Test
    fun `after the upgrade the unique index blocks a second overall budget in the same month`() {
        createVersion4Database()

        migrateToVersion5().use { db ->
            db.execSQL("INSERT INTO budgets (amountMinor, year, month, category) VALUES (5000000, 2026, 12, '')")

            val duplicate = runCatching {
                db.execSQL("INSERT INTO budgets (amountMinor, year, month, category) VALUES (6000000, 2026, 12, '')")
            }
            assertTrue(duplicate.exceptionOrNull()?.message.orEmpty().contains("UNIQUE constraint failed"))

            // A different month, or the same month with a category, is still fine.
            db.execSQL("INSERT INTO budgets (amountMinor, year, month, category) VALUES (5000000, 2027, 12, '')")
            db.execSQL("INSERT INTO budgets (amountMinor, year, month, category) VALUES (100000, 2026, 12, 'food')")
            db.prepare("SELECT COUNT(*) FROM budgets").use { row ->
                assertTrue(row.step())
                assertEquals(3L, row.getLong(0))
            }
        }
    }

    @Test
    fun `the app's own database setup upgrades a version 4 database and keeps its data`() = runBlocking {
        createVersion4Database()

        // Same builder setup as DatabaseModule: real migrations, no destructive fallback.
        val appDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*ALL_MIGRATIONS)
            .build()

        try {
            assertNotNull(appDb.transactionDao().getById(1))
            assertEquals(listOf("Wallet"), appDb.accountDao().getAll().first().map { it.name })

            appDb.budgetDao().insert(
                BudgetEntity.fromDomain(Budget(amount = Money(500_000), year = 2026, month = 12, category = Category.FOOD))
            )
            assertEquals("food", appDb.budgetDao().observeForMonth(2026, 12).first().single().category)
        } finally {
            appDb.close()
        }
    }
}
