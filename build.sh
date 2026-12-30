#!/usr/bin/env bash
set -euo pipefail

echo "========================================"
echo "  CamMod Pro — Build APK (Java puro)"
echo "========================================"

if [ -x "./gradlew" ]; then
    GRADLE_CMD="./gradlew"
elif command -v gradle >/dev/null 2>&1; then
    GRADLE_CMD="gradle"
else
    echo "[ERRO] Gradle nao encontrado. Instale Gradle 8.7+ ou gere o wrapper."
    exit 1
fi

if [ -z "${ANDROID_HOME:-}" ] && [ -z "${ANDROID_SDK_ROOT:-}" ]; then
    echo "[AVISO] ANDROID_HOME nao definido; tentando detectar SDK padrao..."
    if [ -d "$HOME/Android/Sdk" ]; then
        export ANDROID_HOME="$HOME/Android/Sdk"
    fi
fi

echo "[1/2] Compilando app-debug.apk..."
"$GRADLE_CMD" assembleDebug --no-daemon --stacktrace

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$APK_PATH" ]; then
    echo "[2/2] APK gerado com sucesso:"
    ls -lh "$APK_PATH"
    echo ""
    echo "Para instalar via ADB:"
    echo "  adb install -r $APK_PATH"
else
    echo "[ERRO] APK nao encontrado em $APK_PATH"
    exit 1
fi
