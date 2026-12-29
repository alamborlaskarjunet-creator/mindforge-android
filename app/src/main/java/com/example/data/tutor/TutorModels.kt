package com.example.data.tutor

import org.json.JSONArray
import org.json.JSONObject

enum class TutorAttachmentKind(val label: String) {
    PDF("PDF"),
    TEXT("Text"),
    DOCX("DOCX"),
    IMAGE("Image"),
}

/**
 * Persisted metadata for an attachment linked to a specific AI Tutor message or pending composer draft.
 */
data class TutorAttachment(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val kind: TutorAttachmentKind,
    val sizeBytes: Long,
    val localFilePath: String,
    val pageCount: Int = 0,
    val extractedText: String = "",
    val fromCamera: Boolean = false,
) {
    val formattedSize: String
        get() = when {
            sizeBytes >= 1024L * 1024L -> String.format("%.1f MB", sizeBytes / (1024f * 1024f))
            sizeBytes >= 1024L -> "${sizeBytes / 1024L} KB"
            else -> "$sizeBytes B"
        }

    val badgeText: String
        get() = when {
            kind == TutorAttachmentKind.PDF && pageCount > 0 -> "$pageCount ${if (pageCount == 1) "pg" else "pgs"} • $formattedSize"
            fromCamera -> "Camera • $formattedSize"
            else -> "${kind.label} • $formattedSize"
        }
}

/**
 * Transient payload passed to AiStudyService only when the user explicitly sends a message.
 */
data class TutorAttachmentPayload(
    val displayName: String,
    val mimeType: String,
    val kind: TutorAttachmentKind,
    val inlineBytes: ByteArray? = null,
    val extractedText: String? = null,
)

fun encodeTutorAttachments(items: List<TutorAttachment>): String {
    if (items.isEmpty()) return "[]"
    val arr = JSONArray()
    items.forEach { a ->
        arr.put(
            JSONObject().apply {
                put("id", a.id)
                put("displayName", a.displayName)
                put("mimeType", a.mimeType)
                put("kind", a.kind.name)
                put("sizeBytes", a.sizeBytes)
                put("localFilePath", a.localFilePath)
                put("pageCount", a.pageCount)
                put("fromCamera", a.fromCamera)
                // Keep only a compact preview in DB; full extracted text stays in the private file on disk.
                if (a.extractedText.isNotBlank()) {
                    put("extractedPreview", a.extractedText.take(240))
                }
            }
        )
    }
    return arr.toString()
}

fun decodeTutorAttachments(json: String): List<TutorAttachment> {
    if (json.isBlank() || json == "[]") return emptyList()
    return try {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val kindName = o.optString("kind", TutorAttachmentKind.TEXT.name)
                val kind = runCatching { TutorAttachmentKind.valueOf(kindName) }
                    .getOrDefault(TutorAttachmentKind.TEXT)
                val path = o.optString("localFilePath", "")
                if (path.isBlank()) continue
                add(
                    TutorAttachment(
                        id = o.optString("id", "att_$i"),
                        displayName = o.optString("displayName", "Attachment"),
                        mimeType = o.optString("mimeType", "application/octet-stream"),
                        kind = kind,
                        sizeBytes = o.optLong("sizeBytes", 0L),
                        localFilePath = path,
                        pageCount = o.optInt("pageCount", 0),
                        extractedText = o.optString("extractedPreview", ""),
                        fromCamera = o.optBoolean("fromCamera", false),
                    )
                )
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}
