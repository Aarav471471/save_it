package com.phi.nance.domain.usecase

import com.phi.nance.domain.model.Budget
import com.phi.nance.domain.model.BudgetStatus
import com.phi.nance.domain.model.Category
import com.phi.nance.domain.model.Money
import com.phi.nance.domain.model.MonthlyBudgetProgress
import com.phi.nance.domain.model.Transaction
import com.phi.nance.domain.model.TransactionType
import com.phi.nance.domain.repository.BudgetRepository
import com.phi.nance.domain.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class GetMonthlyBudgetProgressUseCaseTest {

    private val budgetRepo = FakeReactiveBudgetRepository()
    private val transactionRepo = FakeReactiveTransactionRepository()
    private val useCase = GetMonthlyBudgetProgressUseCase(budgetRepo, transactionRepo)

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")
    private val ist: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    private fun timestampAt(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 12,
        minute: Int = 0,
        second: Int = 0,
        millis: Int = 0,
        tz: TimeZone = utc
    ): Long = Calendar.getInstance(tz).apply {
        clear()
        set(year, month - 1, day, hour, minute, second)
        set(Calendar.MILLISECOND, millis)
    }.timeInMillis

    private fun expense(
        id: Long = 1L,
        amount: Double,
        category: String = Category.FOOD.label,
        timestamp: Long = timestampAt(2026, 12, 10)
    ) = Transaction(
        id = id,
        amount = amount,
        title = "Tx $id",
        category = category,
        timestamp = timestamp,
        type = TransactionType.EXPENSE
    )

    private fun income(
        id: Long = 100L,
        amount: Double,
        timestamp: Long = timestampAt(2026, 12, 10)
    ) = Transaction(
        id = id,
        amount = amount,
        title = "Income $id",
        category = Category.OTHER.label,
        timestamp = timestamp,
        type = TransactionType.INCOME
    )

    private fun budget(
        id: Long = 1L,
        rupees: Double,
        year: Int = 2026,
        month: Int = 12,
        category: Category? = null
    ) = Budget(
        id = id,
        amount = Money.fromDouble(rupees),
        year = year,
        month = month,
        category = category
    )

    @Test
    fun `overall monthly budget calculates spent, remaining, utilization and status`() {
        val result = useCase.calculateMonthlyProgress(
            year = 2026,
            month = 12,
            budgets = listOf(budget(rupees = 10_000.0)),
            transactions = listOf(
                expense(id = 1, amount = 5_000.0),
                expense(id = 2, amount = 2_500.0, category = Category.TRANSPORT.label)
            ),
            timeZone = utc
        )

        val overall = result.overall!!
        assertEquals(Money.fromDouble(10_000.0), overall.totalBudget)
        assertEquals(Money.fromDouble(7_500.0), overall.totalSpent)
        assertEquals(Money.fromDouble(2_500.0), overall.remaining)
        assertEquals(Money.ZERO, overall.exceeded)
        assertEquals(75.0, overall.utilizationPercent, 0.001)
        assertEquals(BudgetStatus.WARNING, overall.status)
    }

    @Test
    fun `budget status classifies Safe, Warning, Critical, Limit Reached and Exceeded accurately`() {
        val target = budget(rupees = 100.0)

        val safe = useCase.calculateBudgetProgress(target, Money.fromDouble(74.99))
        assertEquals(BudgetStatus.SAFE, safe.status)

        val warningStart = useCase.calculateBudgetProgress(target, Money.fromDouble(75.00))
        assertEquals(BudgetStatus.WARNING, warningStart.status)

        // 89.995% rounds to 90.00 for display but exact minor-unit ratio must stay WARNING
        val thousandBudget = budget(rupees = 1000.0)
        val justBelowCritical = useCase.calculateBudgetProgress(thousandBudget, Money.fromDouble(899.99))
        assertEquals(BudgetStatus.WARNING, justBelowCritical.status)

        val criticalStart = useCase.calculateBudgetProgress(target, Money.fromDouble(90.00))
        assertEquals(BudgetStatus.CRITICAL, criticalStart.status)

        val justBelowLimit = useCase.calculateBudgetProgress(thousandBudget, Money.fromDouble(999.99))
        assertEquals(BudgetStatus.CRITICAL, justBelowLimit.status)

        val exactLimit = useCase.calculateBudgetProgress(target, Money.fromDouble(100.00))
        assertEquals(BudgetStatus.LIMIT_REACHED, exactLimit.status)
        assertEquals(Money.ZERO, exactLimit.remaining)
        assertEquals(Money.ZERO, exactLimit.exceeded)
        assertEquals(100.0, exactLimit.utilizationPercent, 0.001)

        val exceeded = useCase.calculateBudgetProgress(target, Money.fromDouble(125.50))
        assertEquals(BudgetStatus.EXCEEDED, exceeded.status)
        assertEquals(Money.ZERO, exceeded.remaining)
        assertEquals(Money.fromDouble(25.50), exceeded.exceeded)
        assertEquals(125.5, exceeded.utilizationPercent, 0.001)
    }

    @Test
    fun `income transactions are excluded from both overall and category spending`() {
        val result = useCase.calculateMonthlyProgress(
            year = 2026,
            month = 12,
            budgets = listOf(
                budget(id = 1, rupees = 5_000.0, category = null),
                budget(id = 2, rupees = 2_000.0, category = Category.OTHER)
            ),
            transactions = listOf(
                expense(id = 1, amount = 1_000.0, category = Category.FOOD.label),
                income(id = 2, amount = 50_000.0)
            ),
            timeZone = utc
        )

        assertEquals(Money.fromDouble(1_000.0), result.overall!!.totalSpent)
        assertEquals(Money.ZERO, result.categoryProgress.single().totalSpent)
        assertEquals(Money.fromDouble(1_000.0), result.totalExpensesThisMonth)
    }

    @Test
    fun `multiple category budgets aggregate separately while overall counts each expense once`() {
        val result = useCase.calculateMonthlyProgress(
            year = 2026,
            month = 12,
            budgets = listOf(
                budget(id = 1, rupees = 10_000.0, category = null),
                budget(id = 2, rupees = 3_000.0, category = Category.FOOD),
                budget(id = 3, rupees = 2_000.0, category = Category.TRANSPORT)
            ),
            transactions = listOf(
                expense(id = 1, amount = 1_200.0, category = "Food"),
                expense(id = 2, amount = 800.0, category = "FOOD"),
                expense(id = 3, amount = 500.0, category = "transport"),
                // Unbudgeted category should count toward overall, not Food/Transport
                expense(id = 4, amount = 1_500.0, category = Category.BILLS.label)
            ),
            timeZone = utc
        )

        assertEquals(Money.fromDouble(4_000.0), result.overall!!.totalSpent)
        assertEquals(2, result.categoryProgress.size)

        val food = result.categoryProgress.first { it.category == Category.FOOD }
        assertEquals(Money.fromDouble(2_000.0), food.totalSpent)
        assertEquals(Money.fromDouble(1_000.0), food.remaining)
        assertEquals(BudgetStatus.SAFE, food.status)

        val transport = result.categoryProgress.first { it.category == Category.TRANSPORT }
        assertEquals(Money.fromDouble(500.0), transport.totalSpent)
        assertEquals(Money.fromDouble(1_500.0), transport.remaining)
    }

    @Test
    fun `no budget configured returns null overall and empty category list`() {
        val result = useCase.calculateMonthlyProgress(
            year = 2026,
            month = 12,
            budgets = emptyList(),
            transactions = listOf(expense(id = 1, amount = 450.0)),
            timeZone = utc
        )

        assertNull(result.overall)
        assertTrue(result.categoryProgress.isEmpty())
        assertFalse(result.hasAnyBudget)
        assertEquals(Money.fromDouble(450.0), result.totalExpensesThisMonth)
    }

    @Test
    fun `budget with zero expenses reports 0 percent utilization and Safe status`() {
        val result = useCase.calculateMonthlyProgress(
            year = 2026,
            month = 12,
            budgets = listOf(budget(rupees = 5_000.0)),
            transactions = emptyList(),
            timeZone = utc
        )

        val overall = result.overall!!
        assertEquals(Money.ZERO, overall.totalSpent)
        assertEquals(Money.fromDouble(5_000.0), overall.remaining)
        assertEquals(Money.ZERO, overall.exceeded)
        assertEquals(0.0, overall.utilizationPercent, 0.001)
        assertEquals(BudgetStatus.SAFE, overall.status)
    }

    @Test
    fun `transactions outside selected month and year are excluded at exact boundaries`() {
        val decStart = timestampAt(2026, 12, 1, 0, 0, 0, 0, utc)
        val decEndMillis = timestampAt(2026, 12, 31, 23, 59, 59, 999, utc)
        val janStart = timestampAt(2027, 1, 1, 0, 0, 0, 0, utc)
        val novEnd = timestampAt(2026, 11, 30, 23, 59, 59, 999, utc)
        val prevYearDec = timestampAt(2025, 12, 15, 12, 0, 0, 0, utc)

        val result = useCase.calculateMonthlyProgress(
            year = 2026,
            month = 12,
            budgets = listOf(budget(rupees = 5_000.0, year = 2026, month = 12)),
            transactions = listOf(
                expense(id = 1, amount = 100.0, timestamp = novEnd),
                expense(id = 2, amount = 200.0, timestamp = decStart),
                expense(id = 3, amount = 300.0, timestamp = decEndMillis),
                expense(id = 4, amount = 400.0, timestamp = janStart),
                expense(id = 5, amount = 500.0, timestamp = prevYearDec)
            ),
            timeZone = utc
        )

        assertEquals(Money.fromDouble(500.0), result.overall!!.totalSpent)
    }

    @Test
    fun `month boundaries respect local timezone offsets`() {
        // 2026-12-31 19:00:00 UTC is 2027-01-01 00:30:00 in Asia/Kolkata (+05:30)
        val instant = timestampAt(2026, 12, 31, 19, 0, 0, 0, utc)

        val inUtcDec = useCase.calculateMonthlyProgress(
            year = 2026,
            month = 12,
            budgets = listOf(budget(rupees = 1_000.0, year = 2026, month = 12)),
            transactions = listOf(expense(amount = 250.0, timestamp = instant)),
            timeZone = utc
        )
        assertEquals(Money.fromDouble(250.0), inUtcDec.overall!!.totalSpent)

        val inIstDec = useCase.calculateMonthlyProgress(
            year = 2026,
            month = 12,
            budgets = listOf(budget(rupees = 1_000.0, year = 2026, month = 12)),
            transactions = listOf(expense(amount = 250.0, timestamp = instant)),
            timeZone = ist
        )
        assertEquals(Money.ZERO, inIstDec.overall!!.totalSpent)

        val inIstJan = useCase.calculateMonthlyProgress(
            year = 2027,
            month = 1,
            budgets = listOf(budget(rupees = 1_000.0, year = 2027, month = 1)),
            transactions = listOf(expense(amount = 250.0, timestamp = instant)),
            timeZone = ist
        )
        assertEquals(Money.fromDouble(250.0), inIstJan.overall!!.totalSpent)
    }

    @Test
    fun `decimal expenses maintain exact minor-unit arithmetic without float drift`() {
        val result = useCase.calculateMonthlyProgress(
            year = 2026,
            month = 12,
            budgets = listOf(budget(rupees = 100.0)),
            transactions = listOf(
                expense(id = 1, amount = 0.1),
                expense(id = 2, amount = 0.2),
                expense(id = 3, amount = 74.70)
            ),
            timeZone = utc
        )

        val overall = result.overall!!
        assertEquals(Money(7_500), overall.totalSpent)
        assertEquals(Money(2_500), overall.remaining)
        assertEquals(75.0, overall.utilizationPercent, 0.0)
        assertEquals(BudgetStatus.WARNING, overall.status)
    }

    @Test
    fun `flow updates reactively when a transaction is added, updated or deleted`() = runBlocking {
        val initialBudget = budget(id = 1, rupees = 1_000.0, year = 2026, month = 12)
        budgetRepo.setBudgets(listOf(initialBudget))

        val emissions = mutableListOf<MonthlyBudgetProgress>()
        val job = launch(Dispatchers.Unconfined) {
            useCase(2026, 12, utc).collect { emissions.add(it) }
        }

        try {
            val tx1 = expense(id = 1, amount = 500.0, timestamp = timestampAt(2026, 12, 5))
            withTimeout(5_000) {
                transactionRepo.addTransaction(tx1)
                transactionRepo.updateTransaction(tx1.copy(amount = 950.0))
                transactionRepo.deleteTransaction(tx1.copy(amount = 950.0))
            }

            assertTrue(emissions.size >= 4)
            assertEquals(Money.ZERO, emissions.first().overall!!.totalSpent)
            assertTrue(emissions.any { it.overall!!.totalSpent == Money.fromDouble(500.0) })
            assertTrue(
                emissions.any {
                    it.overall!!.totalSpent == Money.fromDouble(950.0) &&
                        it.overall!!.status == BudgetStatus.CRITICAL
                }
            )
            assertEquals(Money.ZERO, emissions.last().overall!!.totalSpent)
        } finally {
            job.cancel()
        }
    }

    @Test
    fun `flow updates reactively when a budget is created, modified or deleted`() = runBlocking {
        val tx = expense(id = 1, amount = 900.0, category = Category.FOOD.label)
        transactionRepo.addTransaction(tx)

        val emissions = mutableListOf<MonthlyBudgetProgress>()
        val job = launch(Dispatchers.Unconfined) {
            useCase(2026, 12, utc).collect { emissions.add(it) }
        }

        try {
            withTimeout(5_000) {
                val bId = budgetRepo.addBudget(budget(id = 0, rupees = 1_000.0, category = Category.FOOD))
                budgetRepo.updateBudget(budget(id = bId, rupees = 800.0, category = Category.FOOD))
                budgetRepo.deleteBudget(bId)
            }

            assertTrue(emissions.size >= 4)
            assertFalse(emissions.first().hasAnyBudget)
            assertTrue(emissions.any { it.categoryProgress.singleOrNull()?.status == BudgetStatus.CRITICAL })
            assertTrue(
                emissions.any {
                    val progress = it.categoryProgress.singleOrNull()
                    progress?.status == BudgetStatus.EXCEEDED &&
                        progress.exceeded == Money.fromDouble(100.0)
                }
            )
            assertTrue(emissions.last().categoryProgress.isEmpty())
        } finally {
            job.cancel()
        }
    }

    @Test
    fun `calculateMonthlyProgress ignores budgets for other months`() {
        val result = useCase.calculateMonthlyProgress(
            year = 2026,
            month = 12,
            budgets = listOf(
                budget(id = 1, rupees = 10_000.0, year = 2026, month = 11),
                budget(id = 2, rupees = 5_000.0, year = 2026, month = 12)
            ),
            transactions = listOf(expense(id = 1, amount = 1_000.0)),
            timeZone = utc
        )

        assertEquals(Money.fromDouble(5_000.0), result.overall!!.totalBudget)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects invalid month below 1`() {
        runBlocking {
            useCase(2026, 0, utc).first()
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects invalid month above 12`() {
        useCase.calculateMonthlyProgress(2026, 13, emptyList(), emptyList(), utc)
    }
}

private class FakeReactiveBudgetRepository : BudgetRepository {
    private val state = MutableStateFlow<List<Budget>>(emptyList())
    private var nextId = 1L

    fun setBudgets(budgets: List<Budget>) {
        state.value = budgets
    }

    override fun observeBudgetsForMonth(year: Int, month: Int): Flow<List<Budget>> =
        state.map { list ->
            list.filter { it.year == year && it.month == month }
                .sortedBy { it.category != null }
        }

    override suspend fun getBudget(id: Long): Budget? = state.value.firstOrNull { it.id == id }

    override suspend fun addBudget(budget: Budget): Long {
        val assignedId = if (budget.id > 0) budget.id else nextId++
        state.value = state.value + budget.copy(id = assignedId)
        return assignedId
    }

    override suspend fun updateBudget(budget: Budget): Boolean {
        if (state.value.none { it.id == budget.id }) return false
        state.value = state.value.map { if (it.id == budget.id) budget else it }
        return true
    }

    override suspend fun deleteBudget(id: Long): Boolean {
        val before = state.value.size
        state.value = state.value.filterNot { it.id == id }
        return state.value.size < before
    }
}

private class FakeReactiveTransactionRepository : TransactionRepository {
    private val state = MutableStateFlow<List<Transaction>>(emptyList())
    private var nextId = 1L

    override fun getAllTransactions(): Flow<List<Transaction>> = state

    override fun getTransactionsByDateRange(start: Long, end: Long): Flow<List<Transaction>> =
        state.map { list -> list.filter { it.timestamp >= start && it.timestamp < end } }

    override suspend fun addTransaction(transaction: Transaction): Long {
        val assignedId = if (transaction.id > 0) transaction.id else nextId++
        state.value = state.value + transaction.copy(id = assignedId)
        return assignedId
    }

    override suspend fun deleteTransaction(transaction: Transaction) {
        state.value = state.value.filterNot { it.id == transaction.id }
    }

    override suspend fun updateTransaction(transaction: Transaction) {
        state.value = state.value.map { if (it.id == transaction.id) transaction else it }
    }
}
