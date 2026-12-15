# Launcher Identidade Off Road

Tela inicial própria para a central multimídia da ASX (Android 14), no estilo 7: relógio, player do Spotify,
dock (Spotify, Waze, Maps, Bluetooth, apps fixados, Todos os apps) e barra de volume fixa.

## Ao ligar a central
1. Toca a abertura (`res/raw/abertura.mp4`) em tela cheia, sem som. Tocar na tela pula.
2. Liga o Wi-Fi durante a abertura.
3. Mostra a tela inicial e, com internet (espera até 20 s), dá play no Spotify.

Também vale quando a central "acorda" depois de mais de 2 minutos com a tela apagada.

## Compilar
- GitHub: cada push roda `.github/workflows/build.yml`; o APK sai em Actions › artefato `LauncherIdentidadeOffRoad`.
- Android Studio: abrir a pasta e usar Build › Build APK(s).

## Instalar na central
1. Copiar o APK para um pendrive e abrir pelo gerenciador de arquivos da central (ou `adb install`).
2. Apertar o botão Home e escolher "Identidade Off Road" › Sempre.
3. Tocar no card do player e liberar "Identidade Off Road" no acesso às notificações (para mostrar a música).

`targetSdk` 28 de propósito: é o que permite a um app comum ligar o Wi-Fi sozinho.
