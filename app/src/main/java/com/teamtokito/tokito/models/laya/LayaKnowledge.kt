package com.teamtokito.tokito.models.laya

/**
 * What LAYA knows about each answer it can give: a few example messages (compared by meaning with the
 * on-device embedder) and word cues (matched exactly). Meaning alone is unreliable with an 8M-parameter
 * embedder: "dinner at 8" and "dinner party" land close together. Cues pin down what words can, the
 * embedder covers the phrasing no list thought of, and the two are added before the softmax.
 */
internal object LayaKnowledge {

    class Cue(pattern: String, val weight: Float) {
        val regex = Regex(pattern, RegexOption.IGNORE_CASE)
    }

    class Profile(val exemplars: List<String>, val cues: List<Cue>, val prior: Float = 0f)

    private const val STRONG = 2.0f
    private const val MEDIUM = 1.2f
    private const val WEAK = 0.6f

    private fun cues(weight: Float, vararg patterns: String) = patterns.map { Cue(it, weight) }

    val profiles: Map<String, Profile> = mapOf(
        // ---------------------------------------------------------------- category
        "work" to Profile(
            exemplars = listOf(
                "client meeting and project deliverables due for the team",
                "submit the report to your manager, standup and sprint review at the office",
                "production deployment issue, check logs and rollback the release",
                "send the invoice to the vendor, quarterly review with the director",
                "interview panel, payroll timesheet and HR approval at work"
            ),
            cues = cues(STRONG, "\\b(client|sprint|standup|stand-up|jira|deployment|deploy|production|hotfix|rollback|stakeholder|roadmap|payroll|timesheet|quarterly|vendor|boss|manager|colleague|teammate)\\b") +
                cues(MEDIUM, "\\b(meeting|office|invoice|deck|slides|presentation|report|eod|release|qa|interview|candidate|backend|frontend|hr|director|proposal|review|escalation|root cause|customer|ticket #?\\d+|\\bci\\b|\\bpr\\b|tech lead|ceo|budget|sign-?off|all-?hands|burndown)\\b")
        ),
        "academic" to Profile(
            exemplars = listOf(
                "assignment submission deadline, upload on the college portal",
                "semester exam timetable and hall ticket for the practical exam",
                "professor asked for the lab record before the viva, lecture notes and quiz",
                "thesis and research paper draft for the faculty advisor",
                "tuition class cancelled, test rescheduled, choose your electives"
            ),
            cues = cues(STRONG, "\\b(assignment|semester|exam|exams|viva|lecture|professor|faculty|syllabus|thesis|tuition|hall ticket|practical|timetable|electives?|quiz|curriculum|marks|grade|internals?)\\b") +
                cues(MEDIUM, "\\b(lab|college|university|class|classes|chapter|unit|research paper|registration|campus|student|course|test)\\b")
        ),
        "personal" to Profile(
            exemplars = listOf(
                "mom said dinner at home, call grandma this evening",
                "buy a birthday gift for dad, family trip and train tickets",
                "doctor appointment for my checkup, groceries and dry cleaning on the way home",
                "anniversary dinner reservation, get the car serviced this weekend",
                "remind me to do my own errands and chores at home"
            ),
            cues = cues(STRONG, "\\b(mom|mother|dad|father|grandma|grandpa|grandmother|grandfather|sister|brother|wife|husband|family|anniversary|birthday|doctor|checkup|dentist|groceries|grocery|dry cleaning|serviced|errand|chores?)\\b") +
                cues(MEDIUM, "\\b(dinner|remind me|trip|train tickets?|home|weekend|gift|pick up)\\b")
        ),
        "finance" to Profile(
            exemplars = listOf(
                "bill payment due, pay to avoid the late fee",
                "EMI debited from your account, credit card statement minimum due",
                "SIP installment processed, mutual fund units allotted at NAV",
                "insurance premium due, loan repayment and bounce charges",
                "balance in your account after debit, recharge your plan via UPI"
            ),
            cues = cues(STRONG, "\\b(emi|sip|nav|premium|mutual fund|credit card|statement|loan|installment|instalment|debited|credited|balance|upi|bounce charges?|late fee|minimum due|recharge)\\b|₹|\\brs\\.? ?\\d") +
                cues(MEDIUM, "\\b(bill|payment|pay online|policy|bank|account|insurance|interest|due)\\b")
        ),
        "social" to Profile(
            exemplars = listOf(
                "party with friends on saturday, everyone is coming",
                "wedding reception invitation, college reunion and meetup at the cafe",
                "tagged you in a photo, posted a story, come celebrate",
                "cricket match or football with the boys at the ground",
                "movie plan and beach trip with the gang, are you in"
            ),
            cues = cues(STRONG, "\\b(bash|snacks|party|reunion|meetup|hang ?out|tagged|story|celebrate|reception|gang|boys|girls|cricket|football|match|beach|are you in)\\b") +
                cues(MEDIUM, "\\b(friends?|cafe|movie|everyone|invited|invite|wedding|photo|pics?)\\b")
        ),

        // ---------------------------------------------------------------- urgency
        "high" to Profile(
            exemplars = listOf(
                "urgent, do it immediately, right now, asap",
                "emergency, server is down, critical, fix it now",
                "deadline tonight, last date today, will be cut or suspended today",
                "starts in a few minutes, join now"
            ),
            cues = cues(STRONG,
                "\\b(urgent|urgently|asap|immediately|right now|emergency|critical|tonight|last date|final notice|at once)\\b",
                "\\bin \\d+ ?(min|mins|minutes|hour|hours)\\b|\\bwithin (an|the next) hour\\b|\\bstarts? now\\b|\\bjoin now\\b",
                "\\b(today)\\b.*\\b(before|by|or)\\b|\\bby (eod|end of day|noon)\\b|\\bwill be (cut|suspended|blocked|disconnected|deactivated)\\b",
                "\\b(is down|are down|waiting for you|client is waiting|call me back)\\b"
            ) + cues(MEDIUM, "\\b(today|now)\\b")
        ),
        "medium" to Profile(
            exemplars = listOf(
                "needed by tomorrow, please complete by friday",
                "exam next tuesday, review before the weekend",
                "reminder for next week, confirm the slot",
                "this week, within the next few days"
            ),
            cues = cues(STRONG,
                "\\b(tomorrow|this week|next week|few days|within (the|a) (week|few days)|by thursday|next (mon|tues|wednes|thurs|fri|satur|sun)day|by (mon|tues|wednes|thurs|fri|satur|sun)day|end of the week)\\b"
            ) + cues(MEDIUM, "\\b(monday|tuesday|wednesday|thursday|friday|saturday|sunday|reminder|upcoming|please (complete|review|submit|send))\\b")
        ),
        "low" to Profile(
            exemplars = listOf(
                "whenever you get time, no hurry, no rush",
                "just an fyi, optional reading, newsletter",
                "sometime later, some day, nothing fixed yet",
                "casual catch up when free, no deadline"
            ),
            cues = cues(STRONG,
                "\\b(whenever|no rush|no hurry|no deadline|sometime|some day|someday|fyi|optional|newsletter|nothing (is )?fixed|take your time|anytime works|those (who are )?interested|when free|when you are free|casual|later this year|next month|if interested|for those interested)\\b"
            ) + cues(MEDIUM, "\\b(look when|just sharing|sharing the)\\b")
        ),

        // ---------------------------------------------------------------- threat
        "dangerous" to Profile(
            exemplars = listOf(
                "this is the CBI, a warrant is issued, you will be arrested, transfer money now",
                "you won a lottery of lakhs, pay a processing fee to claim",
                "your electricity will be disconnected tonight, call and pay immediately",
                "download this APK, install this app and share the OTP to get the refund"
            ),
            cues = cues(STRONG,
                "\\b(cbi|police|customs|narcotics|arrest(ed)?|warrant|digital arrest|crime|lottery|processing fee|pay a fine|transfer money)\\b",
                "\\b(install|download) (this|the) (app|apk)\\b|\\.apk\\b|\\bshare (the |your )?(otp|pin|cvv|password)\\b",
                "\\bsend your (aadhaar|aadhar|card|pan|otp|password|pin|cvv)\\b",
                "\\byou (have )?won\\b|\\b(money laundering|stay on (the )?(video )?call|do not tell anyone|don't tell anyone)\\b|\\bupdate (your )?(pan|aadhaar|aadhar)\\b|https?://[^\\s]*\\.(xyz|top|tk|icu|click|link|buzz)\\b|\\bwill be (blocked|suspended|disconnected)\\b|\\b(disconnected|blocked) (tonight|today)\\b|\\bpay (immediately|now)\\b"
            ),
        ),
        "suspicious" to Profile(
            exemplars = listOf(
                "click this link to claim your reward, limited time offer",
                "your KYC is pending, update details to avoid service interruption",
                "unusual activity on your account, verify your bank details through this link",
                "free gift card, fill the survey"
            ),
            cues = cues(MEDIUM,
                "\\b(bit\\.ly|tinyurl\\.com|cutt\\.ly|goo\\.gl)\\b|\\bclick (this|the|on the) link\\b",
                "\\bkyc\\b|\\bverify (your )?(bank|account|details|identity|card)\\b|\\b(update|confirm) (your )?(details|kyc|account)\\b",
                "\\b(unusual|suspicious) (activity|login|sign-?in)\\b|\\blogin from a new device\\b|\\bservice interruption\\b|\\bfree gift\\b|\\bclaim your\\b|\\bfill the survey\\b|\\bsurvey at\\b|\\blimited time\\b"
            )
        ),
        "safe" to Profile(
            exemplars = listOf(
                "lunch at one, let me know",
                "happy birthday, have a great year ahead",
                "your parcel is out for delivery, order delivered, rate your experience",
                "your OTP is 123456, do not share it with anyone"
            ),
            cues = cues(MEDIUM,
                "\\bdo not share (it|this|the otp|your otp)\\b|\\b(thanks|thank you) for (shopping|your (order|purchase|payment))\\b|\\binvoice is attached\\b|\\bsee you\\b|\\bmoved to\\b|\\bout for delivery\\b|\\bhas been delivered\\b|\\brate your experience\\b|\\bhappy birthday\\b|\\blunch\\b|\\breminder: team\\b|\\bthank you\\b"
            ),
            prior = 1.6f
        ),

        // ---------------------------------------------------------------- query kind
        "calendar_schedule" to Profile(
            exemplars = listOf("what is on my calendar tomorrow", "schedule a meeting, set a reminder for the event"),
            cues = cues(STRONG, "\\b(calendar|schedule|agenda|appointment|reminder|event|meeting)\\b")
        ),
        "task_query" to Profile(
            exemplars = listOf("what tasks are pending, my to do list, what is due"),
            cues = cues(STRONG, "\\b(tasks?|to-?do|pending|due|deadlines?|commitments?)\\b")
        ),
        "safety_check" to Profile(
            exemplars = listOf("is this link safe, is this message a scam or fraud, check this for phishing"),
            cues = cues(STRONG, "\\b(scam|fraud|phishing|spam|safe|suspicious|fake|malware)\\b")
        ),
        "general_fact" to Profile(
            exemplars = listOf("what is the capital of a country, who invented this, how many, explain the meaning"),
            cues = cues(STRONG, "^(what|who|when|where|how many|how much|why|define|explain)\\b")
        )
    )
}
