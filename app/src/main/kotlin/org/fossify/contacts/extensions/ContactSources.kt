package org.fossify.contacts.extensions

import android.accounts.AccountManager
import android.accounts.AuthenticatorDescription
import android.content.Context
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import org.fossify.commons.helpers.ContactsHelper
import org.fossify.commons.helpers.SMT_PRIVATE
import org.fossify.commons.models.contacts.ContactSource
import org.fossify.contacts.R

/*
 * Samsung One UI style contact sources ("accounts"): friendly names and app icons instead of raw account types like
 * vnd.sec.contact.phone, and one entry per account even when Android lists the same address under several types.
 */

private val knownSourceNames = mapOf(
    "com.google" to "Google",
    "com.whatsapp" to "WhatsApp",
    "org.telegram.messenger" to "Telegram",
    "org.thoughtcrime.securesms" to "Signal",
    "com.viber.voip" to "Viber",
    "ch.threema.app" to "Threema",
    "vnd.sec.contact.phone" to "Phone",
    "vnd.sec.contact.sim" to "SIM 1",
    "vnd.sec.contact.sim2" to "SIM 2",
    "com.osp.app.signin" to "Samsung account",
    "at.bitfire.davdroid.address_book" to "DAVx⁵",
    "at.bitfire.davdroid" to "DAVx⁵",
    "com.android.exchange" to "Exchange",
    "com.samsung.android.exchange" to "Exchange",
    "com.google.android.gm.exchange" to "Exchange",
    "com.whatsapp.w4b" to "WhatsApp Business",
    "org.telegram.messenger.web" to "Telegram",
    "org.telegram.plus" to "Telegram Plus",
    "org.thunderdog.challegram" to "Telegram X",
    "com.facebook.orca" to "Messenger",
    "com.facebook.auth.login" to "Facebook",
    "com.skype.raider" to "Skype",
    "com.skype.contacts.sync" to "Skype",
    "com.microsoft.teams" to "Teams",
    "com.linkedin.android" to "LinkedIn",
    "jp.naver.line.android.contact" to "LINE",
    "com.discord" to "Discord",
    "im.vector.app" to "Element",
    "org.briarproject.briar.android" to "Briar",
)

/** Sorting weight: Google first, then other synced accounts, then the phone and SIM cards, then the app's own storage. */
private fun ContactSource.sortWeight() = when {
    type == "com.google" -> 0
    type == SMT_PRIVATE -> 4
    type.startsWith("vnd.sec.contact.sim") -> 3
    type == "vnd.sec.contact.phone" || name.isEmpty() -> 2
    else -> 1
}

private fun Context.getAuthenticator(type: String): AuthenticatorDescription? = try {
    AccountManager.get(this).authenticatorTypes.firstOrNull { it.type == type }
} catch (e: Exception) {
    null
}

/** A short app-style name for a source, like "Google", "WhatsApp", "Phone" or "SIM 1". */
fun Context.getFriendlySourceName(source: ContactSource): String {
    if (source.type == SMT_PRIVATE) return getString(org.fossify.commons.R.string.phone_storage_hidden)
    if (source.name.isEmpty() && source.type.isEmpty()) return getString(R.string.phone_storage)
    knownSourceNames[source.type]?.let { return it }

    // otherwise use the name the app that owns the account gives itself
    getAppLabelForType(source.type)?.let { return it }

    // a name we can't place: show the account type so it can be recognised, e.g. "org.example.app"
    return source.type.ifEmpty { source.publicName.ifEmpty { source.name } }
}

/** Name of the app behind an account type: its account label, else the app's own name. Null when Android can't tell. */
private fun Context.getAppLabelForType(type: String): String? {
    val authenticator = getAuthenticator(type)
    if (authenticator != null) {
        if (authenticator.labelId != 0) {
            try {
                val label = packageManager.getResourcesForApplication(authenticator.packageName).getString(authenticator.labelId)
                if (label.isNotBlank()) return label
            } catch (ignored: Exception) {
            }
        }
        getAppName(authenticator.packageName)?.let { return it }
    }

    // many apps use their package name as the account type, sometimes with a suffix
    var candidate = type
    while (candidate.contains('.')) {
        getAppName(candidate)?.let { return it }
        candidate = candidate.substringBeforeLast('.')
    }
    return null
}

private fun Context.getAppName(packageName: String): String? = try {
    val info = packageManager.getApplicationInfo(packageName, 0)
    packageManager.getApplicationLabel(info).toString().takeIf { it.isNotBlank() }
} catch (e: Exception) {
    null
}

/** The account address under the name, like "someone@gmail.com". Empty for internal names that mean nothing to people. */
fun getSourceDetail(source: ContactSource): String {
    val name = source.name
    if (name.isEmpty() || source.type == SMT_PRIVATE) return ""
    if (name.startsWith("vnd.sec.") || name.endsWith(".account_name") || name.equals("phone", true) || name == source.type) return ""
    return name
}

/** The owning app's icon, if Android has one for this account type. */
fun Context.getSourceIcon(source: ContactSource): Drawable? {
    val authenticator = getAuthenticator(source.type) ?: return try {
        packageManager.getApplicationIcon(source.type)
    } catch (e: Exception) {
        null
    }
    val iconId = if (authenticator.smallIconId != 0) authenticator.smallIconId else authenticator.iconId
    if (iconId == 0) return null
    return try {
        packageManager.getResourcesForApplication(authenticator.packageName).getDrawable(iconId, null)
    } catch (e: Exception) {
        null
    }
}

/**
 * Sources grouped by account name: Android can list one address under several account types, but contacts only remember
 * the account name, so they are one and the same choice. The Google entry wins as the group's face.
 */
fun groupContactSources(sources: List<ContactSource>): List<List<ContactSource>> {
    return sources
        .groupBy { if (it.type == SMT_PRIVATE) SMT_PRIVATE else it.name }
        .values
        .map { group -> group.sortedBy { it.sortWeight() } }
        .sortedWith(compareBy({ it.first().sortWeight() }, { it.first().name.lowercase() }))
}

/** "Google · someone@gmail.com", or just "Phone". */
fun Context.getSourceLabel(source: ContactSource): String {
    val detail = getSourceDetail(source)
    val name = getFriendlySourceName(source)
    return if (detail.isEmpty() || detail == name) name else "$name · $detail"
}

/** Friendly label for a contact's stored source name, looked up on a background thread. */
fun Context.getFriendlySourceLabel(sourceName: String, callback: (String) -> Unit) {
    if (sourceName == SMT_PRIVATE) {
        callback(getString(org.fossify.commons.R.string.phone_storage_hidden))
        return
    }
    ContactsHelper(this).getContactSources { sources ->
        val group = groupContactSources(sources).firstOrNull { it.first().name == sourceName }
        val label = if (group != null) getSourceLabel(group.first()) else sourceName.ifEmpty { getString(R.string.phone_storage) }
        Handler(Looper.getMainLooper()).post { callback(label) }
    }
}

/** Same as [getFriendlySourceLabel], for code that already has the list of sources. */
fun Context.getFriendlySourceLabelSync(sourceName: String, sources: List<ContactSource>): String {
    if (sourceName == SMT_PRIVATE) return getString(org.fossify.commons.R.string.phone_storage_hidden)
    val group = groupContactSources(sources).firstOrNull { it.first().name == sourceName }
    return if (group != null) getSourceLabel(group.first()) else sourceName.ifEmpty { getString(R.string.phone_storage) }
}

// ---------------------------------------------------------------------------------------------
// Default account for new contacts (Settings). Empty means "the last one used", Fossify's own behaviour.
// ---------------------------------------------------------------------------------------------

private const val DEFAULT_SOURCE_KEY = "default_contact_source"

var Context.defaultContactSource: String
    get() = getSharedPreferences("one_ui_style", Context.MODE_PRIVATE).getString(DEFAULT_SOURCE_KEY, "") ?: ""
    set(value) = getSharedPreferences("one_ui_style", Context.MODE_PRIVATE).edit().putString(DEFAULT_SOURCE_KEY, value).apply()

private const val DEFAULT_SOURCE_PRESET_KEY = "default_contact_source_preset"

/**
 * One time only: start with the Google account as the default for new contacts, so they sync to Google Contacts.
 * After that it is the user's choice in Settings, and nothing here changes it again.
 */
fun Context.preselectGoogleDefaultSourceOnce() {
    val prefs = getSharedPreferences("one_ui_style", Context.MODE_PRIVATE)
    if (prefs.getBoolean(DEFAULT_SOURCE_PRESET_KEY, false)) return
    ContactsHelper(this).getSaveableContactSources { sources ->
        val google = sources.firstOrNull { it.type == "com.google" } ?: return@getSaveableContactSources
        if (defaultContactSource.isEmpty()) {
            defaultContactSource = google.name
        }
        prefs.edit().putBoolean(DEFAULT_SOURCE_PRESET_KEY, true).apply()
    }
}
