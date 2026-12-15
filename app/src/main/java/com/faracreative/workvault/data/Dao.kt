package com.faracreative.workvault.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemDao {
    @Query("SELECT * FROM item WHERE deletedAt IS NULL ORDER BY createdAt DESC")
    fun observeActive(): Flow<List<Item>>

    @Query("SELECT * FROM item WHERE deletedAt IS NULL ORDER BY createdAt DESC LIMIT 500")
    suspend fun activeList(): List<Item>

    @Query("SELECT * FROM item WHERE deletedAt IS NULL ORDER BY createdAt DESC")
    suspend fun activeAll(): List<Item>

    @Query("SELECT * FROM item WHERE filePath LIKE '/%'")
    suspend fun withAbsPath(): List<Item>

    @Query("SELECT * FROM item WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<Item>>

    @Query("SELECT * FROM item WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    suspend fun trashList(): List<Item>

    @Query("SELECT * FROM item WHERE id = :id")
    suspend fun byId(id: Long): Item?

    @Query("SELECT * FROM item WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<Item>

    @Insert
    suspend fun insert(item: Item): Long

    @Update
    suspend fun update(item: Item)

    @Query("DELETE FROM item WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM item WHERE sha256 = :sha LIMIT 1")
    suspend fun findBySha(sha: String): Item?

    @Query("SELECT * FROM item WHERE normUrl = :u LIMIT 1")
    suspend fun findByNormUrl(u: String): Item?

    @Query("SELECT * FROM item WHERE kind = 'link' AND deletedAt IS NULL AND createdAt BETWEEN :a AND :b ORDER BY createdAt DESC")
    suspend fun linksBetween(a: Long, b: Long): List<Item>

    @Query("SELECT * FROM item WHERE deletedAt IS NULL AND sub = 'inaproc' AND url IS NOT NULL")
    suspend fun activeInaproc(): List<Item>

    @Query("SELECT * FROM item WHERE enriched = 0 AND deletedAt IS NULL")
    suspend fun pendingEnrich(): List<Item>

    @Query("SELECT * FROM item WHERE deletedAt IS NOT NULL AND deletedAt < :before")
    suspend fun trashOlderThan(before: Long): List<Item>

    @Query("SELECT COUNT(*) FROM item WHERE folder = :f AND deletedAt IS NULL")
    suspend fun countInFolder(f: String): Int

    @Query("UPDATE item SET folder = :to WHERE folder = :from")
    suspend fun renameFolderItems(from: String, to: String)

    @Query("SELECT SUM(size) FROM item WHERE kind = 'file'")
    suspend fun totalBytes(): Long?

    // body
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBody(b: ItemBody)

    @Query("SELECT text FROM item_body WHERE itemId = :id")
    suspend fun bodyFor(id: Long): String?

    @Query("SELECT * FROM item_body WHERE itemId IN (:ids)")
    suspend fun bodies(ids: List<Long>): List<ItemBody>

    @Query("DELETE FROM item_body WHERE itemId = :id")
    suspend fun deleteBody(id: Long)

    // senders
    @Query("SELECT * FROM sender ORDER BY at DESC")
    fun observeSenders(): Flow<List<Sender>>

    @Query("SELECT * FROM sender")
    suspend fun allSenders(): List<Sender>

    @Query("SELECT * FROM sender WHERE itemId = :id ORDER BY at ASC")
    suspend fun sendersFor(id: Long): List<Sender>

    @Insert
    suspend fun insertSender(s: Sender)

    @Query("DELETE FROM sender WHERE itemId = :id")
    suspend fun deleteSenders(id: Long)

    @Query("SELECT i.folder FROM item i JOIN sender s ON s.itemId = i.id WHERE s.name = :name AND s.chat = :chat AND i.deletedAt IS NULL ORDER BY i.createdAt DESC LIMIT 1")
    suspend fun lastFolderForSender(name: String, chat: String): String?

    // price
    @Insert
    suspend fun insertPrice(p: PricePoint)

    @Query("SELECT * FROM price_point WHERE itemId = :id ORDER BY at ASC")
    suspend fun pricesFor(id: Long): List<PricePoint>

    @Query("SELECT * FROM price_point ORDER BY at ASC")
    fun observePrices(): Flow<List<PricePoint>>

    @Query("DELETE FROM price_point WHERE itemId = :id")
    suspend fun deletePrices(id: Long)

    // folders
    @Query("SELECT * FROM folder ORDER BY sortOrder, name")
    fun observeFolders(): Flow<List<Folder>>

    @Query("SELECT * FROM folder ORDER BY sortOrder, name")
    suspend fun folders(): List<Folder>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFolder(f: Folder)

    @Query("DELETE FROM folder WHERE name = :name")
    suspend fun deleteFolder(name: String)

    // fts
    @Query("DELETE FROM item_fts WHERE rowid = :id")
    suspend fun ftsDelete(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun ftsInsert(f: ItemFts)

    @Query("SELECT rowid FROM item_fts WHERE item_fts MATCH :q LIMIT 800")
    suspend fun ftsIds(q: String): List<Long>
}

@Database(
    entities = [Item::class, ItemBody::class, Sender::class, PricePoint::class, Folder::class, ItemFts::class],
    version = 5,
    exportSchema = false,
)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): ItemDao
}
