package com.phi.nance.domain.usecase

import com.phi.nance.domain.repository.BudgetRepository

class DeleteBudgetUseCase(private val repository: BudgetRepository) {
    /** @return false if there was no budget with that id. */
    suspend operator fun invoke(id: Long): Boolean =
        repository.deleteBudget(id)
}
