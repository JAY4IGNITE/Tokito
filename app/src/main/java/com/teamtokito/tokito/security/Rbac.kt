package com.teamtokito.tokito.security

import android.content.Context

enum class Role(val label: String) { Owner("Device owner"), Family("Family member"), Admin("Admin") }

enum class Permission {
    ViewAlerts, UseChat,
    ManageBlocklist, ManageSync, ViewPersonalData, ChangeSettings, ViewAuditLog, ManageRoles
}

/** Who may do what. The same matrix the laptop agent applies to its API (403 for a wrong role). */
object Rbac {
    private val matrix: Map<Role, Set<Permission>> = mapOf(
        Role.Family to setOf(Permission.ViewAlerts, Permission.UseChat),
        Role.Owner to setOf(
            Permission.ViewAlerts, Permission.UseChat, Permission.ManageBlocklist, Permission.ManageSync,
            Permission.ViewPersonalData, Permission.ChangeSettings
        ),
        Role.Admin to Permission.entries.toSet()
    )

    fun can(role: Role, permission: Permission) = permission in matrix.getValue(role)

    private fun rank(role: Role) = when (role) { Role.Family -> 0; Role.Owner -> 1; Role.Admin -> 2 }

    /** Any move to a more powerful role (Family to Owner or Admin, Owner to Admin) needs the device owner's unlock. */
    fun needsOwnerVerification(from: Role, to: Role) = rank(to) > rank(from)

    private const val PREFS = "tokito_prefs"
    private const val KEY = "active_role"

    fun current(context: Context): Role =
        runCatching { Role.valueOf(context.getSharedPreferences(PREFS, 0).getString(KEY, null) ?: "") }.getOrDefault(Role.Owner)

    fun can(context: Context, permission: Permission) = can(current(context), permission)

    private val switchLimiter = RateLimiter(5, 60_000)

    /** Why a role change was refused, or null when it went through. Raising your role needs the device owner's unlock. */
    fun switchTo(context: Context, role: Role, ownerVerified: Boolean): String? {
        val from = current(context)
        val raising = needsOwnerVerification(from, role)
        if (raising && !ownerVerified) {
            val wait = switchLimiter.check("switch")
            AuditLog.record(context, "role.switch", if (wait > 0) "rate-limited" else "denied", role.name)
            return if (wait > 0) {
                context.getString(com.teamtokito.tokito.R.string.rl_rate_limited, wait)
            } else {
                val roleName = when (role) {
                    Role.Owner -> context.getString(com.teamtokito.tokito.R.string.rl_owner)
                    Role.Family -> context.getString(com.teamtokito.tokito.R.string.rl_family)
                    Role.Admin -> context.getString(com.teamtokito.tokito.R.string.rl_admin)
                }
                context.getString(com.teamtokito.tokito.R.string.rl_need_unlock, roleName)
            }
        }
        context.getSharedPreferences(PREFS, 0).edit().putString(KEY, role.name).apply()
        AuditLog.record(context, "role.switch", "ok", role.name)
        return null
    }

    /** True if allowed; otherwise logs the refusal. Callers show the "not allowed for your role" message. */
    fun require(context: Context, permission: Permission): Boolean {
        val ok = can(context, permission)
        if (!ok) AuditLog.record(context, permission.name, "forbidden", "")
        return ok
    }
}

/** Sliding window, like the agent's. [check] returns 0 when allowed, otherwise the seconds to wait. */
class RateLimiter(private val limit: Int, private val windowMs: Long, private val now: () -> Long = System::currentTimeMillis) {
    private val hits = HashMap<String, ArrayDeque<Long>>()

    @Synchronized
    fun check(key: String): Int {
        val t = now()
        val q = hits.getOrPut(key) { ArrayDeque() }
        while (q.isNotEmpty() && t - q.first() >= windowMs) q.removeFirst()
        if (q.size >= limit) return maxOf(1, ((q.first() + windowMs - t + 999) / 1000).toInt())
        q.addLast(t)
        return 0
    }
}
