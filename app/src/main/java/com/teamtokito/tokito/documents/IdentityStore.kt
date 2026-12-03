package com.teamtokito.tokito.documents

import android.content.Context
import com.teamtokito.tokito.security.AppLock
import com.teamtokito.tokito.security.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Stored account / app password sealed in the hardware vault. */
data class VaultPasswordEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val service: String = "",
    val username: String = "",
    val secret: String = "",
    val note: String = ""
)

/** Identity details read from the user's documents. Kept only in the encrypted vault. */
data class Identity(
    val fullName: String = "",
    val dateOfBirth: String = "",
    val gender: String = "",
    val fatherName: String = "",
    val address: String = "",
    val aadhaarNumber: String = "",
    val panNumber: String = "",
    val rationCardNumber: String = "",
    // Financial & Bank Details
    val bankName: String = "",
    val accountNumber: String = "",
    val ifscCode: String = "",
    val cardNumber: String = "",
    val cardExpiry: String = "",
    val atmPin: String = "",
    // Device & App Security Credentials
    val mobilePin: String = "",
    val appPasswordsJson: String = "[]"
) {
    fun getPasswords(): List<VaultPasswordEntry> {
        if (appPasswordsJson.isBlank() || appPasswordsJson == "[]") return emptyList()
        return try {
            val array = org.json.JSONArray(appPasswordsJson)
            val list = mutableListOf<VaultPasswordEntry>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    VaultPasswordEntry(
                        id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                        service = obj.optString("service"),
                        username = obj.optString("username"),
                        secret = obj.optString("secret"),
                        note = obj.optString("note")
                    )
                )
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun withPasswords(list: List<VaultPasswordEntry>): Identity {
        val array = org.json.JSONArray()
        for (entry in list) {
            val obj = JSONObject()
                .put("id", entry.id)
                .put("service", entry.service)
                .put("username", entry.username)
                .put("secret", entry.secret)
                .put("note", entry.note)
            array.put(obj)
        }
        return copy(appPasswordsJson = array.toString())
    }

    fun toJson(): JSONObject = JSONObject()
        .put("fullName", fullName).put("dateOfBirth", dateOfBirth).put("gender", gender)
        .put("fatherName", fatherName).put("address", address).put("aadhaarNumber", aadhaarNumber)
        .put("panNumber", panNumber).put("rationCardNumber", rationCardNumber)
        .put("bankName", bankName).put("accountNumber", accountNumber).put("ifscCode", ifscCode)
        .put("cardNumber", cardNumber).put("cardExpiry", cardExpiry).put("atmPin", atmPin)
        .put("mobilePin", mobilePin).put("appPasswordsJson", appPasswordsJson)

    /** Fills blanks from a newly read document; never overwrites something the user already has. */
    fun mergedWith(f: ExtractedFields): Identity = copy(
        fullName = fullName.ifBlank { f.name },
        dateOfBirth = dateOfBirth.ifBlank { f.dateOfBirth },
        gender = gender.ifBlank { f.gender },
        fatherName = fatherName.ifBlank { f.fatherName },
        address = address.ifBlank { f.address },
        aadhaarNumber = aadhaarNumber.ifBlank { f.aadhaarNumber },
        panNumber = panNumber.ifBlank { f.panNumber },
        rationCardNumber = rationCardNumber.ifBlank { f.rationCardNumber },
        bankName = bankName.ifBlank { f.bankName },
        accountNumber = accountNumber.ifBlank { f.accountNumber },
        ifscCode = ifscCode.ifBlank { f.ifscCode },
        cardNumber = cardNumber.ifBlank { f.cardNumber },
        cardExpiry = cardExpiry.ifBlank { f.cardExpiry }
    )

    companion object {
        fun fromJson(o: JSONObject) = Identity(
            fullName = o.optString("fullName"), dateOfBirth = o.optString("dateOfBirth"),
            gender = o.optString("gender"), fatherName = o.optString("fatherName"),
            address = o.optString("address"), aadhaarNumber = o.optString("aadhaarNumber"),
            panNumber = o.optString("panNumber"), rationCardNumber = o.optString("rationCardNumber"),
            bankName = o.optString("bankName"), accountNumber = o.optString("accountNumber"),
            ifscCode = o.optString("ifscCode"), cardNumber = o.optString("cardNumber"),
            cardExpiry = o.optString("cardExpiry"), atmPin = o.optString("atmPin"),
            mobilePin = o.optString("mobilePin"), appPasswordsJson = o.optString("appPasswordsJson", "[]")
        )
    }
}

/**
 * The single source of the user's identity details, sealed in [Vault]. Screens observe [identity];
 * the autofill service reads it through [load] after the user has unlocked with a fingerprint.
 */
object IdentityStore {
    const val FILE = "identity.bin"

    private val state = MutableStateFlow(Identity())
    private var loaded = false

    val identity: StateFlow<Identity>
        get() {
            if (!AppLock.sensitiveUnlocked() && loaded) {
                invalidate()
            }
            return state.asStateFlow()
        }

    suspend fun load(context: Context): Identity = withContext(Dispatchers.IO) {
        if (!loaded || !AppLock.sensitiveUnlocked()) {
            state.value = Vault.read(context, FILE)?.let { Identity.fromJson(JSONObject(String(it))) } ?: Identity()
            loaded = true
        }
        state.value
    }

    suspend fun save(context: Context, identity: Identity) = withContext(Dispatchers.IO) {
        Vault.write(context, FILE, identity.toJson().toString().toByteArray())
        state.value = identity
        loaded = true
    }

    /** Forgets the cached copy, e.g. after a restore replaced the vault file. */
    fun invalidate() {
        loaded = false
        state.value = Identity()
    }
}
