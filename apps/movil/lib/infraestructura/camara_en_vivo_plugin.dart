import 'dart:io';

import 'package:camera/camera.dart';
import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter/widgets.dart';
import 'package:permission_handler/permission_handler.dart';

import '../dominio/puertos/camara_en_vivo.dart';
import 'lector_de_rostro_mlkit.dart';
import 'lector_de_rostro_vision.dart';
import 'visor_sin_aumento.dart';

/// El formato del VIDEO (la foto sale en JPEG igual): el detector de rostro lee
/// NV21 en Android y BGRA en iOS; sin detector, JPEG. En la web no hay detector
/// (`escucharRostros` devuelve `false`) y `Platform` no existe: JPEG (EJEC-3x).
ImageFormatGroup formatoDelVideo({required bool conDeteccion}) =>
    kIsWeb || !conDeteccion
    ? ImageFormatGroup.jpeg
    : Platform.isIOS
    ? ImageFormatGroup.bgra8888
    : ImageFormatGroup.nv21;

/// El adaptador real sobre el plugin `camera`. Un `CamaraEnVivoPlugin` es de un solo
/// uso: se crea al entrar a la pantalla de cámara y se tira al salir — no se
/// reutiliza entre caras, porque cada una puede pedir un sensor distinto.
class CamaraEnVivoPlugin implements CamaraEnVivo {
  CameraController? _controlador;
  CameraDescription? _descripcion;
  // ML Kit en Android, Vision en iOS (`terceros/README.md`).
  ({
    Future<LecturaDeRostro?> Function(CameraImage) leer,
    Future<void> Function() cerrar,
  })?
  _lector;

  @override
  Future<EstadoDePermiso> pedirPermiso() async {
    final estado = await Permission.camera.request();
    if (estado.isGranted) return EstadoDePermiso.concedido;
    if (estado.isPermanentlyDenied) return EstadoDePermiso.denegadoParaSiempre;
    return EstadoDePermiso.denegado;
  }

  @override
  Future<void> iniciar({
    required bool frontal,
    bool conDeteccion = false,
  }) async {
    final camaras = await availableCameras();
    if (camaras.isEmpty) {
      throw StateError('Este dispositivo no tiene cámara disponible.');
    }
    final direccion = frontal
        ? CameraLensDirection.front
        : CameraLensDirection.back;
    final elegida = camaras.firstWhere(
      (c) => c.lensDirection == direccion,
      orElse: () => camaras.first,
    );
    // `veryHigh` (~1080p) y no `high` (~720p): con 720p la foto sale de 1280×720 y
    // el chequeo de calidad, que pide 1400 px de lado largo como Atlas, la
    // rechazaba siempre por «muy pequeña».
    final controlador = CameraController(
      elegida,
      ResolutionPreset.veryHigh,
      enableAudio: false,
      imageFormatGroup: formatoDelVideo(conDeteccion: conDeteccion),
    );
    await controlador.initialize();
    _controlador = controlador;
    _descripcion = elegida;
  }

  @override
  Widget vista() {
    final controlador = _controlador;
    if (controlador == null || !controlador.value.isInitialized) {
      throw StateError('La cámara todavía no se inició.');
    }
    // H5: con su proporción y contenido, nunca estirado a la de la pantalla.
    // R-B-06: y según la orientación aplicada (la app admite apaisado en iOS).
    return VisorDelSensor(
      tamano: controlador.value.previewSize,
      child: CameraPreview(controlador),
    );
  }

  @override
  Future<String> tomarFoto() async {
    final controlador = _controlador;
    if (controlador == null) {
      throw StateError('La cámara todavía no se inició.');
    }
    if (controlador.value.isStreamingImages) {
      await controlador.stopImageStream();
    }
    final archivo = await controlador.takePicture();
    return archivo.path;
  }

  @override
  Future<bool> escucharRostros(void Function(LecturaDeRostro?) alLeer) async {
    final controlador = _controlador;
    final descripcion = _descripcion;
    if (kIsWeb || controlador == null || descripcion == null) return false;
    final lector = _lector ??= _crearLector(descripcion, controlador);
    var ocupado = false;
    var ultimoProcesamiento = DateTime.fromMillisecondsSinceEpoch(0);
    const intervaloMinimo = Duration(milliseconds: 180);
    try {
      await controlador.startImageStream((cuadro) async {
        final ahora = DateTime.now();
        // Un cuadro a la vez y con limitación de tasa (~5 FPS): los cuadros que
        // llegan mientras ML Kit procesa o antes del intervalo mínimo se descartan
        // para evitar que el SoC (CPU/NPU) corra al 100% y sobrecaliente el teléfono.
        if (ocupado ||
            ahora.difference(ultimoProcesamiento) < intervaloMinimo) {
          return;
        }
        ocupado = true;
        ultimoProcesamiento = ahora;
        try {
          alLeer(await lector.leer(cuadro));
        } on Object {
          // Un cuadro que no se pudo leer no frena la prueba: viene otro enseguida,
          // y si no anda nunca la pantalla ofrece tomar la foto manualmente.
        } finally {
          ocupado = false;
        }
      });
      return true;
    } on Object {
      return false;
    }
  }

  @override
  Future<void> dejarDeEscuchar() async {
    final controlador = _controlador;
    if (controlador != null && controlador.value.isStreamingImages) {
      await controlador.stopImageStream();
    }
  }

  @override
  Future<void> liberar() async {
    await dejarDeEscuchar();
    final controlador = _controlador;
    _controlador = null;
    await _lector?.cerrar();
    _lector = null;
    await controlador?.dispose();
  }

  static ({
    Future<LecturaDeRostro?> Function(CameraImage) leer,
    Future<void> Function() cerrar,
  })
  _crearLector(CameraDescription descripcion, CameraController controlador) {
    if (Platform.isIOS) {
      final vision = LectorDeRostroVision(descripcion);
      return (leer: vision.leer, cerrar: vision.cerrar);
    }
    final mlKit = LectorDeRostroMlKit(descripcion, controlador);
    return (leer: mlKit.leer, cerrar: mlKit.cerrar);
  }
}
