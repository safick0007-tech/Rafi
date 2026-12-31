package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class LocalStudioRepository(
    private val dao: StudioDao,
    val settingsStore: LocalSettingsStore
) {
    val settingsFlow = settingsStore.settings

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(14)}"

    fun observeProjects(): Flow<List<ProjectDoc>> =
        dao.observeProjects().map { list ->
            list.map {
                ProjectDoc(
                    id = it.id,
                    title = it.title,
                    niche = it.niche,
                    targetLanguage = it.targetLanguage,
                    summary = it.summary,
                    mode = it.mode,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt
                )
            }
        }

    fun observeMessages(projectId: String): Flow<List<ChatMessageDoc>> =
        dao.observeMessages(projectId).map { list ->
            list.map {
                ChatMessageDoc(
                    id = it.id,
                    projectId = it.projectId,
                    sender = it.sender,
                    agentId = it.agentId,
                    text = it.text,
                    language = it.language,
                    createdAt = it.createdAt
                )
            }
        }

    fun observeArtifacts(projectId: String): Flow<List<ProductionArtifactDoc>> =
        dao.observeArtifacts(projectId).map { list ->
            list.map {
                ProductionArtifactDoc(
                    id = it.id,
                    projectId = it.projectId,
                    category = it.category,
                    title = it.title,
                    agentId = it.agentId,
                    content = it.content,
                    score = it.score,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt
                )
            }
        }

    suspend fun createProject(
        title: String,
        niche: String = "",
        targetLanguage: TargetLanguage = TargetLanguage.AUTO,
        mode: MeetingMode = MeetingMode.QUICK
    ): String {
        val now = System.currentTimeMillis()
        val id = newId("proj")
        dao.insertProject(
            ProjectEntity(
                id = id,
                title = title.trim().ifBlank { "Untitled Video" }.take(100),
                niche = niche.trim().take(120),
                targetLanguage = targetLanguage.wireValue,
                summary = "",
                mode = mode.wireValue,
                createdAt = now,
                updatedAt = now
            )
        )
        return id
    }

    suspend fun updateProject(
        projectId: String,
        title: String? = null,
        niche: String? = null,
        targetLanguage: TargetLanguage? = null,
        summary: String? = null,
        mode: MeetingMode? = null
    ) {
        val existing = dao.getProjectById(projectId) ?: return
        dao.updateProjectEntity(
            existing.copy(
                title = title?.trim()?.takeIf { it.isNotEmpty() }?.take(100) ?: existing.title,
                niche = niche?.trim()?.take(120) ?: existing.niche,
                targetLanguage = targetLanguage?.wireValue ?: existing.targetLanguage,
                summary = summary?.trim()?.take(2000) ?: existing.summary,
                mode = mode?.wireValue ?: existing.mode,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteProject(projectId: String) {
        dao.deleteProjectById(projectId)
    }

    suspend fun addMessage(
        projectId: String,
        sender: String,
        agentId: String,
        text: String,
        language: String
    ) {
        val safeText = text.trim().take(6000)
        if (safeText.isEmpty()) return
        dao.insertMessage(
            ChatMessageEntity(
                id = newId("msg"),
                projectId = projectId,
                sender = sender.trim().ifBlank { "Creator" }.take(60),
                agentId = agentId,
                text = safeText,
                language = if (language == "BN") "BN" else "EN",
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveArtifact(
        projectId: String,
        category: ArtifactCategory,
        title: String,
        agentId: String,
        content: String,
        score: Int? = null
    ): String {
        val now = System.currentTimeMillis()
        val id = newId("art")
        dao.insertArtifact(
            ProductionArtifactEntity(
                id = id,
                projectId = projectId,
                category = category.wireValue,
                title = title.trim().ifBlank { category.label }.take(120),
                agentId = agentId,
                content = content.trim().ifBlank { "Saved note" }.take(12000),
                score = score?.coerceIn(0, 10),
                createdAt = now,
                updatedAt = now
            )
        )
        return id
    }

    suspend fun deleteArtifact(artifactId: String) {
        dao.deleteArtifactById(artifactId)
    }

    suspend fun clearArtifactsForProject(projectId: String) {
        dao.deleteArtifactsForProject(projectId)
    }
}
