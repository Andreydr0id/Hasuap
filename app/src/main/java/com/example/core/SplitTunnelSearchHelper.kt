package com.example.core

import com.example.model.InstalledAppInfo

object SplitTunnelSearchHelper {

    private val PACKAGE_ID_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun isValidPackageIdCandidate(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.length <= 200 && PACKAGE_ID_REGEX.matches(trimmed)
    }

    fun normalizeQueryToken(token: String): String {
        val lower = token.trim().lowercase()
        return when {
            lower.startsWith("uid:") -> lower.removePrefix("uid:").trim()
            lower.startsWith("id:") -> lower.removePrefix("id:").trim()
            else -> lower
        }
    }

    fun matchesQuery(app: InstalledAppInfo, query: String): Boolean {
        val rawTokens = query.trim()
            .split(WHITESPACE_REGEX)
            .filter { it.isNotEmpty() }
        if (rawTokens.isEmpty()) return true

        val labelLower = app.label.lowercase()
        val pkgLower = app.packageName.lowercase()
        val uidStr = if (app.uid > 0) app.uid.toString() else ""

        return rawTokens.all { rawToken ->
            val token = normalizeQueryToken(rawToken)
            if (token.isEmpty()) {
                true
            } else {
                labelLower.contains(token) ||
                    pkgLower.contains(token) ||
                    (uidStr.isNotEmpty() && uidStr.contains(token))
            }
        }
    }

    fun isExactPackageOrIdMatch(app: InstalledAppInfo, query: String): Boolean {
        val normalized = normalizeQueryToken(query)
        if (normalized.isEmpty()) return false
        return app.packageName.equals(normalized, ignoreCase = true) ||
            (app.uid > 0 && app.uid.toString() == normalized)
    }

    fun filterApps(
        apps: List<InstalledAppInfo>,
        selectedSet: Set<String>,
        query: String,
        showSystemApps: Boolean
    ): List<InstalledAppInfo> {
        val trimmed = query.trim()
        return apps
            .filter { app ->
                val matchesSystem = showSystemApps ||
                    !app.isSystem ||
                    app.packageName in selectedSet ||
                    (trimmed.isNotEmpty() && isExactPackageOrIdMatch(app, trimmed))
                matchesSystem && matchesQuery(app, trimmed)
            }
            .sortedWith(
                compareByDescending<InstalledAppInfo> { it.packageName in selectedSet }
                    .thenBy { it.label.lowercase() }
            )
    }

    fun directAddCandidate(
        query: String,
        knownPackages: Set<String>
    ): String? {
        val candidate = query.trim()
        if (!isValidPackageIdCandidate(candidate)) return null
        val alreadyKnown = knownPackages.any { it.equals(candidate, ignoreCase = true) }
        return if (alreadyKnown) null else candidate
    }
}
