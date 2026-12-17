package com.phi.nance.domain.usecase

import com.phi.nance.domain.model.Budget
import com.phi.nance.domain.model.Category
import com.phi.nance.domain.model.Money
import com.phi.nance.domain.repository.BudgetRepository
import com.phi.nance.domain.repository.DuplicateBudgetException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetUseCasesTest {

    private val repository = FakeBudgetRepository()
    private val add = AddBudgetUseCase(repository)
    private val update = UpdateBudgetUseCase(repository)
    private val delete = DeleteBudgetUseCase(repository)

    private fun budget(minor: Long = 1_000_000, year: Int = 2026, month: Int = 12, category: Category? = null) =
        Budget(amount = Money(minor), year = year, month = month, category = category)

    private fun rejected(error: BudgetError) = BudgetResult.Rejected(error)

    @Test
    fun `a valid budget is saved and gets its new id`() = runBlocking {
        val result = add(budget(category = Category.FOOD))

        assertEquals(BudgetResult.Saved(budget(category = Category.FOOD).copy(id = 1)), result)
        assertEquals(1, repository.added.size)
    }

    @Test
    fun `an id passed in to add is ignored`() = runBlocking {
        add(budget().copy(id = 99))

        assertEquals(0L, repository.added.single().id)
    }

    @Test
    fun `zero, negative and too-large amounts are rejected without touching the database`() = runBlocking {
        val tooLarge = BudgetRules.MAX_AMOUNT.minorUnits + 1

        assertEquals(rejected(BudgetError.InvalidAmount), add(budget(minor = 0)))
        assertEquals(rejected(BudgetError.InvalidAmount), add(budget(minor = -100)))
        assertEquals(rejected(BudgetError.InvalidAmount), add(budget(minor = tooLarge)))
        assertEquals(rejected(BudgetError.InvalidAmount), update(budget(minor = 0).copy(id = 1)))
        assertTrue(repository.added.isEmpty())
        assertTrue(repository.updated.isEmpty())
    }

    @Test
    fun `the smallest and largest allowed amounts are accepted`() = runBlocking {
        assertTrue(add(budget(minor = 1)) is BudgetResult.Saved)
        assertTrue(add(budget(minor = BudgetRules.MAX_AMOUNT.minorUnits, month = 11)) is BudgetResult.Saved)
    }

    @Test
    fun `a month outside 1 to 12 is rejected`() = runBlocking {
        assertEquals(rejected(BudgetError.InvalidMonth), add(budget(month = 0)))
        assertEquals(rejected(BudgetError.InvalidMonth), add(budget(month = 13)))
        assertTrue(add(budget(month = 1)) is BudgetResult.Saved)
        assertTrue(add(budget(month = 12)) is BudgetResult.Saved)
    }

    @Test
    fun `a year outside the allowed range is rejected`() = runBlocking {
        assertEquals(rejected(BudgetError.InvalidYear), add(budget(year = 1999)))
        assertEquals(rejected(BudgetError.InvalidYear), add(budget(year = 20026)))
    }

    @Test
    fun `a duplicate reported by the database becomes a Duplicate error`() = runBlocking {
        repository.failWith = DuplicateBudgetException()

        assertEquals(rejected(BudgetError.Duplicate), add(budget()))
        assertEquals(rejected(BudgetError.Duplicate), update(budget().copy(id = 1)))
    }

    @Test
    fun `any other database failure becomes SaveFailed instead of crashing`() = runBlocking {
        repository.failWith = IllegalStateException("disk full")

        assertEquals(rejected(BudgetError.SaveFailed), add(budget()))
        assertEquals(rejected(BudgetError.SaveFailed), update(budget().copy(id = 1)))
    }

    @Test
    fun `updating a budget that exists saves it`() = runBlocking {
        repository.existingIds += 5

        assertEquals(BudgetResult.Saved(budget(minor = 2_000).copy(id = 5)), update(budget(minor = 2_000).copy(id = 5)))
    }

    @Test
    fun `updating a budget that doesn't exist reports NotFound`() = runBlocking {
        assertEquals(rejected(BudgetError.NotFound), update(budget().copy(id = 5)))
    }

    @Test
    fun `delete reports whether there was a budget to delete`() = runBlocking {
        repository.existingIds += 5

        assertTrue(delete(5))
        assertFalse(delete(6))
    }
}

private class FakeBudgetRepository : BudgetRepository {
    val added = mutableListOf<Budget>()
    val updated = mutableListOf<Budget>()
    val existingIds = mutableSetOf<Long>()
    var failWith: Exception? = null

    override fun observeBudgetsForMonth(year: Int, month: Int): Flow<List<Budget>> = flowOf(emptyList())

    override suspend fun getBudget(id: Long): Budget? = null

    override suspend fun addBudget(budget: Budget): Long {
        failWith?.let { throw it }
        added += budget
        return added.size.toLong()
    }

    override suspend fun updateBudget(budget: Budget): Boolean {
        failWith?.let { throw it }
        if (budget.id !in existingIds) return false
        updated += budget
        return true
    }

    override suspend fun deleteBudget(id: Long): Boolean = existingIds.remove(id)
}
