package com.moneybalancer.app.ui.analyzer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.UiState
import com.moneybalancer.app.model.Category
import com.moneybalancer.app.model.Txn
import com.moneybalancer.app.settings.AppSettings
import com.moneybalancer.app.ui.components.Choices

/** Where the money went, and how to split the next month's. */
@Composable
fun AnalyzerScreen(
    state: UiState,
    settings: AppSettings,
    onUsePlan: (Map<Category, Long>) -> Unit,
    onOpen: (Txn) -> Unit,
) {
    var part by rememberSaveable { mutableIntStateOf(0) }
    Column {
        Choices(listOf("Look back", "Plan ahead"), part, Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp)) { part = it }
        Box(Modifier.weight(1f)) {
            if (part == 0) LookBackPart(state, settings, onOpen) else PlanPart(state, settings.plan, settings::keepPlan, onUsePlan)
        }
    }
}
