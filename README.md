# 🎥 CamMod Pro

Projeto Android em **Java puro**, **zero dependências externas** (sem AndroidX, Material ou Gson), com botão flutuante arrastável e painel de controle de câmera em tempo real.

## Stack Técnica
- **Pacote / Namespace:** `com.cammod.pro`
- **SDK:** `compileSdk 34`, `minSdk 26`, `targetSdk 34`
- **Interface:** 100% programática em Java (sem XML de layout, sem imagens locais)
- **Componentes:** `MainActivity` + `FloatingService` (`foregroundServiceType="specialUse"`)
- **Overlay:** `TYPE_APPLICATION_OVERLAY` (API 26+) e `TYPE_PHONE` abaixo

## Funcionalidades
- **Botão Flutuante 🎥 (56dp):** circular, arrastável por toda a tela; toque simples abre/fecha o painel.
- **Notificação Persistente:** mantém o serviço estável com botão rápido para encerrar.
- **5 Sliders com valor em tempo real:**
  - **ZOOM / FOV:** `10` – `120`
  - **INCLINAÇÃO / Pitch:** `-90` – `+90`
  - **GIRO / Yaw:** `0` – `360`
  - **ROTAÇÃO / Roll:** `0` – `360`
  - **DISTÂNCIA:** `2` – `50`
- **Hook Frida:** `app/src/main/assets/cammod_hook.js` lê automaticamente `cam_config.json`.

## Como gerar o APK pelo GitHub Actions (direto do celular)
1. Extraia `CamModPro_v1.zip` e envie os 11 arquivos para um repositório no GitHub.
2. Abra a aba **Actions** do repositório.
3. Execute o workflow **Build CamMod Pro APK** (ou ele rodará automaticamente no push).
4. Ao finalizar, baixe o artefato **CamModPro-debug-apk** contendo `app-debug.apk`.

## Compilação local
```bash
chmod +x build.sh
./build.sh
```
