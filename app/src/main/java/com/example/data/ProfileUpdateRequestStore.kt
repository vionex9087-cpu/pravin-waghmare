package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object ProfileUpdateStatus {
    const val PENDING = "PENDING"
    const val APPROVED = "APPROVED"
    const val REJECTED = "REJECTED"
}

/**
 * Editable personal/bank profile fields submitted by a non-owner user.
 * Login/access fields (loginId, password, role, accessMode, allowedModuleIds,
 * accountStatus, designation, isOwnerAdmin) are intentionally excluded.
 */
data class ProfileUpdateRequest(
    val id: String = UUID.randomUUID().toString(),
    val userId: String = "",
    val requesterName: String = "",
    val fullName: String = "",
    val mobileNo: String = "",
    val altWhatsapp: String = "",
    val emailId: String = "",
    val dateOfBirth: String = "",
    val state: String = "",
    val fullAddress: String = "",
    val villageCity: String = "",
    val talukaTehsil: String = "",
    val district: String = "",
    val pinCode: String = "",
    val aadhaarNo: String = "",
    val panCardNo: String = "",
    val bankName: String = "",
    val bankAddress: String = "",
    val accountNo: String = "",
    val ifscCode: String = "",
    val status: String = ProfileUpdateStatus.PENDING,
    val reviewRemark: String = "",
    val reviewedByName: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun applyTo(existing: UserFormRecord): UserFormRecord = existing.copy(
        fullName = fullName.trim().ifBlank { existing.fullName },
        mobileNo = mobileNo.trim().ifBlank { existing.mobileNo },
        altWhatsapp = altWhatsapp.trim(),
        emailId = emailId.trim(),
        dateOfBirth = dateOfBirth.trim(),
        state = state.trim(),
        fullAddress = fullAddress.trim(),
        villageCity = villageCity.trim(),
        talukaTehsil = talukaTehsil.trim(),
        district = district.trim(),
        pinCode = pinCode.trim(),
        aadhaarNo = aadhaarNo.trim(),
        panCardNo = panCardNo.trim().uppercase(),
        bankName = bankName.trim(),
        bankAddress = bankAddress.trim(),
        accountNo = accountNo.trim(),
        ifscCode = ifscCode.trim().uppercase(),
        updatedAtMillis = System.currentTimeMillis()
    )

    fun summaryLine(): String = buildList {
        if (fullName.isNotBlank()) add("Name: $fullName")
        if (mobileNo.isNotBlank()) add("Mob: $mobileNo")
        if (villageCity.isNotBlank() || district.isNotBlank()) {
            add("Addr: ${listOf(villageCity, district).filter { it.isNotBlank() }.joinToString(", ")}")
        }
        if (bankName.isNotBlank() || accountNo.isNotBlank()) {
            add("Bank: ${listOf(bankName, ifscCode).filter { it.isNotBlank() }.joinToString(" ")}")
        }
    }.joinToString(" • ").ifBlank { "Profile details update" }
}

/**
 * SharedPreferences-backed store for user profile update requests pending
 * Owner / ASM approval. Also emits a StateFlow so Settings and the Bell Icon
 * update instantly when requests are created, approved, or rejected.
 */
object ProfileUpdateRequestStore {
    private const val PREFS_NAME = "blackworm_profile_update_requests"
    private const val KEY_REQUESTS_JSON = "requests_json"
    private const val MAX_REQUESTS = 200

    private val _requestsFlow = MutableStateFlow<List<ProfileUpdateRequest>>(emptyList())
    val requestsFlow: StateFlow<List<ProfileUpdateRequest>> = _requestsFlow.asStateFlow()

    @Volatile
    private var loadedFromPrefs = false

    fun load(context: Context): List<ProfileUpdateRequest> {
        val ctx = context.applicationContext
        val list = runCatching {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_REQUESTS_JSON, null).orEmpty()
            if (raw.isBlank()) emptyList() else parseJsonArray(raw)
        }.getOrDefault(emptyList())
        loadedFromPrefs = true
        _requestsFlow.value = list
        return list
    }

    fun getAll(context: Context): List<ProfileUpdateRequest> {
        return if (loadedFromPrefs) _requestsFlow.value else load(context)
    }

    fun upsert(context: Context, request: ProfileUpdateRequest) {
        val current = getAll(context).toMutableList()
        val idx = current.indexOfFirst { it.id == request.id }
        if (idx >= 0) {
            current[idx] = request
        } else {
            current.add(0, request)
        }
        val trimmed = current
            .sortedByDescending { it.updatedAtMillis }
            .take(MAX_REQUESTS)
        persist(context, trimmed)
    }

    fun updateStatus(
        context: Context,
        requestId: String,
        status: String,
        reviewedByName: String,
        remark: String = ""
    ): ProfileUpdateRequest? {
        val current = getAll(context).toMutableList()
        val idx = current.indexOfFirst { it.id == requestId }
        if (idx < 0) return null
        val updated = current[idx].copy(
            status = status,
            reviewedByName = reviewedByName,
            reviewRemark = remark,
            updatedAtMillis = System.currentTimeMillis()
        )
        current[idx] = updated
        persist(context, current)
        return updated
    }

    fun canApproveProfileUpdates(profile: UserProfile): Boolean {
        return profile.isAdmin || OperationsAccessHelper.canReviewApprovals(profile)
    }

    private fun persist(context: Context, list: List<ProfileUpdateRequest>) {
        _requestsFlow.value = list
        val ctx = context.applicationContext
        runCatching {
            val arr = JSONArray()
            list.forEach { req ->
                arr.put(
                    JSONObject().apply {
                        put("id", req.id)
                        put("userId", req.userId)
                        put("requesterName", req.requesterName)
                        put("fullName", req.fullName)
                        put("mobileNo", req.mobileNo)
                        put("altWhatsapp", req.altWhatsapp)
                        put("emailId", req.emailId)
                        put("dateOfBirth", req.dateOfBirth)
                        put("state", req.state)
                        put("fullAddress", req.fullAddress)
                        put("villageCity", req.villageCity)
                        put("talukaTehsil", req.talukaTehsil)
                        put("district", req.district)
                        put("pinCode", req.pinCode)
                        put("aadhaarNo", req.aadhaarNo)
                        put("panCardNo", req.panCardNo)
                        put("bankName", req.bankName)
                        put("bankAddress", req.bankAddress)
                        put("accountNo", req.accountNo)
                        put("ifscCode", req.ifscCode)
                        put("status", req.status)
                        put("reviewRemark", req.reviewRemark)
                        put("reviewedByName", req.reviewedByName)
                        put("createdAtMillis", req.createdAtMillis)
                        put("updatedAtMillis", req.updatedAtMillis)
                    }
                )
            }
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_REQUESTS_JSON, arr.toString())
                .commit()
        }
    }

    private fun parseJsonArray(raw: String): List<ProfileUpdateRequest> {
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    ProfileUpdateRequest(
                        id = o.optString("id"),
                        userId = o.optString("userId"),
                        requesterName = o.optString("requesterName"),
                        fullName = o.optString("fullName"),
                        mobileNo = o.optString("mobileNo"),
                        altWhatsapp = o.optString("altWhatsapp"),
                        emailId = o.optString("emailId"),
                        dateOfBirth = o.optString("dateOfBirth"),
                        state = o.optString("state"),
                        fullAddress = o.optString("fullAddress"),
                        villageCity = o.optString("villageCity"),
                        talukaTehsil = o.optString("talukaTehsil"),
                        district = o.optString("district"),
                        pinCode = o.optString("pinCode"),
                        aadhaarNo = o.optString("aadhaarNo"),
                        panCardNo = o.optString("panCardNo"),
                        bankName = o.optString("bankName"),
                        bankAddress = o.optString("bankAddress"),
                        accountNo = o.optString("accountNo"),
                        ifscCode = o.optString("ifscCode"),
                        status = o.optString("status", ProfileUpdateStatus.PENDING),
                        reviewRemark = o.optString("reviewRemark"),
                        reviewedByName = o.optString("reviewedByName"),
                        createdAtMillis = o.optLong("createdAtMillis", 0L),
                        updatedAtMillis = o.optLong("updatedAtMillis", 0L)
                    )
                )
            }
        }
    }
}
