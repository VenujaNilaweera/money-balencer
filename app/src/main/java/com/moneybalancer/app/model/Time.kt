package com.moneybalancer.app.model

import java.time.LocalTime

/** Times are stored and edited as minutes since midnight. */
val LocalTime.minuteOfDay: Int get() = hour * 60 + minute

fun timeAt(minuteOfDay: Int): LocalTime = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
