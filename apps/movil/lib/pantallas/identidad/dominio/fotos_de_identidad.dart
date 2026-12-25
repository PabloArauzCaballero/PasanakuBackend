import 'dart:async';
import 'dart:convert';
import 'dart:io' show File;

import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/puertos/almacen_seguro.dart';
import '../../../proveedores/sesion.dart';
import 'capturas_del_expediente.dart';

const _clave = 'identidad.fotos-en-el-telefono';

/// Las fotos del carnet y las selfies que están en el teléfono (REV-B, R-B-10).
///
/// Son datos de identidad (regla 90.2): se borran **en el mismo cierre de sesión**,
/// sea cual sea el motivo (voluntario, tope de 8 h, revocación; R-B-14), y al
/// arrancar las que hayan quedado sueltas porque la app se mató con fotos sacadas.
/// Para encontrarlas después de un cierre en frío, las rutas se anotan en el almacén
/// seguro: nunca el contenido. Una foto que no se pudo borrar sigue anotada y se
/// reintenta en el próximo cierre o arranque (R-B-16).
class FotosDeIdentidad {
  FotosDeIdentidad(this._almacen, [this._borrarArchivo = _borrarYConfirmar]);

  final AlmacenSeguro _almacen;

  /// `true` si el archivo ya no está.
  final Future<bool> Function(String ruta) _borrarArchivo;
  final _anotadas = <String>{};
  Future<void> _cola = Future<void>.value();

  /// Anota las rutas nuevas. Lo que ya estaba anotado no se vuelve a escribir.
  Future<void> anotar(Iterable<String> rutas) {
    final nuevas = rutas
        .where((r) => r.isNotEmpty && _anotadas.add(r))
        .toList();
    if (nuevas.isEmpty) return _cola;
    return _encolar(_guardarRegistro);
  }

  /// Borra cada foto anotada (también las de una ejecución anterior). Las que no se
  /// pudieron borrar quedan en el registro para el próximo intento.
  Future<void> borrarTodas() => _encolar(() async {
    final rutas = {..._anotadas, ...await _leerPersistidas()};
    _anotadas.clear();
    for (final ruta in rutas) {
      if (!await _borrarArchivo(ruta)) _anotadas.add(ruta);
    }
    await _guardarRegistro();
  });

  Future<void> _guardarRegistro() => _anotadas.isEmpty
      ? _almacen.borrar(_clave)
      : _almacen.guardar(_clave, jsonEncode([..._anotadas]));

  Future<List<String>> _leerPersistidas() async {
    try {
      final crudo = await _almacen.leer(_clave);
      if (crudo == null) return const [];
      return (jsonDecode(crudo) as List<Object?>).whereType<String>().toList();
    } on Object {
      return const []; // almacén ilegible o dato corrupto: no hay qué borrar
    }
  }

  Future<void> _encolar(Future<void> Function() paso) {
    final siguiente = _cola.then((_) => paso()).catchError((Object _) {});
    _cola = siguiente;
    return siguiente;
  }
}

Future<bool> _borrarYConfirmar(String ruta) async {
  await eliminarRutaLocal(ruta);
  // En la web la captura es una URL `blob:`, sin archivo que confirmar.
  if (kIsWeb) return true;
  try {
    return !await File(ruta).exists();
  } on Object {
    return false;
  }
}

/// Además de construir el registro, escucha la sesión: al pasar de activa a sin
/// sesión borra las fotos en ese momento, no cuando algo vuelva a leer el alta
/// (R-B-14). Lo crea el arranque de la app (`app.dart`), así que siempre escucha.
final fotosDeIdentidadProvider = Provider<FotosDeIdentidad>((ref) {
  final fotos = FotosDeIdentidad(ref.watch(almacenSeguroProvider));
  final sesion = ref.watch(sesionProvider);
  var habiaSesion = sesion.activa;
  void alCambiarSesion() {
    if (habiaSesion && !sesion.activa) unawaited(fotos.borrarTodas());
    habiaSesion = sesion.activa;
  }

  sesion.addListener(alCambiarSesion);
  ref.onDispose(() => sesion.removeListener(alCambiarSesion));
  return fotos;
});
