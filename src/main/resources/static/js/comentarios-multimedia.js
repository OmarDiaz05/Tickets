/*
 * Chat de comentarios del ticket: selector de emojis, contador de caracteres que cuenta cada
 * emoji como uno, foto con la cámara (input con capture en celular, getUserMedia en computadora)
 * y compresión de imágenes a JPEG en el navegador antes de enviarlas.
 *
 * Expone window.comentarioMultimedia con:
 *   archivo()             -> File listo para enviar (ya comprimido si era foto) o null
 *   limpiar()             -> quita el archivo y su vista previa
 *   textoDentroDelLimite()-> true si el texto no excede el máximo
 *   longitud(texto)       -> caracteres contados por code point (igual que el servidor)
 */
(function () {
    'use strict';

    const MAX_CARACTERES = 2000;           // igual que ComentarioBusinessLayer.MAX_CARACTERES_COMENTARIO
    const MAX_BYTES = 5 * 1024 * 1024;     // igual que el límite del servidor
    const LADO_MAXIMO = 1600;
    const CALIDAD_JPEG = 0.8;
    const TIPOS_A_COMPRIMIR = ['image/jpeg', 'image/png', 'image/webp'];

    const EMOJIS = [
        ['😊', 'sonrisa'], ['😀', 'feliz'], ['😂', 'risa'], ['🙂', 'leve sonrisa'], ['😉', 'guiño'],
        ['😍', 'encantado'], ['🤔', 'pensando'], ['😅', 'alivio'], ['😢', 'triste'], ['😡', 'enojado'],
        ['😮', 'sorpresa'], ['😴', 'sueño'], ['👍', 'de acuerdo'], ['👎', 'en desacuerdo'], ['👏', 'aplausos'],
        ['🙏', 'gracias'], ['🙌', 'celebración'], ['💪', 'fuerza'], ['👌', 'perfecto'], ['✌️', 'paz'],
        ['🤝', 'acuerdo'], ['👀', 'revisando'], ['✅', 'listo'], ['❌', 'error'], ['⚠️', 'advertencia'],
        ['❗', 'importante'], ['❓', 'pregunta'], ['💡', 'idea'], ['🔧', 'herramienta'], ['🛠️', 'reparación'],
        ['🔌', 'conexión'], ['💻', 'laptop'], ['🖥️', 'computadora'], ['📶', 'señal'], ['📡', 'antena'],
        ['🌐', 'red'], ['🔒', 'seguro'], ['🔓', 'abierto'], ['📎', 'adjunto'], ['📷', 'foto'],
        ['📞', 'teléfono'], ['📧', 'correo'], ['⏳', 'en espera'], ['⏰', 'hora'], ['🚀', 'rápido'],
        ['🔥', 'urgente'], ['⭐', 'estrella'], ['🎉', 'resuelto'], ['💯', 'cien'], ['🟢', 'en línea'],
        ['🟡', 'intermitente'], ['🔴', 'caído']
    ];

    const form = document.getElementById('formComentarioChat');
    const texto = document.getElementById('textoComentario');
    if (!form || !texto) {
        return; // ticket cerrado: no hay formulario de comentarios
    }

    const inputArchivo = document.getElementById('archivoComentario');
    const inputCamaraMovil = document.getElementById('inputCamaraMovil');
    const contador = document.getElementById('contadorComentario');
    const caja = document.getElementById('vistaPreviaLocalChat');
    const imgPrevia = document.getElementById('imgPreviaLocalChat');
    const nombrePrevia = document.getElementById('nombrePreviaLocalChat');
    const btnQuitar = document.getElementById('btnLimpiarPreviaChat');
    const alerta = document.getElementById('alertaComentario');

    let archivoPendiente = null;
    let urlPrevia = null;

    // ---------- Utilidades ----------

    function longitud(valor) {
        return Array.from(valor || '').length;
    }

    function formatearBytes(bytes) {
        if (bytes < 1024) return bytes + ' B';
        const kb = bytes / 1024;
        if (kb < 1024) return kb.toFixed(1) + ' KB';
        return (kb / 1024).toFixed(2) + ' MB';
    }

    function mostrarError(mensaje) {
        if (!alerta) return;
        alerta.textContent = mensaje;
        alerta.classList.remove('d-none');
    }

    function ocultarError() {
        if (alerta) alerta.classList.add('d-none');
    }

    function esMovil() {
        return /Android|iPhone|iPad|iPod|Mobile/i.test(navigator.userAgent)
            || (navigator.maxTouchPoints > 1 && /Macintosh/.test(navigator.userAgent));
    }

    // ---------- Contador de caracteres ----------

    function actualizarContador() {
        const usados = longitud(texto.value.trim());
        if (contador) {
            contador.textContent = `${usados}/${MAX_CARACTERES}`;
            contador.classList.toggle('text-danger', usados > MAX_CARACTERES);
            contador.classList.toggle('fw-semibold', usados > MAX_CARACTERES);
        }
        texto.classList.toggle('is-invalid', usados > MAX_CARACTERES);
    }

    texto.addEventListener('input', actualizarContador);

    // ---------- Emojis ----------

    function insertarEnCursor(valor) {
        const inicio = texto.selectionStart ?? texto.value.length;
        const fin = texto.selectionEnd ?? texto.value.length;
        texto.setRangeText(valor, inicio, fin, 'end');
        texto.focus();
        texto.dispatchEvent(new Event('input', { bubbles: true }));
    }

    const rejilla = document.getElementById('rejillaEmojis');
    if (rejilla) {
        EMOJIS.forEach(([emoji, nombre]) => {
            const boton = document.createElement('button');
            boton.type = 'button';
            boton.className = 'btn btn-light btn-emoji';
            boton.textContent = emoji;
            boton.title = nombre;
            boton.setAttribute('aria-label', `Insertar emoji ${nombre}`);
            // mousedown evita que el textarea pierda la posición del cursor antes del clic
            boton.addEventListener('mousedown', e => e.preventDefault());
            boton.addEventListener('click', () => insertarEnCursor(emoji));
            rejilla.appendChild(boton);
        });
    }

    // ---------- Compresión y vista previa ----------

    async function cargarImagen(file) {
        if (window.createImageBitmap) {
            try {
                // Respeta la orientación EXIF de las fotos de celular
                return await createImageBitmap(file, { imageOrientation: 'from-image' });
            } catch (e) {
                // se intenta con un <img> como respaldo
            }
        }
        return new Promise((resolve, reject) => {
            const url = URL.createObjectURL(file);
            const img = new Image();
            img.onload = () => { URL.revokeObjectURL(url); resolve(img); };
            img.onerror = () => { URL.revokeObjectURL(url); reject(new Error('No se pudo leer la imagen.')); };
            img.src = url;
        });
    }

    function lienzoABlob(lienzo, calidad) {
        return new Promise(resolve => lienzo.toBlob(resolve, 'image/jpeg', calidad));
    }

    /** JPEG de máximo 1600 px de lado mayor y calidad 0.8 (baja la calidad si aún excede 5 MB). */
    async function comprimirAJpeg(fuente, nombreBase) {
        const imagen = fuente instanceof Blob ? await cargarImagen(fuente) : fuente;
        const ancho = imagen.width;
        const alto = imagen.height;
        const escala = Math.min(1, LADO_MAXIMO / Math.max(ancho, alto));

        const lienzo = document.createElement('canvas');
        lienzo.width = Math.max(1, Math.round(ancho * escala));
        lienzo.height = Math.max(1, Math.round(alto * escala));
        const ctx = lienzo.getContext('2d');
        ctx.fillStyle = '#ffffff'; // las transparencias de PNG quedan en blanco
        ctx.fillRect(0, 0, lienzo.width, lienzo.height);
        ctx.drawImage(imagen, 0, 0, lienzo.width, lienzo.height);
        if (imagen.close) imagen.close();

        let blob = null;
        for (const calidad of [CALIDAD_JPEG, 0.65, 0.5]) {
            blob = await lienzoABlob(lienzo, calidad);
            if (blob && blob.size <= MAX_BYTES) break;
        }
        if (!blob || blob.size > MAX_BYTES) {
            throw new Error('La foto no se pudo reducir por debajo de 5 MB. Intenta con otra imagen.');
        }
        return new File([blob], `${nombreBase}.jpg`, { type: 'image/jpeg', lastModified: Date.now() });
    }

    function nombreSinExtension(nombre) {
        const punto = nombre.lastIndexOf('.');
        return (punto > 0 ? nombre.substring(0, punto) : nombre) || 'foto';
    }

    function nombreFotoCamara() {
        const d = new Date();
        const dos = n => String(n).padStart(2, '0');
        return `foto-${d.getFullYear()}${dos(d.getMonth() + 1)}${dos(d.getDate())}-${dos(d.getHours())}${dos(d.getMinutes())}${dos(d.getSeconds())}`;
    }

    function mostrarVistaPrevia(file, nota) {
        if (urlPrevia) {
            URL.revokeObjectURL(urlPrevia);
            urlPrevia = null;
        }
        nombrePrevia.textContent = `${file.name} (${formatearBytes(file.size)})${nota ? ' · ' + nota : ''}`;
        if (file.type && file.type.startsWith('image/')) {
            urlPrevia = URL.createObjectURL(file);
            imgPrevia.src = urlPrevia;
            imgPrevia.classList.remove('d-none');
        } else {
            imgPrevia.src = '';
            imgPrevia.classList.add('d-none');
        }
        caja.classList.remove('d-none');
        caja.classList.add('d-flex');
    }

    function limpiar() {
        archivoPendiente = null;
        if (urlPrevia) {
            URL.revokeObjectURL(urlPrevia);
            urlPrevia = null;
        }
        if (inputArchivo) inputArchivo.value = '';
        if (inputCamaraMovil) inputCamaraMovil.value = '';
        if (imgPrevia) {
            imgPrevia.src = '';
            imgPrevia.classList.add('d-none');
        }
        if (caja) {
            caja.classList.add('d-none');
            caja.classList.remove('d-flex');
        }
    }

    /** Prepara el archivo elegido o fotografiado: las fotos se comprimen a JPEG antes de enviarse. */
    async function prepararArchivo(file, nombreBase) {
        ocultarError();
        if (!file) {
            limpiar();
            return;
        }
        if (TIPOS_A_COMPRIMIR.includes((file.type || '').toLowerCase())) {
            nombrePrevia.textContent = 'Comprimiendo foto...';
            caja.classList.remove('d-none');
            caja.classList.add('d-flex');
            try {
                const comprimido = await comprimirAJpeg(file, nombreBase || nombreSinExtension(file.name));
                archivoPendiente = comprimido;
                mostrarVistaPrevia(comprimido, `comprimida desde ${formatearBytes(file.size)}`);
            } catch (err) {
                limpiar();
                mostrarError(err.message || 'No se pudo procesar la foto.');
            }
            return;
        }
        if (file.size > MAX_BYTES) {
            limpiar();
            mostrarError('El archivo excede el tamaño máximo permitido de 5 MB.');
            return;
        }
        archivoPendiente = file; // PDF, texto o GIF: se envía tal cual
        mostrarVistaPrevia(file);
    }

    if (inputArchivo) {
        inputArchivo.addEventListener('change', () => prepararArchivo(inputArchivo.files[0]));
    }
    if (inputCamaraMovil) {
        inputCamaraMovil.addEventListener('change', () => prepararArchivo(inputCamaraMovil.files[0], nombreFotoCamara()));
    }
    if (btnQuitar) {
        btnQuitar.addEventListener('click', limpiar);
    }

    // ---------- Cámara ----------

    const modalEl = document.getElementById('modalCamara');
    const video = document.getElementById('videoCamara');
    const lienzoCaptura = document.getElementById('lienzoCaptura');
    const fotoCapturada = document.getElementById('fotoCapturada');
    const mensajeCamara = document.getElementById('mensajeCamara');
    const btnCapturar = document.getElementById('btnCapturarFoto');
    const btnRepetir = document.getElementById('btnRepetirFoto');
    const btnUsar = document.getElementById('btnUsarFoto');
    const btnElegirArchivo = document.getElementById('btnElegirArchivoCamara');
    let flujo = null;

    function apagarCamara() {
        if (flujo) {
            flujo.getTracks().forEach(pista => pista.stop());
            flujo = null;
        }
        if (video) video.srcObject = null;
    }

    function estadoCamara(estado, mensaje) {
        const enVivo = estado === 'vivo';
        const capturada = estado === 'capturada';
        video.classList.toggle('d-none', !enVivo);
        fotoCapturada.classList.toggle('d-none', !capturada);
        btnCapturar.classList.toggle('d-none', !enVivo);
        btnRepetir.classList.toggle('d-none', !capturada);
        btnUsar.classList.toggle('d-none', !capturada);
        btnElegirArchivo.classList.toggle('d-none', estado !== 'error');
        mensajeCamara.classList.toggle('d-none', !mensaje);
        mensajeCamara.textContent = mensaje || '';
    }

    function mensajeDeError(err) {
        if (!window.isSecureContext) {
            return 'La cámara solo está disponible en una conexión segura (HTTPS). Puedes elegir un archivo.';
        }
        switch (err && err.name) {
            case 'NotAllowedError':
            case 'SecurityError':
                return 'No se dio permiso para usar la cámara. Puedes permitirlo en el navegador o elegir un archivo.';
            case 'NotFoundError':
            case 'OverconstrainedError':
                return 'No se encontró una cámara en este equipo. Puedes elegir un archivo.';
            case 'NotReadableError':
                return 'La cámara está en uso por otra aplicación. Ciérrala o elige un archivo.';
            default:
                return 'No se pudo abrir la cámara. Puedes elegir un archivo.';
        }
    }

    async function encenderCamara() {
        estadoCamara('cargando', 'Abriendo la cámara...');
        if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
            estadoCamara('error', mensajeDeError(null));
            return;
        }
        try {
            flujo = await navigator.mediaDevices.getUserMedia({
                video: { facingMode: 'environment', width: { ideal: 1920 }, height: { ideal: 1080 } },
                audio: false
            });
            // Si el cuadro se cerró mientras se esperaba el permiso, se apaga de inmediato
            if (!modalEl.classList.contains('show')) {
                apagarCamara();
                return;
            }
            video.srcObject = flujo;
            await video.play();
            estadoCamara('vivo');
        } catch (err) {
            apagarCamara();
            estadoCamara('error', mensajeDeError(err));
        }
    }

    function capturar() {
        if (!video.videoWidth) return;
        lienzoCaptura.width = video.videoWidth;
        lienzoCaptura.height = video.videoHeight;
        lienzoCaptura.getContext('2d').drawImage(video, 0, 0);
        fotoCapturada.src = lienzoCaptura.toDataURL('image/jpeg', 0.9);
        estadoCamara('capturada');
    }

    async function usarFoto() {
        btnUsar.disabled = true;
        try {
            const archivo = await comprimirAJpeg(lienzoCaptura, nombreFotoCamara());
            ocultarError();
            archivoPendiente = archivo;
            mostrarVistaPrevia(archivo, 'tomada con la cámara');
            bootstrap.Modal.getOrCreateInstance(modalEl).hide();
        } catch (err) {
            estadoCamara('capturada', err.message || 'No se pudo procesar la foto.');
        } finally {
            btnUsar.disabled = false;
        }
    }

    const btnTomarFoto = document.getElementById('btnTomarFoto');
    if (btnTomarFoto) {
        btnTomarFoto.addEventListener('click', () => {
            if (esMovil() && inputCamaraMovil) {
                inputCamaraMovil.click(); // abre la cámara del celular directamente
            } else if (modalEl) {
                bootstrap.Modal.getOrCreateInstance(modalEl).show();
            }
        });
    }

    if (modalEl) {
        modalEl.addEventListener('shown.bs.modal', encenderCamara);
        modalEl.addEventListener('hidden.bs.modal', () => {
            apagarCamara();
            fotoCapturada.src = '';
        });
        btnCapturar.addEventListener('click', capturar);
        btnRepetir.addEventListener('click', () => {
            fotoCapturada.src = '';
            if (flujo) {
                estadoCamara('vivo');
            } else {
                encenderCamara();
            }
        });
        btnUsar.addEventListener('click', usarFoto);
        btnElegirArchivo.addEventListener('click', () => {
            bootstrap.Modal.getOrCreateInstance(modalEl).hide();
            if (inputArchivo) inputArchivo.click();
        });
    }
    // Al salir de la página nunca queda la cámara encendida
    window.addEventListener('pagehide', apagarCamara);

    actualizarContador();

    window.comentarioMultimedia = {
        archivo: () => archivoPendiente,
        limpiar: () => { limpiar(); actualizarContador(); },
        textoDentroDelLimite: () => longitud(texto.value.trim()) <= MAX_CARACTERES,
        longitud,
        MAX_CARACTERES
    };
})();
