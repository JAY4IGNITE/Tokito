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
]

def _fill(t, r):
    return (t.replace("{b}", r.choice(BANKS)).replace("{a}", r.choice(AMOUNTS)).replace("{p}", r.choice(PHONES))
             .replace("{u}", r.choice(URLS)).replace("{n}", r.choice(NAMES)).replace("{app}", r.choice(APPS))
             .replace("{d}", str(r.randint(1000, 999999))))

def generate(per_template=40, seed=7):
    r = random.Random(seed)
    scam = sorted({_fill(t, r) for t in SCAM for _ in range(per_template)})
    ham = sorted({_fill(t, r) for t in HAM for _ in range(per_template)})
    return scam, ham
