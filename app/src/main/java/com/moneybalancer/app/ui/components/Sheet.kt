package com.moneybalancer.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.moneybalancer.app.ui.feel.feelsTaps

/** A sheet from the bottom, as tall as what is in it. A pull down, Back or a tap outside puts it away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        // Not on the sheet itself: it would lie over the space outside and swallow the tap that closes it.
        Column(Modifier.feelsTaps(), content = content)
    }
}
