# MinhaTV

Tela inicial (launcher) para **Android TV e Google TV**, limpa e moderna, no estilo Apple TV, com controle pelo celular.
Tudo em português, tudo configurável, sem conta e sem propaganda.

**➜ Na TV, no app Downloader, digite o código `3864812`**
&nbsp;·&nbsp; [Baixar o APK](https://github.com/joaogabrielgt/minhatv-launcher/releases/latest/download/MinhaTV.apk)
&nbsp;·&nbsp; **[Como instalar (passo a passo)](docs/INSTALAR.md)**
&nbsp;·&nbsp; [Todas as versões](https://github.com/joaogabrielgt/minhatv-launcher/releases)

![Tela inicial do MinhaTV](docs/img/tela-inicial.jpg)

<table>
  <tr>
    <td><img src="docs/img/tela-inicial-cor.jpg" alt="O fundo assume a cor do app selecionado"></td>
    <td><img src="docs/img/painel.jpg" alt="Painel com o timer para desligar a TV"></td>
  </tr>
  <tr>
    <td align="center">O fundo assume a cor do app selecionado</td>
    <td align="center">Painel por cima de qualquer app: timer e desligar</td>
  </tr>
  <tr>
    <td><img src="docs/img/ajustes-atalhos.jpg" alt="Ajustes: atalhos com qualquer botão do controle"></td>
    <td><img src="docs/img/protetor-de-tela.jpg" alt="Protetor de tela com relógio e clima"></td>
  </tr>
  <tr>
    <td align="center">Ajustes: tudo configurável, atalhos com qualquer botão</td>
    <td align="center">Protetor de tela com relógio e clima</td>
  </tr>
</table>

<p align="center">
  <img src="docs/img/celular-controle.jpg" alt="Controle pelo celular" width="260">
  &nbsp;&nbsp;
  <img src="docs/img/celular-apps.jpg" alt="Abrir apps da TV pelo celular" width="260">
  <br><sub>Controle pelo celular: abre no navegador, sem instalar nada</sub>
</p>

## O que tem

- **Tela inicial**: relógio, data e clima, apps favoritos e os demais apps, com o fundo na cor do app selecionado.
  Segure OK num app para movê-lo, adicioná-lo aos favoritos, ver informações ou desinstalar.
- **Modo noite**: tela mais escura e com luz mais quente no horário que você escolher.
- **Animações**: saudação ao ligar a TV, efeito ao abrir e voltar de apps, despedida ("Até logo") ao desligar.
- **Painel por cima de qualquer app**: timer para desligar a TV e "desligar agora". Avisa antes de desligar e deixa
  adiar.
- **Atalhos no controle**: escolha **qualquer botão** do seu controle (colorido, numérico, de canal…) para abrir o
  painel, somar 15 min ao timer ou desligar a TV. Sem botão sobrando, o painel também abre pela tela inicial e pelo
  celular.
- **Despertador**: liga a TV num horário e dias escolhidos e abre o app que você quiser.
- **Protetor de tela**: relógio, data e clima, que mudam de lugar a cada minuto.
- **Controle pelo celular**: abre no navegador (mesmo Wi-Fi, sem instalar nada) e pode virar um app na tela inicial
  do celular. Abrir apps, ligar/desligar, timer, volume e mídia; com a Depuração da TV ligada, também setas, OK e
  todas as teclas. Protegido por PIN, com QR code na TV.

## Requisitos

- Android TV ou Google TV com **Android 10 ou mais novo**: TV boxes, Chromecast com Google TV, TVs Sony, TCL,
  Philips etc.
- Não funciona em TVs Samsung (Tizen), LG (webOS), Roku ou Fire TV.

## Por que o controle completo pelo celular precisa da Depuração?

O Android não deixa um app apertar teclas em outros apps. A única saída que funciona em qualquer app é o MinhaTV se
conectar à **depuração (ADB)** da própria TV e criar um controle virtual, por isso ela precisa estar ligada (uma
vez só; o app mostra o passo a passo). Outras saídas foram testadas e não servem:

- mover a seleção pela acessibilidade não funciona na maioria dos apps de TV (YouTube, apps feitos em Compose…);
- o serviço de controle remoto do Google (o mesmo do app Google TV) pareia, mas recusa comandos vindos da própria
  TV: só aceita outro aparelho.

Sem a Depuração, o celular continua com Voltar, Início, volume, mídia, abrir apps, ligar/desligar e timer, e o app
**Google TV** do celular serve como controle completo.

## Compilar

Requer JDK 17 e o Android SDK.

```
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

O APK sai assinado com a chave de debug de quem compilou. As versões publicadas nas
[Releases](https://github.com/joaogabrielgt/minhatv-launcher/releases) são assinadas com a chave oficial do projeto
(certificado `CN=MinhaTV`, SHA-256 `11:C4:07:D2:91:8F:E9:0A:32:9C:9B:4F:F0:34:8B:C1:6D:AF:CB:43:37:F9:86:4E:13:1B:37:8E:C0:F9:20:B4`).
Um APK compilado por você não atualiza por cima do oficial (e vice-versa): é preciso desinstalar antes.

## Licença

[MIT](LICENSE): use, modifique e distribua à vontade, mantendo o aviso de copyright.

## Créditos

- Fonte [Outfit](https://fonts.google.com/specimen/Outfit) (SIL Open Font License, veja `licenses/`).
- [dadb](https://github.com/mobile-dev-inc/dadb) (controle virtual pelo ADB da própria TV), [ZXing](https://github.com/zxing/zxing) (QR code),
  [Open-Meteo](https://open-meteo.com/) (clima).
