# MinhaTV (versão pública) — contexto para quem for continuar o projeto

Launcher para **Android TV / Google TV** (Android 10+), em português, estilo Apple TV, com controle pelo celular.
Projeto aberto (MIT). Guia de uso: `docs/INSTALAR.md`. Responda e comente em **português (pt-BR)**.

## Decisões já tomadas (não refazer)
- **Sem controle de aparelhos da casa** (luzes, ar, cenas): só o que funciona na maioria das TVs.
- **applicationId `com.minhatv.tv`** (namespace do código `com.minhatv.launcher`).
- **Atalhos do controle**: qualquer botão para "abrir o painel", "timer +15 min" e "desligar a TV"
  (`Config.panelKey/timerKey/offKey`, 0 = nenhum). Nenhum vem ligado (não dá para saber se o controle tem cores).
- **Controle pelo celular**: completo só pelo **ADB da própria TV** (Depuração ligada uma vez; passo a passo em
  Ajustes → Controle pelo celular). Sem ADB = modo limitado (`BasicRemote`: voltar/início pela acessibilidade,
  volume e mídia pelo AudioManager) e a página indica o app Google TV. Testado e descartado (não reoferecer):
  - mover o foco pela acessibilidade (não funciona em Compose, YouTube e na maioria dos apps de TV);
  - o "Android TV Remote Service" do Google (portas 6466/6467): pareia, mas **recusa comandos vindos da própria TV**
    (de outro aparelho funciona).
- Depois de recusado o "Permitir depuração?", o app não insiste sozinho (só com "Tentar de novo").
- Ícones do painel desenhados (Material), não emoji: nem toda TV tem ⏻/⏱ na fonte.

## Mapa do código (`app/src/main/java/com/minhatv/launcher/`)
- `MainActivity.kt` (HOME), `ui/HomeScreen.kt`, `ui/Motion.kt`, `ui/FocusTile.kt`, `ui/Theme.kt`.
- `panel/RemoteKeyService.kt` — AccessibilityService: atalhos, painel por cima de tudo, avisos, animações.
  `panel/TvPanel.kt` (painel: timer + desligar), `panel/TvTimer.kt`.
- `settings/Config.kt` (tudo configurável, JSON nas prefs) e `settings/SettingsScreen.kt`.
- `remote/PhoneServer.kt` (HTTP + PIN; serve `assets/phone.html`, PWA), `remote/TvRemote.kt` (ADB local → `hid`),
  `remote/BasicRemote.kt`. `automation/Automation.kt` (despertador), `weather/Weather.kt` (Open-Meteo),
  `screensaver/Screensaver.kt`.
- Accessibility `onKeyEvent` não recebe repetição de tecla (segurar = medir tempo). Teclas de `adb shell input`
  **não** passam pelo serviço de acessibilidade.

## Compilar e publicar
- `./gradlew assembleRelease`. Com a chave oficial (fora do git: `keystore.properties` na raiz ou em
  `~/.minhatv/keystore.properties`) o APK sai assinado por ela; sem ela, com a chave de debug.
- Nova versão: subir `versionCode`/`versionName` em `app/build.gradle.kts`, compilar e
  `gh release create vX.Y MinhaTV.apk` — o arquivo **tem que se chamar `MinhaTV.apk`**: o código do Downloader
  **3864812** e o guia apontam para `releases/latest/download/MinhaTV.apk`.
- Imagens do guia em `docs/img` (JPG ~1280×720). Ao refazer prints, nunca mostrar apps/dados pessoais.
- Commits em português, terminando com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
