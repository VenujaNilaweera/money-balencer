package com.moneybalancer.app.ui

/** Something the app was opened for from outside: the widget, a shortcut or a notification. */
sealed interface Ask {
    data object Add : Ask
    data object Scan : Ask
    data object Speak : Ask
    data object ShowUpdate : Ask
    /** What is usual but not noted today. */
    data object Usual : Ask
    /** The form for a payment the bank told about. */
    data class Payment(val key: String) : Ask
    /** The form for a quick button that has no amount yet. */
    data class Fill(val button: String) : Ask
}
