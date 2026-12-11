# Hindi Voice to English Keyboard (Android)

Hindi me boliye, English me type hota hai.

How it works: Android SpeechRecognizer (hi-IN) -> ML Kit on-device translation (Hindi to English) -> text is typed into any app.

## Build karne ke steps
1. Android Studio (latest) install karein.
2. File > Open > is `HindiVoiceKeyboard` folder ko chunein. Gradle sync apne aap ho jayega (wrapper bhi bana dega).
3. Phone par USB debugging on karke Run dabayein. APK chahiye to Build > Build APK(s).
4. App kholkar 3 steps follow karein: keyboard enable, mic permission, keyboard select.

## Notes
- Pehli baar internet chahiye (translation model download hota hai, lagbhag 30 MB).
- ML Kit translation word-by-word jaisi ho sakti hai. Agar zyada natural English chahiye, to translateAndType() me ML Kit ki jagah Claude API call laga sakte hain.
- Is version me sirf mic, space, backspace, enter hain. Normal typing ke liye globe button se doosra keyboard chunein.

## GitHub se APK banana (Android Studio ke bina)
1. github.com par naya repository banayein aur is folder ki saari files upload karein (.github folder ke saath).
2. Repository ke Actions tab me "Build APK" workflow apne aap chalega (ya Run workflow dabayein).
3. 3-5 minute baad run kholein, neeche Artifacts se HindiVoiceKeyboard-apk download karein.
4. Zip se app-debug.apk nikalkar phone me install karein (Unknown sources allow karna padega).
