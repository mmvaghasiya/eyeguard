# Store listing texts per Google Play language, and screenshot captions.
# English (en-US) is the source; the others are written by hand (not machine translated).
# Used by tools/play_listing.py (uploads) and tools/screenshots.py (captions).
# Limits: title 30, short 80, full 4000 characters.

EMAIL = "support.scankar@gmail.com"

def full_en():
    return open(__file__.replace("listings.py", "store-listing-full.txt"), encoding="utf-8").read().strip()

L = {}

L["en-US"] = dict(
    title="Eye Safe Kids: Screen Distance",
    short="Screen goes dark when kids get too close. Screen time, bedtime, App Lock.",
    full=None,  # store-listing-full.txt
    caps=[("Too close? Screen goes dark", "and comes back when they move back"),
          ("Protection for every child", "with a daily report"),
          ("Rules for each child", "and for everyone else"),
          ("Simple parent settings", "speed, strict mode and PIN")],
)

L["hi-IN"] = dict(
    title="Eye Safe Kids: स्क्रीन दूरी",
    short="बच्चे फ़ोन पास लाएँ तो स्क्रीन बंद। स्क्रीन टाइम, सोने का समय, ऐप लॉक।",
    full="""बच्चे फ़ोन को आँखों के बहुत पास पकड़ते हैं। नेत्र डॉक्टर स्क्रीन को कम से कम 30-40 सेमी (लगभग 1-1.5 फ़ुट) दूर रखने और बीच-बीच में आँखों को आराम देने की सलाह देते हैं। Eye Safe Kids यह दूरी आपके लिए देखता है – YouTube, Netflix, Instagram, गेम और चैट में।

👀 बहुत पास? स्क्रीन बंद
• सामने का कैमरा चेहरे की दूरी मापता है
• पहले 3 सेकंड की प्यारी चेतावनी, फिर स्क्रीन काली और वीडियो रुक जाता है
• बच्चा पीछे हटते ही स्क्रीन वापस
• अँधेरे कमरे में भी काम करता है

👨‍👩‍👧 हर बच्चे के लिए अलग नियम
• हर बच्चे की अपनी सुरक्षित दूरी (1, 1.5 या 2 फ़ुट)
• चेहरा पहचानकर सही नियम लगाता है
• A4 काग़ज़ से आसान दूरी जाँच

⏰ स्क्रीन टाइम और सोने का समय
• हर बच्चे के लिए रोज़ की समय-सीमा (30 मिनट से 3 घंटे)
• रात में सोने के समय बच्चों के ऐप बंद; कॉल चलती रहती हैं
• PIN से +15 मिनट, +30 मिनट या आज कोई सीमा नहीं

📱 अपने फ़ोन से संभालें
• 6 अंकों के कोड से बच्चे का फ़ोन जोड़ें, कोई अकाउंट नहीं
• आज का स्क्रीन टाइम देखें, समय बढ़ाएँ, सीमा बदलें या ऐप रोकें

🔒 ऐप लॉक
• बैंकिंग, UPI, शॉपिंग या कोई भी ऐप लॉक करें – सिर्फ़ PIN या माता-पिता के चेहरे से खुले

🔐 निजता
• सब कुछ फ़ोन पर ही चलता है: कोई फ़ोटो या वीडियो सेव या अपलोड नहीं होता
• कोई विज्ञापन नहीं, कोई ट्रैकिंग नहीं

30 दिन मुफ़्त। उसके बाद ₹17/महीने से सस्ते प्लान। दोस्त को बुलाएँ – दोनों को 1 महीना मुफ़्त।

Eye Safe Kids आदत और स्वास्थ्य का साधन है, कोई चिकित्सा उपकरण नहीं।
मदद: """ + EMAIL,
    caps=[("बहुत पास? स्क्रीन बंद", "पीछे हटते ही वापस चालू"),
          ("हर बच्चे की सुरक्षा", "रोज़ की रिपोर्ट के साथ"),
          ("हर बच्चे के अपने नियम", "और बाकी सबके लिए भी"),
          ("आसान पैरेंट सेटिंग", "स्पीड, सख़्त मोड और PIN")],
)

L["gu-IN"] = dict(
    title="Eye Safe Kids: સ્ક્રીન અંતર",
    short="બાળકો ફોન નજીક લાવે તો સ્ક્રીન બંધ. સ્ક્રીન ટાઇમ, સૂવાનો સમય, એપ લૉક.",
    full="""બાળકો ફોનને આંખોની ખૂબ નજીક પકડે છે. આંખના ડૉક્ટરો સ્ક્રીનને ઓછામાં ઓછું 30-40 સેમી (લગભગ 1-1.5 ફૂટ) દૂર રાખવાની અને વચ્ચે-વચ્ચે આંખોને આરામ આપવાની સલાહ આપે છે. Eye Safe Kids આ અંતર તમારા માટે જુએ છે – YouTube, Netflix, Instagram, ગેમ અને ચેટમાં.

👀 ખૂબ નજીક? સ્ક્રીન બંધ
• આગળનો કૅમેરા ચહેરાનું અંતર માપે છે
• પહેલાં 3 સેકંડની નરમ ચેતવણી, પછી સ્ક્રીન કાળી અને વીડિયો અટકે છે
• બાળક પાછળ ખસે કે તરત સ્ક્રીન પાછી
• અંધારા રૂમમાં પણ કામ કરે છે

👨‍👩‍👧 દરેક બાળક માટે અલગ નિયમ
• દરેક બાળકનું પોતાનું સલામત અંતર (1, 1.5 કે 2 ફૂટ)
• ચહેરો ઓળખીને સાચા નિયમ લાગુ કરે છે
• A4 કાગળથી સરળ અંતર તપાસ

⏰ સ્ક્રીન ટાઇમ અને સૂવાનો સમય
• દરેક બાળક માટે રોજની સમય-મર્યાદા (30 મિનિટથી 3 કલાક)
• રાત્રે સૂવાના સમયે બાળકોની એપ બંધ; કૉલ ચાલુ રહે છે
• PIN થી +15 મિનિટ, +30 મિનિટ કે આજે કોઈ મર્યાદા નહીં

📱 તમારા ફોનથી સંભાળો
• 6 અંકના કોડથી બાળકનો ફોન જોડો, કોઈ એકાઉન્ટ નહીં
• આજનો સ્ક્રીન ટાઇમ જુઓ, સમય વધારો, મર્યાદા બદલો કે એપ રોકો

🔒 એપ લૉક
• બેંકિંગ, UPI, શોપિંગ કે કોઈ પણ એપ લૉક કરો – ફક્ત PIN કે માતા-પિતાના ચહેરાથી ખૂલે

🔐 ગોપનીયતા
• બધું ફોન પર જ ચાલે છે: કોઈ ફોટો કે વીડિયો સેવ કે અપલોડ થતો નથી
• કોઈ જાહેરાત નહીં, કોઈ ટ્રેકિંગ નહીં

30 દિવસ મફત. પછી ₹17/મહિનાથી સસ્તા પ્લાન. મિત્રને બોલાવો – બંનેને 1 મહિનો મફત.

Eye Safe Kids આદત અને સ્વાસ્થ્યનું સાધન છે, તબીબી ઉપકરણ નથી.
મદદ: """ + EMAIL,
    caps=[("ખૂબ નજીક? સ્ક્રીન બંધ", "પાછળ ખસતાં જ ફરી ચાલુ"),
          ("દરેક બાળકની સુરક્ષા", "રોજના રિપોર્ટ સાથે"),
          ("દરેક બાળકના પોતાના નિયમ", "અને બાકી બધા માટે પણ"),
          ("સરળ પેરેન્ટ સેટિંગ", "સ્પીડ, કડક મોડ અને PIN")],
)

L["mr-IN"] = dict(
    title="Eye Safe Kids: स्क्रीन अंतर",
    short="मुलांनी फोन जवळ आणला की स्क्रीन बंद. स्क्रीन टाइम, झोपेची वेळ, ॲप लॉक.",
    full="""मुले फोन डोळ्यांच्या खूप जवळ धरतात. नेत्रतज्ज्ञ स्क्रीन किमान 30-40 सेमी (सुमारे 1-1.5 फूट) दूर ठेवण्याचा आणि मधूनमधून डोळ्यांना विश्रांती देण्याचा सल्ला देतात. Eye Safe Kids हे अंतर तुमच्यासाठी पाहते – YouTube, Netflix, Instagram, गेम्स आणि चॅटमध्ये.

👀 खूप जवळ? स्क्रीन बंद
• पुढचा कॅमेरा चेहऱ्याचे अंतर मोजतो
• आधी 3 सेकंदांची सौम्य सूचना, मग स्क्रीन काळी आणि व्हिडिओ थांबतो
• मूल मागे सरकताच स्क्रीन परत सुरू
• अंधाऱ्या खोलीतही काम करते

👨‍👩‍👧 प्रत्येक मुलासाठी वेगळे नियम
• प्रत्येक मुलाचे स्वतःचे सुरक्षित अंतर (1, 1.5 किंवा 2 फूट)
• चेहरा ओळखून योग्य नियम लावते
• A4 कागदाने सोपी अंतर तपासणी

⏰ स्क्रीन टाइम आणि झोपेची वेळ
• प्रत्येक मुलासाठी रोजची वेळ-मर्यादा (30 मिनिटे ते 3 तास)
• रात्री झोपेच्या वेळी मुलांची ॲप्स बंद; कॉल सुरू राहतात
• PIN ने +15 मिनिटे, +30 मिनिटे किंवा आज मर्यादा नाही

📱 तुमच्या फोनवरून सांभाळा
• 6 अंकी कोडने मुलाचा फोन जोडा, अकाउंट नको
• आजचा स्क्रीन टाइम पाहा, वेळ वाढवा, मर्यादा बदला किंवा ॲप्स थांबवा

🔒 ॲप लॉक
• बँकिंग, UPI, शॉपिंग किंवा कोणतेही ॲप लॉक करा – फक्त PIN किंवा पालकांच्या चेहऱ्याने उघडते

🔐 गोपनीयता
• सर्व काही फोनवरच चालते: कोणताही फोटो किंवा व्हिडिओ सेव्ह किंवा अपलोड होत नाही
• जाहिराती नाहीत, ट्रॅकिंग नाही

30 दिवस मोफत. नंतर ₹17/महिन्यापासून स्वस्त प्लॅन. मित्राला बोलवा – दोघांना 1 महिना मोफत.

Eye Safe Kids हे सवय आणि आरोग्याचे साधन आहे, वैद्यकीय उपकरण नाही.
मदत: """ + EMAIL,
    caps=[("खूप जवळ? स्क्रीन बंद", "मागे सरकताच पुन्हा सुरू"),
          ("प्रत्येक मुलाचे संरक्षण", "रोजच्या अहवालासह"),
          ("प्रत्येक मुलाचे स्वतःचे नियम", "आणि इतर सर्वांसाठीही"),
          ("सोपी पालक सेटिंग्ज", "वेग, कडक मोड आणि PIN")],
)

L["bn-BD"] = dict(
    title="Eye Safe Kids: স্ক্রিন দূরত্ব",
    short="শিশু ফোন কাছে আনলে স্ক্রিন অন্ধকার। স্ক্রিন টাইম, ঘুমের সময়, অ্যাপ লক।",
    full="""শিশুরা ফোন চোখের খুব কাছে ধরে। চোখের ডাক্তাররা স্ক্রিন অন্তত 30-40 সেমি (প্রায় 1-1.5 ফুট) দূরে রাখতে এবং মাঝে মাঝে চোখকে বিশ্রাম দিতে বলেন। Eye Safe Kids আপনার হয়ে এই দূরত্ব দেখে – YouTube, Netflix, Instagram, গেম আর চ্যাটে।

👀 খুব কাছে? স্ক্রিন অন্ধকার
• সামনের ক্যামেরা মুখের দূরত্ব মাপে
• আগে 3 সেকেন্ডের নরম সতর্কতা, তারপর স্ক্রিন অন্ধকার আর ভিডিও থেমে যায়
• শিশু পিছিয়ে গেলেই স্ক্রিন ফিরে আসে
• অন্ধকার ঘরেও কাজ করে

👨‍👩‍👧 প্রতিটি শিশুর জন্য আলাদা নিয়ম
• প্রতিটি শিশুর নিজের নিরাপদ দূরত্ব (1, 1.5 বা 2 ফুট)
• মুখ চিনে সঠিক নিয়ম চালু করে
• A4 কাগজ দিয়ে সহজ দূরত্ব পরীক্ষা

⏰ স্ক্রিন টাইম আর ঘুমের সময়
• প্রতিটি শিশুর জন্য দৈনিক সময়সীমা (30 মিনিট থেকে 3 ঘণ্টা)
• রাতে ঘুমের সময় শিশুদের অ্যাপ বন্ধ; কল চলতে থাকে
• PIN দিয়ে +15 মিনিট, +30 মিনিট বা আজ কোনো সীমা নেই

📱 নিজের ফোন থেকে নিয়ন্ত্রণ
• 6 সংখ্যার কোড দিয়ে শিশুর ফোন যুক্ত করুন, কোনো অ্যাকাউন্ট লাগে না
• আজকের স্ক্রিন টাইম দেখুন, সময় বাড়ান, সীমা বদলান বা অ্যাপ থামান

🔒 অ্যাপ লক
• ব্যাংকিং, পেমেন্ট, শপিং বা যেকোনো অ্যাপ লক করুন – শুধু PIN বা বাবা-মায়ের মুখে খোলে

🔐 গোপনীয়তা
• সবকিছু ফোনেই চলে: কোনো ছবি বা ভিডিও সেভ বা আপলোড হয় না
• কোনো বিজ্ঞাপন নেই, কোনো ট্র্যাকিং নেই

30 দিন বিনামূল্যে। তারপর কম দামের প্ল্যান। বন্ধুকে আমন্ত্রণ জানান – দুজনেই 1 মাস বিনামূল্যে।

Eye Safe Kids অভ্যাস ও সুস্থতার সহায়ক, কোনো চিকিৎসা যন্ত্র নয়।
সাহায্য: """ + EMAIL,
    caps=[("খুব কাছে? স্ক্রিন অন্ধকার", "পিছিয়ে গেলেই আবার চালু"),
          ("প্রতিটি শিশুর সুরক্ষা", "প্রতিদিনের রিপোর্টসহ"),
          ("প্রতিটি শিশুর নিজের নিয়ম", "এবং বাকি সবার জন্যও"),
          ("সহজ অভিভাবক সেটিংস", "গতি, কড়া মোড আর PIN")],
)

L["ta-IN"] = dict(
    title="Eye Safe Kids: திரை தூரம்",
    short="குழந்தைகள் போனை அருகில் கொண்டுவந்தால் திரை இருளும். திரை நேரம், ஆப் லாக்.",
    full="""குழந்தைகள் போனை கண்களுக்கு மிக அருகில் பிடிக்கிறார்கள். திரையை குறைந்தது 30-40 செ.மீ (சுமார் 1-1.5 அடி) தூரத்தில் வைக்கவும், இடையிடையே கண்களுக்கு ஓய்வு கொடுக்கவும் கண் மருத்துவர்கள் அறிவுறுத்துகிறார்கள். Eye Safe Kids இந்த தூரத்தை உங்களுக்காக கவனிக்கிறது – YouTube, Netflix, Instagram, கேம்கள் மற்றும் சாட்டில்.

👀 மிக அருகிலா? திரை இருளும்
• முன் கேமரா முகத்தின் தூரத்தை அளக்கிறது
• முதலில் 3 விநாடி மென்மையான எச்சரிக்கை, பிறகு திரை இருண்டு வீடியோ நிற்கும்
• குழந்தை பின்னால் நகர்ந்ததும் திரை திரும்பும்
• இருட்டு அறையிலும் வேலை செய்யும்

👨‍👩‍👧 ஒவ்வொரு குழந்தைக்கும் தனி விதிகள்
• ஒவ்வொரு குழந்தைக்கும் சொந்த பாதுகாப்பான தூரம் (1, 1.5 அல்லது 2 அடி)
• முகத்தை அடையாளம் கண்டு சரியான விதிகளை பயன்படுத்தும்
• A4 காகிதத்தால் எளிய தூர சோதனை

⏰ திரை நேரம் மற்றும் தூங்கும் நேரம்
• ஒவ்வொரு குழந்தைக்கும் தினசரி நேர வரம்பு (30 நிமிடம் முதல் 3 மணி நேரம்)
• இரவில் தூங்கும் நேரத்தில் குழந்தைகளின் ஆப்கள் நிற்கும்; அழைப்புகள் வேலை செய்யும்
• PIN மூலம் +15 நிமிடம், +30 நிமிடம் அல்லது இன்று வரம்பு இல்லை

📱 உங்கள் போனில் இருந்தே கட்டுப்படுத்துங்கள்
• 6 இலக்க குறியீட்டால் குழந்தையின் போனை இணைக்கவும், கணக்கு தேவையில்லை
• இன்றைய திரை நேரம் பார்க்கவும், நேரம் கூட்டவும், வரம்பை மாற்றவும் அல்லது ஆப்களை நிறுத்தவும்

🔒 ஆப் லாக்
• வங்கி, UPI, ஷாப்பிங் அல்லது எந்த ஆப்பையும் பூட்டுங்கள் – PIN அல்லது பெற்றோரின் முகத்தால் மட்டுமே திறக்கும்

🔐 தனியுரிமை
• அனைத்தும் போனிலேயே இயங்கும்: புகைப்படம் அல்லது வீடியோ சேமிக்கப்படுவதோ பதிவேற்றப்படுவதோ இல்லை
• விளம்பரம் இல்லை, கண்காணிப்பு இல்லை

30 நாட்கள் இலவசம். பிறகு ₹17/மாதம் முதல் குறைந்த விலை திட்டங்கள். நண்பரை அழையுங்கள் – இருவருக்கும் 1 மாதம் இலவசம்.

Eye Safe Kids ஒரு பழக்க மற்றும் நலவாழ்வு கருவி, மருத்துவ சாதனம் அல்ல.
உதவி: """ + EMAIL,
    caps=[("மிக அருகிலா? திரை இருளும்", "பின்னால் நகர்ந்ததும் திரும்பும்"),
          ("ஒவ்வொரு குழந்தைக்கும் பாதுகாப்பு", "தினசரி அறிக்கையுடன்"),
          ("ஒவ்வொரு குழந்தைக்கும் விதிகள்", "மற்ற அனைவருக்கும் கூட"),
          ("எளிய பெற்றோர் அமைப்புகள்", "வேகம், கடுமையான முறை, PIN")],
)

L["te-IN"] = dict(
    title="Eye Safe Kids: స్క్రీన్ దూరం",
    short="పిల్లలు ఫోన్ దగ్గరగా తెస్తే స్క్రీన్ చీకటి. స్క్రీన్ టైమ్, నిద్ర వేళ, యాప్ లాక్.",
    full="""పిల్లలు ఫోన్‌ను కళ్లకు చాలా దగ్గరగా పట్టుకుంటారు. స్క్రీన్‌ను కనీసం 30-40 సెం.మీ (సుమారు 1-1.5 అడుగులు) దూరంలో ఉంచాలని, మధ్యమధ్యలో కళ్లకు విశ్రాంతి ఇవ్వాలని కంటి వైద్యులు సూచిస్తారు. Eye Safe Kids ఈ దూరాన్ని మీ కోసం గమనిస్తుంది – YouTube, Netflix, Instagram, గేమ్స్ మరియు చాట్‌లలో.

👀 చాలా దగ్గరా? స్క్రీన్ చీకటి
• ముందు కెమెరా ముఖం దూరాన్ని కొలుస్తుంది
• ముందుగా 3 సెకన్ల సున్నితమైన హెచ్చరిక, తర్వాత స్క్రీన్ చీకటి, వీడియో ఆగుతుంది
• పిల్లలు వెనక్కి జరగగానే స్క్రీన్ తిరిగి వస్తుంది
• చీకటి గదిలో కూడా పనిచేస్తుంది

👨‍👩‍👧 ప్రతి బిడ్డకూ వేరే నియమాలు
• ప్రతి బిడ్డకు స్వంత సురక్షిత దూరం (1, 1.5 లేదా 2 అడుగులు)
• ముఖాన్ని గుర్తించి సరైన నియమాలు వర్తింపజేస్తుంది
• A4 కాగితంతో సులభమైన దూరం పరీక్ష

⏰ స్క్రీన్ టైమ్ మరియు నిద్ర సమయం
• ప్రతి బిడ్డకు రోజువారీ సమయ పరిమితి (30 నిమిషాల నుండి 3 గంటలు)
• రాత్రి నిద్ర సమయంలో పిల్లల యాప్‌లు ఆగుతాయి; కాల్స్ పనిచేస్తాయి
• PIN తో +15 నిమిషాలు, +30 నిమిషాలు లేదా ఈరోజు పరిమితి లేదు

📱 మీ ఫోన్ నుంచే నియంత్రించండి
• 6 అంకెల కోడ్‌తో బిడ్డ ఫోన్‌ను జత చేయండి, ఖాతా అవసరం లేదు
• ఈరోజు స్క్రీన్ టైమ్ చూడండి, సమయం పెంచండి, పరిమితి మార్చండి లేదా యాప్‌లను ఆపండి

🔒 యాప్ లాక్
• బ్యాంకింగ్, UPI, షాపింగ్ లేదా ఏ యాప్‌నైనా లాక్ చేయండి – PIN లేదా తల్లిదండ్రుల ముఖంతో మాత్రమే తెరుచుకుంటుంది

🔐 గోప్యత
• అంతా ఫోన్‌లోనే నడుస్తుంది: ఫోటోలు లేదా వీడియోలు సేవ్ లేదా అప్‌లోడ్ కావు
• ప్రకటనలు లేవు, ట్రాకింగ్ లేదు

30 రోజులు ఉచితం. తర్వాత ₹17/నెల నుండి తక్కువ ధర ప్లాన్‌లు. స్నేహితుడిని ఆహ్వానించండి – ఇద్దరికీ 1 నెల ఉచితం.

Eye Safe Kids ఒక అలవాటు మరియు ఆరోగ్య సాధనం, వైద్య పరికరం కాదు.
సహాయం: """ + EMAIL,
    caps=[("చాలా దగ్గరా? స్క్రీన్ చీకటి", "వెనక్కి జరగగానే మళ్లీ ఆన్"),
          ("ప్రతి బిడ్డకూ రక్షణ", "రోజువారీ నివేదికతో"),
          ("ప్రతి బిడ్డకూ నియమాలు", "మిగతా అందరికీ కూడా"),
          ("సులభమైన పేరెంట్ సెట్టింగ్‌లు", "వేగం, కఠిన మోడ్, PIN")],
)

L["kn-IN"] = dict(
    title="Eye Safe Kids: ಪರದೆ ಅಂತರ",
    short="ಮಕ್ಕಳು ಫೋನ್ ಹತ್ತಿರ ತಂದರೆ ಪರದೆ ಕತ್ತಲು. ಸ್ಕ್ರೀನ್ ಟೈಮ್, ನಿದ್ರೆ ಸಮಯ, ಆ್ಯಪ್ ಲಾಕ್.",
    full="""ಮಕ್ಕಳು ಫೋನ್ ಅನ್ನು ಕಣ್ಣಿಗೆ ತುಂಬಾ ಹತ್ತಿರ ಹಿಡಿಯುತ್ತಾರೆ. ಪರದೆಯನ್ನು ಕನಿಷ್ಠ 30-40 ಸೆಂ.ಮೀ (ಸುಮಾರು 1-1.5 ಅಡಿ) ದೂರದಲ್ಲಿ ಇಡಲು ಮತ್ತು ನಡುನಡುವೆ ಕಣ್ಣಿಗೆ ವಿಶ್ರಾಂತಿ ನೀಡಲು ಕಣ್ಣಿನ ವೈದ್ಯರು ಸಲಹೆ ನೀಡುತ್ತಾರೆ. Eye Safe Kids ನಿಮಗಾಗಿ ಈ ಅಂತರವನ್ನು ಗಮನಿಸುತ್ತದೆ – YouTube, Netflix, Instagram, ಆಟಗಳು ಮತ್ತು ಚಾಟ್‌ಗಳಲ್ಲಿ.

👀 ತುಂಬಾ ಹತ್ತಿರವೇ? ಪರದೆ ಕತ್ತಲು
• ಮುಂಭಾಗದ ಕ್ಯಾಮೆರಾ ಮುಖದ ಅಂತರವನ್ನು ಅಳೆಯುತ್ತದೆ
• ಮೊದಲು 3 ಸೆಕೆಂಡುಗಳ ಮೃದು ಎಚ್ಚರಿಕೆ, ನಂತರ ಪರದೆ ಕತ್ತಲು ಮತ್ತು ವೀಡಿಯೊ ನಿಲ್ಲುತ್ತದೆ
• ಮಗು ಹಿಂದೆ ಸರಿದ ಕೂಡಲೇ ಪರದೆ ಮರಳುತ್ತದೆ
• ಕತ್ತಲೆ ಕೋಣೆಯಲ್ಲೂ ಕೆಲಸ ಮಾಡುತ್ತದೆ

👨‍👩‍👧 ಪ್ರತಿ ಮಗುವಿಗೆ ಬೇರೆ ನಿಯಮಗಳು
• ಪ್ರತಿ ಮಗುವಿಗೆ ತನ್ನದೇ ಸುರಕ್ಷಿತ ಅಂತರ (1, 1.5 ಅಥವಾ 2 ಅಡಿ)
• ಮುಖ ಗುರುತಿಸಿ ಸರಿಯಾದ ನಿಯಮಗಳನ್ನು ಅನ್ವಯಿಸುತ್ತದೆ
• A4 ಕಾಗದದಿಂದ ಸುಲಭ ಅಂತರ ಪರೀಕ್ಷೆ

⏰ ಸ್ಕ್ರೀನ್ ಟೈಮ್ ಮತ್ತು ನಿದ್ರೆಯ ಸಮಯ
• ಪ್ರತಿ ಮಗುವಿಗೆ ದೈನಂದಿನ ಸಮಯ ಮಿತಿ (30 ನಿಮಿಷದಿಂದ 3 ಗಂಟೆ)
• ರಾತ್ರಿ ನಿದ್ರೆಯ ಸಮಯದಲ್ಲಿ ಮಕ್ಕಳ ಆ್ಯಪ್‌ಗಳು ನಿಲ್ಲುತ್ತವೆ; ಕರೆಗಳು ಕೆಲಸ ಮಾಡುತ್ತವೆ
• PIN ಮೂಲಕ +15 ನಿಮಿಷ, +30 ನಿಮಿಷ ಅಥವಾ ಇಂದು ಮಿತಿ ಇಲ್ಲ

📱 ನಿಮ್ಮ ಫೋನ್‌ನಿಂದಲೇ ನಿಯಂತ್ರಿಸಿ
• 6 ಅಂಕಿಯ ಕೋಡ್‌ನಿಂದ ಮಗುವಿನ ಫೋನ್ ಜೋಡಿಸಿ, ಖಾತೆ ಬೇಡ
• ಇಂದಿನ ಸ್ಕ್ರೀನ್ ಟೈಮ್ ನೋಡಿ, ಸಮಯ ಹೆಚ್ಚಿಸಿ, ಮಿತಿ ಬದಲಿಸಿ ಅಥವಾ ಆ್ಯಪ್‌ಗಳನ್ನು ನಿಲ್ಲಿಸಿ

🔒 ಆ್ಯಪ್ ಲಾಕ್
• ಬ್ಯಾಂಕಿಂಗ್, UPI, ಶಾಪಿಂಗ್ ಅಥವಾ ಯಾವುದೇ ಆ್ಯಪ್ ಲಾಕ್ ಮಾಡಿ – PIN ಅಥವಾ ಪೋಷಕರ ಮುಖದಿಂದ ಮಾತ್ರ ತೆರೆಯುತ್ತದೆ

🔐 ಗೌಪ್ಯತೆ
• ಎಲ್ಲವೂ ಫೋನ್‌ನಲ್ಲೇ ನಡೆಯುತ್ತದೆ: ಫೋಟೋ ಅಥವಾ ವೀಡಿಯೊ ಉಳಿಸುವುದಿಲ್ಲ, ಅಪ್‌ಲೋಡ್ ಮಾಡುವುದಿಲ್ಲ
• ಜಾಹೀರಾತು ಇಲ್ಲ, ಟ್ರ್ಯಾಕಿಂಗ್ ಇಲ್ಲ

30 ದಿನ ಉಚಿತ. ನಂತರ ₹17/ತಿಂಗಳಿನಿಂದ ಕಡಿಮೆ ಬೆಲೆಯ ಪ್ಲಾನ್‌ಗಳು. ಸ್ನೇಹಿತರನ್ನು ಆಹ್ವಾನಿಸಿ – ಇಬ್ಬರಿಗೂ 1 ತಿಂಗಳು ಉಚಿತ.

Eye Safe Kids ಅಭ್ಯಾಸ ಮತ್ತು ಆರೋಗ್ಯದ ಸಾಧನ, ವೈದ್ಯಕೀಯ ಸಾಧನವಲ್ಲ.
ಸಹಾಯ: """ + EMAIL,
    caps=[("ತುಂಬಾ ಹತ್ತಿರವೇ? ಪರದೆ ಕತ್ತಲು", "ಹಿಂದೆ ಸರಿದಾಗ ಮತ್ತೆ ಆನ್"),
          ("ಪ್ರತಿ ಮಗುವಿಗೂ ರಕ್ಷಣೆ", "ದೈನಂದಿನ ವರದಿಯೊಂದಿಗೆ"),
          ("ಪ್ರತಿ ಮಗುವಿಗೂ ನಿಯಮಗಳು", "ಉಳಿದವರಿಗೂ ಕೂಡ"),
          ("ಸುಲಭ ಪೋಷಕರ ಸೆಟ್ಟಿಂಗ್‌ಗಳು", "ವೇಗ, ಕಟ್ಟುನಿಟ್ಟಿನ ಮೋಡ್, PIN")],
)

L["ml-IN"] = dict(
    title="Eye Safe Kids: സ്ക്രീൻ ദൂരം",
    short="കുട്ടികൾ ഫോൺ അടുപ്പിച്ചാൽ സ്ക്രീൻ ഇരുളും. സ്ക്രീൻ ടൈം, ഉറക്കസമയം, ആപ്പ് ലോക്ക്.",
    full="""കുട്ടികൾ ഫോൺ കണ്ണിനോട് വളരെ അടുത്ത് പിടിക്കുന്നു. സ്ക്രീൻ കുറഞ്ഞത് 30-40 സെ.മീ (ഏകദേശം 1-1.5 അടി) അകലെ വയ്ക്കാനും ഇടയ്ക്കിടെ കണ്ണിന് വിശ്രമം നൽകാനും നേത്രരോഗ വിദഗ്ധർ നിർദ്ദേശിക്കുന്നു. Eye Safe Kids ഈ ദൂരം നിങ്ങൾക്കായി ശ്രദ്ധിക്കുന്നു – YouTube, Netflix, Instagram, ഗെയിമുകൾ, ചാറ്റുകൾ എന്നിവയിൽ.

👀 വളരെ അടുത്തോ? സ്ക്രീൻ ഇരുളും
• മുൻ ക്യാമറ മുഖത്തിന്റെ ദൂരം അളക്കുന്നു
• ആദ്യം 3 സെക്കൻഡ് മൃദുവായ മുന്നറിയിപ്പ്, പിന്നെ സ്ക്രീൻ ഇരുളും, വീഡിയോ നിൽക്കും
• കുട്ടി പിന്നോട്ട് മാറിയാൽ ഉടൻ സ്ക്രീൻ തിരികെ
• ഇരുണ്ട മുറിയിലും പ്രവർത്തിക്കും

👨‍👩‍👧 ഓരോ കുട്ടിക്കും വ്യത്യസ്ത നിയമങ്ങൾ
• ഓരോ കുട്ടിക്കും സ്വന്തം സുരക്ഷിത ദൂരം (1, 1.5 അല്ലെങ്കിൽ 2 അടി)
• മുഖം തിരിച്ചറിഞ്ഞ് ശരിയായ നിയമങ്ങൾ പ്രയോഗിക്കും
• A4 പേപ്പർ ഉപയോഗിച്ച് എളുപ്പത്തിൽ ദൂരം പരിശോധിക്കാം

⏰ സ്ക്രീൻ ടൈമും ഉറക്കസമയവും
• ഓരോ കുട്ടിക്കും ദിവസേനയുള്ള സമയപരിധി (30 മിനിറ്റ് മുതൽ 3 മണിക്കൂർ വരെ)
• രാത്രി ഉറക്കസമയത്ത് കുട്ടികളുടെ ആപ്പുകൾ നിൽക്കും; കോളുകൾ പ്രവർത്തിക്കും
• PIN ഉപയോഗിച്ച് +15 മിനിറ്റ്, +30 മിനിറ്റ് അല്ലെങ്കിൽ ഇന്ന് പരിധിയില്ല

📱 നിങ്ങളുടെ ഫോണിൽ നിന്ന് നിയന്ത്രിക്കാം
• 6 അക്ക കോഡ് ഉപയോഗിച്ച് കുട്ടിയുടെ ഫോൺ ബന്ധിപ്പിക്കാം, അക്കൗണ്ട് വേണ്ട
• ഇന്നത്തെ സ്ക്രീൻ ടൈം കാണാം, സമയം കൂട്ടാം, പരിധി മാറ്റാം അല്ലെങ്കിൽ ആപ്പുകൾ നിർത്താം

🔒 ആപ്പ് ലോക്ക്
• ബാങ്കിംഗ്, UPI, ഷോപ്പിംഗ് അല്ലെങ്കിൽ ഏത് ആപ്പും ലോക്ക് ചെയ്യാം – PIN അല്ലെങ്കിൽ രക്ഷിതാവിന്റെ മുഖം കൊണ്ട് മാത്രം തുറക്കും

🔐 സ്വകാര്യത
• എല്ലാം ഫോണിൽ തന്നെ: ഫോട്ടോയോ വീഡിയോയോ സേവ് ചെയ്യുകയോ അപ്‌ലോഡ് ചെയ്യുകയോ ഇല്ല
• പരസ്യങ്ങളില്ല, ട്രാക്കിംഗില്ല

30 ദിവസം സൗജന്യം. പിന്നീട് ₹17/മാസം മുതൽ കുറഞ്ഞ നിരക്കിലുള്ള പ്ലാനുകൾ. സുഹൃത്തിനെ ക്ഷണിക്കൂ – രണ്ടുപേർക്കും 1 മാസം സൗജന്യം.

Eye Safe Kids ഒരു ശീലവും ആരോഗ്യവും മെച്ചപ്പെടുത്താനുള്ള സഹായി മാത്രം, മെഡിക്കൽ ഉപകരണമല്ല.
സഹായം: """ + EMAIL,
    caps=[("വളരെ അടുത്തോ? സ്ക്രീൻ ഇരുളും", "പിന്നോട്ട് മാറിയാൽ വീണ്ടും ഓൺ"),
          ("ഓരോ കുട്ടിക്കും സംരക്ഷണം", "ദിവസേനയുള്ള റിപ്പോർട്ടോടെ"),
          ("ഓരോ കുട്ടിക്കും നിയമങ്ങൾ", "മറ്റെല്ലാവർക്കും കൂടി"),
          ("ലളിതമായ രക്ഷിതാവ് ക്രമീകരണം", "വേഗം, കർശന മോഡ്, PIN")],
)

L["es-419"] = dict(
    title="Eye Safe Kids: Distancia",
    short="La pantalla se oscurece si el niño se acerca. Tiempo de uso, hora de dormir.",
    full="""Los niños sostienen el celular demasiado cerca de los ojos. Los oftalmólogos recomiendan mantener la pantalla a 30-40 cm como mínimo y descansar la vista con frecuencia. Eye Safe Kids vigila esa distancia por ti en YouTube, Netflix, Instagram, juegos y chats.

👀 ¿DEMASIADO CERCA? LA PANTALLA SE OSCURECE
• La cámara frontal mide la distancia de la cara
• Primero un aviso suave de 3 segundos; luego la pantalla se oscurece y el video se pausa
• La pantalla vuelve en cuanto se alejan
• Funciona también con poca luz

👨‍👩‍👧 REGLAS PARA CADA HIJO
• Cada niño con su propia distancia segura (30, 45 o 60 cm)
• Reconoce la cara y aplica las reglas correctas
• Prueba de distancia fácil con una hoja A4

⏰ TIEMPO DE PANTALLA Y HORA DE DORMIR
• Límite diario por niño (de 30 min a 3 h)
• Hora de dormir: las apps infantiles descansan de noche; las llamadas siguen funcionando
• Con tu PIN: +15 min, +30 min o sin límite hoy

📱 CONTROLA DESDE TU PROPIO CELULAR
• Vincula el celular de tu hijo con un código de 6 dígitos, sin cuentas
• Mira el tiempo de hoy, da más tiempo, cambia límites u hora de dormir, o pausa las apps

🔒 BLOQUEO DE APPS
• Bloquea apps de banco, pagos, compras o cualquier otra: solo se abren con el PIN o la cara de un padre

🔐 PRIVACIDAD
• Todo funciona en el teléfono: no se guardan ni se suben fotos ni videos
• Sin anuncios ni rastreo

Gratis por 30 días; después, planes económicos. Invita a un amigo y ambos reciben un mes gratis.

Eye Safe Kids es una herramienta de hábitos y bienestar, no un dispositivo médico.
Ayuda: """ + EMAIL,
    caps=[("¿Muy cerca? Pantalla oscura", "y vuelve cuando se alejan"),
          ("Protección para cada hijo", "con un informe diario"),
          ("Reglas para cada niño", "y para todos los demás"),
          ("Ajustes sencillos", "velocidad, modo estricto y PIN")],
)

L["pt-BR"] = dict(
    title="Eye Safe Kids: Distância",
    short="A tela escurece quando a criança chega perto. Tempo de tela, hora de dormir.",
    full="""As crianças seguram o celular perto demais dos olhos. Oftalmologistas recomendam manter a tela a pelo menos 30-40 cm e fazer pausas para descansar a vista. O Eye Safe Kids cuida dessa distância para você no YouTube, Netflix, Instagram, jogos e chats.

👀 PERTO DEMAIS? A TELA ESCURECE
• A câmera frontal mede a distância do rosto
• Primeiro um aviso suave de 3 segundos; depois a tela escurece e o vídeo pausa
• A tela volta assim que a criança se afasta
• Funciona também no escuro

👨‍👩‍👧 REGRAS PARA CADA FILHO
• Cada criança com sua distância segura (30, 45 ou 60 cm)
• Reconhece o rosto e aplica as regras certas
• Teste de distância fácil com uma folha A4

⏰ TEMPO DE TELA E HORA DE DORMIR
• Limite diário para cada criança (de 30 min a 3 h)
• Hora de dormir: apps infantis descansam à noite; ligações continuam funcionando
• Com seu PIN: +15 min, +30 min ou sem limite hoje

📱 CONTROLE PELO SEU CELULAR
• Conecte o celular do seu filho com um código de 6 dígitos, sem conta
• Veja o tempo de hoje, dê mais tempo, mude limites e hora de dormir, ou pause os apps

🔒 BLOQUEIO DE APPS
• Bloqueie banco, Pix, compras ou qualquer app: só abre com o PIN ou o rosto de um responsável

🔐 PRIVACIDADE
• Tudo funciona no celular: nenhuma foto ou vídeo é salvo ou enviado
• Sem anúncios e sem rastreamento

Grátis por 30 dias; depois, planos baratos. Convide um amigo e os dois ganham um mês grátis.

O Eye Safe Kids é uma ferramenta de hábitos e bem-estar, não um dispositivo médico.
Ajuda: """ + EMAIL,
    caps=[("Perto demais? Tela escura", "e volta quando se afastam"),
          ("Proteção para cada filho", "com relatório diário"),
          ("Regras para cada criança", "e para todos os outros"),
          ("Ajustes simples para os pais", "velocidade, modo rígido e PIN")],
)

L["id"] = dict(
    title="Eye Safe Kids: Jarak Layar",
    short="Layar gelap saat anak terlalu dekat. Batas waktu layar, jam tidur, App Lock.",
    full="""Anak-anak memegang ponsel terlalu dekat dengan mata. Dokter mata menyarankan jarak layar minimal 30-40 cm dan istirahat mata secara teratur. Eye Safe Kids menjaga jarak itu untuk Anda di YouTube, Netflix, Instagram, game, dan chat.

👀 TERLALU DEKAT? LAYAR MENJADI GELAP
• Kamera depan mengukur jarak wajah
• Peringatan lembut 3 detik dulu, lalu layar gelap dan video berhenti
• Layar kembali begitu anak mundur
• Tetap bekerja di ruangan gelap

👨‍👩‍👧 ATURAN UNTUK SETIAP ANAK
• Setiap anak punya jarak aman sendiri (30, 45 atau 60 cm)
• Mengenali wajah dan memakai aturan yang tepat
• Cek jarak mudah dengan selembar kertas A4

⏰ WAKTU LAYAR DAN JAM TIDUR
• Batas harian untuk setiap anak (30 menit sampai 3 jam)
• Jam tidur: aplikasi anak istirahat di malam hari; telepon tetap berfungsi
• Dengan PIN: +15 menit, +30 menit atau tanpa batas hari ini

📱 ATUR DARI PONSEL ANDA
• Hubungkan ponsel anak dengan kode 6 angka, tanpa akun
• Lihat waktu layar hari ini, tambah waktu, ubah batas dan jam tidur, atau jeda aplikasi

🔒 APP LOCK
• Kunci aplikasi bank, dompet digital, belanja atau aplikasi apa pun: hanya terbuka dengan PIN atau wajah orang tua

🔐 PRIVASI
• Semua berjalan di ponsel: tidak ada foto atau video yang disimpan atau diunggah
• Tanpa iklan dan tanpa pelacakan

Gratis 30 hari, lalu paket murah. Ajak teman dan kalian berdua dapat 1 bulan gratis.

Eye Safe Kids adalah alat kebiasaan dan kesehatan, bukan alat medis.
Bantuan: """ + EMAIL,
    caps=[("Terlalu dekat? Layar gelap", "dan menyala lagi saat mundur"),
          ("Perlindungan untuk tiap anak", "dengan laporan harian"),
          ("Aturan untuk setiap anak", "dan untuk orang lain"),
          ("Pengaturan orang tua mudah", "kecepatan, mode ketat dan PIN")],
)

L["ar"] = dict(
    title="Eye Safe Kids: مسافة الشاشة",
    short="تُظلم الشاشة عندما يقترب الطفل كثيرًا. وقت الشاشة، وقت النوم، قفل التطبيقات.",
    full="""يمسك الأطفال الهاتف قريبًا جدًا من أعينهم. ينصح أطباء العيون بإبعاد الشاشة 30-40 سم على الأقل وإراحة العينين بانتظام. يراقب Eye Safe Kids هذه المسافة نيابةً عنك في YouTube وNetflix وInstagram والألعاب والمحادثات.

👀 قريب جدًا؟ تُظلم الشاشة
• تقيس الكاميرا الأمامية بُعد الوجه
• تنبيه لطيف لمدة 3 ثوانٍ أولًا، ثم تُظلم الشاشة ويتوقف الفيديو
• تعود الشاشة بمجرد أن يبتعد الطفل
• يعمل أيضًا في الغرفة المظلمة

👨‍👩‍👧 قواعد لكل طفل
• مسافة آمنة خاصة بكل طفل (30 أو 45 أو 60 سم)
• يتعرّف على الوجه ويطبّق القواعد المناسبة
• فحص سهل للمسافة باستخدام ورقة A4

⏰ وقت الشاشة ووقت النوم
• حد يومي لكل طفل (من 30 دقيقة إلى 3 ساعات)
• وقت النوم: تتوقف تطبيقات الأطفال ليلًا وتبقى المكالمات تعمل
• برمز PIN: ‎+15 دقيقة أو ‎+30 دقيقة أو بلا حد اليوم

📱 تحكّم من هاتفك
• اربط هاتف طفلك برمز من 6 أرقام دون أي حساب
• شاهد وقت اليوم، أضف وقتًا، غيّر الحدود ووقت النوم، أو أوقف التطبيقات مؤقتًا

🔒 قفل التطبيقات
• اقفل تطبيقات البنوك والدفع والتسوق أو أي تطبيق: لا تُفتح إلا برمز PIN أو بوجه أحد الوالدين

🔐 الخصوصية
• كل شيء يعمل على الهاتف: لا تُحفظ صور أو فيديوهات ولا تُرفع
• بلا إعلانات وبلا تتبّع

مجاني لمدة 30 يومًا، ثم خطط منخفضة السعر. ادعُ صديقًا واحصلا معًا على شهر مجاني.

Eye Safe Kids أداة للعادات الصحية وليس جهازًا طبيًا.
المساعدة: """ + EMAIL,
    caps=[("قريب جدًا؟ تُظلم الشاشة", "وتعود عندما يبتعد"),
          ("حماية لكل طفل", "مع تقرير يومي"),
          ("قواعد لكل طفل", "وللجميع أيضًا"),
          ("إعدادات بسيطة للوالدين", "السرعة والوضع الصارم والرمز السري")],
)

L["ru-RU"] = dict(
    title="Eye Safe Kids: Расстояние",
    short="Экран гаснет, если ребёнок слишком близко. Экранное время, отбой, App Lock.",
    full="""Дети держат телефон слишком близко к глазам. Офтальмологи советуют держать экран не ближе 30–40 см и регулярно давать глазам отдых. Eye Safe Kids следит за расстоянием за вас — в YouTube, Netflix, Instagram, играх и чатах.

👀 СЛИШКОМ БЛИЗКО? ЭКРАН ГАСНЕТ
• Фронтальная камера измеряет расстояние до лица
• Сначала мягкое предупреждение на 3 секунды, затем экран темнеет и видео ставится на паузу
• Экран возвращается, как только ребёнок отодвинется
• Работает и в тёмной комнате

👨‍👩‍👧 ПРАВИЛА ДЛЯ КАЖДОГО РЕБЁНКА
• Своё безопасное расстояние для каждого (30, 45 или 60 см)
• Узнаёт лицо и применяет нужные правила
• Простая проверка расстояния листом A4

⏰ ЭКРАННОЕ ВРЕМЯ И ОТБОЙ
• Дневной лимит для каждого ребёнка (от 30 мин до 3 ч)
• Отбой: детские приложения ночью отдыхают, звонки работают
• С PIN-кодом: +15 мин, +30 мин или без лимита сегодня

📱 УПРАВЛЕНИЕ С ВАШЕГО ТЕЛЕФОНА
• Свяжите телефон ребёнка 6-значным кодом, без аккаунтов
• Смотрите время за сегодня, добавляйте время, меняйте лимиты и отбой или ставьте приложения на паузу

🔒 БЛОКИРОВКА ПРИЛОЖЕНИЙ
• Банк, платежи, покупки или любое приложение открываются только по PIN-коду или по лицу родителя

🔐 КОНФИДЕНЦИАЛЬНОСТЬ
• Всё работает на телефоне: фото и видео не сохраняются и не отправляются
• Без рекламы и слежки

30 дней бесплатно, затем недорогие тарифы. Пригласите друга — вы оба получите месяц бесплатно.

Eye Safe Kids — инструмент для полезных привычек, а не медицинское изделие.
Помощь: """ + EMAIL,
    caps=[("Слишком близко? Экран гаснет", "и включается, когда отодвинутся"),
          ("Защита для каждого ребёнка", "с ежедневным отчётом"),
          ("Правила для каждого", "и для всех остальных"),
          ("Простые настройки", "скорость, строгий режим и PIN")],
)

L["tr-TR"] = dict(
    title="Eye Safe Kids: Ekran Mesafesi",
    short="Çocuk çok yaklaşınca ekran kararır. Ekran süresi, uyku saati, uygulama kilidi.",
    full="""Çocuklar telefonu gözlerine çok yakın tutar. Göz doktorları ekranı en az 30-40 cm uzakta tutmayı ve gözleri düzenli dinlendirmeyi önerir. Eye Safe Kids bu mesafeyi sizin için izler: YouTube, Netflix, Instagram, oyunlar ve sohbetlerde.

👀 ÇOK MU YAKIN? EKRAN KARARIR
• Ön kamera yüzün uzaklığını ölçer
• Önce 3 saniyelik nazik bir uyarı, sonra ekran kararır ve video durur
• Çocuk geri çekilince ekran hemen geri gelir
• Karanlık odada da çalışır

👨‍👩‍👧 HER ÇOCUĞA AYRI KURALLAR
• Her çocuğa kendi güvenli mesafesi (30, 45 veya 60 cm)
• Yüzü tanır ve doğru kuralları uygular
• A4 kâğıtla kolay mesafe kontrolü

⏰ EKRAN SÜRESİ VE UYKU SAATİ
• Her çocuk için günlük süre sınırı (30 dk ile 3 saat arası)
• Uyku saati: çocuk uygulamaları gece dinlenir, aramalar çalışmaya devam eder
• PIN ile: +15 dk, +30 dk veya bugün sınırsız

📱 KENDİ TELEFONUNUZDAN YÖNETİN
• Çocuğunuzun telefonunu 6 haneli kodla bağlayın, hesap gerekmez
• Bugünkü süreyi görün, süre ekleyin, sınırları ve uyku saatini değiştirin veya uygulamaları durdurun

🔒 UYGULAMA KİLİDİ
• Banka, ödeme, alışveriş veya herhangi bir uygulamayı kilitleyin: yalnızca PIN veya ebeveyn yüzüyle açılır

🔐 GİZLİLİK
• Her şey telefonda çalışır: fotoğraf veya video kaydedilmez, yüklenmez
• Reklam yok, takip yok

30 gün ücretsiz, sonra uygun fiyatlı planlar. Bir arkadaşınızı davet edin, ikiniz de bir ay ücretsiz kullanın.

Eye Safe Kids bir alışkanlık ve sağlık aracıdır, tıbbi cihaz değildir.
Yardım: """ + EMAIL,
    caps=[("Çok mu yakın? Ekran kararır", "geri çekilince yeniden açılır"),
          ("Her çocuğa koruma", "günlük raporla"),
          ("Her çocuğa kurallar", "ve diğer herkes için"),
          ("Kolay ebeveyn ayarları", "hız, sıkı mod ve PIN")],
)

L["fr-FR"] = dict(
    title="Eye Safe Kids: Distance écran",
    short="L'écran s'assombrit si l'enfant est trop près. Temps d'écran, coucher, verrou.",
    full="""Les enfants tiennent leur téléphone trop près des yeux. Les ophtalmologistes recommandent de garder l'écran à au moins 30-40 cm et de reposer les yeux régulièrement. Eye Safe Kids surveille cette distance pour vous dans YouTube, Netflix, Instagram, les jeux et les messageries.

👀 TROP PRÈS ? L'ÉCRAN S'ASSOMBRIT
• La caméra avant mesure la distance du visage
• D'abord un avertissement doux de 3 secondes, puis l'écran devient noir et la vidéo se met en pause
• L'écran revient dès que l'enfant recule
• Fonctionne aussi dans le noir

👨‍👩‍👧 DES RÈGLES POUR CHAQUE ENFANT
• Une distance de sécurité propre à chacun (30, 45 ou 60 cm)
• Reconnaît le visage et applique les bonnes règles
• Vérification facile avec une feuille A4

⏰ TEMPS D'ÉCRAN ET HEURE DU COUCHER
• Limite quotidienne par enfant (de 30 min à 3 h)
• Coucher : les applis pour enfants se reposent la nuit, les appels fonctionnent toujours
• Avec votre code PIN : +15 min, +30 min ou pas de limite aujourd'hui

📱 GÉREZ DEPUIS VOTRE TÉLÉPHONE
• Reliez le téléphone de votre enfant avec un code à 6 chiffres, sans compte
• Consultez le temps du jour, ajoutez du temps, changez limites et coucher, ou mettez les applis en pause

🔒 VERROUILLAGE D'APPLIS
• Banque, paiement, achats ou toute autre appli : ouverture uniquement avec le code PIN ou le visage d'un parent

🔐 CONFIDENTIALITÉ
• Tout fonctionne sur le téléphone : aucune photo ni vidéo n'est enregistrée ou envoyée
• Sans publicité ni pistage

Gratuit pendant 30 jours, puis des forfaits à petit prix. Invitez un ami : vous recevez tous les deux un mois gratuit.

Eye Safe Kids est un outil de bonnes habitudes, pas un dispositif médical.
Aide : """ + EMAIL,
    caps=[("Trop près ? Écran noir", "et il revient quand ils reculent"),
          ("Protection pour chaque enfant", "avec un rapport quotidien"),
          ("Des règles pour chacun", "et pour tous les autres"),
          ("Réglages parents simples", "vitesse, mode strict et PIN")],
)

L["de-DE"] = dict(
    title="Eye Safe Kids: Abstand",
    short="Bildschirm wird dunkel, wenn Kinder zu nah sind. Bildschirmzeit, Schlafenszeit.",
    full="""Kinder halten das Handy viel zu nah an die Augen. Augenärzte empfehlen mindestens 30-40 cm Abstand und regelmäßige Pausen für die Augen. Eye Safe Kids achtet für Sie auf den Abstand – in YouTube, Netflix, Instagram, Spielen und Chats.

👀 ZU NAH? DER BILDSCHIRM WIRD DUNKEL
• Die Frontkamera misst den Abstand zum Gesicht
• Zuerst ein sanfter 3-Sekunden-Hinweis, dann wird der Bildschirm dunkel und das Video pausiert
• Sobald das Kind zurückgeht, ist der Bildschirm wieder da
• Funktioniert auch im dunklen Zimmer

👨‍👩‍👧 REGELN FÜR JEDES KIND
• Eigener Sicherheitsabstand für jedes Kind (30, 45 oder 60 cm)
• Erkennt das Gesicht und nutzt die passenden Regeln
• Einfacher Abstandstest mit einem A4-Blatt

⏰ BILDSCHIRMZEIT UND SCHLAFENSZEIT
• Tageslimit für jedes Kind (30 Min. bis 3 Std.)
• Schlafenszeit: Kinder-Apps ruhen nachts, Anrufe funktionieren weiter
• Mit Ihrer PIN: +15 Min., +30 Min. oder heute kein Limit

📱 VOM EIGENEN HANDY AUS STEUERN
• Handy des Kindes mit einem 6-stelligen Code verbinden, ohne Konto
• Heutige Zeit sehen, mehr Zeit geben, Limits und Schlafenszeit ändern oder Apps pausieren

🔒 APP-SPERRE
• Banking-, Bezahl-, Shopping- oder andere Apps sperren: öffnen nur mit PIN oder dem Gesicht eines Elternteils

🔐 DATENSCHUTZ
• Alles läuft auf dem Handy: Keine Fotos oder Videos werden gespeichert oder hochgeladen
• Keine Werbung, kein Tracking

30 Tage kostenlos, danach günstige Tarife. Laden Sie Freunde ein – beide erhalten einen Monat gratis.

Eye Safe Kids ist ein Hilfsmittel für gesunde Gewohnheiten und kein Medizinprodukt.
Hilfe: """ + EMAIL,
    caps=[("Zu nah? Bildschirm wird dunkel", "und geht wieder an mit Abstand"),
          ("Schutz für jedes Kind", "mit täglichem Bericht"),
          ("Regeln für jedes Kind", "und für alle anderen"),
          ("Einfache Eltern-Einstellungen", "Tempo, strenger Modus und PIN")],
)

L["vi"] = dict(
    title="Eye Safe Kids: Khoảng cách",
    short="Màn hình tối khi trẻ nhìn quá gần. Giới hạn thời gian, giờ ngủ, khóa ứng dụng.",
    full="""Trẻ em thường cầm điện thoại quá gần mắt. Bác sĩ mắt khuyên nên giữ màn hình cách mắt ít nhất 30-40 cm và cho mắt nghỉ thường xuyên. Eye Safe Kids theo dõi khoảng cách đó thay bạn trên YouTube, Netflix, Instagram, trò chơi và ứng dụng chat.

👀 QUÁ GẦN? MÀN HÌNH TỐI LẠI
• Camera trước đo khoảng cách đến khuôn mặt
• Đầu tiên là nhắc nhở nhẹ 3 giây, sau đó màn hình tối và video tạm dừng
• Màn hình sáng lại ngay khi trẻ lùi ra xa
• Hoạt động cả trong phòng tối

👨‍👩‍👧 QUY TẮC RIÊNG CHO TỪNG TRẺ
• Mỗi trẻ có khoảng cách an toàn riêng (30, 45 hoặc 60 cm)
• Nhận diện khuôn mặt và áp dụng đúng quy tắc
• Kiểm tra khoảng cách dễ dàng bằng tờ giấy A4

⏰ THỜI GIAN SỬ DỤNG VÀ GIỜ NGỦ
• Giới hạn hằng ngày cho từng trẻ (30 phút đến 3 giờ)
• Giờ ngủ: ứng dụng của trẻ nghỉ vào ban đêm, cuộc gọi vẫn hoạt động
• Bằng mã PIN: +15 phút, +30 phút hoặc không giới hạn hôm nay

📱 QUẢN LÝ TỪ ĐIỆN THOẠI CỦA BẠN
• Liên kết điện thoại của trẻ bằng mã 6 số, không cần tài khoản
• Xem thời gian hôm nay, thêm thời gian, đổi giới hạn và giờ ngủ, hoặc tạm dừng ứng dụng

🔒 KHÓA ỨNG DỤNG
• Khóa ứng dụng ngân hàng, thanh toán, mua sắm hay bất kỳ ứng dụng nào: chỉ mở bằng mã PIN hoặc khuôn mặt cha mẹ

🔐 QUYỀN RIÊNG TƯ
• Mọi thứ chạy trên điện thoại: không lưu hay tải lên ảnh hoặc video
• Không quảng cáo, không theo dõi

Miễn phí 30 ngày, sau đó là các gói giá rẻ. Mời bạn bè và cả hai cùng nhận 1 tháng miễn phí.

Eye Safe Kids là công cụ xây dựng thói quen, không phải thiết bị y tế.
Hỗ trợ: """ + EMAIL,
    caps=[("Quá gần? Màn hình tối lại", "và sáng lại khi lùi ra xa"),
          ("Bảo vệ cho từng trẻ", "kèm báo cáo hằng ngày"),
          ("Quy tắc cho từng trẻ", "và cho mọi người khác"),
          ("Cài đặt đơn giản cho cha mẹ", "tốc độ, chế độ nghiêm và PIN")],
)

L["th"] = dict(
    title="Eye Safe Kids: ระยะห่างจอ",
    short="จอมืดเมื่อเด็กดูใกล้เกินไป จำกัดเวลาหน้าจอ เวลานอน ล็อกแอป",
    full="""เด็กๆ มักถือโทรศัพท์ใกล้ตาเกินไป จักษุแพทย์แนะนำให้ห่างจากจออย่างน้อย 30-40 ซม. และพักสายตาเป็นระยะ Eye Safe Kids คอยดูระยะนี้แทนคุณ ทั้งใน YouTube, Netflix, Instagram, เกม และแชท

👀 ใกล้เกินไป? จอจะมืด
• กล้องหน้าวัดระยะห่างจากใบหน้า
• เตือนเบาๆ 3 วินาทีก่อน จากนั้นจอมืดและวิดีโอหยุด
• จอกลับมาทันทีเมื่อเด็กถอยห่าง
• ใช้งานได้แม้ในห้องมืด

👨‍👩‍👧 กฎแยกสำหรับเด็กแต่ละคน
• เด็กแต่ละคนมีระยะปลอดภัยของตัวเอง (30, 45 หรือ 60 ซม.)
• จดจำใบหน้าและใช้กฎที่ถูกต้อง
• ตรวจระยะง่ายๆ ด้วยกระดาษ A4

⏰ เวลาหน้าจอและเวลานอน
• จำกัดเวลาต่อวันสำหรับเด็กแต่ละคน (30 นาทีถึง 3 ชั่วโมง)
• เวลานอน: แอปของเด็กหยุดพักตอนกลางคืน โทรออกรับสายได้ตามปกติ
• ใช้ PIN: +15 นาที, +30 นาที หรือไม่จำกัดวันนี้

📱 จัดการจากโทรศัพท์ของคุณ
• เชื่อมโทรศัพท์ของลูกด้วยรหัส 6 หลัก ไม่ต้องมีบัญชี
• ดูเวลาวันนี้ เพิ่มเวลา เปลี่ยนขีดจำกัดและเวลานอน หรือหยุดแอปชั่วคราว

🔒 ล็อกแอป
• ล็อกแอปธนาคาร การชำระเงิน ช้อปปิ้ง หรือแอปใดก็ได้ เปิดได้ด้วย PIN หรือใบหน้าของผู้ปกครองเท่านั้น

🔐 ความเป็นส่วนตัว
• ทุกอย่างทำงานบนโทรศัพท์ ไม่มีการบันทึกหรืออัปโหลดรูปภาพหรือวิดีโอ
• ไม่มีโฆษณา ไม่มีการติดตาม

ใช้ฟรี 30 วัน จากนั้นมีแพ็กเกจราคาประหยัด ชวนเพื่อนแล้วรับฟรีคนละ 1 เดือน

Eye Safe Kids เป็นเครื่องมือสร้างนิสัยที่ดี ไม่ใช่อุปกรณ์ทางการแพทย์
ช่วยเหลือ: """ + EMAIL,
    caps=[("ใกล้เกินไป จอมืดลง", "และกลับมาเมื่อถอยห่าง"),
          ("ปกป้องเด็กทุกคน", "พร้อมรายงานรายวัน"),
          ("กฎสำหรับเด็กแต่ละคน", "และสำหรับคนอื่นๆ"),
          ("ตั้งค่าผู้ปกครองง่ายๆ", "ความเร็ว โหมดเข้มงวด และ PIN")],
)

L["ja-JP"] = dict(
    title="Eye Safe Kids: 画面との距離",
    short="子どもが画面に近づきすぎると暗くなります。利用時間・おやすみ時間・アプリロック。",
    full="""子どもはスマホを目に近づけすぎがちです。眼科医は画面から30〜40cm以上離し、こまめに目を休めることをすすめています。Eye Safe Kids は YouTube、Netflix、Instagram、ゲーム、チャットの間、その距離を見守ります。

👀 近すぎる？画面が暗くなります
• インカメラで顔までの距離を測定
• まず3秒のやさしいお知らせ、その後画面が暗くなり動画が一時停止
• 離れるとすぐに画面が戻ります
• 暗い部屋でも使えます

👨‍👩‍👧 子どもごとのルール
• 子どもごとに安全な距離を設定（30・45・60cm）
• 顔を見分けて、その子のルールを適用
• A4用紙でかんたん距離チェック

⏰ 利用時間とおやすみ時間
• 子どもごとの1日の利用時間（30分〜3時間）
• おやすみ時間は子ども向けアプリがお休み。通話は使えます
• 保護者のPINで +15分・+30分・今日は制限なし

📱 保護者のスマホから管理
• 6桁のコードで子どものスマホとつなぐだけ。アカウント不要
• 今日の利用時間の確認、時間の追加、制限やおやすみ時間の変更、アプリの一時停止

🔒 アプリロック
• 銀行・決済・ショッピングなど、どのアプリもロック。PINか保護者の顔でだけ開けます

🔐 プライバシー
• すべてスマホの中で処理。写真や動画は保存も送信もしません
• 広告なし、追跡なし

30日間無料、その後は手頃なプランをご用意。友だちを招待すると、2人とも1か月無料。

Eye Safe Kids は習慣づくりのためのツールで、医療機器ではありません。
お問い合わせ: """ + EMAIL,
    caps=[("近すぎると画面が暗く", "離れるとすぐに元どおり"),
          ("子どもみんなを守る", "毎日のレポート付き"),
          ("子どもごとのルール", "ほかの人にも"),
          ("かんたん保護者設定", "速さ・きびしいモード・PIN")],
)

L["ko-KR"] = dict(
    title="Eye Safe Kids: 화면 거리",
    short="아이가 너무 가까이 보면 화면이 어두워져요. 사용 시간, 취침 시간, 앱 잠금.",
    full="""아이들은 휴대폰을 눈에 너무 가까이 들고 봅니다. 안과 의사들은 화면을 30~40cm 이상 떨어뜨리고 눈을 자주 쉬게 하라고 권합니다. Eye Safe Kids가 YouTube, Netflix, Instagram, 게임, 채팅을 하는 동안 이 거리를 대신 지켜봅니다.

👀 너무 가깝나요? 화면이 어두워져요
• 전면 카메라로 얼굴까지의 거리를 측정
• 먼저 3초간 부드럽게 알려 주고, 그다음 화면이 어두워지고 동영상이 멈춰요
• 뒤로 물러나면 바로 화면이 돌아와요
• 어두운 방에서도 작동해요

👨‍👩‍👧 아이마다 다른 규칙
• 아이마다 안전 거리 설정 (30, 45, 60cm)
• 얼굴을 알아보고 맞는 규칙을 적용
• A4 용지로 간편한 거리 확인

⏰ 사용 시간과 취침 시간
• 아이별 하루 사용 시간 제한 (30분~3시간)
• 취침 시간에는 아이 앱이 쉬어요. 전화는 그대로 사용 가능
• 부모 PIN으로 +15분, +30분 또는 오늘은 제한 없음

📱 부모 휴대폰에서 관리
• 6자리 코드로 아이 휴대폰 연결, 계정 필요 없음
• 오늘 사용 시간 확인, 시간 추가, 제한과 취침 시간 변경, 앱 일시 정지

🔒 앱 잠금
• 은행, 결제, 쇼핑 등 어떤 앱이든 잠금. PIN이나 부모 얼굴로만 열려요

🔐 개인정보 보호
• 모든 처리는 휴대폰 안에서. 사진이나 동영상을 저장하거나 업로드하지 않아요
• 광고 없음, 추적 없음

30일 무료, 이후 저렴한 요금제. 친구를 초대하면 두 사람 모두 1개월 무료.

Eye Safe Kids는 습관 형성 도구이며 의료기기가 아닙니다.
문의: """ + EMAIL,
    caps=[("너무 가까우면 화면이 어둡게", "물러나면 다시 켜져요"),
          ("모든 아이를 보호", "매일 리포트와 함께"),
          ("아이마다 규칙", "다른 사람에게도"),
          ("간단한 부모 설정", "속도, 엄격 모드, PIN")],
)

if __name__ == "__main__":
    for k, v in L.items():
        full = v["full"] or full_en()
        print(f"{k:7} title {len(v['title']):2} short {len(v['short']):2} full {len(full):4}")
        assert len(v["title"]) <= 30, k
        assert len(v["short"]) <= 80, k
        assert len(full) <= 4000, k
