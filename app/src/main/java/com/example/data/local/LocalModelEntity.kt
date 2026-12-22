package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "local_models")
data class LocalModelEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val sourceType: String, // "FILE" (SAF URI) or "DOWNLOADED" (internal filesDir path)
    val uriOrPath: String,
    val fileSizeBytes: Long = 0L,
    val quantization: String = "GGUF",
    val paramsLabel: String = "",
    val huggingFaceRepo: String = "",
    val downloadUrl: String = "",
    val contextSize: Int = 2048,
    val threads: Int = 4,
    val temperature: Float = 0.7f,
    val topP: Float = 0.95f,
    val topK: Int = 40,
    val maxTokens: Int = 512,
    val useMlock: Boolean = false,
    val keepAliveInBackground: Boolean = true,
    val chatTemplateOverride: String = "",
    val lastTps: Float = 0f,
    val createdAt: Long = System.currentTimeMillis(),
    val speedProfile: String = "TURBO" // "TURBO", "BALANCED", "QUALITY"
)
