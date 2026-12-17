package com.phi.nance.domain.repository

import com.phi.nance.domain.model.Budget
import kotlinx.coroutines.flow.Flow

interface BudgetRepository {
    /** The month's budgets, overall first; emits again whenever they change. */
    fun observeBudgetsForMonth(year: Int, month: Int): Flow<List<Budget>>

    suspend fun getBudget(id: Long): Budget?

    /**
     * @return the new budget's id.
     * @throws DuplicateBudgetException if the month already has this budget.
     */
    suspend fun addBudget(budget: Budget): Long

    /**
     * @return false if there is no budget with that id.
     * @throws DuplicateBudgetException if the change would clash with another budget.
     */
    suspend fun updateBudget(budget: Budget): Boolean

    /** @return false if there is no budget with that id. */
    suspend fun deleteBudget(id: Long): Boolean
}

/** The month already has an overall budget, or a budget for that category. */
class DuplicateBudgetException(cause: Throwable? = null) : Exception(cause)
