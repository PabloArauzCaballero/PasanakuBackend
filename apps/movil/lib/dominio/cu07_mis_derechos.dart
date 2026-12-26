import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../proveedores/idempotencia.dart';
import 'cliente.dart';

/// CU-07 · lo que una persona puede pedir sobre sus datos personales.
enum DerechoSobreDatos {
  ver('ACCESO'),
  corregir('RECTIFICACION'),
  llevar('PORTABILIDAD'),
  oponerse('OPOSICION'),
  borrar('CANCELACION');

  const DerechoSobreDatos(this.codigo);
  final String codigo;

  static DerechoSobreDatos? desde(Object? codigo) =>
      values.where((d) => d.codigo == codigo).firstOrNull;
}

/// En qué está un pedido. Lo que el servidor agregue y esta versión no conozca se muestra como
/// en proceso: nunca como resuelto.
enum EstadoDelPedido {
  recibido,
  enProceso,
  atendido,
  parcial,
  rechazado;

  static EstadoDelPedido desde(Object? codigo) => switch (codigo) {
    'RECIBIDA' => recibido,
    'ATENDIDA' => atendido,
    'PARCIAL' => parcial,
    'RECHAZADA' => rechazado,
    _ => enProceso,
  };

  bool get abierto => this == recibido || this == enProceso;
}

class PedidoSobreMisDatos {
  const PedidoSobreMisDatos({
    required this.id,
    required this.derecho,
    required this.descripcion,
    required this.estado,
    required this.recibidoEn,
    required this.respondemosHasta,
    required this.borradoAprobado,
    this.respuesta,
  });

  factory PedidoSobreMisDatos.desdeJson(Map<String, dynamic> j) =>
      PedidoSobreMisDatos(
        id: j['solicitudId'] as String,
        derecho: DerechoSobreDatos.desde(j['tipo']),
        descripcion: j['descripcion'] as String,
        estado: EstadoDelPedido.desde(j['estado']),
        recibidoEn: DateTime.parse(j['recibidaEn'] as String),
        respondemosHasta: DateTime.parse(j['respondemosHasta'] as String),
        borradoAprobado: j['borradoAprobado'] == true,
        respuesta: j['respuesta'] as String?,
      );

  final String id;
  final DerechoSobreDatos? derecho;
  final String descripcion;
  final EstadoDelPedido estado;
  final DateTime recibidoEn;
  final DateTime respondemosHasta;

  /// Se aprobó borrar y todavía no consta que se haya hecho: no se dice «borrado».
  final bool borradoAprobado;
  final String? respuesta;
}

/// Algo que la ley obliga a guardar aunque la persona pida borrar, con su plazo y su norma.
class DatoQueSeConserva {
  const DatoQueSeConserva(this.que, this.anios, this.bases);

  factory DatoQueSeConserva.desdeJson(Map<String, dynamic> j) =>
      DatoQueSeConserva(j['que'] as String, j['anios'] as int, [
        for (final b in j['bases'] as List<dynamic>) b as String,
      ]);

  final String que;
  final int anios;
  final List<String> bases;
}

class MisDerechos {
  const MisDerechos({
    required this.diasHabiles,
    required this.pedidos,
    required this.seConserva,
  });

  factory MisDerechos.desdeJson(Map<String, dynamic> j) => MisDerechos(
    diasHabiles: j['diasHabilesDePlazo'] as int,
    pedidos: [
      for (final p in j['pedidos'] as List<dynamic>)
        PedidoSobreMisDatos.desdeJson(p as Map<String, dynamic>),
    ],
    seConserva: [
      for (final c in j['seConserva'] as List<dynamic>)
        DatoQueSeConserva.desdeJson(c as Map<String, dynamic>),
    ],
  );

  final int diasHabiles;
  final List<PedidoSobreMisDatos> pedidos;
  final List<DatoQueSeConserva> seConserva;

  /// Un pedido abierto por derecho: el segundo lo rechaza el servidor (AP-CU07-04).
  bool tieneAbierto(DerechoSobreDatos d) =>
      pedidos.any((p) => p.derecho == d && p.estado.abierto);
}

/// Mis pedidos y lo que se conserva (`listarMisDerechos`).
final misDerechosProvider = FutureProvider.autoDispose<MisDerechos>((
  ref,
) async {
  try {
    final r = await ref
        .watch(dioProvider)
        .get<Map<String, dynamic>>('/auditoria/mis-derechos');
    return MisDerechos.desdeJson(r.data!);
  } catch (e) {
    throw errorDeDominio(e);
  }
});

/// Pide un derecho (`pedirMiDerecho`). Quién pide sale de la sesión. Reintentar lo mismo reusa la
/// clave: no se abren dos pedidos.
final pedirDerechoProvider = Provider(PedirDerecho.new);

class PedirDerecho {
  const PedirDerecho(this._ref);
  final Ref _ref;
  static const _formulario = 'pedir-derecho';

  Future<void> call(DerechoSobreDatos derecho, String descripcion) async {
    final idem = _ref.read(idempotenciaProvider.notifier);
    final texto = descripcion.trim();
    final clave = idem.claveDe(
      _formulario,
      contenido: '${derecho.codigo}|$texto',
    );
    try {
      await _ref
          .read(dioProvider)
          .post<Map<String, dynamic>>(
            '/auditoria/mis-derechos',
            data: {'tipo': derecho.codigo, 'descripcion': texto},
            options: Options(headers: {'Idempotency-Key': clave}),
          );
      idem.cerrar(_formulario);
      _ref.invalidate(misDerechosProvider);
    } catch (e) {
      idem.trasElFallo(_formulario, e);
      throw errorDeDominio(e);
    }
  }
}
