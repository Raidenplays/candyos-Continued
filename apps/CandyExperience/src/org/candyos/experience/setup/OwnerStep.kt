package org.candyos.experience.setup

import android.app.Activity
import android.content.ContentProviderOperation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.UserManager
import android.provider.ContactsContract
import android.provider.MediaStore
import android.util.Log
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.Toast
import java.io.ByteArrayOutputStream

/**
 * CandyOS: 4.4's "This phone belongs to..." setup page. The name and photo fill the owner
 * profile ("Me" in People, ContactsContract.Profile) and this user's name and picture
 * (the user switcher, the lock screen's owner). All optional.
 */
class OwnerStep(
    private val activity: Activity,
    private val photoView: ImageView,
    private val firstName: EditText,
    private val lastName: EditText,
    takePhoto: Button,
    choosePhoto: Button,
) {
    private var photo: Bitmap? = null

    init {
        takePhoto.setOnClickListener {
            try {
                // no EXTRA_OUTPUT: the camera hands back a small picture, enough for a profile
                activity.startActivityForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE),
                        REQUEST_TAKE_PHOTO)
            } catch (e: RuntimeException) {
                Log.w(TAG, "no camera app", e)
                Toast.makeText(activity, android.R.string.cancel, Toast.LENGTH_SHORT).show()
            }
        }
        choosePhoto.setOnClickListener {
            try {
                activity.startActivityForResult(
                        Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                                .addCategory(Intent.CATEGORY_OPENABLE),
                        REQUEST_CHOOSE_PHOTO)
            } catch (e: RuntimeException) {
                Log.w(TAG, "no picker", e)
            }
        }
        photoView.setOnClickListener { takePhoto.performClick() }
    }

    /** Returns true if the result was this step's. */
    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != REQUEST_TAKE_PHOTO && requestCode != REQUEST_CHOOSE_PHOTO) return false
        if (resultCode != Activity.RESULT_OK || data == null) return true
        val picked: Bitmap? = try {
            if (requestCode == REQUEST_TAKE_PHOTO) {
                @Suppress("DEPRECATION")
                data.extras?.get("data") as? Bitmap
            } else {
                data.data?.let { decodeScaled(it) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "could not read the photo", e)
            null
        }
        if (picked != null) {
            photo = squareCrop(picked)
            photoView.setImageBitmap(photo)
        }
        return true
    }

    /** Saves whatever was filled in. Never throws. */
    fun apply() {
        val first = firstName.text.toString().trim()
        val last = lastName.text.toString().trim()
        val full = listOf(first, last).filter { it.isNotEmpty() }.joinToString(" ")
        if (full.isEmpty() && photo == null) return
        val jpeg = photo?.let { bmp ->
            ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    .toByteArray()
        }
        try {
            writeProfile(first, last, jpeg)
        } catch (e: Exception) {
            Log.e(TAG, "could not write the owner profile", e)
        }
        try {
            val um = activity.getSystemService(UserManager::class.java)
            if (full.isNotEmpty()) um.setUserName(full)
            photo?.let { um.setUserIcon(it) }
        } catch (e: Exception) {
            Log.e(TAG, "could not set the user's name or picture", e)
        }
    }

    private fun writeProfile(first: String, last: String, jpeg: ByteArray?) {
        val ops = ArrayList<ContentProviderOperation>()
        ops.add(ContentProviderOperation.newInsert(ContactsContract.Profile.CONTENT_RAW_CONTACTS_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                .build())
        if (first.isNotEmpty() || last.isNotEmpty()) {
            ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, first)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, last)
                    .build())
        }
        if (jpeg != null) {
            ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, jpeg)
                    .build())
        }
        // The data rows reference a profile raw contact, so ContactsProvider puts them in
        // the profile database too.
        activity.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
    }

    private fun decodeScaled(uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        activity.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_SIZE && bounds.outHeight / (sample * 2) >= MAX_SIZE) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return activity.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }

    private fun squareCrop(src: Bitmap): Bitmap {
        val side = minOf(src.width, src.height)
        val cropped = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2,
                side, side)
        return if (side > MAX_SIZE) Bitmap.createScaledBitmap(cropped, MAX_SIZE, MAX_SIZE, true)
        else cropped
    }

    companion object {
        private const val TAG = "CandySetupOwner"
        const val REQUEST_TAKE_PHOTO = 7101
        const val REQUEST_CHOOSE_PHOTO = 7102
        private const val MAX_SIZE = 512
    }
}
