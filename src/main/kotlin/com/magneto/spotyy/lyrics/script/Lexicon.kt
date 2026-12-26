package com.magneto.spotyy.lyrics.script

import java.text.Normalizer

/**
 * Word lists that make transliteration read naturally where rules alone can't:
 * Urdu leaves out short vowels, and casual Roman Hindi has fixed spellings ("toh", "hum", "nahi").
 * All Devanagari is NFC-normalised (nukta as a combining mark) so lookups match any input form.
 */
internal object Lexicon {

    fun nfc(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFC)

    private fun table(src: String): Map<String, String> = src.trimIndent().lineSequence()
        .flatMap { it.split(',').asSequence() }
        .map { it.trim() }
        .filter { it.contains('=') }
        .associate { e -> e.substringBefore('=').trim() to nfc(e.substringAfter('=').trim()) }

    /** Common lyric words, Urdu spelling (no diacritics) → Devanagari. */
    val URDU: Map<String, String> by lazy {
        table(
            """
            میں=मैं, تو=तू, تم=तुम, ہم=हम, وہ=वो, یہ=ये, جو=जो, کو=को, کی=की, کا=का, کے=के, سے=से, نے=ने
            پر=पर, پہ=पे, میرا=मेरा, میری=मेरी, میرے=मेरे, تیرا=तेरा, تیری=तेरी, تیرے=तेरे, مرا=मेरा, مری=मेरी, مرے=मेरे
            ترا=तेरा, تری=तेरी, ترے=तेरे, مجھے=मुझे, تجھے=तुझे, مجھ=मुझ, تجھ=तुझ, مجھکو=मुझको, تجھکو=तुझको
            مجھسے=मुझसे, تجھسے=तुझसे, ہمیں=हमें, تمہیں=तुम्हें, تمہارا=तुम्हारा, تمہاری=तुम्हारी, تمہارے=तुम्हारे
            ہمارا=हमारा, ہماری=हमारी, ہمارے=हमारे, آپ=आप, اپنا=अपना, اپنی=अपनी, اپنے=अपने, کون=कौन, جس=जिस
            جسے=जिसे, اس=इस, اسے=उसे, ان=इन, انہیں=उन्हें, کسی=किसी, کسے=किसे
            ہے=है, ہیں=हैं, ہوں=हूँ, ہو=हो, ہوا=हुआ, ہوئی=हुई, ہوئے=हुए, تھا=था, تھی=थी, تھے=थे, ہوتا=होता, ہوتی=होती
            ہوتے=होते, نہیں=नहीं, نہ=ना, مت=मत, کیا=क्या, کیوں=क्यों, کیونکہ=क्योंकि, کیسے=कैसे, کیسا=कैसा, کیسی=कैसी
            کب=कब, جب=जब, تب=तब, اب=अब, پھر=फिर, بھی=भी, ہی=ही, اور=और, لیکن=लेकिन, مگر=मगर, بس=बस, صرف=सिर्फ़
            یہاں=यहाँ, وہاں=वहाँ, کہاں=कहाँ, جہاں=जहाँ, کہیں=कहीं, یہیں=यहीं, وہیں=वहीं, ہاں=हाँ, کبھی=कभी, ابھی=अभी
            سبھی=सभी, سب=सब, سارا=सारा, ساری=सारी, سارے=सारे, کوئی=कोई, کچھ=कुछ, ہر=हर, ایک=एक, اک=इक, دو=दो
            ایسا=ऐसा, ایسی=ऐसी, ایسے=ऐसे, ویسا=वैसा, جیسا=जैसा, جیسی=जैसी, جیسے=जैसे, سا=सा, سی=सी, ذرا=ज़रा, زرا=ज़रा
            دل=दिल, جان=जान, پیار=प्यार, عشق=इश्क़, محبت=मोहब्बत, یار=यार, صنم=सनम, خدا=ख़ुदा, رب=रब, ربا=रब्बा
            زندگی=ज़िंदगी, دنیا=दुनिया, آنکھ=आँख, آنکھیں=आँखें, آنکھوں=आँखों, آنسو=आँसू, خواب=ख़्वाब, رات=रात
            راتیں=रातें, دن=दिन, شام=शाम, صبح=सुबह, چاند=चाँद, ستارے=सितारे, بارش=बारिश, ہوا=हुआ, آسمان=आसमान
            زمین=ज़मीन, پانی=पानी, آگ=आग, دھوپ=धूप, چھاؤں=छाँव, ساحل=साहिल, سمندر=समंदर, دریا=दरिया
            آ=आ, جا=जा, آجا=आजा, جائے=जाये, آئے=आये, گیا=गया, گئی=गई, گئے=गए, جاؤں=जाऊँ, آؤں=आऊँ, آؤ=आओ, جاؤ=जाओ
            جانا=जाना, جانے=जाने, آنا=आना, آتا=आता, آتی=आती, جاتا=जाता, جاتی=जाती
            لکھ=लिख, لکھوں=लिखूँ, لکھا=लिखा, لکھی=लिखी, لکھے=लिखे, کہوں=कहूँ, کہ=कि, کہا=कहा, کہو=कहो, کہتے=कहते
            کہتا=कहता, کہتی=कहती, کہنا=कहना, سن=सुन, سنو=सुनो, سنا=सुना, دیکھ=देख, دیکھا=देखा, دیکھو=देखो, دیکھوں=देखूँ
            کر=कर, کرے=करे, کرو=करो, کروں=करूँ, کرنا=करना, کرتا=करता, کرتی=करती, رکھ=रख, رکھے=रखे, رکھا=रखा
            بیٹھ=बैठ, بیٹھے=बैठे, بیٹھا=बैठा, نیند=नींद, سو=सो, سوچ=सोच, سوچے=सोचे, سوچا=सोचा, چل=चल, چلو=चलो
            چلا=चला, چلی=चली, چلے=चले, نظم=नज़्म, لفظ=लफ़्ज़, گم=गुम, کھو=खो, کھویا=खोया, آہ=आह, بھروں=भरूँ, ہائے=हाये
            بے=बे, چین=चैन, بےچین=बेचैन, چینی=चैनी, کاٹوں=काटूँ, عین=ऐन, شین=शीन, قاف=क़ाफ़, اڑے=उड़े, شانے=शाने
            سر=सर, تھامے=थामे, تھام=थाम, رہ=रह, رہا=रहा, رہی=रही, رہے=रहे, رہنا=रहना, رہتا=रहता, ساتھ=साथ
            بات=बात, باتیں=बातें, باتوں=बातों, پاس=पास, دور=दूर, آج=आज, کل=कल, پل=पल, لمحہ=लम्हा, وقت=वक़्त
            درد=दर्द, غم=ग़म, خوشی=ख़ुशी, یاد=याद, یادیں=यादें, بن=बिन, بنا=बिना, لیے=लिए, لئے=लिए, نام=नाम
            سانس=साँस, سانسیں=साँसें, دعا=दुआ, دیوانہ=दीवाना, دیوانی=दीवानी, دیوانے=दीवाने, پاگل=पागल
            مل=मिल, ملے=मिले, ملا=मिला, ملی=मिली, ملنا=मिलना, ملتا=मिलता, جینا=जीना, جیتے=जीते, مرنا=मरना, جی=जी
            دے=दे, دیا=दिया, دی=दी, لے=ले, لیا=लिया, لو=लो, پیا=पिया, جیا=जिया, ہاتھ=हाथ, سدا=सदा, ہمیشہ=हमेशा
            ماں=माँ, رنگ=रंग, عادت=आदत, عمر=उम्र, حال=हाल, دھڑکن=धड़कन, نظر=नज़र, نظریں=नज़रें, چہرہ=चेहरा
            روح=रूह, رستہ=रस्ता, راستہ=रास्ता, راہ=राह, منزل=मंज़िल, پیاری=प्यारी, پیارا=प्यारा, دلبر=दिलबर
            ساجن=साजन, ماہی=माही, سجنا=सजना, شاید=शायद, تمام=तमाम, ہوش=होश, چاہے=चाहे, چاہیے=चाहिए
            چاہتا=चाहता, چاہتی=चाहती, چاہت=चाहत, لگتا=लगता, لگتی=लगती, لگے=लगे, لگا=लगा, سمجھ=समझ, سمجھا=समझा
            اکیلا=अकेला, اکیلے=अकेले, تنہا=तन्हा, تنہائی=तन्हाई, روز=रोज़, قسم=क़सम, وعدہ=वादा, ہنسی=हँसी
            رونا=रोना, روئے=रोये, آنچل=आँचल, کاجل=काजल, گلے=गले, لب=लब, ہونٹ=होंठ, بانہیں=बाहें, بانہوں=बाहों
            حسن=हुस्न, نصیب=नसीब, جدا=जुदा, وجود=वजूद, وفا=वफ़ा, بےوفا=बेवफ़ा, دھوکہ=धोखा, سکون=सुकून, جنون=जुनून
            خون=ख़ून, یقین=यक़ीन, حسین=हसीन, پری=परी, شہر=शहर, گھر=घर, گلی=गली, کمرہ=कमरा, دروازہ=दरवाज़ा
            کیسے=कैसे, کتنا=कितना, کتنی=कितनी, کتنے=कितने, اتنا=इतना, اتنی=इतनी, اتنے=इतने, تھوڑا=थोड़ा, بہت=बहुत
            اگر=अगर, تاکہ=ताकि, ورنہ=वरना, بلکہ=बल्कि, یعنی=यानी, اے=ऐ, او=ओ, آہا=आहा
            قسمت=क़िस्मत, جنت=जन्नत, تقدیر=तक़दीर, سفینہ=सफ़ीना, مدینہ=मदीना, غریب=ग़रीब, غریبوں=ग़रीबों, نگاہ=निगाह
            نگاہیں=निगाहें, نگاہوں=निगाहों, کرم=करम, حرم=हरम, جسم=जिस्म, خوبصورت=ख़ूबसूरत, صورت=सूरत, مورت=मूरत
            جادو=जादू, نغمہ=नग़्मा, خوشبو=ख़ुशबू, چاندنی=चाँदनी, دلکش=दिलकश, سورج=सूरज, پہلا=पहला, پہلی=पहली
            کرن=किरन, مجبوری=मजबूरी, مجبور=मजबूर, پوری=पूरी, پورا=पूरा, ڈوبے=डूबे, سنور=सँवर, خالی=ख़ाली, گوارا=गवारा
            ضرورت=ज़रूरत, مشکل=मुश्किल, محفل=महफ़िल, قدم=क़दम, خبر=ख़बर, سفر=सफ़र, چمن=चमन, ہو=हो, جو=जो, رو=रो
            کھلتا=खिलता, کھلی=खिली, مہکتی=महकती, مچلتی=मचलती, راگنی=रागिनी, دلنشیں=दिलनशीं, صندلیں=संदलीं
            مرمریں=मरमरीं, ترشا=तराशा, اجنتا=अजंता, آفریں=आफ़रीं, آفرین=आफ़रीन, نور=नूर, حسرت=हसरत, ارمان=अरमान
            ساون=सावन, بادل=बादल, پھول=फूल, کلیاں=कलियाँ, خوشبوں=ख़ुशबूओं, محبوب=महबूब, محبوبہ=महबूबा, دلدار=दिलदार
            شب=शब, سحر=सहर, صدا=सदा, صدیاں=सदियाँ, صدیوں=सदियों, لوگ=लोग, لوگوں=लोगों, دوست=दोस्त, دشمن=दुश्मन
            مولا=मौला, اللہ=अल्लाह, علی=अली, نبی=नबी, کاتب=कातिब, حامی=हामी, کساں=कसाँ, بیکساں=बेकसाँ
            نوں=नूँ, مینوں=मैनूँ, تینوں=तैनूँ, سانوں=सानूँ, وی=वी, نئیں=नईं, ہووے=होवे, اوہ=ओह, چہ=च, وے=वे, ڈھول=ढोल
            ماہیا=माहिया, سوہنا=सोहना, سوہنی=सोहनी, دلا=दिला, یارا=यारा, ساجنا=साजना, رانجھا=राँझा, ہیر=हीर
            """
        )
    }

    /** Words before میں that mean it's "main" (I) rather than "mein" (in). */
    val URDU_BEFORE_MAIN: Set<String> by lazy {
        setOf("جو", "کہ", "کیونکہ", "اب", "پھر", "تو", "اور", "جب", "اگر", "بھی", "کیا", "ہاں", "تب", "بس", "آج", "نہ", "اے")
    }

    /** Casual Roman spellings of very common words → Devanagari (checked before the Roman rules). */
    private val ROMAN_MANUAL: Map<String, String> by lazy {
        table(
            """
            hum=हम, tum=तुम, main=मैं, mai=मैं, mein=में, me=में, hai=है, hain=हैं, ho=हो, hoon=हूँ, hun=हूँ, hu=हूँ
            nahi=नहीं, nahin=नहीं, nai=नहीं, toh=तो, to=तो, yeh=ये, ye=ये, woh=वो, wo=वो, vo=वो, reh=रह, keh=कह
            kyun=क्यों, kyon=क्यों, kyu=क्यों, kyunki=क्योंकि, koi=कोई, koyi=कोई, kuch=कुछ, kuchh=कुछ, ek=एक, ik=इक
            aur=और, bhi=भी, hi=ही, ki=की, ka=का, ke=के, ko=को, se=से, ne=ने, na=ना, pe=पे, par=पर
            mujhe=मुझे, tujhe=तुझे, kahin=कहीं, yahin=यहीं, wahin=वहीं, kabhi=कभी, sabhi=सभी, abhi=अभी
            dil=दिल, pyar=प्यार, pyaar=प्यार, ishq=इश्क़, khuda=ख़ुदा, zindagi=ज़िंदगी, mohabbat=मोहब्बत
            chain=चैन, nain=नैन, rain=रैन, khoon=ख़ून, junoon=जुनून, sukoon=सुकून, zameen=ज़मीन, yakeen=यक़ीन
            haseen=हसीन, jahaan=जहाँ, jahan=जहाँ, yahaan=यहाँ, yahan=यहाँ, wahaan=वहाँ, wahan=वहाँ, kahaan=कहाँ
            kahan=कहाँ, haan=हाँ, maa=माँ, aankhein=आँखें, aankhon=आँखों, saans=साँस, chaand=चाँद, chand=चाँद
            jaaun=जाऊँ, aaun=आऊँ, lagaaun=लगाऊँ, manaaun=मनाऊँ, jaayenge=जाएँगे, jaaye=जाए, aaye=आए
            tujhse=तुझसे, mujhse=मुझसे, tujhko=तुझको, mujhko=मुझको, khud=ख़ुद, khudko=ख़ुदको, waqt=वक़्त
            khwaab=ख़्वाब, khwab=ख़्वाब, khushi=ख़ुशी, gham=ग़म, ghum=ग़म, khaali=ख़ाली, khali=ख़ाली, fikr=फ़िक्र
            khair=ख़ैर, aashiqui=आशिक़ी, aashiqi=आशिक़ी, naseeb=नसीब, wafa=वफ़ा, lamha=लम्हा, rabba=रब्बा
            """
        )
    }

    /** Devanagari words whose casual Roman spelling isn't what the rules produce. */
    val DEVANAGARI_TO_ROMAN: Map<String, String> by lazy {
        table(
            """
            हम=hum, तो=toh, यह=yeh, वह=woh, रह=reh, कह=keh, सह=seh, बह=beh, रहना=rehna, कहना=kehna
            नहीं=nahi, तूने=tune, क्यों=kyun, क्योंकि=kyunki, यूँ=yun, यूं=yun, ये=ye, वो=wo, मैं=main, में=mein, हैं=hain
            """
        ).entries.associate { nfc(it.key) to it.value }
    }

    /**
     * Roman → Devanagari lookup: the manual list, plus every Devanagari word above spelled the way
     * [RomanWriter] spells it, so "likhoon" → लिखूँ and "teri" → तेरी round-trip.
     */
    fun romanToDevanagari(romanToDeva: (String) -> String): Map<String, String> {
        val m = LinkedHashMap(ROMAN_MANUAL)
        for (deva in URDU.values) m.putIfAbsent(romanToDeva(deva), deva)
        return m
    }

    /** Signs that Latin-script lyrics are Roman Hindi/Urdu rather than English. */
    val HINDI_MARKERS: Set<String> = setOf(
        "hai", "hain", "main", "mein", "mera", "meri", "mere", "tera", "teri", "tere", "tu", "tum", "hum", "ko",
        "ki", "ka", "ke", "se", "ne", "nahi", "nahin", "kya", "dil", "pyaar", "pyar", "ishq", "jaan", "yeh",
        "woh", "toh", "bhi", "aur", "kabhi", "saath", "raat", "kuch", "kuchh", "mujhe", "tujhe", "tujhko",
        "mujhko", "hoon", "tha", "thi", "yaar", "sanam", "zindagi", "phir", "koi", "kaise", "kyun", "aaj", "pal",
        "naam", "aankhein", "sapne", "baat", "rab", "khuda", "dard", "mohabbat", "chain", "piya", "jaana",
        "jaane", "raha", "rahi", "rahe", "lagta", "jaaye", "aaja", "karo", "tujhse", "mujhse", "sajna", "mahi"
    )

    /** English words that stay as they are even inside a Roman Hindi song ("love storiyan", "baby"). */
    val ENGLISH: Set<String> = setOf(
        "the", "and", "you", "your", "you're", "i", "i'm", "my", "is", "are", "am", "was", "were", "it", "it's",
        "this", "that", "love", "baby", "babe", "oh", "ooh", "ohh", "oho", "yeah", "hey", "girl", "boy", "party",
        "dance", "night", "all", "we", "with", "for", "of", "on", "go", "let", "let's", "just", "like", "feel",
        "heart", "mmm", "mm", "hmm", "uh", "woah", "whoa", "wow", "okay", "ok", "tonight", "forever", "never",
        "always", "want", "need", "know", "don't", "can't", "got", "get", "time", "life", "world", "music", "dj",
        "story", "stories", "high", "low", "up", "down", "crazy", "sorry", "please", "thank", "thanks", "hello",
        "bye", "cool", "sexy", "hot", "beautiful", "pretty", "sweet", "honey", "darling", "come", "back", "now",
        "one", "more", "every", "day", "baby's", "la", "da", "dum", "yo", "rap", "beat", "drop", "style",
        "they", "she", "he", "her", "his", "him", "our", "us", "be", "been", "will", "would", "could", "should",
        "what", "when", "where", "who", "why", "how", "if", "but", "or", "not", "no", "yes", "can", "make",
        "take", "say", "see", "look", "way", "out", "in", "at", "by", "from", "about", "into", "only", "too",
        "very", "really", "there", "here", "then", "than", "them", "these", "those"
    )

    /** Hindi words that look English: in a Roman Hindi song these are Hindi. */
    val HINDI_ALSO_ENGLISH: Set<String> = setOf("main", "to", "me", "so", "do", "hi", "na", "pe", "par", "ho", "ye", "bin", "bas", "jab", "sab")
}
