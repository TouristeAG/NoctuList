package com.eventmanager.app.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.eventmanager.app.data.models.CloakroomCard
import kotlinx.coroutines.flow.Flow

@Dao
interface CloakroomCardDao {
    @Query("SELECT * FROM cloakroom_cards ORDER BY venueName ASC, number ASC")
    fun getAll(): Flow<List<CloakroomCard>>

    @Query("SELECT * FROM cloakroom_cards WHERE id = :id")
    suspend fun getById(id: Long): CloakroomCard?

    @Query("SELECT * FROM cloakroom_cards WHERE firebaseOrgId = :orgId AND venueName = :venueName AND number = :number LIMIT 1")
    suspend fun getByKey(orgId: String, venueName: String, number: Int): CloakroomCard?

    @Query("SELECT * FROM cloakroom_cards WHERE firebaseOrgId = :orgId")
    suspend fun getAllForOrgOnce(orgId: String): List<CloakroomCard>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(card: CloakroomCard): Long

    @Delete
    suspend fun delete(card: CloakroomCard)

    @Query("DELETE FROM cloakroom_cards")
    suspend fun deleteAll()

    @Query("DELETE FROM cloakroom_cards WHERE firebaseOrgId = :orgId")
    suspend fun deleteAllForOrg(orgId: String)

    @Query("DELETE FROM cloakroom_cards WHERE firebaseOrgId != '' AND firebaseOrgId NOT IN (:orgIds)")
    suspend fun deleteAllNotInOrgs(orgIds: List<String>)

    @Query("UPDATE cloakroom_cards SET firebaseOrgId = :orgId WHERE firebaseOrgId = ''")
    suspend fun backfillEmptyOrgIds(orgId: String)
}
