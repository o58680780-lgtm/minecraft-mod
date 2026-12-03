# SparBot (Fabric 1.21.8)

Training sparring bot. Run it on a **separate Minecraft account** (the "coach"). It joins a server and
fights ONLY the player name you give it. Use it only where the server owner allows practice bots.

## الحصول على الـ jar (من غير ما تفهم حاجة)

1. اعمل حساب على github.com (مجاني) واعمل Repository جديد.
2. ارفع كل محتويات الفولدر (بما فيها فولدر `.github`) على الـ Repository.
3. افتح تبويب **Actions**، استنى دقيقتين لحد ما يبقى فيه علامة صح خضرا.
4. افتح آخر تشغيل ونزّل **sparbot-jar** من تحت. فك الضغط، هتلاقي ملف `sparbot-1.0.0.jar`.

(لو فشل، افتح التشغيل وانسخلي نص الخطأ.)

## التثبيت

Fabric Loader 1.21.8 + Fabric API `0.129.0+1.21.8` + الـ jar في فولدر `mods`.

## الاستخدام

- **J**: لوحة التحكم (مستويات، سلايدرز، الهدف، السيرفر، Start/Stop).
- **K**: تشغيل/إيقاف التدريب.
- البوت لازم يمسك سيف في الـ hotbar.

## التحكم من بوت الديسكورد

الـ API شغال على `127.0.0.1:25599` بس (نفس الجهاز) ويحتاج التوكن الموجود في `config/sparbot_token.txt`.

    /join?host=play.example.com&target=Steve&level=dream&token=XXX
    /start?target=Steve&level=pro&token=XXX
    /level?name=morolo&token=XXX
    /stop?token=XXX    /leave?token=XXX    /status?token=XXX

مثال Node.js:

    await fetch(`http://127.0.0.1:25599/join?host=${host}&target=${name}&level=${level}&token=${TOKEN}`)

## التخصيص

`config/sparbot.json`: لكل مستوى حقول (reactionMs, cps, aimAccuracy, ...). تقدر تضيف مستويات.
