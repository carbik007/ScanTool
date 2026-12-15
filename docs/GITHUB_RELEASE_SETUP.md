# Nastavení podepsaných GitHub Releases

Do repozitáře nikdy nevkládejte soubor `.jks`, hesla ani `keystore.properties`.

V GitHubu otevřete `Settings → Secrets and variables → Actions` a vytvořte tyto repository secrets:

- `SCANTOOL_KEYSTORE_BASE64` – celý podepisovací klíč převedený do Base64,
- `SCANTOOL_KEYSTORE_PASSWORD` – heslo úložiště,
- `SCANTOOL_KEY_ALIAS` – alias klíče,
- `SCANTOOL_KEY_PASSWORD` – heslo klíče.

PowerShell příkaz pro vytvoření Base64 textu ve Windows:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("C:\\cesta\\scantool-upload-key.jks")) | Set-Clipboard
```

Nové vydání se vytvoří nastavením `enabled` na `true`, změnou `versionName`, `versionCode` a `notes` v souboru `release-request.json` a odesláním této změny do větve `main`. Workflow sestaví podepsaný APK a vytvoří GitHub Release.

Podepisovací klíč musí být stejný jako klíč používaný pro dosavadní instalace, jinak Android aktualizaci odmítne.
