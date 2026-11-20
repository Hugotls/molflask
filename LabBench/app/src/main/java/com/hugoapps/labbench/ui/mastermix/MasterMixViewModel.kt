package com.hugoapps.labbench.ui.mastermix

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hugoapps.labbench.data.MixTemplateRepository
import com.hugoapps.labbench.data.SettingsRepository
import com.hugoapps.labbench.data.StoredMixTemplate
import com.hugoapps.labbench.domain.mastermix.MasterMixCalculator
import com.hugoapps.labbench.domain.mastermix.MasterMixResult
import com.hugoapps.labbench.domain.mastermix.MixTemplate
import com.hugoapps.labbench.domain.mastermix.Overage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

enum class OveragePreset(val label: String, val overage: Overage) {
    PCT_10("+10%", Overage.Percent(10.0)),
    PCT_0("+0%", Overage.Percent(0.0)),
    EXTRA_1("+1 rxn", Overage.Extra(1)),
    EXTRA_2("+2 rxn", Overage.Extra(2)),
    PCT_20("+20%", Overage.Percent(20.0))
}

data class MasterMixUiState(
    val templates: List<StoredMixTemplate> = emptyList(),
    val selectedTemplate: StoredMixTemplate? = null,
    val reactions: Int = 10,
    val overagePreset: OveragePreset = OveragePreset.PCT_10,
    val pipettingFloorUl: Double = 0.5,
    val result: MasterMixResult? = null
)

class MasterMixViewModel(
    private val templateRepository: MixTemplateRepository,
    settingsRepository: SettingsRepository
) : ViewModel() {

    private val _selectedTemplateId = MutableStateFlow<Long?>(null)
    private val _reactions = MutableStateFlow(10)
    private val _overagePreset = MutableStateFlow(OveragePreset.PCT_10)

    val uiState: StateFlow<MasterMixUiState> = combine(
        templateRepository.templates,
        _selectedTemplateId,
        _reactions,
        _overagePreset,
        settingsRepository.settings
    ) { templates, selectedId, reactions, overagePreset, settings ->
        val chosen = templates.firstOrNull { it.id == selectedId } ?: templates.firstOrNull()
        val result = chosen?.let {
            MasterMixCalculator.calculate(
                template = it.template,
                reactions = reactions,
                overage = overagePreset.overage,
                pipettingFloorUl = settings.pipettingFloorUl
            )
        }
        MasterMixUiState(
            templates = templates,
            selectedTemplate = chosen,
            reactions = reactions,
            overagePreset = overagePreset,
            pipettingFloorUl = settings.pipettingFloorUl,
            result = result
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MasterMixUiState()
    )

    fun selectTemplate(id: Long) {
        _selectedTemplateId.value = id
    }

    fun setReactions(count: Int) {
        _reactions.value = count.coerceIn(1, 9999)
    }

    fun incrementReactions(delta: Int) {
        setReactions(_reactions.value + delta)
    }

    fun setOveragePreset(preset: OveragePreset) {
        _overagePreset.value = preset
    }

    fun createTemplate(template: MixTemplate) {
        val newId = templateRepository.createTemplate(template)
        _selectedTemplateId.value = newId
    }

    fun updateTemplate(id: Long, template: MixTemplate) {
        templateRepository.updateTemplate(id, template)
        _selectedTemplateId.value = id
    }

    fun duplicateSelected() {
        val current = uiState.value.selectedTemplate ?: return
        val newId = templateRepository.duplicateTemplate(current)
        _selectedTemplateId.value = newId
    }

    fun deleteSelected() {
        val current = uiState.value.selectedTemplate ?: return
        if (uiState.value.templates.size <= 1) return
        templateRepository.deleteTemplate(current.id)
        _selectedTemplateId.value = null
    }
}
