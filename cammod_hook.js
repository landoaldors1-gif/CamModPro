/**
 * CamMod Pro — Frida Camera Hook (cammod_hook.js)
 * Uso: frida -U -f <pacote.alvo> -l cammod_hook.js
 *
 * Sincroniza automaticamente com /sdcard/Android/data/com.cammod.pro/files/cam_config.json
 * gerado em tempo real pelo painel flutuante do CamMod Pro.
 */
'use strict';

const CONFIG_PATH = '/sdcard/Android/data/com.cammod.pro/files/cam_config.json';

const camState = {
    enabled: true,
    fov: 60,       // 10 .. 120
    pitch: 0,      // -90 .. +90
    yaw: 0,        // 0 .. 360
    roll: 0,       // 0 .. 360
    distance: 10   // 2 .. 50
};

function syncFromConfigFile() {
    try {
        const File = Java.use('java.io.File');
        const f = File.$new(CONFIG_PATH);
        if (!f.exists()) return;

        const Scanner = Java.use('java.util.Scanner');
        const sc = Scanner.$new(f, 'UTF-8').useDelimiter('\\A');
        if (sc.hasNext()) {
            const raw = sc.next();
            const parsed = JSON.parse(raw);
            Object.assign(camState, parsed);
        }
        sc.close();
    } catch (_) {
        // Ignora caso o app alvo nao tenha acesso ao diretorio externo ou arquivo ainda nao exista
    }
}

rpc.exports = {
    getcam: function () {
        return camState;
    },
    setcam: function (params) {
        Object.assign(camState, params);
        return camState;
    },
    resetcam: function () {
        Object.assign(camState, { enabled: true, fov: 60, pitch: 0, yaw: 0, roll: 0, distance: 10 });
        return camState;
    }
};

Java.perform(function () {
    console.log('[CamMod] Hook inicializado. Lendo estado de: ' + CONFIG_PATH);

    // Atualiza configuracao a cada 250ms
    setInterval(syncFromConfigFile, 250);

    // 1) Hook opcional em Android Matrix (android.opengl.Matrix.perspectiveM / setLookAtM)
    try {
        const Matrix = Java.use('android.opengl.Matrix');
        Matrix.perspectiveM.implementation = function (m, offset, fovy, aspect, zNear, zFar) {
            if (camState.enabled) {
                fovy = camState.fov;
            }
            return this.perspectiveM(m, offset, fovy, aspect, zNear, zFar);
        };
        console.log('[CamMod] android.opengl.Matrix.perspectiveM hookado!');
    } catch (e) {
        console.log('[CamMod] Matrix.perspectiveM indisponivel: ' + e);
    }

    // 2) Hook de zoom para Camera1 legacy (se aplicavel)
    try {
        const CameraParams = Java.use('android.hardware.Camera$Parameters');
        CameraParams.setZoom.implementation = function (value) {
            if (camState.enabled && this.isZoomSupported()) {
                const maxZ = this.getMaxZoom();
                const mapped = Math.round(((120 - camState.fov) / 110.0) * maxZ);
                value = Math.max(0, Math.min(maxZ, mapped));
            }
            return this.setZoom(value);
        };
    } catch (_) {}
});

// 3) Hook nativo OpenGL / Unity (exemplo para libunity.so / libUE4.so)
setImmediate(function () {
    const unityMod = Process.findModuleByName('libunity.so');
    if (unityMod) {
        console.log('[CamMod] libunity.so detectada em ' + unityMod.base);
        // Adicione aqui o offset especifico do metodo Camera::SetFieldOfView do seu jogo alvo
    }
});
