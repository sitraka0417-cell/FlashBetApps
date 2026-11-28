# FlashBet – Android app (WebView)

App Android tsotra manokatra ny tranonkala `https://m.flashbet.mg/` ao anaty application,
fa tsy mila Chrome. Mitahiry ny session/cookies, mihaino feo, manohana plein écran
ho an'ny video/jeux, ary misy pejy "Andramo indray" raha tsy misy internet.

## Fomba hanaovana ny APK (GitHub)
1. Mamoròna repository vaovao ao amin'ny GitHub (private na public).
2. Alefaso (upload / `git push`) ny votoatin'ity dossier ity rehetra, ao amin'ny branche `main`.
3. Mankanesa any amin'ny **Actions** → **Build Android APK**. Mandeha ho azy izy rehefa avy mandefa;
   azo atao ihany koa ny **Run workflow**.
4. Rehefa vita (~3-5 min), sokafy ilay run → **Artifacts** → midira ny **FlashBet-apk** → `FlashBet.apk`.
5. Alefaso any amin'ny finday ilay APK ary apetraho (alefaso ny "Allow unknown sources" raha angatahina).

Tag `v1.0` (`git tag v1.0 && git push --tags`) → mamoaka **Release** misy ny APK mivantana.

## Fanovana
- **URL**: `app/build.gradle` (`startUrl`) na ny input `start_url` amin'ny Run workflow.
- **Anarana app**: `app/src/main/res/values/strings.xml`.
- **Icône**: soloy ny `mipmap-*/ic_launcher*.png`.
- **Version**: `versionCode` / `versionName` ao amin'ny `app/build.gradle`
  (ampiakaro ny `versionCode` isaky ny manao mise à jour).

## Fanamarihana
- Ilaina ny internet: ny tranonkala velona no sokafana (tsy copy hors-ligne), noho izany
  mandeha ny connexion/compte/pari/jeux toy ny amin'ny navigateur.
- `app/release.keystore` dia fanalahidy tsy miankina ho an'ny fampiasana manokana
  (password `flashweb123`). Raha tianao ho tsy ampahibemaso, soloy fanalahidy anao
  ary ampiasao ny env `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
  Mitazona ny fanalahidy iray ihany foana mba hahafahana manao mise à jour tsy esorina ny app.
