package com.example.ruzhtranslator.domain

import com.example.ruzhtranslator.core.model.EngineMode
import com.example.ruzhtranslator.core.model.Language
import com.example.ruzhtranslator.core.model.LanguagePair
import com.example.ruzhtranslator.core.model.TypedFailure
import org.junit.Assert.*
import org.junit.Test

class PoliciesTest {

    private val pair = LanguagePair(Language.RUSSIAN, Language.CHINESE_SIMPLIFIED)
    private val policy = DefaultTranslationPolicy()

    @Test
    fun `privacy mode blocks cloud completely`() {
        val cloudPolicy = DefaultCloudAccessPolicy()
        assertFalse(cloudPolicy.isCloudAllowed(privacyModeEnabled = true, cloudAllowedSetting = true))
        assertFalse(cloudPolicy.isCloudAllowed(privacyModeEnabled = true, cloudAllowedSetting = false))
        assertTrue(cloudPolicy.isCloudAllowed(privacyModeEnabled = false, cloudAllowedSetting = true))
    }

    @Test
    fun `local only mode with available model succeeds without cloud`() {
        val result = policy.createPlan(
            mode = EngineMode.LOCAL_ONLY,
            pair = pair,
            privacyModeEnabled = false,
            cloudAllowedSetting = true,
            isLocalModelAvailable = true
        )
        assertTrue(result is EitherPlan.Plan)
        val plan = (result as EitherPlan.Plan).plan
        assertEquals("local-ru-zh-v1", plan.primaryEngineId)
        assertFalse(plan.allowCloudFallback)
    }

    @Test
    fun `local only mode without model fails with ModelNotInstalled`() {
        val result = policy.createPlan(
            mode = EngineMode.LOCAL_ONLY,
            pair = pair,
            privacyModeEnabled = false,
            cloudAllowedSetting = true,
            isLocalModelAvailable = false
        )
        assertTrue(result is EitherPlan.Failure)
        val failure = (result as EitherPlan.Failure).failure
        assertTrue(failure is TypedFailure.TranslationFailure.ModelNotInstalled)
    }

    @Test
    fun `online only mode in privacy mode fails with PrivacyModeEnabled`() {
        val result = policy.createPlan(
            mode = EngineMode.ONLINE_ONLY,
            pair = pair,
            privacyModeEnabled = true,
            cloudAllowedSetting = true,
            isLocalModelAvailable = true
        )
        assertTrue(result is EitherPlan.Failure)
        val failure = (result as EitherPlan.Failure).failure
        assertTrue(failure is TypedFailure.TranslationFailure.PrivacyModeEnabled)
    }
}
