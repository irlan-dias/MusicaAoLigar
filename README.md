# Bot Spotify

App Android para a central multimídia do carro. Ao tocar no ícone **Bot Spotify**:

1. Liga o Wi-Fi.
2. Espera 10 segundos.
3. Abre o Spotify e dá play.
4. Mostra uma barra no rodapé com ⏮ ▶ ⏸ ⏭ 🔉 🔇 🔊 e ✕ (fecha a barra).

Na primeira vez, o app pede a permissão **Sobrepor a outros apps**.

O APK é gerado automaticamente pelo GitHub Actions e fica na página **Releases**.

## Volume pela barra (Plano B)
A central não deixa apps mudarem o volume. Por isso, os botões 🔉 🔇 🔊 usam o serviço de
**Acessibilidade** para abrir a barra lateral da central (arraste da borda direita) e tocar no
botão de volume dela. Configure uma vez pelo ícone **Bot Spotify - Ajustes**:
1. Permitir "Sobrepor a outros apps".
2. Ativar "Bot Spotify" em Acessibilidade.
3. Calibrar os botões de volume da barra lateral.
