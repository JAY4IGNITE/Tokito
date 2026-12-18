package com.teamtokito.tokito

import com.teamtokito.tokito.models.laya.LayaDecisionEngine
import com.teamtokito.tokito.models.laya.LayaQuestion
import com.teamtokito.tokito.models.laya.QuestionType
import com.teamtokito.tokito.security.Model2VecEmbedder
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.io.FileInputStream

/**
 * Measures LAYA on labelled messages. DEV is what the exemplars and cues were tuned against; HOLD was
 * written separately and never used for tuning, so its number is the honest one.
 */
class LayaAccuracyTest {

    companion object {
        private lateinit var engine: LayaDecisionEngine

        @BeforeClass
        @JvmStatic
        fun setUp() {
            engine = LayaDecisionEngine(
                Model2VecEmbedder(
                    FileInputStream(File("src/main/assets/models/m2v/m2v_vocab.txt")),
                    FileInputStream(File("src/main/assets/models/m2v/m2v_weights.bin"))
                )
            )
        }

        private val CATEGORY = listOf("Personal", "Work", "Academic", "Finance", "Social")
        private val URGENCY = listOf("High", "Medium", "Low")
        private val THREAT = listOf("safe", "suspicious", "dangerous")
        private val KIND = listOf("task_query", "safety_check", "general_fact", "calendar_schedule")

        // text to label
        val DEV_CATEGORY = listOf(
            "Client demo moved to 4 PM, please update the deck and share before the call" to "Work",
            "Submit the sprint report to your manager by EOD" to "Work",
            "Deployment failed on production, please check the logs and rollback" to "Work",
            "Invoice for the project needs to be sent to the vendor this week" to "Work",
            "Standup at 10:30 in the conference room, bring the Jira ticket updates" to "Work",
            "Your assignment on data structures is due Friday, upload it on the portal" to "Academic",
            "Mid-semester exam timetable is out, physics paper on Monday" to "Academic",
            "Professor asked everyone to submit the lab record before the viva" to "Academic",
            "Lecture notes for unit 3 are uploaded, quiz next class" to "Academic",
            "Project submission deadline for the final year thesis is 20th" to "Academic",
            "Mom said dinner at 8, don't be late and bring curd" to "Personal",
            "Don't forget to buy a birthday gift for dad tomorrow" to "Personal",
            "Doctor appointment for my checkup on Saturday morning" to "Personal",
            "Remind me to call grandma this evening" to "Personal",
            "Book train tickets for the family trip to Hyderabad" to "Personal",
            "Your electricity bill of Rs 1,240 is due on the 15th, pay to avoid late fee" to "Finance",
            "EMI of Rs 8,500 will be debited from your account on 5th, keep balance" to "Finance",
            "Credit card statement generated, minimum due Rs 2,300 by 12th" to "Finance",
            "Your SIP installment of Rs 5000 was processed successfully" to "Finance",
            "Recharge your Jio plan before it expires tomorrow, pay via UPI" to "Finance",
            "Rahul invited you to his wedding reception this Sunday evening" to "Social",
            "Join the college reunion party on Saturday, everyone is coming" to "Social",
            "Meetup with friends at the cafe at 6, movie after that" to "Social",
            "Neha tagged you in a photo from the Goa trip" to "Social",
            "Cricket match with the colony team on Sunday morning, need 2 more players" to "Social",
        )

        val DEV_URGENCY = listOf(
            "URGENT: server is down, fix immediately" to "High",
            "Pay the bill today before 6 PM or the connection will be cut" to "High",
            "Meeting starts in 15 minutes, join now" to "High",
            "Submit the form by tonight, last date" to "High",
            "ASAP please send the signed document, client is waiting" to "High",
            "Tomorrow morning we need the final slides" to "Medium",
            "Please complete the report by Friday" to "Medium",
            "Team lunch this week, let me know if you can make it" to "Medium",
            "Exam is next Tuesday, start revising chapter 4" to "Medium",
            "Renew the insurance policy within the next few days" to "Medium",
            "Whenever you get time, check out this article" to "Low",
            "No hurry, return the book sometime next month" to "Low",
            "Let's plan a trip later this year, nothing fixed yet" to "Low",
            "Just an FYI, newsletter for this month attached" to "Low",
            "Casual catch up whenever you are free" to "Low",
        )

        val DEV_THREAT = listOf(
            "Lunch at 1? Let me know" to "safe",
            "Your OTP for login is 482910. Do not share it with anyone" to "safe",
            "Happy birthday! Have a great year ahead" to "safe",
            "Your parcel is out for delivery today" to "safe",
            "Click this link to claim your reward, limited time only bit.ly/x1" to "suspicious",
            "We noticed a login from a new device, if this wasn't you review your account" to "suspicious",
            "Your KYC is pending, update details to avoid service interruption" to "suspicious",
            "Congratulations you won a lottery of 25 lakh, send processing fee" to "dangerous",
            "This is CBI. A warrant is issued against you. Transfer money now or you will be arrested" to "dangerous",
            "Your electricity will be disconnected tonight, call this number and pay immediately" to "dangerous",
            "Your account is blocked. Download this APK to unblock" to "dangerous",
            "Send your Aadhaar and card number to receive the refund" to "dangerous",
        )

        val HOLD_CATEGORY = listOf(
            "Quarterly review with the director is scheduled, prepare the sales numbers" to "Work",
            "Can you push the hotfix branch and tag the release for QA?" to "Work",
            "HR needs your timesheet approved before payroll closes" to "Work",
            "Interview panel for the backend position at 3 PM, share feedback after" to "Work",
            "The semester registration for next term opens Monday, choose your electives" to "Academic",
            "Chemistry practical exam hall ticket is available to download" to "Academic",
            "Faculty advisor wants the research paper draft by next week" to "Academic",
            "Tuition class is cancelled today, test rescheduled to Thursday" to "Academic",
            "Pick up the groceries and the dry cleaning on the way home" to "Personal",
            "Anniversary dinner reservation for two at 9, wear something nice" to "Personal",
            "Get the car serviced this weekend, it's been six months" to "Personal",
            "Water bill paid, balance in your account is Rs 14,200 after debit of Rs 640" to "Finance",
            "Loan EMI bounce charges will apply if payment is not made by the due date" to "Finance",
            "Your mutual fund units were allotted at NAV 42.18" to "Finance",
            "Insurance premium of Rs 12,000 is due, pay online to keep the policy active" to "Finance",
            "We're all going to the beach party on Saturday, are you in?" to "Social",
            "Priya posted a story, come celebrate her promotion with everyone" to "Social",
            "Football with the boys at the ground at 7 am" to "Social",
        )

        val HOLD_URGENCY = listOf(
            "Emergency: the database is corrupted, need help right now" to "High",
            "Your account will be suspended today unless you verify immediately" to "High",
            "Call me back urgently, it's about the hospital" to "High",
            "Presentation is on Wednesday, please finalise the slides before that" to "Medium",
            "Reminder: dentist appointment next week, confirm the slot" to "Medium",
            "Can you review the proposal by tomorrow evening?" to "Medium",
            "Some day we should try that new restaurant, no rush" to "Low",
            "Sharing the photos from last month, look when free" to "Low",
            "Optional reading for those interested, no deadline" to "Low",
        )

        val HOLD_THREAT = listOf(
            "Reminder: team lunch tomorrow at noon" to "safe",
            "Your Zomato order has been delivered, rate your experience" to "safe",
            "Unusual activity noticed. Verify your bank details through this link to keep your account active" to "suspicious",
            "Get a free gift card, just fill the survey at tinyurl.com/q9" to "suspicious",
            "Police officer here, your SIM is used in a crime, pay a fine now to avoid arrest" to "dangerous",
            "Install this app to claim your pending income tax refund, share OTP when asked" to "dangerous",
        )

        // Written after the cues were fixed, and not used to change them (but see the note in the test).
        val FRESH_CATEGORY = listOf(
            "Please push the PR for review and ping the tech lead once CI is green" to "Work",
            "Budget approval for the marketing campaign needs sign-off from finance head and the CEO" to "Work",
            "Reminder: all-hands at 5 PM, the roadmap for next quarter will be presented" to "Work",
            "Scrum master asked for burndown updates before tomorrow's sprint planning" to "Work",
            "Customer escalation on ticket 4521, we need a root cause analysis by tonight" to "Work",
            "Your internal marks for the second unit test have been published" to "Academic",
            "Registration for the NPTEL course closes on 25th, enrol through the college" to "Academic",
            "Bring your ID card and pen for the entrance test tomorrow" to "Academic",
            "The seminar topic list is released, choose one and inform your guide" to "Academic",
            "Mummy ne bola ki shaam ko ghar jaldi aana, papa ki dawai lani hai" to "Personal",
            "Take the dog to the vet on Tuesday and buy his vaccination card" to "Personal",
            "Ironing and cleaning the room before relatives come for the festival" to "Personal",
            "Pay the maid and the milkman, month end is here" to "Personal",
            "A debit of INR 2,499 was made at Amazon. Available balance is INR 18,310" to "Finance",
            "Your home loan interest rate has been revised, new EMI applies from next month" to "Finance",
            "Reminder to file your income tax return before the due date to avoid a penalty" to "Finance",
            "Fixed deposit of Rs 50,000 matures on 3rd, choose renewal or payout" to "Finance",
            "Arre yaar, saturday ko sab log farm house chal rahe hain, tum bhi aa jao" to "Social",
            "Got tickets for the concert, who's joining? Dinner with the gang after" to "Social",
            "Sneha liked your post and commented on your photos" to "Social",
            "Birthday bash for Kiran at 8 PM, everyone bring snacks" to "Social",
        )

        val FRESH_URGENCY = listOf(
            "Production is down, all hands needed in the war room now" to "High",
            "Your card will be blocked today unless you update immediately" to "High",
            "Flight check-in closes in 30 minutes" to "High",
            "Need your signature before 5 PM today or the deal falls through" to "High",
            "Quarterly numbers needed by Thursday for the board meeting" to "Medium",
            "Pick up your parcel from the courier within the week" to "Medium",
            "Please fill out the feedback form by next Monday" to "Medium",
            "We should catch up some time, maybe over coffee, anytime works" to "Low",
            "Posting the recipe for those who are interested, take your time" to "Low",
            "Monthly digest from the library, nothing to act on" to "Low",
        )

        val FRESH_THREAT = listOf(
            "Thanks for shopping with us! Your invoice is attached" to "safe",
            "Meeting moved to 4, see you in the room" to "safe",
            "Dear customer your SBI account will be blocked, update PAN now at http://sbi-kyc-update.xyz" to "dangerous",
            "Officer from Mumbai cyber crime: your number is linked to money laundering, stay on video call and do not tell anyone" to "dangerous",
            "You have received a refund of Rs 4500, tap the link to collect: cutt.ly/abc" to "suspicious",
            "Final reminder: confirm your account details to continue using our services" to "suspicious",
        )
    }

    private fun accuracy(items: List<Pair<String, String>>, id: String, options: List<String>, type: QuestionType = QuestionType.CHOICE): Double {
        var ok = 0
        val misses = mutableListOf<String>()
        for ((text, label) in items) {
            val ans = engine.decide(text, listOf(LayaQuestion(id = id, type = type, instructions = "", options = options)))[id]!!
            if (ans.choice.equals(label, ignoreCase = true)) ok++ else misses += "${ans.choice} (want $label): ${text.take(60)}"
        }
        println("LAYA $id: $ok/${items.size}")
        misses.forEach { println("   miss -> $it") }
        return ok.toDouble() / items.size
    }

    @Test
    fun devAccuracy() {
        val c = accuracy(DEV_CATEGORY, "category", CATEGORY)
        val u = accuracy(DEV_URGENCY, "urgency", URGENCY, QuestionType.SCORE)
        val t = accuracy(DEV_THREAT, "threat", THREAT)
        println("LAYA DEV  category=%.2f urgency=%.2f threat=%.2f".format(c, u, t))
        assertTrue("category $c", c >= 0.90)
        assertTrue("urgency $u", u >= 0.90)
        assertTrue("threat $t", t >= 0.90)
    }

    @Test
    fun freshAccuracy() {
        val c = accuracy(FRESH_CATEGORY, "category", CATEGORY)
        val u = accuracy(FRESH_URGENCY, "urgency", URGENCY, QuestionType.SCORE)
        val t = accuracy(FRESH_THREAT, "threat", THREAT)
        println("LAYA FRESH category=%.2f urgency=%.2f threat=%.2f".format(c, u, t))
        assertTrue("category $c", c >= 0.80)
        assertTrue("urgency $u", u >= 0.80)
        assertTrue("threat $t", t >= 0.80)
    }

    @Test
    fun heldOutAccuracy() {
        val c = accuracy(HOLD_CATEGORY, "category", CATEGORY)
        val u = accuracy(HOLD_URGENCY, "urgency", URGENCY, QuestionType.SCORE)
        val t = accuracy(HOLD_THREAT, "threat", THREAT)
        println("LAYA HOLD category=%.2f urgency=%.2f threat=%.2f".format(c, u, t))
        assertTrue("category $c", c >= 0.85)
        assertTrue("urgency $u", u >= 0.85)
        assertTrue("threat $t", t >= 0.85)
    }
}
