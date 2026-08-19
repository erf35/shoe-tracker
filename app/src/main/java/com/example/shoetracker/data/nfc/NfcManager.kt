package com.example.shoetracker.data.nfc

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.util.Log
import androidx.core.content.IntentCompat
import java.nio.charset.Charset

class NfcManager(private val activity: Activity) {

    private val nfcAdapter: NfcAdapter? = NfcAdapter.getDefaultAdapter(activity)

    fun enableForegroundDispatch() {
        val adapter = nfcAdapter ?: return
        val intent = Intent(activity, activity.javaClass).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pendingIntent = PendingIntent.getActivity(
            activity, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        val ndefFilter = IntentFilter(NfcAdapter.ACTION_NDEF_DISCOVERED).apply {
            try {
                addDataType("text/plain")
            } catch (e: IntentFilter.MalformedMimeTypeException) {
                Log.e("NfcManager", "Malformed mime type", e)
            }
        }
        val tagFilter = IntentFilter(NfcAdapter.ACTION_TAG_DISCOVERED)
        val techFilter = IntentFilter(NfcAdapter.ACTION_TECH_DISCOVERED)

        adapter.enableForegroundDispatch(activity, pendingIntent, arrayOf(ndefFilter, tagFilter, techFilter), null)
    }

    fun disableForegroundDispatch() {
        nfcAdapter?.disableForegroundDispatch(activity)
    }

    fun readShoeId(intent: Intent): String? {
        val tag: Tag? = IntentCompat.getParcelableExtra(intent, NfcAdapter.EXTRA_TAG, Tag::class.java)
        tag ?: return null

        val ndef = Ndef.get(tag) ?: return null
        
        try {
            ndef.connect()
            val message = ndef.ndefMessage
            if (message != null && message.records.isNotEmpty()) {
                val record = message.records[0]
                val payload = record.payload
                
                if (payload.isEmpty()) return null

                // Decode text record status byte
                val textEncoding = if ((payload[0].toInt() and 128) == 0) Charset.forName("UTF-8") else Charset.forName("UTF-16")
                val languageCodeLength = payload[0].toInt() and 0x3F
                val textOffset = languageCodeLength + 1
                val textLength = payload.size - textOffset
                if (textLength < 0) return null

                return String(payload, textOffset, textLength, textEncoding)
            }
        } catch (e: Exception) {
            Log.e("NfcManager", "Error reading NFC", e)
        } finally {
            try { ndef.close() } catch (e: Exception) {}
        }
        return null
    }

    fun writeShoeId(intent: Intent, shoeId: String): Boolean {
        val tag: Tag? = IntentCompat.getParcelableExtra(intent, NfcAdapter.EXTRA_TAG, Tag::class.java)
        tag ?: return false

        val textRecord = createTextRecord(shoeId)
        val message = NdefMessage(arrayOf(textRecord))

        var ndef: Ndef? = null
        var formatable: NdefFormatable? = null

        try {
            ndef = Ndef.get(tag)
            if (ndef != null) {
                ndef.connect()
                if (!ndef.isWritable) {
                    return false
                }
                ndef.writeNdefMessage(message)
                return true
            } else {
                formatable = NdefFormatable.get(tag)
                if (formatable != null) {
                    formatable.connect()
                    formatable.format(message)
                    return true
                }
            }
        } catch (e: Exception) {
            Log.e("NfcManager", "Error writing NFC", e)
        } finally {
            try { ndef?.close() } catch (e: Exception) {}
            try { formatable?.close() } catch (e: Exception) {}
        }
        return false
    }

    private fun createTextRecord(payload: String): NdefRecord {
        val langBytes = "en".toByteArray(Charset.forName("US-ASCII"))
        val textBytes = payload.toByteArray(Charset.forName("UTF-8"))
        val utfBit = 0
        val status = (utfBit + langBytes.size).toChar()
        val data = ByteArray(1 + langBytes.size + textBytes.size)
        data[0] = status.code.toByte()
        System.arraycopy(langBytes, 0, data, 1, langBytes.size)
        System.arraycopy(textBytes, 0, data, 1 + langBytes.size, textBytes.size)
        return NdefRecord(NdefRecord.TNF_WELL_KNOWN, NdefRecord.RTD_TEXT, ByteArray(0), data)
    }
}
