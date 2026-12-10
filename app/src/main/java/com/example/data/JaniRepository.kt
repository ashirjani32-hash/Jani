package com.example.data

import kotlinx.coroutines.flow.Flow

class JaniRepository(private val database: JaniDatabase) {
    private val memoryDao = database.memoryDao()
    private val historyDao = database.commandHistoryDao()
    private val projectDao = database.projectDao()
    private val reminderDao = database.reminderDao()
    private val logDao = database.activityLogDao()

    val memories: Flow<List<MemoryEntity>> = memoryDao.observeAll()
    val history: Flow<List<CommandHistoryEntity>> = historyDao.observeRecent()
    val projects: Flow<List<ProjectEntity>> = projectDao.observeAll()
    val reminders: Flow<List<ReminderEntity>> = reminderDao.observeAll()
    val activityLogs: Flow<List<ActivityLogEntity>> = logDao.observeRecent()

    suspend fun getMemoriesSnapshot(): List<MemoryEntity> = memoryDao.getAllSnapshot()

    suspend fun searchMemories(query: String): List<MemoryEntity> = memoryDao.search(query)

    suspend fun saveMemory(key: String, content: String, category: String = "Personal"): Long {
        return memoryDao.insert(
            MemoryEntity(key = key.trim(), content = content.trim(), category = category)
        )
    }

    suspend fun updateMemory(memory: MemoryEntity) {
        memoryDao.update(memory.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteMemory(id: Long) {
        memoryDao.deleteById(id)
    }

    suspend fun deleteMemoryByKeyword(keyword: String): Int = memoryDao.deleteByKeyword(keyword)

    suspend fun recordInteraction(
        userInput: String,
        janiResponse: String,
        modeUsed: String,
        language: String
    ) {
        historyDao.insert(
            CommandHistoryEntity(
                userInput = userInput,
                janiResponse = janiResponse,
                modeUsed = modeUsed,
                language = language
            )
        )
    }

    suspend fun clearHistory() = historyDao.clearAll()

    suspend fun saveProject(project: ProjectEntity): Long = projectDao.insert(project)

    suspend fun updateProject(project: ProjectEntity) =
        projectDao.update(project.copy(updatedAt = System.currentTimeMillis()))

    suspend fun deleteProject(id: Long) = projectDao.deleteById(id)

    suspend fun addReminder(title: String, timeLabel: String): Long =
        reminderDao.insert(ReminderEntity(title = title, timeLabel = timeLabel))

    suspend fun toggleReminder(id: Long, done: Boolean) = reminderDao.setDone(id, done)

    suspend fun deleteReminder(id: Long) = reminderDao.deleteById(id)

    suspend fun logActivity(action: String, detail: String, status: String = "OK") {
        logDao.insert(ActivityLogEntity(action = action, detail = detail, status = status))
    }

    suspend fun clearLogs() = logDao.clearAll()
}
