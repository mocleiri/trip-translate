package ca.rivulet.triptranslate.data

import ca.rivulet.triptranslate.translation.ModelProfile

sealed class ModelStatus {
    data class NotDownloaded(val profile: ModelProfile? = null) : ModelStatus()
    data class Downloading(val progress: Float, val currentFile: String, val profile: ModelProfile? = null) : ModelStatus()
    data class Initializing(val step: String = "") : ModelStatus()
    data object Ready : ModelStatus()
    data class Error(val message: String) : ModelStatus()
}

