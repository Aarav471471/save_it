package com.phi.nance.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.phi.nance.data.local.entity.BudgetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetDao {

    /** The month's budgets, overall first (its category is the empty string), then by category. */
    @Query("SELECT * FROM budgets WHERE year = :year AND month = :month ORDER BY category")
    fun observeForMonth(year: Int, month: Int): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE id = :id")
    suspend fun getById(id: Long): BudgetEntity?

    /**
     * ABORT rather than REPLACE: a second budget for the same month and category must fail,
     * not silently overwrite the first.
     * @throws android.database.sqlite.SQLiteConstraintException if that budget already exists.
     */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: BudgetEntity): Long

    /**
     * @return the number of rows updated, 0 if there is no budget with that id.
     * @throws android.database.sqlite.SQLiteConstraintException if the change would duplicate
     * another budget of the same month and category.
     */
    @Update(onConflict = OnConflictStrategy.ABORT)
    suspend fun update(entity: BudgetEntity): Int

    /** @return the number of rows deleted, 0 if there is no budget with that id. */
    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}
