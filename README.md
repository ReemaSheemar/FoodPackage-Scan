# Akshi · FoodPackage-Scan

Akshi ("eye") is an accessibility-first Android app for blind and low-vision people. Point the phone at a
packaged food and Akshi says what it is, warns about allergens on your list by voice and vibration, and
lets you save favourites. It works fully offline. Only sign-in and product database updates use the internet.

## Install a test build on your phone

1. On your Android phone, open the **Releases** page of this repository (signed in to GitHub) and open
   **Akshi test build**. Every push builds a new one automatically.
2. Tap **Akshi.apk** to download it.
3. Open the downloaded file. If Android asks, allow your browser to *install unknown apps*, then tap **Install**.
4. New builds install over the old one and keep your settings.

To test scanning without real packages, open `docs/akshi-test-barcodes.pdf` on a laptop screen (or print it).
These 10 test products are built into the app's offline database.

## How it works

| Part | What it uses |
| --- | --- |
| Barcode, package finding, label reading | ML Kit, bundled on-device models (barcode, object detection, Latin and Devanagari text) |
| Product facts | Room database on the phone: seeded test products, plus Indian products from Open Food Facts when online, plus anything read from labels |
| Speech | Android TextToSpeech (offline voices), English, Hindi, Punjabi |
| Voice answers | Android SpeechRecognizer, on-device where the phone supports it, with Yes/No buttons as a fallback |
| Allergy profile, favourites, settings | Stored only on the phone (DataStore, Room) |

Design: the Akshi Figma file (Warm Cream palette; Light, Dark and High contrast; Manrope + Inter, Mukta and
Mukta Mahee for Hindi and Punjabi). The home screen is the camera with no text or buttons. Gestures: tap to
repeat, double tap for details, press and hold for the voice menu. TalkBack users get the same as custom actions.

Akshi never says a product is "safe": it says which of your allergens were or were not found, and says when
the ingredients are missing or were read from a label (which can miss words).

## Build it yourself

Open the project in Android Studio (JDK 17) and run the `app` configuration, or run `./gradlew assembleDebug`.
