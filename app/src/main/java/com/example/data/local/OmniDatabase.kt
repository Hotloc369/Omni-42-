package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [ChatEntity::class, MessageEntity::class, LocalModelEntity::class],
    version = 4,
    exportSchema = false
)
abstract class OmniDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun localModelDao(): LocalModelDao

    companion object {
        @Volatile
        private var INSTANCE: OmniDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_models` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `uriOrPath` TEXT NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `quantization` TEXT NOT NULL,
                        `paramsLabel` TEXT NOT NULL,
                        `huggingFaceRepo` TEXT NOT NULL,
                        `downloadUrl` TEXT NOT NULL,
                        `contextSize` INTEGER NOT NULL,
                        `threads` INTEGER NOT NULL,
                        `temperature` REAL NOT NULL,
                        `topP` REAL NOT NULL,
                        `topK` INTEGER NOT NULL,
                        `maxTokens` INTEGER NOT NULL,
                        `useMlock` INTEGER NOT NULL,
                        `keepAliveInBackground` INTEGER NOT NULL,
                        `chatTemplateOverride` TEXT NOT NULL,
                        `lastTps` REAL NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `chats` ADD COLUMN `memorySummary` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `chats` ADD COLUMN `summarizedUpToMsgId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `actionsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `local_models` ADD COLUMN `speedProfile` TEXT NOT NULL DEFAULT 'TURBO'")
            }
        }

        fun getDatabase(context: Context): OmniDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    OmniDatabase::class.java,
                    "omni_database"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                    .addCallback(DatabaseCallback())
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private class DatabaseCallback : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                CoroutineScope(Dispatchers.IO).launch {
                    populateInitialData(INSTANCE)
                }
            }

            private suspend fun populateInitialData(database: OmniDatabase?) {
                val dao = database?.chatDao() ?: return
                val now = System.currentTimeMillis()

                val chatId1 = dao.insertChat(
                    ChatEntity(
                        title = "Включи фонарик",
                        timestamp = now
                    )
                )

                dao.insertMessage(
                    MessageEntity(
                        chatId = chatId1,
                        role = "user",
                        content = "Включи фонарик",
                        timestamp = now - 50000
                    )
                )

                dao.insertMessage(
                    MessageEntity(
                        chatId = chatId1,
                        role = "assistant",
                        content = "Готово. Скажите «выключи», когда он больше не нужен.",
                        timestamp = now - 45000,
                        hasAction = true,
                        actionType = "FLASHLIGHT",
                        actionTitle = "Фонарик",
                        actionStatusText = "Включён",
                        actionSuccess = true,
                        actionIconKey = "flashlight",
                        actionDetail = "ON"
                    )
                )

                dao.insertMessage(
                    MessageEntity(
                        chatId = chatId1,
                        role = "user",
                        content = "Открой YouTube",
                        timestamp = now - 35000
                    )
                )

                dao.insertMessage(
                    MessageEntity(
                        chatId = chatId1,
                        role = "assistant",
                        content = "",
                        timestamp = now - 30000,
                        hasAction = true,
                        actionType = "OPEN_APP",
                        actionTitle = "YouTube",
                        actionStatusText = "Открыто",
                        actionSuccess = true,
                        actionIconKey = "youtube",
                        actionDetail = "com.google.android.youtube"
                    )
                )

                dao.insertMessage(
                    MessageEntity(
                        chatId = chatId1,
                        role = "user",
                        content = "Что такое API-ключ простыми словами?",
                        timestamp = now - 20000
                    )
                )

                dao.insertMessage(
                    MessageEntity(
                        chatId = chatId1,
                        role = "assistant",
                        content = "API-ключ — это пароль для программы. Он подтверждает, что запросы к ИИ идут от вас, поэтому его нельзя никому показывать.",
                        timestamp = now - 15000,
                        hasAction = false
                    )
                )

                dao.insertChat(ChatEntity(title = "Что такое API-ключ", timestamp = now - 100000))
                dao.insertChat(ChatEntity(title = "Идеи для ужина", timestamp = now - 200000))
                dao.insertChat(ChatEntity(title = "План поездки", timestamp = now - 300000))
                dao.insertChat(ChatEntity(title = "Резюме: правки", timestamp = now - 400000))
                dao.insertChat(ChatEntity(title = "Будильник на 7:00", timestamp = now - 500000))
            }
        }
    }
}
