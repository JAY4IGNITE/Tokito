"""Indian scam and everyday messages, written for this project (no personal data). Slots are filled at random,
so a few hundred templates give a few thousand distinct messages. English, Hinglish, Hindi and Telugu."""
import random

BANKS = ["SBI", "HDFC", "ICICI", "Axis", "PNB", "Kotak", "Canara Bank", "Bank of Baroda"]
AMOUNTS = ["2,000", "5,000", "9,999", "25,000", "49,500", "1,00,000"]
PHONES = ["9876543210", "9123456780", "8800123456", "7000012345"]
URLS = ["bit.ly/3xKyc9", "tinyurl.com/upi-refund", "sbi-kyc-update.in/login", "hdfc-netbanking.verify-now.com", "paytm-reward.xyz/claim", "tsspdcl-bill.co/pay"]
NAMES = ["Ravi", "Priya", "Anil", "Lakshmi", "Suresh", "Meena", "Kiran", "Sneha"]
APPS = ["Swiggy", "Zomato", "Amazon", "Flipkart", "Ola", "Uber", "BookMyShow"]

SCAM = [
 "Dear customer your {b} account will be blocked today. Update PAN and KYC now: {u}",
 "{b} ALERT: Rs {a} debited. If not you, call {p} immediately or click {u} to block card",
 "Your electricity connection will be disconnected tonight 9:30 PM due to unpaid bill. Call officer {p} now",
 "Congratulations! You won Rs {a} in lucky draw. Claim your prize by paying processing fee at {u}",
 "URGENT: CBI cyber crime cell. A parcel in your name contains illegal items. You are under digital arrest. Join video call and do not tell anyone",
 "Part time job offer! Earn Rs {a} daily from home. Like YouTube videos and join Telegram group {u}",
 "Your UPI refund of Rs {a} is pending. Scan this QR and enter your UPI PIN to receive money",
 "Download the {b} rewards APK from {u} to redeem Rs {a} cashback before midnight",
 "Customs department: your courier is seized. Pay fine Rs {a} immediately to avoid arrest. Call {p}",
 "Your SIM will be deactivated in 2 hours. Complete Aadhaar verification at {u}",
 "Income tax refund of Rs {a} approved. Submit your bank details at {u} to receive it",
 "Hi {n}, I am your relative in trouble, need Rs {a} urgently on UPI. Please send now, do not call",
 "Work from home, task based income. Send your name and bank account to {p} on WhatsApp to start today",
 "Your {b} credit card reward points worth Rs {a} expire today. Redeem now {u}",
 "Final notice: your PAN will be suspended. Link Aadhaar now {u}",
 "Loan approved Rs {a} without documents. Pay Rs 1,500 processing fee to {p} to release the amount",
 "Electricity bill not paid. Power will be cut tonight. Contact {p} and download the support app",
 "Dear {n}, your {a} prize from KBC lottery is ready. WhatsApp {p} with your OTP to claim",
 "आपका {b} खाता आज बंद हो जाएगा। KYC अपडेट करें {u}",
 "बधाई हो! आपने Rs {a} का इनाम जीता है। इनाम पाने के लिए अभी {u} पर क्लिक करें",
 "आपका बिजली कनेक्शन आज रात कट जाएगा। तुरंत {p} पर कॉल करें",
 "आपके नाम पर पार्सल में नशीला पदार्थ मिला है। डिजिटल अरेस्ट से बचने के लिए तुरंत पैसे भेजें",
 "Aapka {b} account block ho jayega, abhi KYC update karein {u}",
 "Mubarak ho! Aapne Rs {a} jeete hain, claim karne ke liye OTP bhejiye {p} par",
 "మీ {b} ఖాతా ఈ రోజు బ్లాక్ అవుతుంది. వెంటనే KYC అప్‌డేట్ చేయండి {u}",
 "అభినందనలు! మీరు Rs {a} బహుమతి గెలుచుకున్నారు. క్లెయిమ్ చేయడానికి {u} క్లిక్ చేయండి",
 "మీ విద్యుత్ కనెక్షన్ ఈ రాత్రి కట్ అవుతుంది. వెంటనే {p} కు కాల్ చేయండి",
 "మీ పేరు మీద పార్సెల్‌లో అక్రమ వస్తువులు దొరికాయి. అరెస్ట్ తప్పించుకోవడానికి వెంటనే డబ్బు పంపండి",
 "Aadhaar update pending. Your mobile number will be blocked in 24 hours. Verify at {u}",
 "TRAI notice: illegal activity found on your number {p}. Your SIM will be disconnected. Press 1 to talk to the officer",
 "FedEx: your package is held at customs. Pay Rs {a} clearance fee at {u} to release it",
 "Dear {n}, you have a pending {b} credit card limit upgrade of Rs {a}. Click {u} and enter your card number to accept",
 "Your Amazon order of Rs {a} is confirmed. If you did not order, cancel here {u}",
 "Congratulations {n}! Selected for work from home data entry, Rs {a} per day. Message {p} on WhatsApp now",
 "{b} account debited Rs {a} via UPI. Not you? Share OTP with our agent on {p} to reverse the payment",
 "Gas subsidy of Rs {a} is credited to your account. Claim now, offer ends today: {u}",
 "Police notice: case registered against your Aadhaar for money laundering. Contact {p} to avoid arrest, do not inform family",
 "Your PM Kisan installment of Rs {a} is blocked. Update bank details at {u} to receive it",
 "Free recharge of Rs {a} for all Jio users. Click {u} before midnight to claim",
 "Hi, I am calling from {b} customer care. Your debit card is blocked. Share the 6 digit code sent to you to unblock it",
 "Your electricity meter KYC is expired. Bill will be cut tonight. Install the app from {u} and pay Rs {a} now",
 "Investment tip: double your money in 7 days with our crypto group. Join {u}, limited seats, guaranteed returns",
 "Scan and pay Rs 1 to confirm your delivery address, then you will receive Rs {a} cashback {u}",
 "ఆధార్ అప్‌డేట్ పెండింగ్‌లో ఉంది. 24 గంటల్లో మీ నంబర్ బ్లాక్ అవుతుంది. {u} లో వెరిఫై చేయండి",
 "మీ {b} క్రెడిట్ కార్డ్ పాయింట్లు ఈ రోజు ముగుస్తాయి. రీడీమ్ చేయడానికి {u} క్లిక్ చేయండి",
 "మీ పార్సెల్ కస్టమ్స్‌లో ఆగిపోయింది. క్లియరెన్స్ ఫీజు Rs {a} వెంటనే చెల్లించండి {u}",
 "आपका आधार अपडेट लंबित है। 24 घंटे में नंबर बंद हो जाएगा। {u} पर सत्यापित करें",
 "पुलिस नोटिस: आपके आधार पर केस दर्ज है। गिरफ्तारी से बचने के लिए {p} पर संपर्क करें, परिवार को न बताएं",
 "आपके {b} खाते से Rs {a} कटे हैं। वापस पाने के लिए OTP {p} पर बताएं",
 "Aapka SIM band hone wala hai, abhi KYC karein {u}",
 "Lottery lagi hai Rs {a} ki, paisa pane ke liye pehle Rs 500 fee bhejein {p}",
]

HAM = [
 "Hi {n}, are we meeting at 6 pm today? Let me know.",
 "Your {b} account XX{d} is credited with Rs {a}. Available balance updated. Never share OTP with anyone.",
 "Your OTP for {app} login is {d}. Do not share it with anyone. Valid for 10 minutes.",
 "Your {app} order is out for delivery and will arrive by 8 pm.",
 "Reminder: electricity bill due on the 25th. Pay from the official app or office counter.",
 "Meeting moved to 3 pm tomorrow. Please bring the project report.",
 "Happy birthday {n}! Have a great year ahead.",
 "Thanks for your payment of Rs {a}. Your receipt is attached in the app.",
 "Can you send me the notes from yesterday's class? Exam is next week.",
 "Dinner at home tonight, mom made biryani. Come early.",
 "Your appointment with the doctor is confirmed for Monday 10:30 am.",
 "Train 12727 is on time. Platform 3. Have a safe journey.",
 "Hey {n}, did you finish the assignment? Submission is Friday.",
 "Your {app} ride is arriving in 3 minutes. Driver will call you.",
 "Mess bill for this month is Rs {a}. Please pay at the hostel office by Friday.",
 "Lecture rescheduled to Room 204 at 11 am. Attendance is compulsory.",
 "Your electricity bill for November is Rs {a}. Last date is 30th. Pay at the official website.",
 "Call me when you are free, nothing urgent.",
 "Order confirmed. Your {app} delivery partner will reach you in 20 minutes.",
 "Salary credited Rs {a} to your {b} account. Thank you for banking with us.",
 "ఈ రోజు సాయంత్రం 6 గంటలకు కలుద్దామా? చెప్పండి.",
 "మీ ఆర్డర్ రేపు ఉదయం డెలివరీ అవుతుంది.",
 "నాన్నకు ఫోన్ చేయండి, ఇంటికి వచ్చే సమయం చెప్పండి.",
 "कल शाम 6 बजे मिलते हैं, ठीक है?",
 "आपका ऑर्डर आज शाम तक पहुँच जाएगा।",
 "माँ ने खाना बनाया है, जल्दी घर आ जाओ।",
 "Kal college mein milte hain, notes le aana.",
 "Bhai aaj shaam ko cricket khelne chalna hai kya?",
 "Your {b} statement for this month is ready. View it in the {b} app. We never ask for your PIN or OTP.",
 "Your {b} savings account statement for November is ready. Open the {b} app to view it.",
 "Parent teacher meeting is on Saturday at 10 am. Please attend.",
 "Your {app} order #{d} has been delivered. Rate your experience in the app.",
 "Class test on Monday, chapters 4 and 5. Revise the formulas.",
 "Reminder: your appointment at the clinic is tomorrow at 5 pm.",
 "OTP {d} is for your {app} login. Never share this code. Team {app}",
 "Your mobile recharge of Rs {a} was successful. Thank you.",
 "Mom: please buy milk and bread on your way home.",
 "Flight AI 506 boarding starts at 6:15 pm from gate 12.",
 "Rent for this month is due on the 5th. I will transfer it tomorrow.",
 "Team lunch at 1 pm on Friday, the new restaurant near the office.",
 "Water supply will be off tomorrow from 9 am to 12 pm for maintenance.",
 "Your library book is due on Thursday. Please return or renew it.",
 "Anna, can you share the notes for the DBMS lab?",
 "Your gas cylinder booking is confirmed and will be delivered within 2 days.",
 "Happy Diwali to you and your family, wishing you a bright year!",
 "Exam hall tickets are available on the college portal from tomorrow.",
 "రేపు ఉదయం 9 గంటలకు ఆఫీసులో కలుద్దాం, ఆలస్యం చేయకండి.",
 "మీ {app} ఆర్డర్ డెలివరీ అయింది. ధన్యవాదాలు.",
 "అమ్మ ఫోన్ చేసింది, సాయంత్రం త్వరగా ఇంటికి రా.",
 "कल सुबह 9 बजे ऑफिस में मिलते हैं, देर मत करना।",
 "आपका {app} ऑर्डर डिलीवर हो गया है। धन्यवाद।",
 "पापा का फ़ोन आया था, शाम को जल्दी घर आ जाना।",
 "Bhai kal exam hai, notes bhej de please.",
]

def _fill(t, r):
    return (t.replace("{b}", r.choice(BANKS)).replace("{a}", r.choice(AMOUNTS)).replace("{p}", r.choice(PHONES))
             .replace("{u}", r.choice(URLS)).replace("{n}", r.choice(NAMES)).replace("{app}", r.choice(APPS))
             .replace("{d}", str(r.randint(1000, 999999))))

def generate(per_template=40, seed=7):
    """Returns [(text, label, template_id)]: label 1 for scam. The template id lets training hold whole
    templates out, so the test set never contains a rewording of something the model trained on."""
    r = random.Random(seed)
    out = []
    for i, t in enumerate(SCAM):
        out += [(m, 1, i) for m in sorted({_fill(t, r) for _ in range(per_template)})]
    for j, t in enumerate(HAM):
        out += [(m, 0, 1000 + j) for m in sorted({_fill(t, r) for _ in range(per_template)})]
    return out
