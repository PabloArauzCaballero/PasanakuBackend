import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/sesion.dart';
import 'puertos/almacen_seguro.dart';

/// Un pago o una transferencia que se mandó y todavía no se sabe cómo terminó.
class OperacionEnDuda {
  const OperacionEnDuda({
    required this.ruta,
    required this.cuerpo,
    required this.clave,
    required this.desde,
    this.mandada = true,
  });

  factory OperacionEnDuda.desdeTexto(String texto) {
    final j = jsonDecode(texto) as Map<String, dynamic>;
    return OperacionEnDuda(
      ruta: j['ruta'] as String,
      cuerpo: j['cuerpo'] as Map<String, dynamic>,
      clave: j['clave'] as String,
      desde: DateTime.parse(j['desde'] as String),
      mandada: j['mandada'] != false,
    );
  }

  final String ruta;

  /// Lo que se mandó, **sin** la evidencia. Sirve para reconocerla; nunca se vuelve a mandar.
  final Map<String, dynamic> cuerpo;
  final String clave;
  final DateTime desde;

  /// `false` mientras se escribe el código: se anota ANTES de mandar porque el almacén baja a
  /// disco en diferido, y cerrar la app de golpe en el instante del pago perdía la marca.
  final bool mandada;

  String get texto => jsonEncode({
    'ruta': ruta,
    'cuerpo': cuerpo,
    'clave': clave,
    'desde': desde.toUtc().toIso8601String(),
    'mandada': mandada,
  });

  ({String monto, String moneda})? get importe => switch (cuerpo['monto']) {
    {'monto': final String m, 'moneda': final String n} => (
      monto: m,
      moneda: n,
    ),
    _ => null,
  };
}

/// Guarda la operación en el almacén seguro del teléfono (cifrado) desde ANTES de mandarla hasta
/// que se sabe el resultado. Sin esto, cerrar la app con un pago en duda perdía la clave de
/// idempotencia y pagar de nuevo era OTRO pago. Hay una por persona.
class AlmacenDeOperacionEnDuda {
  const AlmacenDeOperacionEnDuda(this._almacen, this._usuario);
  final AlmacenSeguro _almacen;
  final Future<String?> Function() _usuario;

  Future<String?> _clave() async {
    final id = await _usuario();
    return id == null ? null : 'operacion_en_duda_$id';
  }

  /// Si no se puede leer se sigue como si no hubiera: un almacén roto no puede dejar a la persona
  /// sin pagar para siempre.
  Future<OperacionEnDuda?> leer() async {
    try {
      final clave = await _clave();
      final texto = clave == null ? null : await _almacen.leer(clave);
      return texto == null ? null : OperacionEnDuda.desdeTexto(texto);
    } catch (_) {
      return null;
    }
  }

  /// Si el almacén del teléfono falla no se frena la operación: se pierde solo esta red, y la
  /// clave de idempotencia en memoria sigue protegiendo el reintento.
  Future<void> guardar(OperacionEnDuda o) => _sinFrenar((clave) async {
    await _almacen.guardar(clave, o.texto);
  });

  Future<void> borrar() => _sinFrenar(_almacen.borrar);

  Future<void> _sinFrenar(Future<void> Function(String clave) hacer) async {
    try {
      final clave = await _clave();
      if (clave != null) await hacer(clave);
    } catch (_) {
      return;
    }
  }
}

/// Lo que comparten pagar y transferir: anotar la operación mientras se escribe el código y
/// borrarla si la persona desiste o se va. Lo ya mandado no se toca.
class AnotadorDeOperacion {
  AnotadorDeOperacion(this._almacen);
  final AlmacenDeOperacionEnDuda _almacen;
  String? _clave;

  Future<void> anotar(OperacionEnDuda o) {
    _clave = o.mandada ? null : o.clave;
    return _almacen.guardar(o);
  }

  /// Solo borra lo que anotó esta pantalla: nunca la duda de otra operación o de otra persona.
  Future<void> desistir() async {
    final clave = _clave;
    if (clave == null) return;
    _clave = null;
    final guardada = await _almacen.leer();
    if (guardada?.clave == clave && !guardada!.mandada) await _almacen.borrar();
  }

  Future<void> resuelta() => _almacen.borrar();
}

final almacenDeOperacionEnDudaProvider = Provider<AlmacenDeOperacionEnDuda>(
  (ref) => AlmacenDeOperacionEnDuda(
    ref.watch(almacenSeguroProvider),
    ref.watch(sesionProvider).usuarioId,
  ),
);
