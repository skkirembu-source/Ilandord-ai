const functions = require("firebase-functions");
const admin = require("firebase-admin");
const axios = require("axios");

admin.initializeApp();
const db = admin.firestore();

// Replace these with your Safaricom Daraja Portal credentials (Sandbox or Live)
const CONSUMER_KEY = process.env.DARAJA_CONSUMER_KEY || "YOUR_DARAJA_CONSUMER_KEY";
const CONSUMER_SECRET = process.env.DARAJA_CONSUMER_SECRET || "YOUR_DARAJA_CONSUMER_SECRET";
const SHORTCODE = process.env.DARAJA_SHORTCODE || "174379"; // Sandbox Paybill
const PASSKEY = process.env.DARAJA_PASSKEY || "YOUR_DARAJA_PASSKEY";
const CALLBACK_URL = "https://us-central1-YOUR_PROJECT_ID.cloudfunctions.net/mpesaCallback";
const DARAJA_BASE = "https://safaricom.co.ke"; // Switch to https://safaricom.co.ke for production

async function getDarajaAccessToken() {
  const auth = Buffer.from(`${CONSUMER_KEY}:${CONSUMER_SECRET}`).toString("base64");
  const res = await axios.get(`${DARAJA_BASE}/oauth/v1/generate?grant_type=client_credentials`, {
    headers: { Authorization: `Basic ${auth}` },
  });
  return res.data.access_token;
}

/**
 * Endpoint 1: Trigger M-Pesa STK Push (KES 100 for Services / KES 150 for Landlords)
 */
exports.stkPush = functions.https.onRequest(async (req, res) => {
  try {
    const { phoneNumber, amount, listingId, collectionName } = req.body;
    const token = await getDarajaAccessToken();

    const timestamp = new Date().toISOString().replace(/[^0-9]/g, "").slice(0, 14);
    const password = Buffer.from(`${SHORTCODE}${PASSKEY}${timestamp}`).toString("base64");

    const stkPayload = {
      BusinessShortCode: SHORTCODE,
      Password: password,
      Timestamp: timestamp,
      TransactionType: "CustomerPayBillOnline",
      Amount: Math.round(amount),
      PartyA: phoneNumber,
      PartyB: SHORTCODE,
      PhoneNumber: phoneNumber,
      CallBackURL: CALLBACK_URL,
      AccountReference: `ILANDLORD-${listingId}`,
      TransactionDesc: "iLandlord AI Ad Fee",
    };

    const darajaRes = await axios.post(`${DARAJA_BASE}/mpesa/stkpush/v1/processrequest`, stkPayload, {
      headers: { Authorization: `Bearer ${token}` },
    });

    // Save pending checkout session so callback knows which listing to unlock
    await db.collection("mpesa_pending").doc(darajaRes.data.CheckoutRequestID).set({
      listingId,
      collectionName,
      phoneNumber: `+${phoneNumber}`,
      amount,
      createdAt: Date.now(),
    });

    return res.status(200).json(darajaRes.data);
  } catch (error) {
    console.error("STK Push Error:", error.response?.data || error.message);
    return res.status(500).json({ errorMessage: "Failed to initiate M-Pesa prompt." });
  }
});

/**
 * Endpoint 2: Safaricom Callback Webhook (runs automatically after user enters M-Pesa PIN)
 */
exports.mpesaCallback = functions.https.onRequest(async (req, res) => {
  try {
    const stkCallback = req.body?.Body?.stkCallback;
    if (!stkCallback) return res.status(400).send("Invalid callback");

    const checkoutId = stkCallback.CheckoutRequestID;
    const resultCode = stkCallback.ResultCode;

    if (resultCode === 0) {
      const pendingDoc = await db.collection("mpesa_pending").doc(checkoutId).get();
      if (pendingDoc.exists) {
        const { listingId, collectionName, phoneNumber, amount } = pendingDoc.data();
        const items = stkCallback.CallbackMetadata?.Item || [];
        const receipt = items.find((i) => i.Name === "MpesaReceiptNumber")?.Value || "N/A";

        // Record M-Pesa payment for Admin revenue dashboard
        await db.collection("payments").add({
          phoneNumber,
          listingId,
          amountKes: amount,
          mpesaReceiptNumber: receipt,
          isFirstFreeAd: false,
          paidAt: Date.now(),
        });

        // Move listing from PENDING_PAYMENT to PENDING_ADMIN approval queue
        await db.collection(collectionName).doc(listingId).update({
          status: "PENDING_ADMIN",
        });
      }
    }

    return res.status(200).json({ ResultCode: 0, ResultDesc: "Accepted" });
  } catch (err) {
    console.error("Callback Error:", err);
    return res.status(500).send("Server Error");
  }
});
