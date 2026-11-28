package com.ilandlord.ai.payment

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MpesaDarajaService(
    private val consumerKey: String = "YOUR_DARAJA_CONSUMER_KEY",
    private val consumerSecret: String = "YOUR_DARAJA_CONSUMER_SECRET",
    private val passkey: String = "YOUR_DARAJA_PASSKEY",
    private val shortCode: String = "174379",
    private val callbackUrl: String = "https://mydomain.com",
    private val isSandbox: Boolean = true
) {
    private val baseUrl = if (isSandbox) {
        "https://safaricom.co.ke"
    } else {
        "https://safaricom.co.ke"
    }

    suspend fun initiateStkPush(
        phoneNumber: String,
        amountKes: Int,
        accountReference: String = "iLandlordAI",
        transactionDesc: String = "Ad Listing Payment"
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val formattedPhone = formatPhoneNumber(phoneNumber)
            val accessToken = getAccessToken()
                ?: return@withContext Result.failure(Exception("Failed to authenticate with M-Pesa"))

            val timestamp = SimpleDateFormat("yyyyMMddHHmmss", Locale.getDefault()).format(Date())
            val password = Base64.encodeToString(
                "$shortCode$passkey$timestamp".toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP
            )

            val payload = JSONObject().apply {
                put("BusinessShortCode", shortCode)
                put("Password", password)
                put("Timestamp", timestamp)
                put("TransactionType", "CustomerPayBillOnline")
                put("Amount", amountKes)
                put("PartyA", formattedPhone)
                put("PartyB", shortCode)
                put("PhoneNumber", formattedPhone)
                put("CallBackURL", callbackUrl)
                put("AccountReference", accountReference)
                put("TransactionDesc", transactionDesc)
            }

            val url = URL("$baseUrl/mpesa/stkpush/v1/processrequest")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "application/json")
                doOutput = true
            }

            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val responseCode = conn.responseCode
            val responseText = if (responseCode in 200..299) {
                conn.inputStream.bufferedReader().readText()
            } else {
                conn.errorStream?.bufferedReader()?.readText() ?: "Unknown M-Pesa error"
            }

            if (responseCode in 200..299) {
                Result.success(responseText)
            } else {
                Result.failure(Exception("STK Push failed ($responseCode): $responseText"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun getAccessToken(): String? {
        val credentials = "$consumerKey:$consumerSecret"
        val basicAuth = "Basic " + Base64.encodeToString(
            credentials.toByteArray(Charsets.UTF_8),
            Base64.NO_WRAP
        )

        val url = URL("$baseUrl/oauth/v1/generate?grant_type=client_credentials")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", basicAuth)
        }

        return if (conn.responseCode in 200..299) {
            val response = conn.inputStream.bufferedReader().readText()
            JSONObject(response).optString("access_token", null)
        } else {
            null
        }
    }

    private fun formatPhoneNumber(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        return when {
            digits.startsWith("254") && digits.length == 12 -> digits
            digits.startsWith("0") && digits.length == 10 -> "254" + digits.substring(1)
            digits.length == 9 -> "254$digits"
            else -> digits
        }
    }
}
