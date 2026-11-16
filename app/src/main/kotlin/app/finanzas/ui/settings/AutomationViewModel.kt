package app.finanzas.ui.settings

import app.finanzas.AppContainer
import app.finanzas.data.RulePreview
import app.finanzas.data.db.RuleEntity
import app.finanzas.domain.MatchMode
import app.finanzas.domain.RuleActions
import app.finanzas.domain.RuleCondition
import app.finanzas.domain.RuleField
import app.finanzas.domain.RuleJson
import app.finanzas.domain.RuleOperator
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AutomationViewModel(private val c: AppContainer, private val viewModelScope: kotlinx.coroutines.CoroutineScope) {
    val rules = c.database.automation().observeRules().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )
    val proposals = c.database.automation().observeProposals().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )
    val preview = MutableStateFlow<RulePreview?>(null)
    val editing = MutableStateFlow<RuleEntity?>(null)
    val busy = MutableStateFlow(false)
    val error = MutableStateFlow(false)

    fun edit(rule: RuleEntity) {
        editing.value = rule
    }
    fun cancelEdit() {
        editing.value = null
    }
    fun create() {
        editing.value = emptyRule()
    }
    fun fromMovement(id: String) {
        viewModelScope.launch {
            val tx = c.database.transactions().get(id) ?: return@launch
            editing.value = emptyRule().copy(
                conditionsJson = RuleJson.encode(
                    listOf(RuleCondition(RuleField.MERCHANT, RuleOperator.EQUALS, tx.merchant.orEmpty()))
                ),
                actionsJson = RuleJson.encode(RuleActions(categoryId = tx.categoryId))
            )
        }
    }
    fun save(rule: RuleEntity) = run {
        if (c.automation.save(rule.copy(updatedAtMs = System.currentTimeMillis()))) {
            editing.value = null
        } else {
            error.value =
                true
        }
    }
    fun delete(id: String) = run { c.automation.delete(id) }
    fun toggle(rule: RuleEntity) = save(rule.copy(enabled = !rule.enabled))
    fun move(id: String, delta: Int) = run { c.automation.move(id, delta) }
    fun preview() = run { preview.value = c.automation.preview() }
    fun cancelPreview() {
        preview.value = null
    }
    fun apply() = run {
        val p = preview.value ?: return@run
        error.value = !c.automation.apply(p)
        preview.value = null
    }
    fun search() = run { c.automation.searchTransfers() }
    fun decide(id: String, confirm: Boolean) = run { error.value = !c.automation.decideTransfer(id, confirm) }
    private fun run(block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        error.value = false
        viewModelScope.launch {
            try {
                block()
            } catch (e: android.database.SQLException) {
                error.value = true
            } finally {
                busy.value = false
            }
        }
    }
    private fun emptyRule(): RuleEntity {
        val now = System.currentTimeMillis()
        return RuleEntity(
            UUID.randomUUID().toString(), "", true, rules.value.size, MatchMode.ALL.name,
            "[]", "{}", now, now
        )
    }
}
