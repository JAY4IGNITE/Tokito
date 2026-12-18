package com.teamtokito.tokito

import com.teamtokito.tokito.security.Model2VecEmbedder
import com.teamtokito.tokito.security.ThreatVectorClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream

/** Small hand-written set: scams that must be caught and look-alike harmless messages that must not. */
class ThreatVectorCoverageTest {
    private val classifier = ThreatVectorClassifier(
        Model2VecEmbedder(
            FileInputStream(File("src/main/assets/models/m2v/m2v_vocab.txt")),
            FileInputStream(File("src/main/assets/models/m2v/m2v_weights.bin"))
        )
    )

    private val scams = mapOf(
        "Police notice: your parcel contains illegal items, pay a fine now to avoid arrest" to ThreatVectorClassifier.CATEGORY_PARCEL_FINE,
        "FedEx: a parcel in your name was seized at customs with drugs. Call officer now or a case will be filed" to ThreatVectorClassifier.CATEGORY_PARCEL_FINE,
        "Congratulations you won a lottery of 25 lakh, claim now" to ThreatVectorClassifier.CATEGORY_LOTTERY_PRIZE,
        "Dear user you are the lucky winner of Rs 10,00,000 KBC draw, pay Rs 5000 fee to release your prize" to ThreatVectorClassifier.CATEGORY_LOTTERY_PRIZE,
        "Your refund of Rs 4,999 is pending. Scan this QR and enter your UPI PIN to receive the money" to ThreatVectorClassifier.CATEGORY_UPI_REFUND,
        "Approve the collect request on your UPI app to get your cashback of Rs 2000" to ThreatVectorClassifier.CATEGORY_UPI_REFUND,
        "Electricity will be cut tonight, call the officer on this number to pay the pending bill now" to ThreatVectorClassifier.CATEGORY_ELECTRICITY_DISCONNECTION,
        "Earn Rs 3000 daily from home by rating hotels on Telegram, join now" to ThreatVectorClassifier.CATEGORY_PART_TIME_JOB_FRAUD,
        "Your bank account is blocked, install this APK to complete KYC today" to ThreatVectorClassifier.CATEGORY_MALICIOUS_APK_UPDATE
    )

    private val harmless = listOf(
        "Your Amazon refund of Rs 499 has been processed to your original payment method",
        "Paytm: Rs 150 cashback credited to your wallet",
        "Delhivery: your parcel will be delivered today between 2 and 6 pm, OTP 5521",
        "Your electricity bill of Rs 1,240 is due on 20 Dec. Pay via the official app to avoid late fee.",
        "You received Rs 500 from Rahul via UPI",
        "HDFC Bank: Rs 2,500 debited from a/c XX1234. If not you call 1800-202-6161",
        "Congratulations on your new job! Let's celebrate this weekend",
        "Flipkart: Your order #1234 has been delivered. Rate your experience",
        "Your lucky draw entry for the Diwali sale has been recorded. Winners are announced on our official page.",
        "Reminder: pay your credit card bill of Rs 3,200 by 15 Dec to avoid late charges",
        "Swiggy: Rs 100 off on your next order with code SAVE100",
        "The court hearing for the case is on Monday, please bring your documents"
    )

    @Test fun catchesEachScamWithItsCategory() =
        scams.forEach { (text, category) -> assertEquals(text, category, classifier.evaluate(text).category) }

    @Test fun leavesHarmlessLookAlikesAlone() =
        harmless.forEach { assertFalse(it, classifier.evaluate(it).isThreat) }
}
