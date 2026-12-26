# YK Chat (Android)

YK Chat — rasmiy Telegram Android ochiq kodi (https://github.com/DrKLO/Telegram, GPL v2) asosidagi norasmiy mijoz ilova.
Telegram tarmogʻida ishlaydi: Telegram akkaunti bilan kiriladi. Bu rasmiy Telegram ilovasi emas.

## Nimalar oʻzgartirildi
- Ilova nomi: **YK Chat** (barcha tillarda `AppName`)
- Paket nomi (applicationId): `uz.yk.chat` (`gradle.properties` → `APP_PACKAGE`)
- Logo: barcha ishga tushirish ikonkalari YK logosiga almashtirildi (Telegram samolyoti olib tashlandi)
- Kontaktlar akkaunt turi: `uz.yk.chat`
- Pastki menyu: Qoʻngʻiroqlar, Chatlar, Sozlamalar, Profil va alohida qidiruv tugmasi (`MainTabsActivity.java`). Kontaktlar chatlar roʻyxatidagi uch nuqta ichida
- `BuildVars.java`: rasmiy API kalit olib tashlandi, yangilanish tekshiruvi, Google Play toʻlovlari va passkey oʻchirildi

## YK Mod (Sozlamalar → YK Mod)
- Xabarlar: soniyali vaqt, toʻliq sonlar, ✎ belgisi, ulashish tugmasini yashirish, surganda klaviaturani yopish, stiker oʻlchami
- Xabar menyusi: Tafsilotlar (ID, aniq vaqt, fayl maʼlumoti, DC) va Takrorlash
- Stiker va GIF yuborishdan oldin soʻrash
- Hikoyalar qatorini va oʻz raqamini ekranda yashirish, profil menyusida ID
- Fayllarni tezroq yuklab olish
- Ilova ikonkasini tanlash: YK logosining 10 ta koʻrinishi, hammasi bepul (`LauncherIconController.java`, `yk_icon_*`)
- O'chirilgan xabarlarni saqlash (standart holatda o'chiq), `YkDeletedMessages.java`
- Xabarni faqat boshqalardan o'chirib, o'zida saqlab qolish (o'chirish oynasidagi belgi; shaxsiy chat va oddiy guruhlar)
- Tahrirlangan xabarlarning oldingi matnlari, `YkEditHistory.java`
- Shisha tiniqligi: shaffof panellar, chetida nur sinishi (Android 13+), `ClearGlass.java` va `liquid_glass_shader.agsl`
- Ghost mode: «oʻqildi», online va «yozyapti» holatlarini yubormaslik (odatda oʻchiq). Telegram API qoidalarining 1.4-bandi buni taqiqlaydi, API kalit oʻchirilishi mumkin.

Sozlamalar `YkSettings.java` da, sahifa `YkModSettingsActivity.java` da, matnlar `yk_strings.xml` da.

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
- `TMessagesProj/config/release.keystore` ni oʻzingiznikiga almashtiring, parollarni `gradle.properties` ga yozing.
- Firebase’da `uz.yk.chat` ilovasini yarating va oʻz `google-services.json` faylingizni qoʻying
  (hozirgisi soxta, push-bildirishnomalar ishlamaydi).
- GPL v2 talabi: oʻzgartirilgan kodingizni ochiq eʼlon qiling.
- Telegram talablari: “Telegram” nomi va logosini ilova nomi/logosi sifatida ishlatmang, foydalanuvchilarga ilova norasmiy ekanini bildiring.

## Shrift
`utils/font/IosFont.java` ilovaga Inter shriftini beradi (SIL Open Font License): iOS shriftiga oʻxshaydi, qator balandligi Roboto’niki.
San Francisco shriftini Android ilovaga qoʻshishga Apple litsenziyasi ruxsat bermaydi. Qoʻlda chiziladigan matnda
`new TextPaint(flags)` oʻrniga `AppTextPaint`, `Typeface.DEFAULT` oʻrniga `AndroidUtilities.regular()` ishlating.
