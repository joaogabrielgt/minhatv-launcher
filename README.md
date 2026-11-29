# MinhaTV

Tela inicial (launcher) para **Android TV e Google TV**, limpa e moderna, no estilo Apple TV, com controle pelo celular.
Tudo em português e tudo configurável.

> Projeto em andamento. O guia de instalação completo está sendo escrito.

## O que tem

- **Tela inicial**: relógio, data e clima (Open-Meteo, sem cadastro), apps favoritos e os demais apps, com o fundo na cor do
  app selecionado. Segure OK num app para movê-lo, adicioná-lo aos favoritos, ver informações ou desinstalar.
- **Modo noite**: tela mais escura e com luz mais quente no horário que você escolher.
- **Animações**: saudação ao ligar a TV, efeito ao abrir e voltar de apps, despedida ("Até logo") ao desligar.
- **Painel por cima de qualquer app** (botão configurável do controle): timer para desligar a TV e "desligar agora".
  Avisa antes de desligar e deixa adiar com o mesmo botão.
- **Atalhos no controle**: escolha **qualquer botão** do seu controle (colorido, numérico, de app…) para abrir o painel,
  somar 15 min ao timer ou desligar a TV. Sem botão sobrando, o painel também abre pela tela inicial e pelo celular.
- **Despertador**: liga a TV num horário e dias escolhidos e abre o app que você quiser.
- **Protetor de tela**: relógio, data e clima, que mudam de lugar a cada minuto.
- **Controle pelo celular** (mesmo Wi-Fi, sem instalar nada: abre no navegador e pode virar app na tela inicial):
  direcional, OK, voltar, início, volume, mídia, digitar texto, abrir apps, ligar/desligar e timer. Protegido por PIN,
  com QR code na TV.

## Requisitos

- Android TV ou Google TV com **Android 10 ou mais novo** (TV boxes, Chromecast com Google TV, TVs Sony, TCL, Philips etc.).
- Não funciona em TVs Samsung (Tizen), LG (webOS) ou Roku: elas não rodam apps Android.
- O controle pelo celular tem dois modos:
  - **Completo**: setas, OK e todas as teclas, em qualquer app. Precisa ligar a **Depuração** da TV uma vez
    (os Ajustes do MinhaTV mostram o passo a passo). O Android não deixa um app apertar teclas em outros apps de
    outro jeito: até o serviço de controle remoto do Google recusa comandos vindos da própria TV.
  - **Limitado**: sem a Depuração. Voltar, Início, volume, mídia, abrir apps, ligar/desligar e timer.
    Para um controle completo sem configurar nada, o app **Google TV** do celular também serve.

## Instalar (resumo)

1. Baixe o APK na página de versões (Releases) e instale na TV, por exemplo com o app **Downloader** ou pelo `adb install`.
2. Abra o MinhaTV e, quando o Android perguntar, escolha-o como tela inicial.
   Em alguns aparelhos é preciso desativar a tela inicial do Google pelo PC:
   `adb shell pm disable-user --user 0 com.google.android.tvlauncher` (para voltar: `adb shell pm enable com.google.android.tvlauncher`).
3. Ative o serviço **"MinhaTV — botões do controle"** em Configurações → Acessibilidade. Ele faz o painel, os botões do
   controle e as animações funcionarem por cima de qualquer app.
4. Protetor de tela: Ajustes do MinhaTV → Protetor de tela → escolha "MinhaTV".
5. Controle pelo celular: Ajustes do MinhaTV → Controle pelo celular → aponte a câmera para o QR code.
   Para o modo completo, siga os 3 passos em Ajustes do MinhaTV → Controle pelo celular: abrir "Sobre" e apertar
   OK 7 vezes em "Build"; ligar "Depuração USB" (e "Depuração por rede", se existir) nas Opções do desenvolvedor;
   testar e aceitar "Permitir depuração?" marcando "Sempre permitir".
   Para ligar a TV pelo celular, em TVs (não TV boxes) ative também a opção de ligar pela rede/Wi-Fi nas configurações
   de energia da TV.

## Compilar

Requer JDK 17 e o Android SDK.

```
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

## Licença

[MIT](LICENSE): use, modifique e distribua à vontade, mantendo o aviso de copyright.

## Créditos

- Fonte [Outfit](https://fonts.google.com/specimen/Outfit) (SIL Open Font License, veja `licenses/`).
- [dadb](https://github.com/mobile-dev-inc/dadb) (controle virtual pelo ADB da própria TV), [ZXing](https://github.com/zxing/zxing) (QR code),
  [Open-Meteo](https://open-meteo.com/) (clima).
