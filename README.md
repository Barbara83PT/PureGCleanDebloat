# PureG Clean Debloat (Android TV)

Complemento Android TV para a **PureG Launcher** (`io.pureg.cleandebloat`), concebido para Google TV / Android TV (minSdk 26, targetSdk 36, interface D-Pad). Concentra o motor ADB Wireless, perfis reversíveis CleanYourTV, gestão manual de pacotes, fixação da Home predefinida e suporte Watch Next em equipamentos restritos.

## Distribuição

Exclusivamente via **GitHub Releases**. A app atualiza-se sozinha a partir das releases estáveis:

- Asset oficial por versão: **`PureGCleanDebloat-TV.apk`** (release assinada; o `SHA256SUMS.txt` acompanha as notas).
- **Auto-updater integrado:** verificação discreta a cada **12 h** (com `ETag`/HTTP 304 sobre a API de Releases), deteção por comparação semântica de versões, download com validação **SHA-256** contra as notas da release e instalação via `FileProvider` (`${applicationId}.updater.fileprovider`) com `REQUEST_INSTALL_PACKAGES`.
- O APK de debug (`PureGCleanDebloat-TV-debug.apk`) existe apenas para testes internos e nunca é escolhido pelo atualizador.

## Motor ADB Wireless

- Emparelhamento e ligação ADB sem fios (`mDNS` + código de 6 dígitos), com handshake **SPAKE2+** (`Spake25519`) e TLS 1.3 via **Conscrypt** (`libconscrypt_jni.so` embutido).
- Chaves RSA de adbd geridas em ficheiros privados (`AdbKeyVault`), política de ligação restrita a endpoints locais (`AdbHostPolicy.LocalOnly`).

## Otimização reversível (CleanYourTV)

- **Perfis reversíveis** SAFE e HARD a partir de um catálogo sincronizado (`CleanYourTvSyncRepository`, cache com `ETag`), com **histórico de rollback** (`DebloatHistoryStore`) para restaurar tudo.
- **Gestão manual de pacotes:** listas CleanYourTV por variante, filtros (Recomendados/Todos/Desativados) e aplicações pessoais (custom) com verificação por `pm` via ADB.
- **Home & Launcher:** fixar a PureG Launcher como Home, reparar conflitos de recovery Google TV (`launcherx`/`setupwraith`), conceder `READ_TV_LISTINGS` e restaurar a launcher original.
- **Watch Next:** diagnóstico de itens Watch Next/Preview no convidado.
- **Proteção permanente (`ProtectedServicesPolicy`):** bloqueia a desativação da Google Play Store, Chromecast integrado, comando remoto Google Home, firmware/OTA, teclados remotos, **PureG Launcher** (`io.pureg.launcher`), a própria app (`io.pureg.cleandebloat`) e o futuro PureG TV Companion (`io.pureg.tvcompanion`).

## Interface e temas

- Temas oficiais **PureG Material**, **PureG Glass** e **PureG Nothing**, cada um nos modos **Noite** e **Dia**, com estados de foco D-Pad dedicados (*Quiet Until Focused*, anel 2.5 dp, animação 140 ms). Nenhuma marca de terceiros.
- Painel de **Aparência** (tema + modo Noite/Dia) com persistência local; ao abrir via PureG Launcher herda tema, idioma e modo Ultra-Leve (RAM ≤ 2 GB) por Intent extras.

## Integração com a PureG Launcher

- **Ponte AIDL autenticada (`ICleanYourTvBridge`):** serviço protegido por permissão `signature` (`io.pureg.cleandebloat.permission.BRIDGE_SERVICE`) e validação mútua de certificado SHA-256 (`OFFICIAL_COMPANION_CERT_SHA256`).
- `CleanYourTvBridgeService` expõe estado ADB, fixação de Home, reparação de recovery, concessão de Watch Next e restauração da launcher stock.

## Segurança

- `android:usesCleartextTraffic="false"` (todo o tráfego é HTTPS; a ponte local do telemóvel é isolada e pede PIN).
- `allowBackup="false"`, token GitHub do atualizador cifrado no AndroidKeyStore (`GitHubTokenVault`), whitelist de comandos ADB (`AdbCommandWhitelist`) e verificação mútua de assinatura do companion (`CompanionSignatureVerifier`).

## Compilação e testes

```bash
./gradlew :core-adb:testDebugUnitTest :core-cleanyourtv:testDebugUnitTest :app-tv:testDebugUnitTest :app-tv:assembleDebug
```

Com limite de memória (ex.: portáteis com pouca RAM):

```bash
./gradlew :core-adb:testDebugUnitTest :core-cleanyourtv:testDebugUnitTest :app-tv:testDebugUnitTest :app-tv:assembleDebug \
  --no-daemon --max-workers=2 -Dorg.gradle.jvmargs="-Xmx1536m -XX:MaxMetaspaceSize=512m"
```

## Módulos

| Módulo | Função |
|---|---|
| `:core-adb` | Motor ADB (SPAKE2+, TLS Conscrypt, mDNS, chaves RSA, whitelist de comandos) |
| `:core-cleanyourtv` | Catálogo CleanYourTV, perfis, histórico de rollback, políticas de proteção (233 strings × 40 locales) |
| `:app-tv` | Aplicação Android TV (Compose para TV, temas PureG, atualizador GitHub, serviço AIDL) |
