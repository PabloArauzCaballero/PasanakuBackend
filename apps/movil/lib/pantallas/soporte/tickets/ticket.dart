import 'dart:convert' show jsonEncode;

import 'reclamo_de_entrega.dart';

/// CU-160 · El modelo de soporte como lo publica `conversaciones.yaml` 0.2.0.
/// Un valor que esta versión no conoce cae en un «otro» legible: una categoría o un
/// estado nuevo en el servidor no puede dejar a nadie sin ver su ticket.
typedef Json = Map<String, Object?>;

enum CategoriaDeTicket {
  acceso('ACCESO', 'No puedo entrar'),
  seguridad('SEGURIDAD', 'Seguridad de mi cuenta'),
  pagos('PAGOS', 'Pagos y aportes'),
  grupo('GRUPO', 'Mi pasanaku'),
  billetera('BILLETERA', 'Mi billetera'),
  tienda('TIENDA', 'Compras en la tienda'),
  cuenta('CUENTA', 'Mis datos y verificación'),
  otro('OTRO', 'Otra cosa');

  const CategoriaDeTicket(this.codigo, this.texto);
  final String codigo;
  final String texto;

  static CategoriaDeTicket desde(Object? v) =>
      values.where((c) => c.codigo == v).firstOrNull ?? otro;
}

enum EstadoDeTicket {
  abierto('ABIERTO', 'Recibido'),
  enAtencion('EN_ATENCION', 'Lo estamos viendo'),
  esperandoPersona('ESPERANDO_PERSONA', 'Esperamos tu respuesta'),
  resuelto('RESUELTO', 'Resuelto'),
  cerrado('CERRADO', 'Cerrado'),
  desconocido('', 'En curso');

  const EstadoDeTicket(this.codigo, this.texto);
  final String codigo;
  final String texto;

  static EstadoDeTicket desde(Object? v) =>
      values.where((e) => e.codigo == v).firstOrNull ?? desconocido;
}

/// La operación desde la que se pidió ayuda: solo su tipo y su identificador.
class ReferenciaDeTicket {
  const ReferenciaDeTicket(this.tipo, this.id);
  final String tipo;
  final String id;

  static final _uuid = RegExp(
    r'^[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}$',
  );

  /// Desde la URL de la app: un tipo o un id que el contrato no admite se ignora
  /// (un enlace roto no puede impedir pedir ayuda).
  static ReferenciaDeTicket? deLaUrl(Map<String, String> q) {
    final tipo = q['referenciaTipo'];
    final id = q['referenciaId'];
    if (id == null || !_uuid.hasMatch(id)) return null;
    if (!const {'MOVIMIENTO', 'GRUPO', 'COMPRA'}.contains(tipo)) return null;
    return ReferenciaDeTicket(tipo!, id);
  }
}

class Ticket {
  const Ticket({
    required this.id,
    required this.codigo,
    required this.categoria,
    required this.asunto,
    required this.estado,
    required this.ultimaSecuencia,
    required this.noLeidos,
    required this.ultimoMovimientoEn,
    this.referenciaTipo,
    this.reclamo,
    this.puntaje,
    this.sePuedeCalificar = false,
  });

  factory Ticket.desde(Json j) => Ticket(
    id: _campo(j, 'ticketId'),
    codigo: _campo(j, 'codigo'),
    categoria: CategoriaDeTicket.desde(j['categoria']),
    asunto: _campo(j, 'asunto'),
    estado: EstadoDeTicket.desde(j['estado']),
    ultimaSecuencia: _campo(j, 'ultimaSecuencia'),
    noLeidos: _campo(j, 'noLeidos'),
    ultimoMovimientoEn: _campo(j, 'ultimoMovimientoEn'),
    referenciaTipo: switch (j['referencia']) {
      {'tipo': final String t} => t,
      _ => null,
    },
    reclamo: ReclamoDeEntrega.desde(j['reclamoDeEntrega']),
    puntaje: switch (j['encuesta']) {
      {'puntaje': final int p} => p,
      _ => null,
    },
    sePuedeCalificar: j['sePuedeCalificar'] == true,
  );

  final String id;
  final String codigo;
  final CategoriaDeTicket categoria;
  final String asunto;
  final EstadoDeTicket estado;
  final int ultimaSecuencia;
  final int noLeidos;
  final String ultimoMovimientoEn;
  final String? referenciaTipo;

  /// Solo si lo abrió el reclamo de un negocio (CU-162).
  final ReclamoDeEntrega? reclamo;

  /// Cómo calificó la atención, de 1 a 5; nulo si no lo hizo.
  final int? puntaje;

  /// Lo dice el servidor: cerrado, contestado por soporte y sin calificar.
  final bool sePuedeCalificar;
}

class MensajeDeTicket {
  const MensajeDeTicket({
    required this.id,
    required this.secuencia,
    required this.esMio,
    required this.enviadoEn,
    this.texto,
    this.adjuntoId,
  });

  factory MensajeDeTicket.desde(Json j) => MensajeDeTicket(
    id: _campo(j, 'mensajeId'),
    secuencia: _campo(j, 'secuencia'),
    esMio: _campo(j, 'esMio'),
    enviadoEn: _campo(j, 'enviadoEn'),
    texto: j['texto'] as String?,
    adjuntoId: switch (j['adjunto']) {
      {'adjuntoId': final String a} => a,
      _ => null,
    },
  );

  final String id;
  final int secuencia;
  final bool esMio;
  final String enviadoEn;
  final String? texto;
  final String? adjuntoId;
}

typedef PaginaDeTickets = ({List<Ticket> elementos, String? proximoCursor});
typedef PaginaDelHilo = ({
  List<MensajeDeTicket> elementos,
  bool hayAnteriores,
  bool hayPosteriores,
});

/// Cuándo atiende soporte y en cuánto contesta. Lo fija el servidor.
class AtencionDeSoporte {
  const AtencionDeSoporte({
    required this.dias,
    required this.desde,
    required this.hasta,
    required this.abiertoAhora,
    required this.primeraRespuestaMinutos,
  });

  factory AtencionDeSoporte.desde(Json j) => AtencionDeSoporte(
    dias: [for (final d in j['dias']! as List) d as String],
    desde: _campo(j, 'desde'),
    hasta: _campo(j, 'hasta'),
    abiertoAhora: _campo(j, 'abiertoAhora'),
    primeraRespuestaMinutos: _campo(j, 'primeraRespuestaMinutos'),
  );

  final List<String> dias;
  final String desde;
  final String hasta;
  final bool abiertoAhora;
  final int primeraRespuestaMinutos;
}

T _campo<T>(Json j, String clave) {
  final v = j[clave];
  if (v is T) return v;
  throw FormatException('Contrato roto: «$clave» falta o no es $T');
}

/// Lo que se escribió, como huella: el mismo contenido reusa su `idCliente`.
String huellaDe(List<Object?> partes) => jsonEncode(partes);
