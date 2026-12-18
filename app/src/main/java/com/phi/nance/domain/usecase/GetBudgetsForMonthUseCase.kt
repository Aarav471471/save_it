package com.phi.nance.domain.usecase

import com.phi.nance.domain.model.Budget
import com.phi.nance.domain.repository.BudgetRepository
import kotlinx.coroutines.flow.Flow

class GetBudgetsForMonthUseCase(private val repository: BudgetRepository) {
    /** @param month 1 = January … 12 = December. */
    operator fun invoke(year: Int, month: Int): Flow<List<Budget>> =
        repository.observeBudgetsForMonth(year, month)
}
