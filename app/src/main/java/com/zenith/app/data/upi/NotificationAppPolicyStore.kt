package com.zenith.app.data.upi

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

enum class AppNotificationGroup(val label: String) {
    UPI_WALLET("UPI & Wallets"),
    BANK_CARD("Banks & Cards"),
    SMS("SMS Alerts"),
    MESSAGING("WhatsApp & Messaging"),
    OTHER("Installed & Custom Apps")
}

enum class ParserProfile(val label: String) {
    PAYMENT_APP("UPI / Payment App"),
    BANK_OR_SMS("Bank / SMS Alert"),
    MESSENGER_STRICT("Strict Bank Alert")
}

enum class MessengerFilterMode(val label: String, val description: String) {
    OFF("Off", "Block all WhatsApp / messenger notifications"),
    STRICT_BANK_ALERTS_ONLY(
        "Bank & Pay Alerts Only",
        "Ignore personal & group chats; allow only structured bank/WhatsApp Pay alerts"
    ),
    ALL_FINANCIAL(
        "All Payment Alerts",
        "Allow any non-group payment alert matching transaction patterns"
    );

    companion object {
        fun fromName(raw: String?): MessengerFilterMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: OFF
        }
    }
}

data class CuratedNotificationApp(
    val packageName: String,
    val displayName: String,
    val group: AppNotificationGroup,
    val parserProfile: ParserProfile,
    val defaultEnabled: Boolean
)

data class SelectableNotificationApp(
    val packageName: String,
    val displayName: String,
    val group: AppNotificationGroup,
    val parserProfile: ParserProfile,
    val isEnabled: Boolean,
    val isInstalled: Boolean,
    val isBuiltIn: Boolean,
    val icon: Drawable? = null,
    val lastSeenAt: Long? = null
)

data class NotificationFilterDiagnostic(
    val appName: String,
    val packageName: String,
    val decision: String,
    val accepted: Boolean,
    val timestampMillis: Long = System.currentTimeMillis()
)

/**
 * Privacy-first per-app policy store controlling which installed apps Zenith can read
 * notifications from, including dedicated WhatsApp filtering and custom app selection.
 */
object NotificationAppPolicyStore {
    private const val PREFS_NAME = "zenith_upi_prefs"
    private const val KEY_DISABLED_PACKAGES = "policy_disabled_packages"
    private const val KEY_ENABLED_CUSTOM_PACKAGES = "policy_enabled_custom_packages"
    private const val KEY_WHATSAPP_MODE = "policy_whatsapp_filter_mode"
    private const val KEY_CUSTOM_PROFILES_JSON = "policy_custom_profiles_json"
    private const val KEY_RECENT_APPS_JSON = "policy_recent_seen_apps_json"
    private const val MAX_RECENT_APPS = 45
    private const val MAX_DIAGNOSTICS = 20

    val CURATED_APPS: List<CuratedNotificationApp> = listOf(
        // UPI & Wallets
        CuratedNotificationApp("com.google.android.apps.nbu.paisa.user", "Google Pay", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("com.google.android.apps.nbu.paisa.merchant", "Google Pay Business", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("com.phonepe.app", "PhonePe", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("com.phonepe.app.business", "PhonePe Business", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("net.one97.paytm", "Paytm", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("com.paytm.business", "Paytm Business", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("com.dreamplug.androidapp", "CRED", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("in.org.npci.upiapp", "BHIM", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("in.amazon.mShop.android.shopping", "Amazon Pay (IN)", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("com.amazon.mShop.android.shopping", "Amazon Pay", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("com.naviapp", "Navi UPI", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("com.mobikwik_new", "MobiKwik", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("com.freecharge.android", "Freecharge", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("money.super.upi", "super.money", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("money.jupiter", "Jupiter", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("com.epi.fi", "Fi Money", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("indwin.c3.shareapp", "slice", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("in.indwealth", "INDmoney", AppNotificationGroup.UPI_WALLET, ParserProfile.PAYMENT_APP, true),

        // Banks & Cards
        CuratedNotificationApp("com.snapwork.hdfc", "HDFC Bank", AppNotificationGroup.BANK_CARD, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.hdfcbank.hdfcbankapp", "HDFC Bank (New)", AppNotificationGroup.BANK_CARD, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.enstage.wibmo.hdfc", "PayZapp", AppNotificationGroup.BANK_CARD, ParserProfile.PAYMENT_APP, true),
        CuratedNotificationApp("com.sbi.lotusintouch", "SBI YONO", AppNotificationGroup.BANK_CARD, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.sbi.SBIFreedomPlus", "SBI YONO Lite", AppNotificationGroup.BANK_CARD, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.csam.icici.bank.imobile", "iMobile Pay", AppNotificationGroup.BANK_CARD, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.axis.mobile", "Axis Mobile", AppNotificationGroup.BANK_CARD, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.msf.kbank.mobile", "Kotak Bank", AppNotificationGroup.BANK_CARD, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.kotak.bank.mobile", "Kotak811", AppNotificationGroup.BANK_CARD, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.bankofbaroda.mconnect", "BOB World", AppNotificationGroup.BANK_CARD, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.pnb.pnbone", "PNB One", AppNotificationGroup.BANK_CARD, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.canarabank.ai1", "Canara ai1", AppNotificationGroup.BANK_CARD, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.fedmobile", "FedMobile", AppNotificationGroup.BANK_CARD, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.idfcfirstbank.optimus", "IDFC FIRST Bank", AppNotificationGroup.BANK_CARD, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.fss.indus", "IndusMobile", AppNotificationGroup.BANK_CARD, ParserProfile.BANK_OR_SMS, true),

        // SMS Alerts
        CuratedNotificationApp("com.google.android.apps.messaging", "Google Messages", AppNotificationGroup.SMS, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.android.mms", "Android Messages", AppNotificationGroup.SMS, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.samsung.android.messaging", "Samsung Messages", AppNotificationGroup.SMS, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.oneplus.mms", "OnePlus Messages", AppNotificationGroup.SMS, ParserProfile.BANK_OR_SMS, true),
        CuratedNotificationApp("com.coloros.mms", "ColorOS Messages", AppNotificationGroup.SMS, ParserProfile.BANK_OR_SMS, true),

        // Messaging / WhatsApp (Disabled by default until user opts in)
        CuratedNotificationApp("com.whatsapp", "WhatsApp", AppNotificationGroup.MESSAGING, ParserProfile.MESSENGER_STRICT, false),
        CuratedNotificationApp("com.whatsapp.w4b", "WhatsApp Business", AppNotificationGroup.MESSAGING, ParserProfile.MESSENGER_STRICT, false),
        CuratedNotificationApp("org.telegram.messenger", "Telegram", AppNotificationGroup.MESSAGING, ParserProfile.MESSENGER_STRICT, false)
    )

    private val curatedByPackage: Map<String, CuratedNotificationApp> =
        CURATED_APPS.associateBy { it.packageName }

    val MESSENGER_PACKAGES: Set<String> = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger"
    )

    @Volatile
    private var prefs: SharedPreferences? = null

    private val lock = Any()
    private val disabledPackages = ConcurrentHashMap.newKeySet<String>()
    private val enabledCustomPackages = ConcurrentHashMap.newKeySet<String>()
    private val customProfiles = ConcurrentHashMap<String, ParserProfile>()
    private val recentApps = ConcurrentHashMap<String, Pair<String, Long>>()

    @Volatile
    private var messengerFilterMode: MessengerFilterMode = MessengerFilterMode.OFF

    private val _policyVersion = MutableStateFlow(0L)
    val policyVersion: StateFlow<Long> = _policyVersion.asStateFlow()

    private val _recentDiagnostics = MutableStateFlow<List<NotificationFilterDiagnostic>>(emptyList())
    val recentDiagnostics: StateFlow<List<NotificationFilterDiagnostic>> = _recentDiagnostics.asStateFlow()

    fun init(context: Context) {
        if (prefs == null) {
            synchronized(lock) {
                if (prefs == null) {
                    val appContext = context.applicationContext ?: context
                    val sp = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    prefs = sp
                    loadLocked(sp)
                }
            }
        }
    }

    private fun loadLocked(sp: SharedPreferences) {
        disabledPackages.clear()
        enabledCustomPackages.clear()
        customProfiles.clear()
        recentApps.clear()

        sp.getStringSet(KEY_DISABLED_PACKAGES, emptySet())?.forEach {
            if (it.isNotBlank()) disabledPackages.add(it)
        }
        sp.getStringSet(KEY_ENABLED_CUSTOM_PACKAGES, emptySet())?.forEach {
            if (it.isNotBlank()) enabledCustomPackages.add(it)
        }
        messengerFilterMode = MessengerFilterMode.fromName(
            sp.getString(KEY_WHATSAPP_MODE, MessengerFilterMode.OFF.name)
        )

        sp.getString(KEY_CUSTOM_PROFILES_JSON, null)?.let { raw ->
            runCatching {
                val obj = JSONObject(raw)
                obj.keys().forEach { pkg ->
                    val profile = ParserProfile.entries.firstOrNull {
                        it.name == obj.optString(pkg)
                    }
                    if (profile != null) {
                        customProfiles[pkg] = profile
                    }
                }
            }
        }

        sp.getString(KEY_RECENT_APPS_JSON, null)?.let { raw ->
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val pkg = obj.optString("pkg", "").trim()
                    val label = obj.optString("label", pkg).trim()
                    val ts = obj.optLong("ts", 0L)
                    if (pkg.isNotBlank()) {
                        recentApps[pkg] = label.ifBlank { pkg } to ts
                    }
                }
            }
        }
    }

    fun isPackageAllowed(packageName: String): Boolean {
        val pkg = packageName.trim()
        if (pkg.isBlank()) return false

        if (pkg in MESSENGER_PACKAGES) {
            if (messengerFilterMode == MessengerFilterMode.OFF) return false
            if (disabledPackages.contains(pkg)) return false
            // Messenger requires explicit user enablement or non-OFF mode
            val curated = curatedByPackage[pkg]
            return if (prefs == null) {
                curated?.defaultEnabled == true
            } else {
                enabledCustomPackages.contains(pkg) || messengerFilterMode != MessengerFilterMode.OFF
            }
        }

        val curated = curatedByPackage[pkg]
        if (curated != null) {
            if (disabledPackages.contains(pkg)) return false
            return curated.defaultEnabled || enabledCustomPackages.contains(pkg)
        }

        return enabledCustomPackages.contains(pkg) && !disabledPackages.contains(pkg)
    }

    fun getParserProfile(packageName: String): ParserProfile {
        customProfiles[packageName]?.let { return it }
        curatedByPackage[packageName]?.let { return it.parserProfile }
        if (packageName in MESSENGER_PACKAGES) return ParserProfile.MESSENGER_STRICT
        return ParserProfile.BANK_OR_SMS
    }

    fun getDisplayName(packageName: String): String {
        curatedByPackage[packageName]?.let { return it.displayName }
        recentApps[packageName]?.first?.takeIf { it.isNotBlank() }?.let { return it }
        return packageName.substringAfterLast(".").replaceFirstChar { it.uppercase() }
    }

    fun getMessengerFilterMode(context: Context? = null): MessengerFilterMode {
        context?.let { init(it) }
        return messengerFilterMode
    }

    fun setMessengerFilterMode(context: Context, mode: MessengerFilterMode) {
        init(context)
        synchronized(lock) {
            messengerFilterMode = mode
            if (mode == MessengerFilterMode.OFF) {
                MESSENGER_PACKAGES.forEach { pkg ->
                    enabledCustomPackages.remove(pkg)
                    disabledPackages.add(pkg)
                }
            } else {
                // Enable WhatsApp & WhatsApp Business when user picks a non-OFF filter mode
                listOf("com.whatsapp", "com.whatsapp.w4b").forEach { pkg ->
                    disabledPackages.remove(pkg)
                    enabledCustomPackages.add(pkg)
                }
            }
            persistLocked()
        }
    }

    fun setPackageEnabled(
        context: Context,
        packageName: String,
        enabled: Boolean,
        customProfile: ParserProfile? = null
    ) {
        init(context)
        val pkg = packageName.trim()
        if (pkg.isBlank()) return
        synchronized(lock) {
            if (enabled) {
                disabledPackages.remove(pkg)
                val curated = curatedByPackage[pkg]
                if (curated == null || !curated.defaultEnabled) {
                    enabledCustomPackages.add(pkg)
                }
                if (pkg in MESSENGER_PACKAGES && messengerFilterMode == MessengerFilterMode.OFF) {
                    messengerFilterMode = MessengerFilterMode.STRICT_BANK_ALERTS_ONLY
                }
            } else {
                disabledPackages.add(pkg)
                enabledCustomPackages.remove(pkg)
                if (pkg in MESSENGER_PACKAGES && MESSENGER_PACKAGES.none { isPackageAllowed(it) }) {
                    messengerFilterMode = MessengerFilterMode.OFF
                }
            }
            if (customProfile != null) {
                customProfiles[pkg] = customProfile
            }
            persistLocked()
        }
    }

    fun applyPreset(context: Context, preset: String) {
        init(context)
        synchronized(lock) {
            when (preset) {
                "ALL_UPI" -> {
                    CURATED_APPS.filter { it.group == AppNotificationGroup.UPI_WALLET }.forEach {
                        disabledPackages.remove(it.packageName)
                    }
                }
                "BANKS_SMS" -> {
                    CURATED_APPS.filter {
                        it.group == AppNotificationGroup.BANK_CARD || it.group == AppNotificationGroup.SMS
                    }.forEach {
                        disabledPackages.remove(it.packageName)
                    }
                }
                "BLOCK_MESSENGERS" -> {
                    messengerFilterMode = MessengerFilterMode.OFF
                    MESSENGER_PACKAGES.forEach {
                        enabledCustomPackages.remove(it)
                        disabledPackages.add(it)
                    }
                }
                "RESET_DEFAULTS" -> {
                    disabledPackages.clear()
                    enabledCustomPackages.clear()
                    customProfiles.clear()
                    messengerFilterMode = MessengerFilterMode.OFF
                }
            }
            persistLocked()
        }
    }

    fun recordSeenApp(context: Context, packageName: String, appLabel: String?) {
        init(context)
        val pkg = packageName.trim()
        if (pkg.isBlank() || pkg == context.packageName) return
        val cleanLabel = appLabel?.trim()?.takeIf { it.isNotBlank() } ?: getDisplayName(pkg)
        synchronized(lock) {
            recentApps[pkg] = cleanLabel to System.currentTimeMillis()
            if (recentApps.size > MAX_RECENT_APPS) {
                val sorted = recentApps.entries.sortedByDescending { it.value.second }.take(MAX_RECENT_APPS)
                recentApps.clear()
                sorted.forEach { recentApps[it.key] = it.value }
            }
            persistRecentAppsLocked()
        }
    }

    fun recordDiagnostic(
        appName: String,
        packageName: String,
        decision: String,
        accepted: Boolean
    ) {
        val current = _recentDiagnostics.value
        val item = NotificationFilterDiagnostic(
            appName = appName,
            packageName = packageName,
            decision = decision,
            accepted = accepted
        )
        _recentDiagnostics.value = (listOf(item) + current).take(MAX_DIAGNOSTICS)
    }

    fun getSelectableApps(context: Context): List<SelectableNotificationApp> {
        init(context)
        val pm = context.packageManager
        val discoveredLauncherApps = mutableMapOf<String, Pair<String, Drawable?>>()

        // Discover launcher apps visible via manifest <queries>
        runCatching {
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION")
            val resolved = pm.queryIntentActivities(mainIntent, 0)
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == context.packageName) continue
                val label = runCatching { ri.loadLabel(pm).toString() }.getOrNull().orEmpty()
                val icon = runCatching { ri.loadIcon(pm) }.getOrNull()
                if (pkg !in discoveredLauncherApps) {
                    discoveredLauncherApps[pkg] = label.ifBlank { pkg } to icon
                }
            }
        }

        val allPackages = linkedSetOf<String>()
        CURATED_APPS.forEach { allPackages.add(it.packageName) }
        enabledCustomPackages.forEach { allPackages.add(it) }
        recentApps.keys.forEach { allPackages.add(it) }
        discoveredLauncherApps.keys.forEach { allPackages.add(it) }

        return allPackages.mapNotNull { pkg ->
            if (pkg == context.packageName) return@mapNotNull null
            val curated = curatedByPackage[pkg]
            val launcherInfo = discoveredLauncherApps[pkg]
            val appInfo = runCatching {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(pkg, 0)
            }.getOrNull()

            val isInstalled = appInfo != null || launcherInfo != null
            val resolvedLabel = curated?.displayName
                ?: launcherInfo?.first?.takeIf { it.isNotBlank() }
                ?: appInfo?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() }
                ?: recentApps[pkg]?.first
                ?: pkg
            val resolvedIcon = launcherInfo?.second
                ?: appInfo?.let { runCatching { pm.getApplicationIcon(it) }.getOrNull() }

            val group = curated?.group ?: when {
                pkg in MESSENGER_PACKAGES -> AppNotificationGroup.MESSAGING
                else -> AppNotificationGroup.OTHER
            }

            SelectableNotificationApp(
                packageName = pkg,
                displayName = resolvedLabel,
                group = group,
                parserProfile = getParserProfile(pkg),
                isEnabled = isPackageAllowed(pkg),
                isInstalled = isInstalled,
                isBuiltIn = curated != null,
                icon = resolvedIcon,
                lastSeenAt = recentApps[pkg]?.second
            )
        }.sortedWith(
            compareByDescending<SelectableNotificationApp> { it.isEnabled }
                .thenByDescending { it.isInstalled }
                .thenByDescending { it.isBuiltIn }
                .thenBy { it.displayName.lowercase() }
        )
    }

    fun enabledAppCount(context: Context): Int {
        init(context)
        return getSelectableApps(context).count { it.isInstalled && it.isEnabled }
    }

    fun clearForTesting() {
        synchronized(lock) {
            disabledPackages.clear()
            enabledCustomPackages.clear()
            customProfiles.clear()
            recentApps.clear()
            messengerFilterMode = MessengerFilterMode.OFF
            prefs?.edit()
                ?.remove(KEY_DISABLED_PACKAGES)
                ?.remove(KEY_ENABLED_CUSTOM_PACKAGES)
                ?.remove(KEY_WHATSAPP_MODE)
                ?.remove(KEY_CUSTOM_PROFILES_JSON)
                ?.remove(KEY_RECENT_APPS_JSON)
                ?.apply()
            _recentDiagnostics.value = emptyList()
            _policyVersion.value = _policyVersion.value + 1
        }
    }

    private fun persistLocked() {
        val profileObj = JSONObject()
        customProfiles.forEach { (k, v) -> profileObj.put(k, v.name) }
        prefs?.edit()
            ?.putStringSet(KEY_DISABLED_PACKAGES, disabledPackages.toSet())
            ?.putStringSet(KEY_ENABLED_CUSTOM_PACKAGES, enabledCustomPackages.toSet())
            ?.putString(KEY_WHATSAPP_MODE, messengerFilterMode.name)
            ?.putString(KEY_CUSTOM_PROFILES_JSON, profileObj.toString())
            ?.apply()
        _policyVersion.value = _policyVersion.value + 1
    }

    private fun persistRecentAppsLocked() {
        val arr = JSONArray()
        recentApps.entries.sortedByDescending { it.value.second }.take(MAX_RECENT_APPS).forEach { (pkg, pair) ->
            arr.put(
                JSONObject().apply {
                    put("pkg", pkg)
                    put("label", pair.first)
                    put("ts", pair.second)
                }
            )
        }
        prefs?.edit()?.putString(KEY_RECENT_APPS_JSON, arr.toString())?.apply()
        _policyVersion.value = _policyVersion.value + 1
    }
}
