package com.graphium.contacts.util

import android.content.Context
import android.util.TypedValue
import androidx.annotation.AttrRes

object ColorUtils {
    fun getMaterialColorForName(context: Context, identifier: String): Pair<Int, Int> {
        val colorAttrs = listOf(
            com.google.android.material.R.attr.colorPrimaryContainer to com.google.android.material.R.attr.colorOnPrimaryContainer,
            com.google.android.material.R.attr.colorSecondaryContainer to com.google.android.material.R.attr.colorOnSecondaryContainer,
            com.google.android.material.R.attr.colorTertiaryContainer to com.google.android.material.R.attr.colorOnTertiaryContainer,
            com.google.android.material.R.attr.colorErrorContainer to com.google.android.material.R.attr.colorOnErrorContainer,
            com.google.android.material.R.attr.colorSurfaceVariant to com.google.android.material.R.attr.colorOnSurfaceVariant
        )
        
        val clean = identifier.replace("[^A-Za-z0-9]".toRegex(), "")
        var hash = 0L
        for (char in clean) hash = char.code + (hash shl 5) - hash
        val index = (Math.abs(hash) % colorAttrs.size).toInt()
        val selectedPair = colorAttrs[index]
        
        return getColor(context, selectedPair.first) to getColor(context, selectedPair.second)
    }

    fun getColor(context: Context, @AttrRes attr: Int): Int {
        val typedValue = TypedValue()
        context.theme.resolveAttribute(attr, typedValue, true)
        return typedValue.data
    }
}
