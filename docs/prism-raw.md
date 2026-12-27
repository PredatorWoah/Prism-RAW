# Prism RAW

Prism RAW uses the release camera pipeline with its own launcher, adaptive icon and Android application ID, `com.rawr.camera.prism`. Official Rawr and Rawr Debug remain separate. Each installation has its own preferences and permissions.

## Build an update on Windows

Use PowerShell 7, JDK 17 and Android SDK build tools 36.0.0. Set `JAVA_HOME` and `ANDROID_HOME`. From the repository root, run

```powershell
.\gradlew.bat :app:assemblePrism
.\scripts\sign-prism.ps1
```

The signer checks the application ID before signing and verifies the finished APK. Install the path printed by the signer with `adb install -r`. The signed output goes into `app/build/outputs/signed-prism`. The standard Debug workflow builds a different package.

## Signing identity

Only for a brand new identity, run `.\scripts\sign-prism.ps1 -Initialize` once. The signer refuses to initialize over an existing folder. It keeps a PKCS12 keystore and a Windows user-protected credential in `~/.android/prism-raw` outside the repository. Updates require access to the same identity and Windows user profile. Losing that identity can prevent in-place updates. Keep it private. Never commit signing material or upload it with APKs.
