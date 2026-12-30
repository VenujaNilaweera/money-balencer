package com.moneybalancer.app.ui.motion

// Names shared by a tile and the page it stretches into.
const val ADD_KEY = "add"
const val SCAN_KEY = "scan"
const val SETTINGS_KEY = "settings"
fun entryKey(id: Long) = "entry $id"
const val ADD_ROUTINE_KEY = "add routine"
const val ADD_KOKO_KEY = "add koko"
fun routineKey(id: Long) = "routine $id"
fun accountKey(digits: String) = "account $digits"
fun kokoKey(purchase: Long) = "koko $purchase"
const val COMPARE_KEY = "compare"
fun comparisonKey(id: Long) = "comparison $id"
