package com.graphium.contacts.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

fun Context.makeCall(phoneNumber: String) {
    try {
        val intent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$phoneNumber")
        }
        startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(this, "Could not make call", Toast.LENGTH_SHORT).show()
    }
}
