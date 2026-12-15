# ScanTool

ScanTool je bezplatná Android aplikace, která spojuje digitální lupu, skener QR/EAN/UPC kódů a offline OCR rozpoznávání textu.

## Hlavní funkce

- digitální lupa se zmrazením obrazu, zoomem a poznámkami,
- QR a čárové kódy včetně režimu hledání konkrétního EAN,
- offline OCR z fotoaparátu nebo galerie,
- Smart Parser pro e-mail, telefon, web, VIN a sériová čísla,
- lokální historie, export a sdílení,
- rozhraní optimalizované pro telefon na výšku i na šířku,
- automatická kontrola nové verze na GitHubu při spuštění,
- bez reklam a analytického sledování.

## Aktuální výchozí verze

- `versionName`: 4.7.3
- `versionCode`: 31
- `minSdk`: 24 (Android 7.0)
- `targetSdk`: 36
- `compileSdk`: 37.2

## Sestavení

Projekt používá JDK 17. Kontrolní sestavení:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Výsledný debug APK je v `app/build/outputs/apk/debug/`.

## Automatizace na GitHubu

- `android-ci.yml` kontroluje testy, lint a sestavení při každé změně.
- `release.yml` vytvoří podepsaný APK a GitHub Release po změně souboru `release-request.json`.
- Dependabot jednou měsíčně kontroluje Gradle a GitHub Actions.

Podepisovací klíč není uložen v repozitáři. Release workflow vyžaduje GitHub Secrets popsané v `docs/GITHUB_RELEASE_SETUP.md`.

## Soukromí

OCR a rozpoznávání kódů probíhá přímo v zařízení. Při spuštění aplikace načítá veřejná metadata aktuálního vydání z GitHubu; obsah skenů ani fotky neposílá. Zdrojový projekt neobsahuje reklamní ani analytické SDK.
