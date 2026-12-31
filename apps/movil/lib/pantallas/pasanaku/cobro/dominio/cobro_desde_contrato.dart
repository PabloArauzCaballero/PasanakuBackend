import 'package:aportaya_cliente_entregas/aportaya_cliente_entregas.dart' as e;

import 'errores_del_cobro.dart';
import 'mi_cobro.dart';

/// `Dinero.monto` de entregas.yaml es una cadena decimal con dos decimales. En esta vista
/// (pozo, descuentos, neto) un importe negativo tampoco tiene sentido: el signo lo pone la
/// línea, no el número (regla 91.2.2).
final _montoExacto = RegExp(r'^\d+\.\d{2}$');

/// Lee el cuerpo de `GET /entregas/mi-cobro` con el modelo GENERADO (`MiCobro` 2.4.0). Lo
/// que no cumple el contrato es [CobroIlegible], nunca un valor por defecto.
MiCobro miCobroDesdeJson(Object? json, {String? trazaId}) {
  final e.MiCobro c;
  try {
    c = e.MiCobro.fromJson((json! as Map).cast<String, dynamic>());
  } catch (_) {
    throw CobroIlegible(trazaId: trazaId);
  }
  return miCobroDesdeContrato(c, trazaId: trazaId);
}

MiCobro miCobroDesdeContrato(e.MiCobro c, {String? trazaId}) {
  final cuenta = c.cuentaDestino;
  final en = c.entrega;
  return MiCobro(
    grupoId: c.grupoId,
    turnoId: c.turnoId,
    turnoNumero: c.turnoNumero,
    enProceso: c.enProceso,
    cuenta: cuenta == null
        ? null
        : CuentaDestino(
            cuentaId: cuenta.cuentaId,
            numeroEnmascarado: cuenta.numeroEnmascarado,
            estado: estadoDeCuentaDesde(cuenta.estado.value),
            entidadFinanciera: cuenta.entidadFinanciera,
            disponibleDesde: cuenta.disponibleDesde,
          ),
    entrega: en == null ? null : _entrega(en, trazaId),
  );
}

MiEntrega _entrega(e.MiCobroEntrega en, String? trazaId) {
  final moneda = en.moneda.value;
  // Todo el desglose en la moneda de la entrega; si no, no se pinta (R3-26, regla 91.1.2).
  Importe importe(e.Dinero d) {
    if (!_montoExacto.hasMatch(d.monto) || d.moneda.value != moneda) {
      throw CobroIlegible(trazaId: trazaId);
    }
    return Importe(monto: d.monto, moneda: d.moneda.value);
  }

  return MiEntrega(
    entregaId: en.entregaId,
    estado: en.estado.value,
    moneda: moneda,
    bruto: importe(en.bruto),
    totalDeducciones: importe(en.totalDeducciones),
    neto: importe(en.neto),
    fechaProgramada: en.fechaProgramada,
    fechaEntrega: en.fechaEntrega,
    envioRechazado: en.envioRechazado ?? false,
    deducciones: [
      for (final d in en.deducciones)
        LineaDeDeduccion(
          tipo: d.tipo,
          descripcion: d.descripcion,
          monto: importe(d.monto),
        ),
    ],
  );
}
