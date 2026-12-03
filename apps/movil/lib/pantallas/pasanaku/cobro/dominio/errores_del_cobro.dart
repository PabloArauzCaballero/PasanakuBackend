import 'package:aportaya_diseno/errores.dart';

import '../../../../dominio/cliente.dart';
import '../../../../dominio/errores.dart';
import '../textos_del_cobro.dart';

/// Lo que `GET /entregas/mi-cobro` (entregas.yaml 2.4.0) puede responder además del 200, ya
/// traducido para la persona. Ninguno inventa un turno, una cuenta ni un importe.
sealed class FallaDelCobro implements Exception, ErrorPresentable {
  const FallaDelCobro({this.trazaId});

  @override
  final String? trazaId;

  @override
  bool get sinConexion => false;
}

/// La ruta no existe en el servidor (`AP-VAL-05`, y SOLO ese código: R3-18). No es «no tenés
/// cobro» ni «no tenés cuenta».
class LecturaDelCobroNoDisponible extends FallaDelCobro {
  const LecturaDelCobroNoDisponible({super.trazaId});

  @override
  String get mensaje => TextosDelCobro.lecturaNoDisponible;
}

/// 403: rechazo de regla (`AP-CU22-19` NO_ES_INTEGRANTE, o sin permiso). Reintentar no lo
/// cambia, así que la pantalla no lo ofrece (R3-12).
class RechazoDelCobro extends FallaDelCobro {
  const RechazoDelCobro({required this.mensaje, super.trazaId});

  @override
  final String mensaje;
}

/// 503 `AP-CU22-18`: `grupos` no confirmó la pertenencia y `entregas` falla cerrado. Pasajero:
/// se ofrece reintentar.
class PertenenciaNoConfirmada extends FallaDelCobro {
  const PertenenciaNoConfirmada({super.trazaId});

  @override
  String get mensaje => TextosDelCobro.pertenenciaNoConfirmada;
}

/// El 200 no cumple el contrato: falta un importe o su moneda, el monto no es decimal exacto,
/// o el desglose mezcla monedas (R3-02, R3-26). Nunca se rellena con `0.00` ni `BOB`.
class CobroIlegible extends FallaDelCobro {
  const CobroIlegible({super.trazaId});

  @override
  String get mensaje => TextosDelCobro.cobroIlegible;
}

/// Traduce la falla de la lectura. Lo que no es de este contrato sigue como `ErrorDeApi` o
/// `ErrorDeRed` (con su texto por estado y su reintento).
Object errorDelCobro(Object falla) {
  final error = errorDeDominio(falla);
  if (error is! ErrorDeApi) return error;
  return switch ((error.estado, error.codigo)) {
    (_, 'AP-VAL-05') => LecturaDelCobroNoDisponible(trazaId: error.trazaId),
    (_, 'AP-CU22-19') => RechazoDelCobro(
      mensaje: TextosDelCobro.soloIntegrantes,
      trazaId: error.trazaId,
    ),
    (403, _) => RechazoDelCobro(mensaje: error.mensaje, trazaId: error.trazaId),
    (_, 'AP-CU22-18') => PertenenciaNoConfirmada(trazaId: error.trazaId),
    _ => error,
  };
}
