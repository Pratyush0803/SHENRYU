package app.shenryu.core.storage.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "library_entries",
    indices = [
        Index(value = ["isAnime", "mediaId"], unique = true),
        Index(value = ["status"]),
        Index(value = ["updatedAtMs"]),
    ],
)
data class LibraryEntryEntity(
    @PrimaryKey val entryKey: String,
    val mediaId: Int,
    val isAnime: Boolean,
    val title: String,
    val status: String,
    val progress: Int,
    val score: Int,
    val repeat: Int,
    val notes: String?,
    val isFav: Boolean,
    val updatedAtMs: Long,
    val mediaJson: String,
    val pendingTrackerSync: Boolean = false,
    val lastNotifiedNumber: Float = 0f,
)

@Entity(tableName = "custom_categories")
data class CustomCategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "library_entry_categories",
    primaryKeys = ["entryKey", "categoryId"],
    foreignKeys = [
        ForeignKey(
            entity = LibraryEntryEntity::class,
            parentColumns = ["entryKey"],
            childColumns = ["entryKey"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = CustomCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("entryKey"), Index("categoryId")],
)
data class LibraryEntryCategoryCrossRef(
    val entryKey: String,
    val categoryId: String,
)

@Entity(tableName = "category_order")
data class CategoryOrderEntity(
    @PrimaryKey val categoryKey: String,
    val position: Int,
)

data class LibraryEntryWithCategories(
    @Embedded val entry: LibraryEntryEntity,
    @Relation(
        parentColumn = "entryKey",
        entityColumn = "id",
        associateBy = Junction(
            value = LibraryEntryCategoryCrossRef::class,
            parentColumn = "entryKey",
            entityColumn = "categoryId",
        ),
    )
    val categories: List<CustomCategoryEntity>,
)

// Separate rows allow one provider to acknowledge a change while another retries.
@Entity(tableName = "tracker_outbox")
data class TrackerOperation(
    @PrimaryKey(autoGenerate = true) val sequence: Long = 0,
    val entryKey: String,
    val mal: Boolean,
    val owner: Int,
    val payload: String,
)
