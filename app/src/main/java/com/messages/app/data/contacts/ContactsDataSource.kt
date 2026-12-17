package com.messages.app.data.contacts

import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.util.LruCache
import com.messages.app.core.common.PhoneNumberNormalizer
import com.messages.app.core.permissions.PermissionAndRoleHelper
import com.messages.app.domain.model.ContactInfo
import com.messages.app.domain.repository.ContactsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ContactsDataSource(private val context: Context) : ContactsRepository {

    private val avatarCache = LruCache<String, Bitmap>(128)
    private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 8)

    @Volatile
    private var cachedContacts: List<ContactInfo>? = null

    @Volatile
    private var cachedByMatchingKey: Map<String, ContactInfo> = emptyMap()

    @Volatile
    private var cachedPermissionGranted: Boolean = false

    fun notifyContactsChanged() {
        cachedContacts = null
        refreshTrigger.tryEmit(Unit)
    }

    fun getCachedAvatarBitmap(photoUri: String?): Bitmap? {
        if (photoUri.isNullOrBlank()) return null
        return avatarCache.get(photoUri)
    }

    override fun observeContacts(): Flow<List<ContactInfo>> = callbackFlow {
        var observerRegistered = false
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                launch(Dispatchers.IO) {
                    cachedContacts = null
                    trySend(loadAllContactsSync(forceRefresh = true))
                }
            }
        }

        fun ensureObserverRegistered() {
            if (!observerRegistered && PermissionAndRoleHelper.hasContactsPermission(context)) {
                observerRegistered = runCatching {
                    context.contentResolver.registerContentObserver(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        true,
                        observer
                    )
                    true
                }.getOrDefault(false)
            }
        }

        ensureObserverRegistered()
        trySend(loadAllContacts())

        val refreshJob = launch(Dispatchers.IO) {
            refreshTrigger.collect {
                ensureObserverRegistered()
                trySend(loadAllContactsSync(forceRefresh = true))
            }
        }

        awaitClose {
            refreshJob.cancel()
            if (observerRegistered) {
                runCatching { context.contentResolver.unregisterContentObserver(observer) }
            }
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun searchContacts(query: String): List<ContactInfo> = withContext(Dispatchers.IO) {
        val all = loadAllContactsSync(forceRefresh = false)
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext all
        val normalizedQuery = PhoneNumberNormalizer.matchingKey(trimmed)
        all.filter { contact ->
            contact.displayName.contains(trimmed, ignoreCase = true) ||
                contact.phoneNumber.contains(trimmed, ignoreCase = true) ||
                (normalizedQuery.isNotEmpty() &&
                    PhoneNumberNormalizer.matchingKey(contact.phoneNumber).contains(normalizedQuery))
        }
    }

    override suspend fun lookupContactByAddress(address: String): ContactInfo? = withContext(Dispatchers.IO) {
        if (!PermissionAndRoleHelper.hasContactsPermission(context) || address.isBlank()) {
            return@withContext null
        }
        val matchKey = PhoneNumberNormalizer.matchingKey(address)
        if (matchKey.isNotEmpty()) {
            cachedByMatchingKey[matchKey]?.let { return@withContext it }
        }

        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(address)
        )
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.PhoneLookup._ID,
                    ContactsContract.PhoneLookup.DISPLAY_NAME,
                    ContactsContract.PhoneLookup.NUMBER,
                    ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = if (!cursor.isNull(0)) cursor.getLong(0) else 0L
                    val name = cursor.getString(1).orEmpty()
                    val number = cursor.getString(2).orEmpty().ifBlank { address }
                    val photo = cursor.getString(3)
                    ContactInfo(
                        id = id,
                        displayName = name,
                        phoneNumber = number,
                        normalizedNumber = PhoneNumberNormalizer.normalize(number),
                        photoUri = photo
                    )
                } else null
            }
        }.getOrNull()
    }

    suspend fun loadAllContacts(): List<ContactInfo> = withContext(Dispatchers.IO) {
        loadAllContactsSync(forceRefresh = false)
    }

    suspend fun loadAvatarBitmap(photoUri: String?): Bitmap? = withContext(Dispatchers.IO) {
        if (photoUri.isNullOrBlank()) return@withContext null
        avatarCache.get(photoUri)?.let { return@withContext it }
        runCatching {
            val parsedUri = Uri.parse(photoUri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(parsedUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            if (maxDim > 160) {
                while ((maxDim / sampleSize) > 160) {
                    sampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            context.contentResolver.openInputStream(parsedUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull()?.also { bitmap ->
            avatarCache.put(photoUri, bitmap)
        }
    }

    @Synchronized
    private fun loadAllContactsSync(forceRefresh: Boolean): List<ContactInfo> {
        val hasPerm = PermissionAndRoleHelper.hasContactsPermission(context)
        if (!hasPerm) {
            cachedPermissionGranted = false
            cachedContacts = emptyList()
            cachedByMatchingKey = emptyMap()
            return emptyList()
        }
        val existing = cachedContacts
        if (!forceRefresh && existing != null && cachedPermissionGranted) {
            return existing
        }

        val result = mutableListOf<ContactInfo>()
        val byKey = HashMap<String, ContactInfo>()
        val seenKeys = HashSet<String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            ContactsContract.CommonDataKinds.Phone.TYPE
        )
        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val colId = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val colName = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val colNumber = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val colPhoto = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
                val colType = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)

                while (cursor.moveToNext()) {
                    val id = if (colId >= 0 && !cursor.isNull(colId)) cursor.getLong(colId) else 0L
                    val name = if (colName >= 0 && !cursor.isNull(colName)) cursor.getString(colName).orEmpty() else ""
                    val number = if (colNumber >= 0 && !cursor.isNull(colNumber)) cursor.getString(colNumber).orEmpty() else ""
                    if (number.isBlank()) continue
                    val normalized = PhoneNumberNormalizer.normalize(number)
                    val matchingKey = PhoneNumberNormalizer.matchingKey(normalized)
                    val dedupKey = "$id:$matchingKey"
                    if (!seenKeys.add(dedupKey)) continue

                    val photo = if (colPhoto >= 0 && !cursor.isNull(colPhoto)) cursor.getString(colPhoto) else null
                    val type = if (colType >= 0 && !cursor.isNull(colType)) {
                        cursor.getInt(colType)
                    } else {
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    }
                    val label = runCatching {
                        ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                            context.resources,
                            type,
                            null
                        )?.toString()
                    }.getOrNull()

                    val info = ContactInfo(
                        id = id,
                        displayName = name.ifBlank { number },
                        phoneNumber = number,
                        normalizedNumber = normalized,
                        photoUri = photo,
                        label = label
                    )
                    result.add(info)
                    if (matchingKey.isNotEmpty() && !byKey.containsKey(matchingKey)) {
                        byKey[matchingKey] = info
                    }
                }
            }
        }
        cachedPermissionGranted = true
        cachedContacts = result
        cachedByMatchingKey = byKey
        return result
    }
}
