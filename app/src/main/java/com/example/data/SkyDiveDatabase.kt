package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val preview: String,
    val providerLabel: String,
    val messageCount: Int,
    val updatedAt: Long,
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val role: String,
    val content: String,
    val providerLabel: String,
    val createdAt: Long,
)

@Entity(tableName = "user_memories")
data class UserMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val category: String,
    val createdAt: Long,
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC, id ASC")
    fun observeMessages(sessionId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC, id ASC")
    suspend fun getMessages(sessionId: Long): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query(
        "UPDATE chat_sessions SET title = :title, preview = :preview, providerLabel = :providerLabel, " +
            "messageCount = :count, updatedAt = :updatedAt WHERE id = :sessionId"
    )
    suspend fun updateSessionSummary(
        sessionId: Long,
        title: String,
        preview: String,
        providerLabel: String,
        count: Int,
        updatedAt: Long,
    )

    @Query("SELECT * FROM chat_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSession(sessionId: Long): ChatSessionEntity?

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("DELETE FROM chat_sessions")
    suspend fun deleteAllSessions()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM user_memories ORDER BY createdAt DESC")
    fun observeMemories(): Flow<List<UserMemoryEntity>>

    @Query("SELECT * FROM user_memories ORDER BY createdAt DESC")
    suspend fun getAllMemories(): List<UserMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(entity: UserMemoryEntity): Long

    @Query("DELETE FROM user_memories WHERE id = :id")
    suspend fun deleteMemory(id: Long)

    @Query("DELETE FROM user_memories")
    suspend fun clearAllMemories()
}

private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `user_memories` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `content` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }
}

@Database(
    entities = [ChatSessionEntity::class, ChatMessageEntity::class, UserMemoryEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class SkyDiveDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun memoryDao(): MemoryDao

    companion object {
        @Volatile
        private var instance: SkyDiveDatabase? = null

        fun getInstance(context: Context): SkyDiveDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SkyDiveDatabase::class.java,
                    "skydive_chats.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}

class ChatRepository(private val dao: ChatDao) {
    val sessions: Flow<List<ChatSessionSummary>> = dao.observeSessions().map { list ->
        list.map {
            ChatSessionSummary(
                id = it.id,
                title = it.title,
                preview = it.preview,
                providerLabel = it.providerLabel,
                messageCount = it.messageCount,
                updatedAt = it.updatedAt,
            )
        }
    }

    fun observeMessages(sessionId: Long): Flow<List<ChatMessage>> =
        dao.observeMessages(sessionId).map { list ->
            list.map {
                ChatMessage(
                    id = it.id,
                    sessionId = it.sessionId,
                    role = if (it.role == MessageRole.USER.name) MessageRole.USER else MessageRole.ASSISTANT,
                    content = it.content,
                    providerLabel = it.providerLabel,
                    createdAt = it.createdAt,
                )
            }
        }

    suspend fun getMessages(sessionId: Long): List<ChatMessage> =
        dao.getMessages(sessionId).map {
            ChatMessage(
                id = it.id,
                sessionId = it.sessionId,
                role = if (it.role == MessageRole.USER.name) MessageRole.USER else MessageRole.ASSISTANT,
                content = it.content,
                providerLabel = it.providerLabel,
                createdAt = it.createdAt,
            )
        }

    suspend fun createSession(firstUserText: String, providerLabel: String): Long {
        val now = System.currentTimeMillis()
        val title = firstUserText.trim().replace("\n", " ").take(44).ifEmpty { "New voice chat" }
        return dao.insertSession(
            ChatSessionEntity(
                title = title,
                preview = firstUserText.trim().take(90),
                providerLabel = providerLabel,
                messageCount = 0,
                updatedAt = now,
            )
        )
    }

    suspend fun appendMessage(
        sessionId: Long,
        role: MessageRole,
        content: String,
        providerLabel: String,
    ): ChatMessage {
        val now = System.currentTimeMillis()
        val id = dao.insertMessage(
            ChatMessageEntity(
                sessionId = sessionId,
                role = role.name,
                content = content,
                providerLabel = providerLabel,
                createdAt = now,
            )
        )
        val existing = dao.getSession(sessionId)
        val newCount = (existing?.messageCount ?: 0) + 1
        val title = if (existing == null || existing.title == "New voice chat") {
            content.trim().replace("\n", " ").take(44).ifEmpty { "Voice chat" }
        } else {
            existing.title
        }
        dao.updateSessionSummary(
            sessionId = sessionId,
            title = title,
            preview = content.trim().replace("\n", " ").take(96),
            providerLabel = providerLabel,
            count = newCount,
            updatedAt = now,
        )
        return ChatMessage(
            id = id,
            sessionId = sessionId,
            role = role,
            content = content,
            providerLabel = providerLabel,
            createdAt = now,
        )
    }

    suspend fun deleteSession(sessionId: Long) = dao.deleteSession(sessionId)

    suspend fun deleteAllSessions() = dao.deleteAllSessions()
}

class MemoryRepository(private val dao: MemoryDao) {
    val memories: Flow<List<UserMemoryItem>> = dao.observeMemories().map { list ->
        list.map { UserMemoryItem(it.id, it.content, it.category, it.createdAt) }
    }

    suspend fun getAll(): List<UserMemoryItem> =
        dao.getAllMemories().map { UserMemoryItem(it.id, it.content, it.category, it.createdAt) }

    suspend fun addMemory(content: String, category: String = "Personal"): Long {
        return dao.insertMemory(
            UserMemoryEntity(
                content = content.trim(),
                category = category,
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun deleteMatching(query: String): Int {
        val matches = dao.getAllMemories().filter { it.content.contains(query, ignoreCase = true) }
        matches.forEach { dao.deleteMemory(it.id) }
        return matches.size
    }

    suspend fun deleteMemory(id: Long) = dao.deleteMemory(id)

    suspend fun clearAll() = dao.clearAllMemories()
}
