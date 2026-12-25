/// En qué está el caso. Lo deduce el servidor (`Firmeza`) de los plazos y las respuestas; la app no
/// lo calcula. [desconocida]: un valor que esta versión no conoce.
enum SituacionDelCaso {
  puedeResponder('EN_PLAZO_DE_DESCARGO'),
  revisando('DESCARGO_SIN_RESOLVER'),
  puedeApelar('EN_PLAZO_DE_APELACION'),
  apelando('EN_APELACION'),
  cerrado('TERMINADO'),
  firme('FIRME'),
  desconocida('');

  const SituacionDelCaso(this.codigo);
  final String codigo;

  static SituacionDelCaso desde(Object? v) =>
      values.where((s) => s.codigo == v && v != '').firstOrNull ?? desconocida;

  bool get esperaALaPersona => this == puedeResponder || this == puedeApelar;
}

/// Lo que la persona escribió y lo que le contestaron. Sirve para el descargo y para la apelación.
class EscritoDelCaso {
  const EscritoDelCaso({
    required this.argumento,
    required this.enviadoEn,
    this.evidencias = '[]',
    this.aceptado,
    this.respuesta,
    this.respondidoEn,
    this.responderAntesDe,
  });

  final String argumento;
  final DateTime enviadoEn;

  /// El arreglo JSON que se mandó con el descargo; la apelación no lleva.
  final String evidencias;

  /// `null` mientras no hay respuesta.
  final bool? aceptado;
  final String? respuesta;
  final DateTime? respondidoEn;
  final DateTime? responderAntesDe;
}

/// Un caso abierto a quien tiene la sesión (`MiExpediente` de garantia 5.1, `GET /incumplimientos/mios`).
class MiExpediente {
  const MiExpediente({
    required this.id,
    required this.codigo,
    required this.tipo,
    required this.monto,
    required this.moneda,
    required this.situacion,
    this.descargoHasta,
    this.obligacionId,
    this.apelarHasta,
    this.motivos = const [],
    this.descargo,
    this.apelacion,
  });

  factory MiExpediente.desde(Map<String, dynamic> j) {
    final monto = j['montoInvolucrado'] as Map<String, dynamic>;
    return MiExpediente(
      id: j['expedienteId'] as String,
      codigo: j['codigoExpediente'] as String,
      tipo: j['tipo'] as String,
      monto: monto['monto'] as String,
      moneda: monto['moneda'] as String,
      situacion: SituacionDelCaso.desde(j['situacion']),
      descargoHasta: _fecha(j['descargoHasta']),
      obligacionId: j['obligacionId'] as String?,
      apelarHasta: _fecha(j['apelarHasta']),
      motivos: [
        for (final e in j['evidencias'] as List<dynamic>? ?? const [])
          (e as Map<String, dynamic>)['descripcion'] as String,
      ],
      descargo: _escrito(j['descargo'], 'presentadoEn', 'resueltoEn'),
      apelacion: _escrito(j['apelacion'], 'presentadaEn', 'resueltaEn'),
    );
  }

  final String id;

  /// El número con que soporte lo encuentra.
  final String codigo;
  final String tipo;
  final String monto;
  final String moneda;
  final SituacionDelCaso situacion;

  /// `null` mientras el plazo no empezó: corre desde que el aviso a la persona quedó guardado.
  final DateTime? descargoHasta;
  final String? obligacionId;
  final DateTime? apelarHasta;

  /// En qué se basa el caso, como lo registró el servidor.
  final List<String> motivos;
  final EscritoDelCaso? descargo;
  final EscritoDelCaso? apelacion;

  /// Hasta cuándo puede hacer lo que ahora le toca; `null` si no le toca nada o si el plazo todavía no
  /// empezó ([SituacionDelCaso.esperaALaPersona] los distingue).
  DateTime? get limite => switch (situacion) {
    SituacionDelCaso.puedeResponder => descargoHasta,
    SituacionDelCaso.puedeApelar => apelarHasta,
    _ => null,
  };
}

DateTime? _fecha(Object? v) => v is String ? DateTime.tryParse(v) : null;

EscritoDelCaso? _escrito(Object? v, String enviado, String respondido) {
  if (v is! Map<String, dynamic>) return null;
  return EscritoDelCaso(
    argumento: v['argumento'] as String,
    enviadoEn: DateTime.parse(v[enviado] as String),
    evidencias: v['evidenciasJson'] as String? ?? '[]',
    aceptado: switch (v['estado']) {
      'ACEPTADO' || 'ACEPTADA' => true,
      'RECHAZADO' || 'RECHAZADA' => false,
      _ => null,
    },
    respuesta: v['resolucion'] as String?,
    respondidoEn: _fecha(v[respondido]),
    responderAntesDe: v['estado'] == 'DESISTIDA'
        ? null
        : _fecha(v['resolverAntesDe']),
  );
}
