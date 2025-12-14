package com.example.lab4

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.room.*
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

// --- ENTITIES (Таблиці) ---

enum class Status(val label: String) {
    TO_DO("До виконання"),
    IN_PROGRESS("В процесі"),
    POSTPONED("Відкладено"),
    COMPLETED("Виконано")
}

class Converters {
    @TypeConverter fun fromStatus(s: Status): String = s.name
    @TypeConverter fun toStatus(n: String): Status = Status.valueOf(n)
}

@Entity(tableName = "subjects")
data class SubjectEntity(
    @PrimaryKey(autoGenerate = true) val subjectId: Long = 0,
    val name: String,
    val totalLabs: Int,
    val semester: Int = 1
)

@Entity(
    tableName = "lab_works",
    foreignKeys = [ForeignKey(entity = SubjectEntity::class, parentColumns = ["subjectId"], childColumns = ["subjectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("subjectId")]
)
data class LabWorkEntity(
    @PrimaryKey(autoGenerate = true) val labWorkId: Long = 0,
    val subjectId: Long,
    val number: Int,
    val name: String,
    val status: Status = Status.TO_DO,
    val comment: String? = null
)

// --- DAO (Запити до БД) ---

@Dao
interface AppDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubject(subject: SubjectEntity): Long

    @Query("SELECT * FROM subjects ORDER BY name ASC")
    fun getAllSubjects(): Flow<List<SubjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLabWork(labWork: LabWorkEntity)

    @Update
    suspend fun updateLabWork(labWork: LabWorkEntity)

    @Query("SELECT * FROM lab_works WHERE subjectId = :subjectId ORDER BY number ASC")
    fun getLabWorksForSubject(subjectId: Long): Flow<List<LabWorkEntity>>

    @Query("SELECT * FROM lab_works WHERE labWorkId = :id")
    fun getLabWorkById(id: Long): Flow<LabWorkEntity>
}

// --- DATABASE (Налаштування бази) ---

@Database(entities = [SubjectEntity::class, LabWorkEntity::class], version = 1, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null
        fun getDatabase(context: Application): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "task_tracker.db")
                    .fallbackToDestructiveMigration()
                    .addCallback(object : RoomDatabase.Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                val dao = getDatabase(context).appDao()
                                prepopulate(dao)
                            }
                        }
                    })
                    .build().also { INSTANCE = it }
            }
        }

        suspend fun prepopulate(dao: AppDao) {
            val s1 = dao.insertSubject(SubjectEntity(name = "Мобільна розробка", totalLabs = 5))
            dao.insertLabWork(LabWorkEntity(subjectId = s1, number = 1, name = "Kotlin Basics", status = Status.COMPLETED))
            dao.insertLabWork(LabWorkEntity(subjectId = s1, number = 2, name = "UI Layouts", status = Status.IN_PROGRESS))
        }
    }
}

// --- VIEWMODEL (Управління даними) ---

data class LabDetailState(
    val labWork: LabWorkEntity? = null,
    val currentComment: String = "",
    val currentStatus: Status = Status.TO_DO
)

class TaskViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.getDatabase(app).appDao()

    val subjectsState: StateFlow<List<SubjectEntity>> = dao.getAllSubjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var currentSubjectId: Long by mutableStateOf(-1L)

    val labWorksState: StateFlow<List<LabWorkEntity>> = snapshotFlow { currentSubjectId }
        .filter { it != -1L }
        .flatMapLatest { dao.getLabWorksForSubject(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var labDetailState by mutableStateOf(LabDetailState())

    fun setSubject(id: Long) { currentSubjectId = id }

    // --- ФУНКЦІЇ ДОДАВАННЯ ---
    fun addSubject(name: String, totalLabs: Int) {
        viewModelScope.launch {
            dao.insertSubject(SubjectEntity(name = name, totalLabs = totalLabs))
        }
    }

    fun addLabWork(subjectId: Long, name: String, number: Int) {
        viewModelScope.launch {
            dao.insertLabWork(LabWorkEntity(subjectId = subjectId, name = name, number = number))
        }
    }
    // -------------------------

    fun loadLabDetail(id: Long) {
        viewModelScope.launch {
            dao.getLabWorkById(id).collect {
                labDetailState = LabDetailState(it, it.comment.orEmpty(), it.status)
            }
        }
    }

    fun updateStatus(s: Status) { labDetailState = labDetailState.copy(currentStatus = s) }
    fun updateComment(c: String) { labDetailState = labDetailState.copy(currentComment = c) }

    fun saveLab() {
        val lab = labDetailState.labWork ?: return
        viewModelScope.launch {
            dao.updateLabWork(lab.copy(status = labDetailState.currentStatus, comment = labDetailState.currentComment))
        }
    }

    class Factory(private val app: Application) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TaskViewModel(app) as T
        }
    }
}