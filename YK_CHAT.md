# YK Chat (Android)

YK Chat — rasmiy Telegram Android ochiq kodi (https://github.com/DrKLO/Telegram, GPL v2) asosidagi norasmiy mijoz ilova.
Telegram tarmogʻida ishlaydi: Telegram akkaunti bilan kiriladi. Bu rasmiy Telegram ilovasi emas.

## Nimalar oʻzgartirildi
- Ilova nomi: **YK Chat** (barcha tillarda `AppName`)
- Paket nomi (applicationId): `uz.yk.chat` (`gradle.properties` → `APP_PACKAGE`)
- Logo: ishga tushirish ikonkalari, kirish ekrani, bildirishnoma belgisi va shartlar oynasi YK logosiga almashtirildi (Telegram samolyoti olib tashlandi)
- Ilovaning oʻzi haqidagi matnlarda «Telegram» oʻrniga «YK Chat» chiqadi (`YkName.java`); tarmoq, akkaunt va xizmatlar haqidagi matnlar oʻzgarmagan
- Kontaktlar akkaunt turi: `uz.yk.chat`
- Pastki menyu: Qoʻngʻiroqlar, Chatlar, Sozlamalar, Profil va alohida qidiruv tugmasi (`MainTabsActivity.java`). Kontaktlar chatlar roʻyxatidagi uch nuqta ichida
- `BuildVars.java`: rasmiy API kalit olib tashlandi, yangilanish tekshiruvi, Google Play toʻlovlari va passkey oʻchirildi

## YK Mod (Sozlamalar → YK Mod)
- Xabarlar: soniyali vaqt, toʻliq sonlar, ✎ belgisi, ulashish tugmasini yashirish, surganda klaviaturani yopish, stiker oʻlchami
- Xabar menyusi: Tafsilotlar (ID, aniq vaqt, fayl maʼlumoti, DC) va Takrorlash
- Narxni soʻmda koʻrish: xabardagi 100$, 50 yevro kabi narx bosilsa, Markaziy bank (cbu.uz) kursi boʻyicha soʻmda chiqadi (`PriceFinder.java`, `YkCurrencyRates.java`, `YkPriceMenu.java`)
- Lotin ↔ kirill: xabarni yoki butun chatni boshqa alifboda koʻrsatadi, yozayotgan matnni ham oʻgiradi (`UzbekScript.java`, `YkScripts.java`)
- Stiker va GIF yuborishdan oldin soʻrash
- Hikoyalar qatorini va oʻz raqamini ekranda yashirish, profil menyusida ID
- Fayllarni tezroq yuklab olish
- Mavzular: Samarqand, Neon, Tun va Oltin ranglar, chat foni va ikonkani birga almashtiradi (`YkThemes.java`)
- Galereyadagi videoni dumaloq qilib yuborish: yuborish tugmasini bosib turing (`YkRoundVideo.java`)
- Yil yakuni: shaxsiy chatlardagi yillik xabarlar soni va eng koʻp yozishilgan 5 kishi, ulashiladigan karta (`YkYear.java`, `YkYearCard.java`, `YkYearActivity.java`). Botlar, guruhlar, maxfiy va qulflangan chatlar sanalmaydi
- Chatga qulf va maxfiy papka: chatni bosib turing → ⋮ → «Qulflash». PIN yoki barmoq izi bilan ochiladi (`YkLock.java`, `YkLockGuard.java`, `YkPinSheet.java`). Chat roʻyxat, qidiruv va ulashishdan yoʻqoladi, bildirishnomada ism va matn chiqmaydi, papkada skrinshot olinmaydi. Qoʻngʻiroqlar tarixi va kontaktlarda ism qoladi. Bu shu telefondagi qulf: Telegramning boshqa qurilmalarida chat oddiy koʻrinadi
- Ilova ikonkasini tanlash: YK logosining 10 ta koʻrinishi, hammasi bepul (`LauncherIconController.java`, `yk_icon_*`)
- O'chirilgan xabarlarni saqlash (standart holatda o'chiq), `YkDeletedMessages.java`
- Xabarni faqat boshqalardan o'chirib, o'zida saqlab qolish (o'chirish oynasidagi belgi; shaxsiy chat va oddiy guruhlar)
- Tahrirlangan xabarlarning oldingi matnlari, `YkEditHistory.java`
- Shisha tiniqligi: shaffof panellar, chetida nur sinishi (Android 13+), `ClearGlass.java` va `liquid_glass_shader.agsl`
- Ghost rejim: «oʻqildi», online va «yozyapti» holatlarini yubormaslik (odatda oʻchiq). Telegram API qoidalarining 1.4-bandi buni taqiqlaydi, API kalit oʻchirilishi mumkin.

Sozlamalar `YkSettings.java` da, sahifa `YkModSettingsActivity.java` da, matnlar `yk_strings.xml` da.

## GitHub’da APK yigʻish
Actions → **APK yigʻish** → Run workflow. `release` turi tez ishlaydigan tayyor ilova, `debug` sinov uchun. Ikkalasining paket nomi
(`uz.yk.chat.beta`) va kaliti bir xil: biri ikkinchisining ustiga oʻrnatiladi, qayta kirish shart emas. APK ish sahifasining pastida: `YKChat-apk`.

## Ilova ichida yangilanish
**APK yigʻish**ni `release` turi va belgilangan `publish` bilan ishga tushiring, `notes` ga yangiliklarni `|` bilan ajratib yozing. APK GitHub
Releases’ga chiqadi, ilova uni 6 soatda bir tekshirib topadi va oʻzi taklif qiladi (`YkUpdater.java`, `YkUpdateSheet.java`).

## Imzo kaliti
YK Chat oʻz kaliti bilan imzolanadi. Kalit repoda yoʻq, u GitHub’dagi `YK_SIGNING_KEY` sirida turadi (`parol.base64` koʻrinishida).
**Zaxira nusxasini saqlang:** kalit yoʻqolsa, ilovani boshqa yangilab boʻlmaydi. Uni hech kimga bermang.
Sir qoʻyilmagan boʻlsa, sinov uchun APK ochiq kalit bilan yigʻiladi, `publish` esa toʻxtaydi.

Birinchi versiyalar Telegramning ochiq `release.keystore` kaliti bilan chiqqan. `TMessagesProj/config/yk-lineage.bin` eski kalit
oʻrnini yangisi olganini bildiradi, shu sabab Android 9 va undan yangi telefonlarda ilova oʻchirmasdan yangilanadi, keyin esa ochiq kalitli
soxta APK uning ustiga oʻrnatilmaydi. Ikkala faylni ham oʻchirmang. Imzolash: `.github/scripts/sign-apk.sh`.

## Yigʻishdan oldin (majburiy)
1. https://my.telegram.org ga telefon raqamingiz bilan kiring → **API development tools** → ilova yarating.
   `api_id` va `api_hash` ni `TMessagesProj/src/main/java/org/telegram/messenger/BuildVars.java` dagi
   `APP_ID` va `APP_HASH` ga yozing. Bu kalitlarni hech kimga bermang va ochiq joyga qoʻymang.
2. Android Studio (2025.1.4 yoki yangiroq), Android SDK 36 va NDK 27.2.12479018 oʻrnating.
3. Kodni submodullari bilan oling:
   ```
   git clone --recursive --shallow-submodules <sizning-repo-manzilingiz> YKChat
   ```
   Yoki allaqachon olingan boʻlsa: `git submodule update --init --recursive --depth=1`
4. Android Studio’da loyihani **Open** orqali oching (Import emas).
5. Build Variants’dan `TMessagesProj_App` → `afatDebug` ni tanlab, telefoningizga oʻrnating.

## Chiqarishdan (Play Market) oldin
- `google-services.json` hozir faqat `uz.yk.chat.beta` uchun. Boshqa package bilan chiqarsangiz, Firebase loyihasiga uni ham qoʻshing
  va yangi faylni `TMessagesProj` hamda `TMessagesProj_App` ga qoʻying.
- GPL v2 talabi: oʻzgartirilgan kodingizni ochiq eʼlon qiling.
- Telegram talablari: “Telegram” nomi va logosini ilova nomi/logosi sifatida ishlatmang, foydalanuvchilarga ilova norasmiy ekanini bildiring.

## Shrift
`utils/font/IosFont.java` ilovaga Inter shriftini beradi (SIL Open Font License): iOS shriftiga oʻxshaydi, qator balandligi Roboto’niki.
San Francisco shriftini Android ilovaga qoʻshishga Apple litsenziyasi ruxsat bermaydi. Qoʻlda chiziladigan matnda
`new TextPaint(flags)` oʻrniga `AppTextPaint`, `Typeface.DEFAULT` oʻrniga `AndroidUtilities.regular()` ishlating.

## Nechta odam ishlatayotgani
Firebase konsolida **Analytics → Dashboard** kunlik va oylik telefonlar sonini, **Realtime** hozir ochiqlarini koʻrsatadi.
`messenger/YkStats.java` faqat ilova ochilganini sanaydi: ism, raqam, chat, sahifa nomi va reklama identifikatori yuborilmaydi.
Foydalanuvchi YK Moddagi «Anonim statistika yuborish»ni oʻchirib qoʻysa, u sanalmaydi.

## Kanal
`messenger/YkChannel.java` da kanal username’i turadi (`YKchat_uz`). Qoʻshilmagan odamga ilova ochilganda `YkChannelSheet` chiqadi, bir soatda
koʻpi bilan bir marta, har bir hisob uchun alohida. Faqat odam «Qoʻshilish»ni bossa qoʻshiladi: Telegram qoidalari buni soʻramasdan qilishni taqiqlaydi.
