package com.phi.nance.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.phi.nance.data.local.dao.BudgetDao
import com.phi.nance.data.local.entity.BudgetEntity
import com.phi.nance.domain.model.Budget
import com.phi.nance.domain.repository.BudgetRepository
import com.phi.nance.domain.repository.DuplicateBudgetException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Duplicates are caught by the table's unique index, not by looking first, so two saves
 * at the same moment can't both get through.
 */
class BudgetRepositoryImpl(
    private val dao: BudgetDao
) : BudgetRepository {

    override fun observeBudgetsForMonth(year: Int, month: Int): Flow<List<Budget>> =
        dao.observeForMonth(year, month).map { list -> list.map { it.toDomain() } }

    override suspend fun getBudget(id: Long): Budget? =
        dao.getById(id)?.toDomain()

    override suspend fun addBudget(budget: Budget): Long = try {
        dao.insert(BudgetEntity.fromDomain(budget))
    } catch (e: SQLiteConstraintException) {
        throw DuplicateBudgetException(e)
    }

    override suspend fun updateBudget(budget: Budget): Boolean = try {
        dao.update(BudgetEntity.fromDomain(budget)) > 0
    } catch (e: SQLiteConstraintException) {
        throw DuplicateBudgetException(e)
    }

    override suspend fun deleteBudget(id: Long): Boolean =
        dao.deleteById(id) > 0
}
