package com.teamtokito.tokito.db.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "email_accounts")
data class EmailAccountEntity(
    @PrimaryKey val id: String,
    val provider: String, // GMAIL or OUTLOOK
    val emailAddress: String,
    val displayName: String = "",
    val addedAt: Long = System.currentTimeMillis(),
    val lastSyncedAt: Long = 0L,
    val syncError: String? = null
)

@Entity(
    tableName = "cached_emails",
    indices = [Index(value = ["accountId", "folder", "receivedAt"])]
)
data class CachedEmailEntity(
    @PrimaryKey val id: String, // "${accountId}:${remoteId}"
    val accountId: String,
    val provider: String,
    val remoteId: String,
    val threadId: String = "",
    val folder: String = "INBOX",
    val fromAddress: String = "",
    val toAddresses: String = "",
    val subject: String = "",
    val snippet: String = "",
    val bodyText: String = "",
    val receivedAt: Long = System.currentTimeMillis(),
    val isUnread: Boolean = false,
    /** 0 = no signals, 1 = suspicious, 2 = likely phishing or scam (see EmailThreatScanner). */
    val threatLevel: Int = 0,
    /** Plain-language reasons, one per line. */
    val threatReasons: String = ""
)
