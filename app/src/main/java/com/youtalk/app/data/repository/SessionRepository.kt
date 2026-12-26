package com.youtalk.app.data.repository

import com.youtalk.app.data.local.DebriefDao
import com.youtalk.app.data.local.DebriefEntity
import com.youtalk.app.data.model.Correction
import com.youtalk.app.data.model.DebriefReport
import com.youtalk.app.data.model.VocabUpgrade
import com.youtalk.app.data.prefs.UserPrefsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

class SessionRepository(
    private val dao: DebriefDao,
    private val prefs: UserPrefsRepository
) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val latestDebrief: Flow<DebriefEntity?> = dao.observeLatest()
    val history: Flow<List<DebriefEntity>> = dao.observeAll()

    suspend fun saveDebrief(
        mode: String,
        topic: String,
        durationSeconds: Int,
        report: DebriefReport
    ): Long = dao.insert(
        DebriefEntity(
            mode = mode,
            topic = topic,
            durationSeconds = durationSeconds,
            snapshot = report.snapshot,
            correctionsJson = json.encodeToString(
                ListSerializer(Correction.serializer()),
                report.corrections
            ),
            vocabUpgradesJson = json.encodeToString(
                ListSerializer(VocabUpgrade.serializer()),
                report.vocabUpgrades
            ),
            nextPrompt = report.nextPrompt
        )
    )

    fun correctionsOf(entity: DebriefEntity?): List<Correction> {
        if (entity == null) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(Correction.serializer()), entity.correctionsJson)
        }.getOrDefault(emptyList())
    }

    fun vocabOf(entity: DebriefEntity?): List<VocabUpgrade> {
        if (entity == null) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(VocabUpgrade.serializer()), entity.vocabUpgradesJson)
        }.getOrDefault(emptyList())
    }

    /** One weak phrase or next-session question for the Home warm-up card. */
    fun warmUpLine(entity: DebriefEntity?): String? {
        if (entity == null) return null
        val correction = correctionsOf(entity).firstOrNull()?.moreNatural
        return correction?.takeIf { it.isNotBlank() }
            ?: entity.nextPrompt.takeIf { it.isNotBlank() }
    }

    suspend fun byId(id: Long): DebriefEntity? = dao.byId(id)

    suspend fun clearLocalData(keepApiKey: Boolean) {
        dao.clear()
        prefs.clearEverything(keepApiKey)
    }
}
