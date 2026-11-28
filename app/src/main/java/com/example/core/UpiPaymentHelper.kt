package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.Locale

object UpiPaymentHelper {
    fun buildUpiIntent(
        payeeVpa: String = "oneshop.merchant@upi",
        payeeName: String,
        transactionRef: String,
        note: String,
        amount: Double
    ): Intent {
        val uri = Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", payeeVpa)
            .appendQueryParameter("pn", payeeName.take(40))
            .appendQueryParameter("tr", transactionRef)
            .appendQueryParameter("tn", note.take(60))
            .appendQueryParameter("am", String.format(Locale.US, "%.2f", amount))
            .appendQueryParameter("cu", "INR")
            .build()
        return Intent(Intent.ACTION_VIEW, uri)
    }

    fun hasUpiApp(context: Context): Boolean {
        val intent = buildUpiIntent(payeeName = "ONE SHOP", transactionRef = "TEST", note = "Order", amount = 1.0)
        return intent.resolveActivity(context.packageManager) != null
    }

    fun parseUpiResponse(data: Intent?): Pair<String, String> {
        val response = data?.getStringExtra("response").orEmpty()
        val pairs = response.split("&").mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx > 0) part.substring(0, idx).lowercase() to part.substring(idx + 1) else null
        }.toMap()
        val status = pairs["status"]?.uppercase() ?: "SUBMITTED"
        val txnRef = pairs["txnref"] ?: pairs["txnId"] ?: ""
        return status to txnRef
    }
}
