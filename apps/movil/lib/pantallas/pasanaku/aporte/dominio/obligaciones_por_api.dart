import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart'
    hide Importe;
import 'package:aportaya_diseno/errores.dart';
import 'package:dio/dio.dart';

import '../../../../dominio/cliente.dart';
import '../../../../dominio/errores.dart';
import '../../cobro/dominio/mi_cobro.dart' show Importe;
import 'obligacion_abierta.dart';

/// Cuántas cuotas abiertas se piden por participación. Se lee SOLO la primera página: el
/// servidor las ordena por (vencimiento, id) ascendente y la app usa la que vence primero;
/// no sigue `proximoDespuesDe`/`proximoDespuesDeId`.
const limiteDeCuotasAbiertas = 20;

/// El adaptador real sobre el cliente generado de `aportes` (1.1.0, B-39).
/// 404 sin cuerpo → [CuotaNoEncontrada]; `AP-VAL-05` (la ruta no está en el gateway) →
/// [LecturaDeCuotaNoDisponible]; una respuesta fuera de contrato → [CuotaIlegible].
class ObligacionesPorApi implements PuertoDeObligaciones {
  ObligacionesPorApi(Dio dio) : _api = DefaultApi(dio);
  final DefaultApi _api;

  Future<T> _leer<T>(Future<T> Function() leer) async {
    try {
      return await leer();
    } on CuotaIlegible {
      rethrow;
    } catch (falla) {
      final error = errorDeDominio(falla);
      if (error is ErrorDeApi) {
        if (error.codigo == 'AP-VAL-05') {
          throw const LecturaDeCuotaNoDisponible();
        }
        if (error.estado == 404) throw const CuotaNoEncontrada();
        throw error;
      }
      if (error is ErrorPresentable) throw error;
      // El cliente generado no pudo leer el cuerpo con la forma del contrato.
      throw const CuotaIlegible();
    }
  }

  @override
  Future<ObligacionAbierta> obligacion(String obligacionId) => _leer(() async {
    final r = await _api.consultarMiObligacion(obligacionId: obligacionId);
    return obligacionDesdeContrato(r.data);
  });

  @override
  Future<List<ObligacionAbierta>> abiertas(String participanteId) =>
      _leer(() async {
        final r = await _api.listarMisObligacionesAbiertas(
          participanteId: participanteId,
          limite: limiteDeCuotasAbiertas,
        );
        final pagina = r.data;
        if (pagina == null) throw const CuotaIlegible();
        return [for (final o in pagina.items) obligacionDesdeContrato(o)];
      });
}

final RegExp _montoNoNegativo = RegExp(r'^\d{1,12}\.\d{2}$');

/// La cuota del contrato, validada. Sin dato no hay cuota: nunca `0.00` ni `BOB` por omisión.
ObligacionAbierta obligacionDesdeContrato(ObligacionDelParticipante? o) {
  if (o == null || !_montoNoNegativo.hasMatch(o.pendiente.monto)) {
    throw const CuotaIlegible();
  }
  return ObligacionAbierta(
    obligacionId: o.obligacionId,
    grupoId: o.grupoId,
    periodoId: o.periodoId,
    pendiente: Importe(
      monto: o.pendiente.monto,
      moneda: o.pendiente.moneda.value,
    ),
    estado: o.estado,
    vence: o.vence,
    pagoEnProceso: o.pagoEnProceso ?? false,
    cuotaPorQr: o.cuotaPorQrDisponible ?? false,
    devolucionEnCamino: switch (o.devolucionEnCamino) {
      null => null,
      final d when _montoNoNegativo.hasMatch(d.monto) => Importe(
        monto: d.monto,
        moneda: d.moneda.value,
      ),
      _ => throw const CuotaIlegible(),
    },
  );
}

/// Un cuerpo JSON con la forma de `ObligacionDelParticipante`. Si falta un campo obligatorio
/// o trae un valor fuera del enum, es [CuotaIlegible].
ObligacionAbierta obligacionDesdeJson(Map<String, dynamic> json) {
  final ObligacionDelParticipante o;
  try {
    o = ObligacionDelParticipante.fromJson(json);
  } catch (_) {
    throw const CuotaIlegible();
  }
  return obligacionDesdeContrato(o);
}
