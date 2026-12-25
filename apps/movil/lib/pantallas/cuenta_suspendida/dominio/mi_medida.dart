import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../dominio/cliente.dart';
import '../../../dominio/errores.dart';
import '../../../proveedores/sesion.dart';

const rutaDeMiMedida = '/identidad/medidas-cuenta/mia';

/// En qué está la medida, dicho por lo que la persona puede hacer.
enum MomentoDeLaMedida {
  puedeResponder,
  puedeApelar,
  revisando,
  firme,

  /// Se levantó: la sesión todavía es la vieja y hay que renovarla.
  terminada,

  /// Un estado que esta versión no conoce.
  otro,
}

/// Lo que `identidad` cuenta de la medida sobre la cuenta propia (CU-134): causal, estado y plazos.
class MiMedida {
  const MiMedida({
    required this.id,
    required this.causal,
    required this.estado,
    this.descargoHasta,
    this.apelarHasta,
    this.vigenteHasta,
    this.yaRespondio = false,
  });
  final String id;
  final String causal;
  final String estado;
  final DateTime? descargoHasta;
  final DateTime? apelarHasta;
  final DateTime? vigenteHasta;
  final bool yaRespondio;

  /// `null` si no hay nada que contar. Una respuesta sin identificador o sin estado no se entiende, y
  /// vale lo mismo: la pantalla no distingue el porqué.
  static MiMedida? desde(Map<String, dynamic>? j) {
    if (j == null || j['hayMedida'] != true) return null;
    final id = j['expedienteId'];
    final estado = j['estado'];
    if (id is! String || id.isEmpty || estado is! String) return null;
    DateTime? fecha(String k) => switch (j[k]) {
      final String v => DateTime.tryParse(v)?.toUtc(),
      _ => null,
    };
    final causal = j['causal'];
    return MiMedida(
      id: id,
      causal: causal is String ? causal : '',
      estado: estado,
      descargoHasta: fecha('descargoHasta'),
      apelarHasta: fecha('apelarHasta'),
      vigenteHasta: fecha('vigenteHasta'),
      yaRespondio: j['descargoPresentado'] == true,
    );
  }

  MomentoDeLaMedida momento(DateTime ahora) => switch (estado) {
    'PROPUESTA' || 'CAUTELAR' || 'NOTIFICACION_PENDIENTE' || 'EN_DESCARGO' =>
      _vencio(descargoHasta, ahora)
          ? MomentoDeLaMedida.revisando
          : MomentoDeLaMedida.puedeResponder,
    'DECIDIDA' =>
      _vencio(apelarHasta, ahora)
          ? MomentoDeLaMedida.firme
          : MomentoDeLaMedida.puedeApelar,
    'EN_APELACION' => MomentoDeLaMedida.revisando,
    'FIRME' => MomentoDeLaMedida.firme,
    'DESESTIMADA' ||
    'REVOCADA' ||
    'CUMPLIDA' ||
    'PRESCRITO' => MomentoDeLaMedida.terminada,
    _ => MomentoDeLaMedida.otro,
  };

  /// La fecha que la persona tiene que saber ahora, si hay una.
  DateTime? limite(DateTime ahora) => switch (momento(ahora)) {
    MomentoDeLaMedida.puedeResponder => descargoHasta,
    MomentoDeLaMedida.puedeApelar => apelarHasta,
    _ => null,
  };

  static bool _vencio(DateTime? hasta, DateTime ahora) =>
      hasta != null && ahora.isAfter(hasta);
}

/// `null`: no hay expediente que mostrar. Puede ser que no exista o que el servidor no lo cuente, y la
/// app no intenta distinguirlo ni lo registra. Solo una caída es un error, para poder reintentar.
final miMedidaProvider = FutureProvider.autoDispose<MiMedida?>((ref) async {
  ref.watch(generacionDeSesionProvider);
  try {
    final r = await ref
        .watch(dioProvider)
        .get<Map<String, dynamic>>(rutaDeMiMedida);
    return MiMedida.desde(r.data);
  } catch (e) {
    final error = errorDeDominio(e);
    if (error case ErrorDeApi(estado: 403 || 404)) return null;
    throw error;
  }
});
