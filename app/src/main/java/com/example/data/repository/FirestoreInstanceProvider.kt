package com.example.data.repository

import android.content.Context
import com.example.R
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.UUID

object FirestoreProvider {
    fun get(context: Context): FirebaseFirestore {
        val dbId = context.getString(R.string.firestore_database_id)
        return FirebaseFirestore.getInstance(dbId)
    }

    fun newId(prefix: String = "doc"): String {
        val raw = UUID.randomUUID().toString().replace("-", "").take(16)
        return "${prefix}_$raw"
    }

    val estimateOption = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
}

fun serverTs(): Any = FieldValue.serverTimestamp()
