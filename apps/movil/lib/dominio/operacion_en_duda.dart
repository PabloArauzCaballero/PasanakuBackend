import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/sesion.dart';
import 'puertos/almacen_seguro.dart';

/// Un pago, una transferencia o un retiro que se mandó y todavía no se sabe cómo terminó.
class OperacionEnDuda {
  const OperacionEnDuda({
    required this.ruta,
    required this.cuerpo,
    required this.clave,
    required this.desde,
    this.mandada = true,
    this.formularioId,
    this.contenido = '',
  });

  factory OperacionEnDuda.desdeTexto(String texto) {
    final j = jsonDecode(texto) as Map<String, dynamic>;
    return OperacionEnDuda(
      ruta: j['ruta'] as String,
      cuerpo: j['cuerpo'] as Map<String, dynamic>,
      clave: j['clave'] as String,
      desde: DateTime.parse(j['desde'] as String),
      mandada: j['mandada'] != false,
      formularioId: j['formularioId'] as String?,
      contenido: j['contenido'] as String? ?? '',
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

  /// De qué formulario y con qué contenido es la [clave]: volver a hacer lo mismo la retoma.
  /// `null` en lo que guardó una versión anterior de la app.
  final String? formularioId;
  final String contenido;

  /// La misma, con el momento desde el que se espera que la repitan.
  OperacionEnDuda apartadaEn(DateTime ahora) => OperacionEnDuda(
    ruta: ruta,
    cuerpo: cuerpo,
    clave: clave,
    desde: ahora,
    mandada: mandada,
    formularioId: formularioId,
    contenido: contenido,
  );

  String get texto => jsonEncode({
    'ruta': ruta,
    'cuerpo': cuerpo,
    'clave': clave,
    'desde': desde.toUtc().toIso8601String(),
    'mandada': mandada,
    'formularioId': ?formularioId,
    'contenido': contenido,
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

  /// Lo que dura apartada una operación para repetirla con su misma clave.
  static const vigenciaParaRepetir = Duration(hours: 24);

  static const _enDuda = 'operacion_en_duda_';
  static const _porRepetir = 'operacion_por_repetir_';

  Future<String?> _clave(String cual) async {
    final id = await _usuario();
    return id == null ? null : '$cual$id';
  }

  /// Si no se puede leer se sigue como si no hubiera: un almacén roto no puede dejar a la persona
  /// sin pagar para siempre.
  Future<OperacionEnDuda?> leer() => _leer(_enDuda);

  /// La que se dio por no hecha y la persona todavía puede repetir (condición 284). Se guarda
  /// aparte para que cerrar la app otra vez, antes de repetirla, no le cambie la clave.
  Future<OperacionEnDuda?> porRepetir(DateTime ahora) async {
    final o = await _leer(_porRepetir);
    if (o == null) return null;
    if (ahora.difference(o.desde) < vigenciaParaRepetir) return o;
    await _sinFrenar(_porRepetir, _almacen.borrar);
    return null;
  }

  Future<OperacionEnDuda?> _leer(String cual) async {
    try {
      final clave = await _clave(cual);
      final texto = clave == null ? null : await _almacen.leer(clave);
      return texto == null ? null : OperacionEnDuda.desdeTexto(texto);
    } catch (_) {
      return null;
    }
  }

  /// Si el almacén del teléfono falla no se frena la operación: se pierde solo esta red, y la
  /// clave de idempotencia en memoria sigue protegiendo el reintento.
  Future<void> guardar(OperacionEnDuda o) =>
      _sinFrenar(_enDuda, (clave) => _almacen.guardar(clave, o.texto));

  Future<void> borrar() => _sinFrenar(_enDuda, _almacen.borrar);

  /// Deja de estar en duda y queda para repetir. Primero se guarda y después se borra: un corte en
  /// el medio no la pierde.
  Future<void> apartar(OperacionEnDuda o, DateTime ahora) async {
    // Mientras se averiguaba pudo entrar otra persona: no se le anota lo que no es suyo.
    if ((await leer())?.clave != o.clave) return;
    await _sinFrenar(
      _porRepetir,
      (clave) => _almacen.guardar(clave, o.apartadaEn(ahora).texto),
    );
    await borrar();
  }

  /// Se sabe cómo terminó: la próxima igual es otra operación.
  ///
  /// La respuesta puede llegar cuando lo guardado ya es otra operación, o entró otra persona al
  /// mismo teléfono: solo se borra la que terminó.
  Future<void> terminar(String claveDeLaOperacion) async {
    for (final cual in const [_enDuda, _porRepetir]) {
      if ((await _leer(cual))?.clave == claveDeLaOperacion) {
        await _sinFrenar(cual, _almacen.borrar);
      }
    }
  }

  Future<void> _sinFrenar(
    String cual,
    Future<void> Function(String clave) hacer,
  ) async {
    try {
      final clave = await _clave(cual);
      if (clave != null) await hacer(clave);
    } catch (_) {
      return;
    }
  }
}

/// Lo que comparten pagar, transferir y retirar: anotar la operación mientras se escribe el código y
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

  /// Terminó: ni en duda ni para repetir.
  Future<void> resuelta(OperacionEnDuda o) => _almacen.terminar(o.clave);
}

final almacenDeOperacionEnDudaProvider = Provider<AlmacenDeOperacionEnDuda>(
  (ref) => AlmacenDeOperacionEnDuda(
    ref.watch(almacenSeguroProvider),
    ref.watch(sesionProvider).usuarioId,
  ),
);
