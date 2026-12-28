package com.moneybalancer.app.model

import androidx.annotation.DrawableRes
import com.moneybalancer.app.R

enum class TxnType { EXPENSE, INCOME }

/** Entries are saved by constant name: labels can change freely, the names cannot. */
enum class Category(
    val type: TxnType,
    val label: String,
    @param:DrawableRes val icon: Int,
) {
    FOOD(TxnType.EXPENSE, "Food", R.drawable.ic_restaurant),
    GROCERIES(TxnType.EXPENSE, "Groceries", R.drawable.ic_shopping_cart),
    TRANSPORT(TxnType.EXPENSE, "Transport", R.drawable.ic_directions_bus),
    RENT(TxnType.EXPENSE, "Rent", R.drawable.ic_bed),
    BILLS(TxnType.EXPENSE, "Bills", R.drawable.ic_receipt_long),
    PHONE(TxnType.EXPENSE, "Phone & data", R.drawable.ic_smartphone),
    EDUCATION(TxnType.EXPENSE, "Education", R.drawable.ic_school),
    HEALTH(TxnType.EXPENSE, "Health", R.drawable.ic_medical_services),
    SHOPPING(TxnType.EXPENSE, "Shopping", R.drawable.ic_shopping_bag),
    FUN(TxnType.EXPENSE, "Fun", R.drawable.ic_movie),
    OTHER_EXPENSE(TxnType.EXPENSE, "Other", R.drawable.ic_more_horiz),

    ALLOWANCE(TxnType.INCOME, "Allowance", R.drawable.ic_payments),
    SALARY(TxnType.INCOME, "Salary", R.drawable.ic_work),
    GIFT(TxnType.INCOME, "Gift", R.drawable.ic_redeem),
    /** Money already in hand. Counts toward the balance, but not as a month's income. */
    STARTING_BALANCE(TxnType.INCOME, "Starting balance", R.drawable.ic_account_balance_wallet),
    OTHER_INCOME(TxnType.INCOME, "Other", R.drawable.ic_more_horiz);

    companion object {
        fun of(type: TxnType) = entries.filter { it.type == type }
    }
}
