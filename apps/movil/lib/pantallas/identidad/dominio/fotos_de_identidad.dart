import 'dart:async';
import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/puertos/almacen_seguro.dart';
import '../../../proveedores/sesion.dart';
import 'capturas_del_expediente.dart';

const _clave = 'identidad.fotos-en-el-telefono';

/// Las fotos del carnet y las selfies que están en el teléfono (REV-B, R-B-10).
///
/// Son datos de identidad (regla 90.2): se borran en **todo** cierre de sesión
/// (voluntario, tope de 8 h, revocación) y, al arrancar, las que hayan quedado
/// sueltas porque la app se mató con fotos sacadas. Para encontrarlas después de
/// un cierre en frío, las rutas se anotan en el almacén seguro: nunca el contenido.
class FotosDeIdentidad {
  FotosDeIdentidad(this._almacen, [this._borrarArchivo = eliminarRutaLocal]);

  final AlmacenSeguro _almacen;
  final Future<void> Function(String ruta) _borrarArchivo;
  final _anotadas = <String>{};
  Future<void> _cola = Future<void>.value();

  /// Anota las rutas nuevas. Lo que ya estaba anotado no se vuelve a escribir.
  Future<void> anotar(Iterable<String> rutas) {
    final nuevas = rutas
        .where((r) => r.isNotEmpty && _anotadas.add(r))
        .toList();
    if (nuevas.isEmpty) return _cola;
    return _encolar(() => _almacen.guardar(_clave, jsonEncode([..._anotadas])));
  }

  /// Borra cada foto anotada (también las de una ejecución anterior) y el registro.
  Future<void> borrarTodas() => _encolar(() async {
    final rutas = {..._anotadas, ...await _leerPersistidas()};
    _anotadas.clear();
    for (final ruta in rutas) {
      await _borrarArchivo(ruta);
    }
    await _almacen.borrar(_clave);
  });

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

final fotosDeIdentidadProvider = Provider<FotosDeIdentidad>(
  (ref) => FotosDeIdentidad(ref.watch(almacenSeguroProvider)),
);
