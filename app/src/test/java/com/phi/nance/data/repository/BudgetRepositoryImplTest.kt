package com.phi.nance.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.phi.nance.data.local.AppDatabase
import com.phi.nance.domain.model.Budget
import com.phi.nance.domain.model.Category
import com.phi.nance.domain.model.Money
import com.phi.nance.domain.repository.DuplicateBudgetException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Runs against a real (in-memory) Room database, so the unique index itself is what's tested. */
@RunWith(RobolectricTestRunner::class)
class BudgetRepositoryImplTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: BudgetRepositoryImpl

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
        repository = BudgetRepositoryImpl(db.budgetDao())
    }

    @After
    fun tearDown() = db.close()

    private fun budget(year: Int = 2026, month: Int = 12, category: Category? = null, minor: Long = 1_000_000) =
        Budget(amount = Money(minor), year = year, month = month, category = category)

    private suspend fun month(year: Int = 2026, month: Int = 12) = repository.observeBudgetsForMonth(year, month).first()

    @Test
    fun `a budget is saved and read back unchanged`() = runBlocking {
        val id = repository.addBudget(budget(category = Category.FOOD, minor = 1_234_567))

        assertEquals(budget(category = Category.FOOD, minor = 1_234_567).copy(id = id), repository.getBudget(id))
        assertEquals(listOf(id), month().map { it.id })
    }

    @Test
    fun `the overall budget is stored as an empty category and comes back as null`() = runBlocking {
        val id = repository.addBudget(budget(category = null))

        assertEquals("", db.budgetDao().getById(id)!!.category)
        assertNull(repository.getBudget(id)!!.category)
    }

    @Test
    fun `a month lists the overall budget first, then categories`() = runBlocking {
        repository.addBudget(budget(category = Category.TRANSPORT))
        repository.addBudget(budget(category = null))
        repository.addBudget(budget(category = Category.FOOD))

        assertEquals(listOf(null, Category.FOOD, Category.TRANSPORT), month().map { it.category })
    }

    @Test(expected = DuplicateBudgetException::class)
    fun `a second overall budget in the same month is rejected`() = runBlocking<Unit> {
        repository.addBudget(budget(category = null))
        repository.addBudget(budget(category = null, minor = 2_000_000))
    }

    @Test(expected = DuplicateBudgetException::class)
    fun `a second budget for the same category in the same month is rejected`() = runBlocking<Unit> {
        repository.addBudget(budget(category = Category.FOOD))
        repository.addBudget(budget(category = Category.FOOD, minor = 2_000_000))
    }

    @Test
    fun `a rejected duplicate leaves the first budget as it was`() = runBlocking {
        val id = repository.addBudget(budget(category = Category.FOOD, minor = 1_000_000))
        runCatching { repository.addBudget(budget(category = Category.FOOD, minor = 2_000_000)) }

        assertEquals(Money(1_000_000), repository.getBudget(id)!!.amount)
        assertEquals(1, month().size)
    }

    @Test
    fun `an overall budget and category budgets share a month`() = runBlocking {
        repository.addBudget(budget(category = null))
        repository.addBudget(budget(category = Category.FOOD))
        repository.addBudget(budget(category = Category.BILLS))

        assertEquals(3, month().size)
    }

    @Test
    fun `budgets are kept apart by month and by year`() = runBlocking {
        repository.addBudget(budget(year = 2026, month = 11, category = Category.FOOD))
        repository.addBudget(budget(year = 2026, month = 12, category = Category.FOOD))
        repository.addBudget(budget(year = 2027, month = 12, category = Category.FOOD))
        repository.addBudget(budget(year = 2027, month = 12, category = null))

        assertEquals(1, month(2026, 11).size)
        assertEquals(1, month(2026, 12).size)
        assertEquals(2, month(2027, 12).size)
        assertTrue(month(2027, 1).isEmpty())
    }

    @Test
    fun `a budget can be updated`() = runBlocking {
        val id = repository.addBudget(budget(category = Category.FOOD, minor = 1_000_000))

        assertTrue(repository.updateBudget(budget(category = Category.HEALTH, minor = 750_000).copy(id = id)))

        assertEquals(budget(category = Category.HEALTH, minor = 750_000).copy(id = id), repository.getBudget(id))
    }

    @Test(expected = DuplicateBudgetException::class)
    fun `an update onto a month and category that already has a budget is rejected`() = runBlocking<Unit> {
        repository.addBudget(budget(category = Category.FOOD))
        val id = repository.addBudget(budget(category = Category.BILLS))

        repository.updateBudget(budget(category = Category.FOOD).copy(id = id))
    }

    @Test
    fun `updating or deleting a budget that doesn't exist reports false`() = runBlocking {
        assertFalse(repository.updateBudget(budget().copy(id = 42)))
        assertFalse(repository.deleteBudget(42))
    }

    @Test
    fun `a deleted budget is gone and its slot can be used again`() = runBlocking {
        val id = repository.addBudget(budget(category = null))

        assertTrue(repository.deleteBudget(id))
        assertNull(repository.getBudget(id))
        assertTrue(month().isEmpty())

        repository.addBudget(budget(category = null))
        assertEquals(1, month().size)
    }

    @Test
    fun `the month's flow emits again when a budget is added`() = runBlocking {
        val flow = repository.observeBudgetsForMonth(2026, 12)
        assertTrue(flow.first().isEmpty())

        repository.addBudget(budget(category = Category.FOOD))

        withTimeout(5_000) { flow.first { it.size == 1 } }
        Unit
    }
}
