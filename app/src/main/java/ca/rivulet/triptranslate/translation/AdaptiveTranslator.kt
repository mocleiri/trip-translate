package ca.rivulet.triptranslate.translation

import ca.rivulet.triptranslate.data.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adaptive text translator that routes to Google ML Kit (for compact / low-RAM devices)
 * or Hy-MT2 LLM (for high-RAM / flagship devices) according to the active ModelProfile.
 */
@Singleton
class AdaptiveTranslator @Inject constructor(
    private val modelManager: HyMt2ModelManager,
    private val mlKitTranslator: MlKitTranslator,
    private val llamaCppTranslator: LlamaCppTranslator,
) : TextTranslator {

    private val _isAvailable = MutableStateFlow(true)
    override val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    override suspend fun translate(
        text: String,
        from: String,
        to: String,
        previousTranslation: String?,
        onToken: ((String) -> Unit)?
    ): Result<String> {
        val profile = modelManager.getActiveProfile()
        return if (profile.isMlKit) {
            mlKitTranslator.translate(text, from, to, previousTranslation, onToken)
        } else {
            llamaCppTranslator.translate(text, from, to, previousTranslation, onToken)
        }
    }
}
