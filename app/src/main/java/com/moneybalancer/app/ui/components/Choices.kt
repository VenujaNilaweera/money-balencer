package com.moneybalancer.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.moneybalancer.app.ui.feel.LocalFeel
import com.moneybalancer.app.ui.feel.Touch
import com.moneybalancer.app.ui.theme.moneyColors

/** A row of choices of which one is picked. */
@Composable
fun Choices(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val feel = LocalFeel.current
    SingleChoiceSegmentedButtonRow(modifier) {
        labels.forEachIndexed { i, label ->
            SegmentedButton(
                selected = i == selected,
                onClick = { feel(Touch.PICK); onPick(i) },
                shape = SegmentedButtonDefaults.itemShape(i, labels.size, MaterialTheme.shapes.medium),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = moneyColors.hero, activeContentColor = moneyColors.onHero,
                    activeBorderColor = moneyColors.hero, inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                ),
                icon = {},
            ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}
