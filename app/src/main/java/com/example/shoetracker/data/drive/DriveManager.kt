package com.example.shoetracker.data.drive

import android.content.Context
import android.util.Log
import com.example.shoetracker.data.model.ShoeRecord
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.googleapis.extensions.android.gms.auth.UserRecoverableAuthIOException
import com.google.api.client.http.ByteArrayContent
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import com.google.api.services.drive.model.File
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

class DriveManager(private val context: Context, val account: android.accounts.Account) {

    private val credential = GoogleAccountCredential.usingOAuth2(
        context, listOf(DriveScopes.DRIVE_APPDATA)
    ).setSelectedAccount(account)

    private val driveService = Drive.Builder(
        NetHttpTransport(),
        GsonFactory.getDefaultInstance(),
        credential
    ).setApplicationName("ShoeTracker").build()

    private val ledgerFileName = "shoes_ledger.json"
    private val gson = Gson()

    private var cachedFileId: String? = null

    /**
     * Reads the shoes_ledger.json from the Drive App Data folder.
     * Throws UserRecoverableAuthIOException if Drive scopes are not yet granted by the user.
     */
    suspend fun getShoesLedger(): List<ShoeRecord> = withContext(Dispatchers.IO) {
        val fileId = getLedgerFileId()
        if (fileId == null) {
            return@withContext emptyList()
        }
        return@withContext try {
            val outputStream = ByteArrayOutputStream()
            driveService.files().get(fileId).executeMediaAndDownloadTo(outputStream)
            val json = String(outputStream.toByteArray())
            val type = object : TypeToken<List<ShoeRecord>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: UserRecoverableAuthIOException) {
            throw e
        } catch (e: Exception) {
            Log.e("DriveManager", "Error reading shoes ledger from Drive", e)
            emptyList()
        }
    }

    /**
     * Overwrites or creates shoes_ledger.json in the Drive App Data folder.
     */
    suspend fun updateShoesLedger(shoes: List<ShoeRecord>) = withContext(Dispatchers.IO) {
        try {
            val fileId = getLedgerFileId()
            val json = gson.toJson(shoes)
            val content = ByteArrayContent.fromString("application/json", json)

            if (fileId == null) {
                // Create new file
                val fileMetadata = File().apply {
                    name = ledgerFileName
                    parents = listOf("appDataFolder")
                }
                val createdFile = driveService.files().create(fileMetadata, content).execute()
                cachedFileId = createdFile.id
            } else {
                // Update existing file
                val fileMetadata = File().apply {
                    name = ledgerFileName
                }
                driveService.files().update(fileId, fileMetadata, content).execute()
            }
        } catch (e: UserRecoverableAuthIOException) {
            throw e
        } catch (e: Exception) {
            Log.e("DriveManager", "Error updating ledger", e)
        }
    }

    /**
     * Clears or deletes the shoes_ledger.json file in the Drive App Data folder.
     */
    suspend fun clearShoesLedger() {
        withContext(Dispatchers.IO) {
            try {
                val fileId = getLedgerFileId()
                if (fileId != null) {
                    driveService.files().delete(fileId).execute()
                    cachedFileId = null
                }
            } catch (e: UserRecoverableAuthIOException) {
                throw e
            } catch (e: Exception) {
                Log.e("DriveManager", "Error clearing ledger file", e)
            }
            Unit
        }
    }

    private fun getLedgerFileId(): String? {
        if (cachedFileId != null) return cachedFileId
        
        return try {
            val result = driveService.files().list()
                .setSpaces("appDataFolder")
                .setQ("name='$ledgerFileName' and trashed=false")
                .setOrderBy("modifiedTime desc")
                .setFields("files(id, name)")
                .execute()
            
            cachedFileId = result.files?.firstOrNull()?.id
            cachedFileId
        } catch (e: Exception) {
            Log.e("DriveManager", "Error querying ledger file ID", e)
            null
        }
    }
}
