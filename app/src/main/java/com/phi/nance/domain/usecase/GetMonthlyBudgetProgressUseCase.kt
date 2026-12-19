package com.phi.nance.domain.usecase

import com.phi.nance.domain.model.Budget
import com.phi.nance.domain.model.BudgetProgress
import com.phi.nance.domain.model.BudgetStatus
import com.phi.nance.domain.model.Category
import com.phi.nance.domain.model.Money
import com.phi.nance.domain.model.MonthlyBudgetProgress
import com.phi.nance.domain.model.Transaction
import com.phi.nance.domain.model.TransactionType
import com.phi.nance.domain.model.money
import com.phi.nance.domain.model.sumOfMoney
import com.phi.nance.domain.repository.BudgetRepository
import com.phi.nance.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import java.util.TimeZone

/**
 * Observes monthly budgets and transactions to emit reactive, minor-unit-precise
 * [MonthlyBudgetProgress] updates whenever budgets or transactions change.
 */
class GetMonthlyBudgetProgressUseCase(
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository
) {

    /**
     * Returns a reactive [Flow] of [MonthlyBudgetProgress] for [year] and 1-based [month] (1..12).
     */
    operator fun invoke(
        year: Int,
        month: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Flow<MonthlyBudgetProgress> {
        require(month in 1..12) { "Month must be between 1 and 12, got $month" }
        val (monthStart, nextMonthStart) = monthBoundsMillis(year, month, timeZone)

        return combine(
            budgetRepository.observeBudgetsForMonth(year, month),
            transactionRepository.getTransactionsByDateRange(monthStart, nextMonthStart)
        ) { budgets, transactions ->
            calculateMonthlyProgress(
                year = year,
                month = month,
                budgets = budgets,
                transactions = transactions,
                timeZone = timeZone
            )
        }
    }

    /**
     * Computes progress for all budgets belonging to ([year], [month]) from [transactions].
     * Enforces local month boundaries, excludes income transactions, and counts each
     * monthly expense once for overall budgets.
     */
    fun calculateMonthlyProgress(
        year: Int,
        month: Int,
        budgets: List<Budget>,
        transactions: List<Transaction>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): MonthlyBudgetProgress {
        require(month in 1..12) { "Month must be between 1 and 12, got $month" }
        val (monthStart, nextMonthStart) = monthBoundsMillis(year, month, timeZone)

        val monthlyExpenses = transactions.filter { tx ->
            tx.type == TransactionType.EXPENSE &&
                tx.timestamp >= monthStart &&
                tx.timestamp < nextMonthStart
        }

        val matchingBudgets = budgets.filter { it.year == year && it.month == month }
        val overallBudget = matchingBudgets.firstOrNull { it.category == null }
        val categoryBudgets = matchingBudgets.filter { it.category != null }

        val totalExpensesThisMonth = monthlyExpenses.sumOfMoney { it.money }

        val overallProgress = overallBudget?.let { budget ->
            calculateBudgetProgress(budget = budget, spent = totalExpensesThisMonth)
        }

        val categoryProgressList = categoryBudgets.map { budget ->
            val targetCategory = budget.category!!
            val categorySpent = monthlyExpenses
                .filter { tx -> matchesCategory(tx, targetCategory) }
                .sumOfMoney { it.money }
            calculateBudgetProgress(budget = budget, spent = categorySpent)
        }

        return MonthlyBudgetProgress(
            year = year,
            month = month,
            overall = overallProgress,
            categoryProgress = categoryProgressList,
            totalExpensesThisMonth = totalExpensesThisMonth
        )
    }

    /**
     * Calculates [BudgetProgress] for a single [budget] given already-aggregated [spent] [Money].
     */
    fun calculateBudgetProgress(budget: Budget, spent: Money): BudgetProgress {
        val allocated = budget.amount
        val remaining = if (spent <= allocated) allocated - spent else Money.ZERO
        val exceeded = if (spent > allocated) spent - allocated else Money.ZERO
        val utilizationPercent = calculateUtilizationPercent(allocated, spent)
        val status = determineStatus(allocated, spent)

        return BudgetProgress(
            budget = budget,
            totalBudget = allocated,
            totalSpent = spent,
            remaining = remaining,
            exceeded = exceeded,
            utilizationPercent = utilizationPercent,
            status = status
        )
    }

    private fun matchesCategory(tx: Transaction, category: Category): Boolean =
        Category.fromSlug(tx.category) == category ||
            tx.category.equals(category.label, ignoreCase = true) ||
            tx.category.equals(category.name, ignoreCase = true)

    companion object {
        private val ONE_HUNDRED = BigDecimal.valueOf(100)
        private val WARNING_THRESHOLD = BigDecimal.valueOf(75)
        private val CRITICAL_THRESHOLD = BigDecimal.valueOf(90)

        /**
         * Returns half-open [startInclusive, endExclusive) epoch millisecond bounds
         * matching [com.phi.nance.data.local.dao.TransactionDao.getTransactionsByDateRange].
         */
        fun monthBoundsMillis(
            year: Int,
            month: Int,
            timeZone: TimeZone = TimeZone.getDefault()
        ): Pair<Long, Long> {
            require(month in 1..12) { "Month must be between 1 and 12, got $month" }
            val startCal = Calendar.getInstance(timeZone).apply {
                clear()
                set(year, month - 1, 1, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startMillis = startCal.timeInMillis
            startCal.add(Calendar.MONTH, 1)
            val endExclusiveMillis = startCal.timeInMillis
            return startMillis to endExclusiveMillis
        }

        internal fun calculateUtilizationPercent(budget: Money, spent: Money): Double {
            if (budget.minorUnits <= 0L) {
                return if (spent.minorUnits > 0L) 100.0 else 0.0
            }
            return BigDecimal.valueOf(spent.minorUnits)
                .multiply(ONE_HUNDRED)
                .divide(BigDecimal.valueOf(budget.minorUnits), 2, RoundingMode.HALF_UP)
                .toDouble()
        }

        /**
         * Evaluates [BudgetStatus] using exact minor-unit cross-multiplication so decimal
         * rounding in [utilizationPercent] never misclassifies threshold boundaries.
         */
        internal fun determineStatus(budget: Money, spent: Money): BudgetStatus {
            val budgetUnits = budget.minorUnits
            val spentUnits = spent.minorUnits

            if (budgetUnits <= 0L) {
                return if (spentUnits > 0L) BudgetStatus.EXCEEDED else BudgetStatus.SAFE
            }
            if (spentUnits > budgetUnits) return BudgetStatus.EXCEEDED
            if (spentUnits == budgetUnits) return BudgetStatus.LIMIT_REACHED

            val spentScaled = BigDecimal.valueOf(spentUnits).multiply(ONE_HUNDRED)
            val budgetBd = BigDecimal.valueOf(budgetUnits)

            return when {
                spentScaled >= budgetBd.multiply(CRITICAL_THRESHOLD) -> BudgetStatus.CRITICAL
                spentScaled >= budgetBd.multiply(WARNING_THRESHOLD) -> BudgetStatus.WARNING
                else -> BudgetStatus.SAFE
            }
        }
    }
}
