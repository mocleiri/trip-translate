package ca.rivulet.triptranslate.data.bookmarks

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A durable snapshot of a translation, or a user-created folder in the bookmark tree. */
@Entity(tableName = "translation_bookmarks", indices = [Index(value = ["parentId", "sortOrder"])])
data class TranslationBookmark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val parentId: Long? = null,
    val name: String,
    val sourceText: String = "",
    val translatedText: String = "",
    val sourceLanguage: String = "",
    val targetLanguage: String = "",
    val isFolder: Boolean = false,
    val sortOrder: Long = 0,
    val url: String = "",
)
