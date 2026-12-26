import 'package:aportaya_diseno/errores.dart';

import '../textos.dart';

/// Lo que un fallo de red o del servidor sabe de su estado HTTP. El conductor del
/// canal lo usa para distinguir «sesión vencida» (401) de «sin red» (`null`).
abstract interface class ConEstadoHttp {
  int? get estadoHttp;
}

/// Qué le pasó a una operación del chat, en términos de lo que la persona puede
/// hacer. Sale de los códigos `AP-CU15x-nn` de `conversaciones.yaml` 0.1.0; un
/// código desconocido es [desconocido], nunca el texto crudo del servidor.
enum MotivoDelFallo {
  sinRed,
  sesionVencida,
  noEncontrada,
  bloqueada,
  adjuntoNoDisponible,
  contenidoIncoherente,
  adjuntoNoAdmitido,
  limiteDeEnvio,
  fueraDeLaVentana,
  enRevision,
  soloElAutor,
  yaDenunciado,
  noSeDenunciaElPropio,
  noReaccionable,
  bloqueoDelOtroLado,
  versionFueraDelFeed,
  socioNoVerificable,
  esTuPropioNegocio,
  productoNoDisponible,
  servicioNoDisponible,
  desconocido;

  /// Se puede reintentar la misma operación sin cambiar nada.
  bool get reintentable =>
      this == sinRed ||
      this == limiteDeEnvio ||
      this == servicioNoDisponible ||
      this == socioNoVerificable;
}

const Map<String, MotivoDelFallo> _porCodigo = {
  'AP-CU151-01': MotivoDelFallo.esTuPropioNegocio,
  'AP-CU151-02': MotivoDelFallo.productoNoDisponible,
  'AP-CU151-03': MotivoDelFallo.socioNoVerificable,
  'AP-CU152-01': MotivoDelFallo.bloqueada,
  'AP-CU152-02': MotivoDelFallo.contenidoIncoherente,
  'AP-CU152-03': MotivoDelFallo.adjuntoNoAdmitido,
  'AP-CU152-04': MotivoDelFallo.contenidoIncoherente,
  'AP-CU152-05': MotivoDelFallo.limiteDeEnvio,
  'AP-CU152-06': MotivoDelFallo.adjuntoNoDisponible,
  'AP-CU152-07': MotivoDelFallo.servicioNoDisponible,
  'AP-CU153-02': MotivoDelFallo.versionFueraDelFeed,
  'AP-CU154-01': MotivoDelFallo.noReaccionable,
  'AP-CU154-02': MotivoDelFallo.bloqueada,
  'AP-CU156-01': MotivoDelFallo.bloqueoDelOtroLado,
  'AP-CU157-01': MotivoDelFallo.fueraDeLaVentana,
  'AP-CU157-02': MotivoDelFallo.soloElAutor,
  'AP-CU157-03': MotivoDelFallo.enRevision,
  'AP-CU158-01': MotivoDelFallo.noSeDenunciaElPropio,
  'AP-CU158-02': MotivoDelFallo.yaDenunciado,
};

/// El único error que sale del adaptador REST del chat.
class FalloDelChat implements Exception, ConEstadoHttp, ErrorPresentable {
  const FalloDelChat(
    this.motivo, {
    this.estadoHttp,
    this.codigo,
    this.reintentarEn,
    this.trazaId,
  });

  /// Traduce estado + código del contrato. `estado == null` es «no llegó».
  factory FalloDelChat.desde({
    int? estado,
    String? codigo,
    Duration? reintentarEn,
    String? trazaId,
  }) {
    final motivo = switch ((estado, _porCodigo[codigo])) {
      (null, _) => MotivoDelFallo.sinRed,
      (_, final MotivoDelFallo conocido) => conocido,
      (401, _) => MotivoDelFallo.sesionVencida,
      (403 || 404, _) => MotivoDelFallo.noEncontrada,
      (413, _) => MotivoDelFallo.adjuntoNoAdmitido,
      (429, _) => MotivoDelFallo.limiteDeEnvio,
      (503, _) => MotivoDelFallo.servicioNoDisponible,
      _ => MotivoDelFallo.desconocido,
    };
    return FalloDelChat(
      motivo,
      estadoHttp: estado,
      codigo: codigo,
      reintentarEn: reintentarEn,
      trazaId: trazaId,
    );
  }

  final MotivoDelFallo motivo;
  @override
  final int? estadoHttp;

  /// Código `AP-…` para soporte; nunca se muestra como texto principal.
  final String? codigo;

  /// De `Retry-After` en un 429.
  final Duration? reintentarEn;

  /// Traza del servidor para soporte (no es dato personal).
  @override
  final String? trazaId;

  @override
  String get mensaje => mensajeDelFallo(motivo, reintentarEn: reintentarEn);

  @override
  bool get sinConexion => motivo == MotivoDelFallo.sinRed;

  @override
  String toString() => 'FalloDelChat($motivo, $estadoHttp, $codigo)';
}
