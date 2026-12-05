package org.fossify.contacts.helpers

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract.AUTHORITY
import android.provider.ContactsContract.CommonDataKinds
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import org.fossify.commons.extensions.getIntValue
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.helpers.ContactsHelper
import org.fossify.commons.helpers.DEFAULT_ORGANIZATION_TYPE
import org.fossify.commons.helpers.DEFAULT_WEBSITE_TYPE
import org.fossify.commons.helpers.LocalContactsHelper
import org.fossify.commons.models.contacts.Contact

/**
 * The same email address can belong to several accounts on a phone (for example a Google account and a
 * Samsung account). Commons saves new contacts into whichever of those it finds first, which can send a
 * contact meant for Google somewhere else. This picks Google when it is one of them.
 */
fun Context.resolveAccountType(accountName: String): String {
    val matches = ContactsHelper(this).getDeviceContactSources().filter { it.name == accountName }
    return (matches.firstOrNull { it.type == "com.google" } ?: matches.firstOrNull())?.type ?: ""
}

/** A copy of Commons ContactsHelper.insertContact that saves into the given account type. */
fun Context.insertContactIntoAccount(contact: Contact, accountType: String = resolveAccountType(contact.source)): Boolean {
    if (contact.isPrivate()) {
        return LocalContactsHelper(this).insertOrUpdateContact(contact)
    }

    val context = this
    try {
        val operations = ArrayList<ContentProviderOperation>()
        ContentProviderOperation.newInsert(RawContacts.CONTENT_URI).apply {
            withValue(RawContacts.ACCOUNT_NAME, contact.source)
            withValue(RawContacts.ACCOUNT_TYPE, accountType)
            operations.add(build())
        }

        // names
        ContentProviderOperation.newInsert(Data.CONTENT_URI).apply {
            withValueBackReference(Data.RAW_CONTACT_ID, 0)
            withValue(Data.MIMETYPE, CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
            withValue(CommonDataKinds.StructuredName.PREFIX, contact.prefix)
            withValue(CommonDataKinds.StructuredName.GIVEN_NAME, contact.firstName)
            withValue(CommonDataKinds.StructuredName.MIDDLE_NAME, contact.middleName)
            withValue(CommonDataKinds.StructuredName.FAMILY_NAME, contact.surname)
            withValue(CommonDataKinds.StructuredName.SUFFIX, contact.suffix)
            operations.add(build())
        }

        // nickname
        ContentProviderOperation.newInsert(Data.CONTENT_URI).apply {
            withValueBackReference(Data.RAW_CONTACT_ID, 0)
            withValue(Data.MIMETYPE, CommonDataKinds.Nickname.CONTENT_ITEM_TYPE)
            withValue(CommonDataKinds.Nickname.NAME, contact.nickname)
            operations.add(build())
        }

        // phone numbers
        contact.phoneNumbers.forEach {
            ContentProviderOperation.newInsert(Data.CONTENT_URI).apply {
                withValueBackReference(Data.RAW_CONTACT_ID, 0)
                withValue(Data.MIMETYPE, CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                withValue(CommonDataKinds.Phone.NUMBER, it.value)
                withValue(CommonDataKinds.Phone.NORMALIZED_NUMBER, it.normalizedNumber)
                withValue(CommonDataKinds.Phone.TYPE, it.type)
                withValue(CommonDataKinds.Phone.LABEL, it.label)
                withValue(CommonDataKinds.Phone.IS_PRIMARY, it.isPrimary)
                operations.add(build())
            }
        }

        // emails
        contact.emails.forEach {
            ContentProviderOperation.newInsert(Data.CONTENT_URI).apply {
                withValueBackReference(Data.RAW_CONTACT_ID, 0)
                withValue(Data.MIMETYPE, CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                withValue(CommonDataKinds.Email.DATA, it.value)
                withValue(CommonDataKinds.Email.TYPE, it.type)
                withValue(CommonDataKinds.Email.LABEL, it.label)
                operations.add(build())
            }
        }

        // addresses
        contact.addresses.forEach {
            ContentProviderOperation.newInsert(Data.CONTENT_URI).apply {
                withValueBackReference(Data.RAW_CONTACT_ID, 0)
                withValue(Data.MIMETYPE, CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE)
                withValue(CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS, it.value)
                withValue(CommonDataKinds.StructuredPostal.COUNTRY, it.country)
                withValue(CommonDataKinds.StructuredPostal.REGION, it.region)
                withValue(CommonDataKinds.StructuredPostal.CITY, it.city)
                withValue(CommonDataKinds.StructuredPostal.POSTCODE, it.postcode)
                withValue(CommonDataKinds.StructuredPostal.POBOX, it.pobox)
                withValue(CommonDataKinds.StructuredPostal.STREET, it.street)
                withValue(CommonDataKinds.StructuredPostal.NEIGHBORHOOD, it.neighborhood)
                withValue(CommonDataKinds.StructuredPostal.TYPE, it.type)
                withValue(CommonDataKinds.StructuredPostal.LABEL, it.label)
                operations.add(build())
            }
        }

        // IMs
        contact.IMs.forEach {
            ContentProviderOperation.newInsert(Data.CONTENT_URI).apply {
                withValueBackReference(Data.RAW_CONTACT_ID, 0)
                withValue(Data.MIMETYPE, CommonDataKinds.Im.CONTENT_ITEM_TYPE)
                withValue(CommonDataKinds.Im.DATA, it.value)
                withValue(CommonDataKinds.Im.PROTOCOL, it.type)
                withValue(CommonDataKinds.Im.CUSTOM_PROTOCOL, it.label)
                operations.add(build())
            }
        }

        // events
        contact.events.forEach {
            ContentProviderOperation.newInsert(Data.CONTENT_URI).apply {
                withValueBackReference(Data.RAW_CONTACT_ID, 0)
                withValue(Data.MIMETYPE, CommonDataKinds.Event.CONTENT_ITEM_TYPE)
                withValue(CommonDataKinds.Event.START_DATE, it.value)
                withValue(CommonDataKinds.Event.TYPE, it.type)
                operations.add(build())
            }
        }

        // notes
        ContentProviderOperation.newInsert(Data.CONTENT_URI).apply {
            withValueBackReference(Data.RAW_CONTACT_ID, 0)
            withValue(Data.MIMETYPE, CommonDataKinds.Note.CONTENT_ITEM_TYPE)
            withValue(CommonDataKinds.Note.NOTE, contact.notes)
            operations.add(build())
        }

        // organization
        if (contact.organization.isNotEmpty()) {
            ContentProviderOperation.newInsert(Data.CONTENT_URI).apply {
                withValueBackReference(Data.RAW_CONTACT_ID, 0)
                withValue(Data.MIMETYPE, CommonDataKinds.Organization.CONTENT_ITEM_TYPE)
                withValue(CommonDataKinds.Organization.COMPANY, contact.organization.company)
                withValue(CommonDataKinds.Organization.TYPE, DEFAULT_ORGANIZATION_TYPE)
                withValue(CommonDataKinds.Organization.TITLE, contact.organization.jobPosition)
                withValue(CommonDataKinds.Organization.TYPE, DEFAULT_ORGANIZATION_TYPE)
                operations.add(build())
            }
        }

        // websites
        contact.websites.forEach {
            ContentProviderOperation.newInsert(Data.CONTENT_URI).apply {
                withValueBackReference(Data.RAW_CONTACT_ID, 0)
                withValue(Data.MIMETYPE, CommonDataKinds.Website.CONTENT_ITEM_TYPE)
                withValue(CommonDataKinds.Website.URL, it)
                withValue(CommonDataKinds.Website.TYPE, DEFAULT_WEBSITE_TYPE)
                operations.add(build())
            }
        }

        // groups
        contact.groups.forEach {
            ContentProviderOperation.newInsert(Data.CONTENT_URI).apply {
                withValueBackReference(Data.RAW_CONTACT_ID, 0)
                withValue(Data.MIMETYPE, CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE)
                withValue(CommonDataKinds.GroupMembership.GROUP_ROW_ID, it.id)
                operations.add(build())
            }
        }

        // photo (inspired by https://gist.github.com/slightfoot/5985900)
        var fullSizePhotoData: ByteArray? = null
        if (contact.photoUri.isNotEmpty()) {
            val photoUri = Uri.parse(contact.photoUri)
            fullSizePhotoData = context.contentResolver.openInputStream(photoUri)?.readBytes()
        }

        val results = context.contentResolver.applyBatch(AUTHORITY, operations)

        // storing contacts on some devices seems to be messed up and they move on Phone instead, or disappear completely
        // try storing a lighter contact version with this oldschool version too just so it wont disappear, future edits work well
        if (accountType.contains(".sim")) {
            val simUri = Uri.parse("content://icc/adn")
            ContentValues().apply {
                put("number", contact.phoneNumbers.firstOrNull()?.value ?: "")
                put("tag", contact.getNameToDisplay())
                context.contentResolver.insert(simUri, this)
            }
        }

        // fullsize photo
        val rawId = ContentUris.parseId(results[0].uri!!)
        if (contact.photoUri.isNotEmpty() && fullSizePhotoData != null) {
            addFullSizePhoto(rawId, fullSizePhotoData)
        }

        // favorite, ringtone
        val userId = getRealContactId(rawId)
        if (userId != 0) {
            val uri = Uri.withAppendedPath(Contacts.CONTENT_URI, userId.toString())
            val contentValues = ContentValues(2)
            contentValues.put(Contacts.STARRED, contact.starred)
            contentValues.put(Contacts.CUSTOM_RINGTONE, contact.ringtone)
            context.contentResolver.update(uri, contentValues, null, null)
        }

        return true
    } catch (e: Exception) {
        context.showErrorToast(e)
        return false
    }
}

private fun Context.getRealContactId(rawId: Long): Int {
    val selection = "(${Data.MIMETYPE} = ? OR ${Data.MIMETYPE} = ?) AND ${Data.RAW_CONTACT_ID} = ?"
    val selectionArgs = arrayOf(CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE, CommonDataKinds.Organization.CONTENT_ITEM_TYPE, rawId.toString())
    contentResolver.query(Data.CONTENT_URI, arrayOf(Data.CONTACT_ID), selection, selectionArgs, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            return cursor.getIntValue(Data.CONTACT_ID)
        }
    }
    return 0
}

private fun Context.addFullSizePhoto(rawId: Long, fullSizePhotoData: ByteArray) {
    val baseUri = ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId)
    val displayPhotoUri = Uri.withAppendedPath(baseUri, RawContacts.DisplayPhoto.CONTENT_DIRECTORY)
    val fileDescriptor = contentResolver.openAssetFileDescriptor(displayPhotoUri, "rw")
    val photoStream = fileDescriptor!!.createOutputStream()
    photoStream.write(fullSizePhotoData)
    photoStream.close()
    fileDescriptor.close()
}
