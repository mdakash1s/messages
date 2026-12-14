package com.messages.app.core.common

import com.messages.app.domain.model.BlockedNumber
import com.messages.app.domain.model.ScheduledSms
import com.messages.app.domain.model.ScheduledSmsStatus
import com.messages.app.domain.model.SmsMessage
import com.messages.app.domain.model.SpamRule
import org.json.JSONArray
import org.json.JSONObject

data class BackupDocument(
    val version: Int = 1,
    val exportedAt: Long,
    val messages: List<BackupMessageRecord>,
    val archivedAddresses: List<String>,
    val spamAddresses: List<String>,
    val blockedNumbers: List<BlockedNumber>,
    val spamRules: List<SpamRule>,
    val scheduledMessages: List<ScheduledSms>
)

data class BackupMessageRecord(
    val address: String,
    val body: String,
    val timestamp: Long,
    val isIncoming: Boolean,
    val isRead: Boolean,
    val subscriptionId: Int
)

object SmsBackupSerializer {

    fun toJson(document: BackupDocument): String {
        val root = JSONObject().apply {
            put("messagesBackupVersion", document.version)
            put("exportedAt", document.exportedAt)

            put("messages", JSONArray().apply {
                document.messages.forEach { msg ->
                    put(JSONObject().apply {
                        put("address", msg.address)
                        put("body", msg.body)
                        put("timestamp", msg.timestamp)
                        put("isIncoming", msg.isIncoming)
                        put("isRead", msg.isRead)
                        put("subscriptionId", msg.subscriptionId)
                    })
                }
            })

            put("archivedAddresses", JSONArray(document.archivedAddresses))
            put("spamAddresses", JSONArray(document.spamAddresses))

            put("blockedNumbers", JSONArray().apply {
                document.blockedNumbers.forEach { blocked ->
                    put(JSONObject().apply {
                        put("normalizedNumber", blocked.normalizedNumber)
                        put("displayNumber", blocked.displayNumber)
                        put("reason", blocked.reason ?: "")
                        put("blockedAt", blocked.blockedAt)
                    })
                }
            })

            put("spamRules", JSONArray().apply {
                document.spamRules.forEach { rule ->
                    put(JSONObject().apply {
                        put("pattern", rule.pattern)
                        put("isRegex", rule.isRegex)
                        put("matchSender", rule.matchSender)
                        put("matchBody", rule.matchBody)
                        put("isEnabled", rule.isEnabled)
                        put("createdAt", rule.createdAt)
                    })
                }
            })

            put("scheduledMessages", JSONArray().apply {
                document.scheduledMessages.forEach { item ->
                    put(JSONObject().apply {
                        put("recipientAddress", item.recipientAddress)
                        put("recipientName", item.recipientName ?: "")
                        put("body", item.body)
                        put("scheduledAtMillis", item.scheduledAtMillis)
                        put("subscriptionId", item.subscriptionId)
                        put("status", item.status.name)
                        put("createdAt", item.createdAt)
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun fromJson(rawJson: String): BackupDocument {
        val root = JSONObject(rawJson)
        val version = root.optInt("messagesBackupVersion", 1)
        val exportedAt = root.optLong("exportedAt", System.currentTimeMillis())

        val messages = buildList {
            val arr = root.optJSONArray("messages") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    BackupMessageRecord(
                        address = o.getString("address"),
                        body = o.getString("body"),
                        timestamp = o.getLong("timestamp"),
                        isIncoming = o.optBoolean("isIncoming", true),
                        isRead = o.optBoolean("isRead", true),
                        subscriptionId = o.optInt("subscriptionId", -1)
                    )
                )
            }
        }

        val archivedAddresses = buildList {
            val arr = root.optJSONArray("archivedAddresses") ?: JSONArray()
            for (i in 0 until arr.length()) add(arr.getString(i))
        }

        val spamAddresses = buildList {
            val arr = root.optJSONArray("spamAddresses") ?: JSONArray()
            for (i in 0 until arr.length()) add(arr.getString(i))
        }

        val blockedNumbers = buildList {
            val arr = root.optJSONArray("blockedNumbers") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    BlockedNumber(
                        normalizedNumber = o.getString("normalizedNumber"),
                        displayNumber = o.optString("displayNumber", o.getString("normalizedNumber")),
                        reason = o.optString("reason").takeIf { it.isNotBlank() },
                        blockedAt = o.optLong("blockedAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val spamRules = buildList {
            val arr = root.optJSONArray("spamRules") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(
                    SpamRule(
                        pattern = o.getString("pattern"),
                        isRegex = o.optBoolean("isRegex", false),
                        matchSender = o.optBoolean("matchSender", true),
                        matchBody = o.optBoolean("matchBody", true),
                        isEnabled = o.optBoolean("isEnabled", true),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val scheduled = buildList {
            val arr = root.optJSONArray("scheduledMessages") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val statusName = o.optString("status", ScheduledSmsStatus.PENDING.name)
                val status = runCatching { ScheduledSmsStatus.valueOf(statusName) }
                    .getOrDefault(ScheduledSmsStatus.PENDING)
                add(
                    ScheduledSms(
                        recipientAddress = o.getString("recipientAddress"),
                        recipientName = o.optString("recipientName").takeIf { it.isNotBlank() },
                        body = o.getString("body"),
                        scheduledAtMillis = o.getLong("scheduledAtMillis"),
                        subscriptionId = o.optInt("subscriptionId", -1),
                        status = status,
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        return BackupDocument(
            version = version,
            exportedAt = exportedAt,
            messages = messages,
            archivedAddresses = archivedAddresses,
            spamAddresses = spamAddresses,
            blockedNumbers = blockedNumbers,
            spamRules = spamRules,
            scheduledMessages = scheduled
        )
    }

    fun SmsMessage.toBackupRecord(): BackupMessageRecord = BackupMessageRecord(
        address = address,
        body = body,
        timestamp = timestamp,
        isIncoming = isIncoming,
        isRead = isRead,
        subscriptionId = subscriptionId
    )
}
