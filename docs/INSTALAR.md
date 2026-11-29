# Como instalar o MinhaTV

Guia passo a passo, para quem nunca instalou um app fora da loja na TV. Leva uns 10 minutos.

<img src="img/tela-inicial.jpg" alt="Tela inicial do MinhaTV">

> As imagens deste guia são de um aparelho **Android TV**. No **Google TV** os menus têm os mesmos nomes, com
> outro visual.

**Sumário**

1. [Antes de começar](#1-antes-de-começar)
2. [Liberar a instalação de apps de fora da loja](#2-liberar-a-instalação-de-apps-de-fora-da-loja)
3. [Baixar e instalar o MinhaTV](#3-baixar-e-instalar-o-minhatv)
4. [Ativar o serviço do MinhaTV (acessibilidade)](#4-ativar-o-serviço-do-minhatv-acessibilidade)
5. [Usar o MinhaTV como tela inicial](#5-usar-o-minhatv-como-tela-inicial)
6. [Primeiros ajustes](#6-primeiros-ajustes)
7. [Controle pelo celular](#7-controle-pelo-celular)
8. [Protetor de tela](#8-protetor-de-tela)
9. [Atualizar](#9-atualizar)
10. [Voltar para a tela inicial original e desinstalar](#10-voltar-para-a-tela-inicial-original-e-desinstalar)
11. [Problemas comuns](#11-problemas-comuns)
12. [Privacidade](#12-privacidade)

---

## 1. Antes de começar

**Funciona em:** aparelhos com **Android TV** ou **Google TV**, versão **Android 10 ou mais nova**: TV boxes
(Mi Box, Mecool, etc.), Chromecast com Google TV e TVs com Android/Google TV (Sony, TCL, Philips, etc.).

**Não funciona em:** TVs Samsung (Tizen), LG (webOS), Roku e Fire TV (Amazon). Esses sistemas não rodam este tipo de
app (no Fire TV o app até instala, mas a Amazon não deixa trocar a tela inicial).

**Como saber qual é o meu?** Abra as Configurações da TV:

| Se o menu tem…                                             | Seu aparelho é    |
|------------------------------------------------------------|-------------------|
| "Preferências do dispositivo"                              | **Android TV**    |
| "Sistema" e a tela inicial tem abas "Para você", "Filmes"… | **Google TV**     |

Os caminhos de menu mudam um pouco entre os dois; este guia mostra os dois. Os nomes também podem variar um pouco
de marca para marca, mas ficam sempre parecidos.

**Você vai precisar de:** a TV conectada à internet, o controle remoto e, para alguns passos opcionais, um celular.
Um computador só é necessário no [passo 5](#5-usar-o-minhatv-como-tela-inicial), e só em alguns aparelhos.

---

## 2. Liberar a instalação de apps de fora da loja

O MinhaTV não está na Play Store, então a TV precisa permitir instalar apps baixados.

1. Na TV, abra a **Play Store**, procure **Downloader** (ícone laranja, de "AFTVnews") e instale. É gratuito.
2. Libere o Downloader para instalar apps:
   - **Android TV:** Configurações → Preferências do dispositivo → Segurança e restrições → **Fontes desconhecidas**
     → ligue **Downloader**.
   - **Google TV:** primeiro ative o modo desenvolvedor: Configurações → Sistema → Sobre → desça até
     **"Build do SO do Android TV"** e aperte **OK 7 vezes** (aparece "Você agora é um desenvolvedor").
     Depois: Configurações → Apps → Segurança e restrições → **Fontes desconhecidas** → ligue **Downloader**.

---

## 3. Baixar e instalar o MinhaTV

1. Abra o **Downloader**. Se ele pedir permissão para acessar arquivos, aceite.
2. No campo de endereço, digite o código **`3864812`** e aperte **Go**.

   > O código leva sempre à versão mais nova. Se preferir, dá para digitar o endereço completo no lugar dele:
   > `github.com/joaogabrielgt/minhatv-launcher/releases/latest/download/MinhaTV.apk`
3. Quando o download terminar, toque em **Instalar** e depois em **Concluído**. O Downloader oferece apagar o
   arquivo baixado: pode apagar, ele não é mais necessário.

> **Pelo computador (alternativa):** baixe o `MinhaTV.apk` na página de
> [versões](https://github.com/joaogabrielgt/minhatv-launcher/releases/latest) e instale com
> `adb install MinhaTV.apk` (veja como conectar o ADB no [passo 5](#5-usar-o-minhatv-como-tela-inicial)).

---

## 4. Ativar o serviço do MinhaTV (acessibilidade)

É o que faz funcionar, **por cima de qualquer app**: o painel do timer, os atalhos do controle, as animações de
ligar/desligar, o "desligar a TV" e os botões Voltar/Início do celular.

- **Android TV:** Configurações → Preferências do dispositivo → **Acessibilidade**
- **Google TV:** Configurações → Sistema → **Acessibilidade**

Entre em **"MinhaTV — botões do controle"** e ative.

<table>
  <tr>
    <td><img src="img/android-menu-acessibilidade.jpg" alt="Configurações → Preferências do dispositivo → Acessibilidade"></td>
    <td><img src="img/android-acessibilidade-lista.jpg" alt="Lista de serviços com MinhaTV — botões do controle"></td>
    <td><img src="img/android-acessibilidade-servico.jpg" alt="Ativar o serviço do MinhaTV"></td>
  </tr>
  <tr>
    <td align="center">1. Preferências do dispositivo → <b>Acessibilidade</b></td>
    <td align="center">2. Em "Serviços": <b>MinhaTV — botões do controle</b></td>
    <td align="center">3. <b>Ativar</b></td>
  </tr>
</table>

O Android mostra um aviso dizendo que o app poderá "observar suas ações", "ver o conteúdo da tela" e "controlar o
dispositivo". É o aviso padrão para qualquer serviço desse tipo. O MinhaTV usa isso só para os botões do controle,
as animações e o desligar; nada sai da TV (veja [Privacidade](#12-privacidade)).

> Sem o serviço, o MinhaTV funciona como tela inicial normalmente. Só ficam de fora as coisas listadas acima.

---

## 5. Usar o MinhaTV como tela inicial

Abra o MinhaTV uma vez (ele aparece na lista de apps) e aperte o botão **Início (Home)** do controle.

- **Se a TV perguntar qual tela inicial usar:** escolha **MinhaTV** e **Sempre**. Pronto, pode pular para o
  [passo 6](#6-primeiros-ajustes).
- **Se continuar abrindo a tela do Google** (é o normal no Google TV e em muitos aparelhos Android TV), é preciso
  desativar a tela inicial do Google por um computador, uma vez só. Isso **não apaga nada** e pode ser desfeito
  quando quiser.

### Desativar a tela inicial do Google pelo computador

1. **Na TV, ligue a depuração:**
   - Ative o modo desenvolvedor, se ainda não ativou: Configurações → Sobre (Android TV: Preferências do
     dispositivo → Sobre; Google TV: Sistema → Sobre) → aperte **OK 7 vezes** em **"Build"**.
   - Abra as **Opções do desenvolvedor** (Android TV: Preferências do dispositivo → Opções do desenvolvedor;
     Google TV: Sistema → Opções do desenvolvedor) e ligue **Depuração USB**. Se existir, ligue também
     **Depuração por rede** / **ADB pela rede**.

     <table>
       <tr>
         <td><img src="img/android-menu-desenvolvedor.jpg" alt="Preferências do dispositivo → Opções do desenvolvedor"></td>
         <td><img src="img/android-depuracao.jpg" alt="Depuração USB ligada"></td>
       </tr>
       <tr>
         <td align="center">Preferências do dispositivo → <b>Opções do desenvolvedor</b></td>
         <td align="center">Em "Depuração": ligue <b>Depuração USB</b></td>
       </tr>
     </table>
   - Anote o **IP da TV**: Configurações → Rede e Internet → (sua rede Wi-Fi) → Endereço IP. Ex.: `192.168.0.50`.
2. **No computador** (Windows, Mac ou Linux), baixe as
   [Ferramentas da plataforma do Android (platform-tools)](https://developer.android.com/tools/releases/platform-tools),
   descompacte e abra um terminal (Prompt de Comando) dentro da pasta `platform-tools`.
3. Conecte na TV (troque pelo IP anotado):

   ```
   adb connect 192.168.0.50:5555
   ```

   A TV pergunta **"Permitir depuração?"**: marque **"Sempre permitir"** e aperte **OK**. Se o comando der erro na
   primeira vez, rode de novo depois de aceitar.

   <img src="img/permitir-depuracao.jpg" alt="Pergunta Permitir a depuração USB, com Sempre permitir marcado" width="640">
4. Desative a tela inicial do Google (rode as linhas do seu tipo de aparelho; se alguma der erro de "pacote não
   encontrado", tudo bem, é só porque ela não existe no seu aparelho):

   **Android TV:**
   ```
   adb shell pm disable-user --user 0 com.google.android.tvlauncher
   ```

   **Google TV:**
   ```
   adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx
   adb shell pm disable-user --user 0 com.google.android.tungsten.setupwraith
   ```
5. Aperte **Início** no controle: agora abre o MinhaTV. Se a TV perguntar qual usar, escolha MinhaTV e **Sempre**.

> **Sem computador?** Celulares Android conseguem mandar os mesmos comandos com apps de "ADB" da Play Store
> (procure por "Remote ADB Shell"): conecte no IP da TV e rode as mesmas linhas, sem o `adb shell` do começo.

Deixe a **Depuração ligada** se quiser o controle completo pelo celular ([passo 7](#7-controle-pelo-celular)).

---

## 6. Primeiros ajustes

Na tela inicial, aperte o botão de **engrenagem** (no topo, à direita) para abrir os Ajustes do MinhaTV.

<img src="img/botao-ajustes.jpg" alt="Botão de engrenagem no topo da tela inicial" width="640">

- **Tela inicial → Cidade do clima:** digite sua cidade para o clima aparecer ao lado do relógio.
- **Botões do controle:** escolha **qualquer botão** do seu controle para:
  - **Abrir o painel** (timer para desligar a TV e "desligar agora");
  - **Timer da TV (+15 min)**;
  - **Desligar a TV**.

  Aperte OK num atalho e depois o botão desejado. Com **◀** você remove. Não precisa ter botões coloridos: serve
  qualquer botão que você não use (numérico, de canal, etc.). Sem botão sobrando, o painel também abre pelo
  botão **⏱** da tela inicial e pelo celular.

  <table>
    <tr>
      <td><img src="img/ajustes-atalhos.jpg" alt="Ajustes: Botões do controle"></td>
      <td><img src="img/escolher-botao.jpg" alt="Tela: aperte o botão do controle"></td>
    </tr>
    <tr>
      <td align="center">OK num atalho…</td>
      <td align="center">…e aperte o botão do controle que você quer usar</td>
    </tr>
  </table>
- **Tela inicial → Modo noite:** escurece a tela e deixa a luz mais quente à noite, no horário que você escolher.
- **TV e despertador:** aviso antes de o timer desligar a TV, e um despertador que liga a TV e abre um app.

<table>
  <tr>
    <td><img src="img/ajustes-tela-inicial.jpg" alt="Ajustes: Tela inicial (clima e modo noite)"></td>
    <td><img src="img/ajustes-tv.jpg" alt="Ajustes: TV e despertador"></td>
  </tr>
</table>

### O painel (timer para desligar a TV)

Abre pelo botão **⏱** da tela inicial, pelo atalho que você escolheu no controle (funciona por cima de qualquer
app) ou pelo celular. **◀ ▶** mudam o tempo; o botão ⏱ fica amarelo e mostra quanto falta.

<table>
  <tr>
    <td><img src="img/painel.jpg" alt="Painel: Desligar a TV em 30 min"></td>
    <td><img src="img/tela-inicial-timer.jpg" alt="Botão do timer mostrando Desliga em 30 min"></td>
  </tr>
</table>

Na tela inicial, **segure OK** num app para movê-lo, adicioná-lo aos favoritos, ver informações ou desinstalar.

<img src="img/menu-do-app.jpg" alt="Menu do app: Mover, Favoritos, Informações, Desinstalar" width="640">

---

## 7. Controle pelo celular

O celular vira um controle e um atalho para abrir apps na TV. Funciona no navegador, sem instalar nada. O celular
precisa estar no **mesmo Wi-Fi** da TV.

1. Na TV: Ajustes do MinhaTV → **Controle pelo celular**.
2. Aponte a câmera do celular para o **QR code** (o PIN já vai junto).

   <img src="img/ajustes-celular.jpg" alt="Ajustes: Controle pelo celular, com o QR code" width="640">
3. Para virar um "app" no celular:
   - **iPhone:** no Safari, toque em Compartilhar → **Adicionar à Tela de Início**.
   - **Android:** no Chrome, menu (⋮) → **Adicionar à tela inicial**.

<p align="center">
  <img src="img/celular-controle.jpg" alt="Controle pelo celular" width="260">
  &nbsp;&nbsp;
  <img src="img/celular-apps.jpg" alt="Abrir apps da TV pelo celular" width="260">
  <br><sub>Aba <b>Controle</b> (com o timer da TV no fim) e aba <b>Apps</b></sub>
</p>

### Modo completo (setas e OK)

Sem a Depuração, o celular faz Voltar, Início, volume, mídia, abrir apps, ligar/desligar e o timer. Para ter
**setas, OK e todas as teclas** em qualquer app, a TV precisa estar com a **Depuração ligada**: o Android não
deixa um app apertar teclas em outros apps de outro jeito.

Os Ajustes do MinhaTV → Controle pelo celular mostram os 3 passos, com atalhos:

1. **Abrir "Sobre"** → apertar OK 7 vezes em "Build" (se ainda não fez);
2. **Abrir "Opções do desenvolvedor"** → ligar **Depuração USB** e, se existir, **Depuração por rede**;
3. **Testar** → a TV pergunta **"Permitir depuração?"**: marque **"Sempre permitir"** e OK.

<img src="img/permitir-depuracao.jpg" alt="Permitir a depuração USB, com Sempre permitir marcado" width="640">

Pronto: no celular, o aviso some e as setas acendem.

> Prefere não ligar a Depuração? O app **Google TV** (Android e iPhone) também funciona como controle completo
> da TV, sem configurar nada. Dá para usar os dois juntos.

### Ligar a TV pelo celular

- **TV box / Chromecast:** deixe ligada a opção **"Ligar a TV pelo celular"** (Ajustes do MinhaTV → Controle pelo
  celular). A TV liga junto pelo HDMI-CEC; se não ligar, ative o **HDMI-CEC** nas configurações da sua TV (cada
  marca dá um nome: Anynet+, Bravia Sync, SimpLink…).
- **TV com Android/Google TV:** ative também a opção de **ligar pela rede / pelo Wi-Fi** nas configurações de
  energia da TV.

---

## 8. Protetor de tela

O protetor do MinhaTV mostra relógio, data e clima, que mudam de lugar a cada minuto.

<table>
  <tr>
    <td><img src="img/ajustes-protetor.jpg" alt="Ajustes: Protetor de tela"></td>
    <td><img src="img/protetor-de-tela.jpg" alt="Protetor de tela do MinhaTV"></td>
  </tr>
</table>

- **Android TV:** Ajustes do MinhaTV → Protetor de tela → **Escolher o protetor de tela do Android** →
  selecione **MinhaTV** e o tempo para ligar.
- **Google TV:** o Google TV não deixa escolher protetores de outros apps pelo menu. Dá para ativar pelo computador
  (com o ADB do [passo 5](#5-usar-o-minhatv-como-tela-inicial)):

  ```
  adb shell settings put secure screensaver_components com.minhatv.tv/com.minhatv.launcher.screensaver.Screensaver
  ```

---

## 9. Atualizar

Baixe a versão nova do mesmo jeito do [passo 3](#3-baixar-e-instalar-o-minhatv) e instale por cima. Seus favoritos
e ajustes continuam.

Depois de atualizar, confira se o serviço **"MinhaTV — botões do controle"** continua ligado
([passo 4](#4-ativar-o-serviço-do-minhatv-acessibilidade)): alguns aparelhos o desligam na atualização.

---

## 10. Voltar para a tela inicial original e desinstalar

1. Se você desativou a tela inicial do Google no [passo 5](#5-usar-o-minhatv-como-tela-inicial), reative **antes**
   de desinstalar:

   **Android TV:**
   ```
   adb shell pm enable com.google.android.tvlauncher
   ```

   **Google TV:**
   ```
   adb shell pm enable com.google.android.apps.tv.launcherx
   adb shell pm enable com.google.android.tungsten.setupwraith
   ```
2. Desinstale: Configurações → Apps → MinhaTV → Desinstalar (ou `adb uninstall com.minhatv.tv`).

---

## 11. Problemas comuns

**O botão Início continua abrindo a tela do Google.**
Siga o [passo 5](#5-usar-o-minhatv-como-tela-inicial) para desativar a tela inicial do Google.

**O painel, os atalhos do controle ou o "desligar" não funcionam.**
O serviço de acessibilidade está desligado (ou foi desligado por uma atualização). Veja o
[passo 4](#4-ativar-o-serviço-do-minhatv-acessibilidade).

**Escolhi um botão para um atalho, mas nada acontece.**
Alguns botões nunca chegam aos apps (o Android ou o fabricante usam antes), como o botão de ligar e, em alguns
controles, os botões de apps (Netflix, YouTube). Escolha outro botão.

**O celular não abre a página do controle.**
Confira se o celular está no **mesmo Wi-Fi** da TV (não nos dados móveis). O endereço da TV pode mudar quando o
roteador reinicia: escaneie o QR code de novo (Ajustes do MinhaTV → Controle pelo celular).

**No celular, as setas e o OK estão apagados.**
Falta a Depuração: veja [Modo completo](#modo-completo-setas-e-ok). Se você recusou o pedido "Permitir depuração?",
toque em **Tentar de novo** no celular e aceite marcando "Sempre permitir".

**O pedido "Permitir depuração?" não aparece.**
Confira se a **Depuração USB** está ligada e, se existir, a **Depuração por rede**. Algumas TVs mais novas só têm
"Depuração por Wi-Fi" (sem a por rede); nelas o modo completo pelo celular não funciona, mas o modo limitado e o
app Google TV sim.

**O clima não aparece.**
Escolha a cidade em Ajustes do MinhaTV → Tela inicial → Cidade do clima.

**"Desligar a TV" apaga a TV box, mas a TV continua ligada.**
Ative o **HDMI-CEC** nas configurações da TV (Anynet+, Bravia Sync, SimpLink…).

---

## 12. Privacidade

- O MinhaTV não tem conta, cadastro, propaganda nem coleta de dados.
- O controle pelo celular funciona **só dentro da sua rede Wi-Fi** e é protegido por um **PIN** (que vai no QR code).
- A única coisa que sai da TV é o pedido do clima ao [Open-Meteo](https://open-meteo.com/), com as coordenadas da
  cidade escolhida.
- O código é aberto: qualquer pessoa pode conferir o que o app faz.
