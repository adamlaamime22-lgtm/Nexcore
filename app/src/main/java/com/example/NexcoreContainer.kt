package com.example

import android.content.Context
import com.example.ai.AiRepository
import com.example.ai.PlaceholderAiRepository
import com.example.data.GameConfigRepository
import com.example.engine.GameSessionOrchestrator
import com.example.engine.HybridPrivilegeCoordinator
import com.example.engine.RootEngine
import com.example.engine.ShizukuEngine
import com.example.engine.TelemetrySampler

object NexcoreContainer {
    @Volatile
    private var orchestratorInstance: GameSessionOrchestrator? = null

    @Volatile
    private var aiRepositoryInstance: AiRepository? = null

    fun getOrchestrator(context: Context): GameSessionOrchestrator {
        return orchestratorInstance ?: synchronized(this) {
            orchestratorInstance ?: run {
                val appCtx = context.applicationContext
                val rootEngine = RootEngine()
                val shizukuEngine = ShizukuEngine(appCtx)
                val coordinator = HybridPrivilegeCoordinator(rootEngine, shizukuEngine)
                val telemetrySampler = TelemetrySampler(appCtx, rootEngine)
                val repository = GameConfigRepository(appCtx)
                GameSessionOrchestrator(
                    context = appCtx,
                    coordinator = coordinator,
                    telemetrySampler = telemetrySampler,
                    repository = repository
                ).also {
                    it.startTelemetryAndWatchdog()
                    orchestratorInstance = it
                }
            }
        }
    }

    fun getAiRepository(): AiRepository {
        return aiRepositoryInstance ?: synchronized(this) {
            aiRepositoryInstance ?: PlaceholderAiRepository().also { aiRepositoryInstance = it }
        }
    }
}
