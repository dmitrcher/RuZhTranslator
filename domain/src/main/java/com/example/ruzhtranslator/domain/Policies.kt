package com.example.ruzhtranslator.domain

import com.example.ruzhtranslator.core.model.EngineMode
import com.example.ruzhtranslator.core.model.LanguagePair
import com.example.ruzhtranslator.core.model.TypedFailure

data class TranslationPlan(
    val primaryEngineId: String,
    val allowCloudFallback: Boolean,
    val reason: String
)

interface CloudAccessPolicy {
    fun isCloudAllowed(privacyModeEnabled: Boolean, cloudAllowedSetting: Boolean): Boolean
}

class DefaultCloudAccessPolicy : CloudAccessPolicy {
    override fun isCloudAllowed(privacyModeEnabled: Boolean, cloudAllowedSetting: Boolean): Boolean {
        // Privacy Mode strictly overrides everything — when Privacy Mode is enabled, ZERO cloud requests are allowed.
        if (privacyModeEnabled) return false
        return cloudAllowedSetting
    }
}

interface TranslationPolicy {
    fun createPlan(
        mode: EngineMode,
        pair: LanguagePair,
        privacyModeEnabled: Boolean,
        cloudAllowedSetting: Boolean,
        isLocalModelAvailable: Boolean
    ): EitherPlan
}

sealed interface EitherPlan {
    data class Plan(val plan: TranslationPlan) : EitherPlan
    data class Failure(val failure: TypedFailure.TranslationFailure) : EitherPlan
}

class DefaultTranslationPolicy(
    private val cloudAccessPolicy: CloudAccessPolicy = DefaultCloudAccessPolicy()
) : TranslationPolicy {
    override fun createPlan(
        mode: EngineMode,
        pair: LanguagePair,
        privacyModeEnabled: Boolean,
        cloudAllowedSetting: Boolean,
        isLocalModelAvailable: Boolean
    ): EitherPlan {
        val canUseCloud = cloudAccessPolicy.isCloudAllowed(privacyModeEnabled, cloudAllowedSetting)

        return when (mode) {
            EngineMode.LOCAL_ONLY -> {
                if (isLocalModelAvailable) {
                    EitherPlan.Plan(
                        TranslationPlan(
                            primaryEngineId = "local-ru-zh-v1",
                            allowCloudFallback = false,
                            reason = "LOCAL_ONLY mode requested and local model is available"
                        )
                    )
                } else {
                    EitherPlan.Failure(
                        TypedFailure.TranslationFailure.ModelNotInstalled("local-ru-zh-v1")
                    )
                }
            }
            EngineMode.ONLINE_ONLY -> {
                if (privacyModeEnabled) {
                    EitherPlan.Failure(TypedFailure.TranslationFailure.PrivacyModeEnabled)
                } else if (!canUseCloud) {
                    EitherPlan.Failure(TypedFailure.TranslationFailure.CloudDisabled)
                } else {
                    EitherPlan.Plan(
                        TranslationPlan(
                            primaryEngineId = "openai-compat",
                            allowCloudFallback = false,
                            reason = "ONLINE_ONLY mode requested and cloud access is allowed"
                        )
                    )
                }
            }
            EngineMode.AUTO -> {
                if (isLocalModelAvailable) {
                    EitherPlan.Plan(
                        TranslationPlan(
                            primaryEngineId = "local-ru-zh-v1",
                            allowCloudFallback = canUseCloud,
                            reason = "AUTO mode: using local model as primary with cloud fallback = $canUseCloud"
                        )
                    )
                } else if (canUseCloud) {
                    EitherPlan.Plan(
                        TranslationPlan(
                            primaryEngineId = "openai-compat",
                            allowCloudFallback = false,
                            reason = "AUTO mode: local model missing, falling back to cloud engine"
                        )
                    )
                } else if (privacyModeEnabled) {
                    EitherPlan.Failure(TypedFailure.TranslationFailure.PrivacyModeEnabled)
                } else {
                    EitherPlan.Failure(
                        TypedFailure.TranslationFailure.ModelNotInstalled("local-ru-zh-v1")
                    )
                }
            }
        }
    }
}
