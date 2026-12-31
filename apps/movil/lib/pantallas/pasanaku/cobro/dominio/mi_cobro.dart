/// «Cobrar mi turno» (M-01): lo que la persona beneficiaria necesita ver de su cobro.
///
/// Tipos propios de la vista. Se llenan SOLO desde el modelo generado de
/// `GET /entregas/mi-cobro` (`entregas.yaml` 2.4.0, `MiCobro`) en `cobro_desde_contrato.dart`,
/// que rechaza lo que no cumple el contrato en vez de completarlo.
///
/// Los importes son CADENAS decimales del servidor (regla 91.1.1): la app no suma ni resta;
/// muestra el bruto, cada deducción y el neto que el servidor calculó.
library;

/// Un importe tal como viaja: decimal exacto en texto y su moneda ISO-4217.
class Importe {
  const Importe({required this.monto, required this.moneda});
  final String monto;
  final String moneda;
}

/// Estado de verificación de la cuenta destino (`cuenta_bancaria_beneficiario`).
enum EstadoDeCuenta { pendiente, enRevision, verificada, rechazada }

EstadoDeCuenta estadoDeCuentaDesde(String codigo) => switch (codigo) {
  'VERIFICADA' => EstadoDeCuenta.verificada,
  'RECHAZADA' => EstadoDeCuenta.rechazada,
  'EN_REVISION' => EstadoDeCuenta.enRevision,
  _ => EstadoDeCuenta.pendiente,
};

class CuentaDestino {
  const CuentaDestino({
    required this.cuentaId,
    required this.numeroEnmascarado,
    required this.estado,
    this.entidadFinanciera,
    this.disponibleDesde,
  });
  final String cuentaId;

  /// Lo único que se muestra del número: los últimos cuatro dígitos (R-SEG-01).
  final String numeroEnmascarado;
  final EstadoDeCuenta estado;
  final String? entidadFinanciera;

  /// Fin de la ventana de enfriamiento; lo GUARDA el servidor al verificar.
  final DateTime? disponibleDesde;

  bool lista(DateTime ahora) =>
      estado == EstadoDeCuenta.verificada &&
      !(disponibleDesde?.isAfter(ahora) ?? false);
}

/// La línea de tiempo que ve la persona. Agrupa los once códigos de `entrega_fondo.estado`
/// en cuatro pasos; los bloqueos y anulaciones no son un paso sino un aviso con motivo.
enum EtapaDeEntrega { programada, autorizada, enDesembolso, entregada }

/// Lo que se le dice cuando la entrega no avanza (no es un paso de la línea de tiempo).
enum DesvioDeEntrega { faltaPlata, enRevision, rechazada, anulada, reversada }

EtapaDeEntrega etapaDesde(String codigo) => switch (codigo) {
  'AUTORIZADA' => EtapaDeEntrega.autorizada,
  'EN_PROCESO_DESEMBOLSO' => EtapaDeEntrega.enDesembolso,
  'ENTREGADA' => EtapaDeEntrega.entregada,
  _ => EtapaDeEntrega.programada,
};

DesvioDeEntrega? desvioDesde(String codigo) => switch (codigo) {
  'BLOQUEADA_POR_FONDO_INCOMPLETO' => DesvioDeEntrega.faltaPlata,
  'BLOQUEADA_POR_VALIDACION' => DesvioDeEntrega.enRevision,
  'RECHAZADA_POR_BENEFICIARIO' => DesvioDeEntrega.rechazada,
  'ANULADA' => DesvioDeEntrega.anulada,
  'REVERSADA' => DesvioDeEntrega.reversada,
  _ => null,
};

/// Un descuento de la entrega, con su descripción: sin línea no hay deducción (91.3.4).
class LineaDeDeduccion {
  const LineaDeDeduccion({
    required this.tipo,
    required this.descripcion,
    required this.monto,
  });
  final String tipo;
  final String descripcion;
  final Importe monto;
}

class MiEntrega {
  const MiEntrega({
    required this.entregaId,
    required this.estado,
    required this.moneda,
    required this.bruto,
    required this.deducciones,
    required this.totalDeducciones,
    required this.neto,
    this.fechaProgramada,
    this.fechaEntrega,
    this.envioRechazado = false,
  });
  final String entregaId;

  /// El banco no aceptó el último envío a la cuenta que se muestra, y no salió otro.
  final bool envioRechazado;

  /// El código tal como lo guarda `entrega_fondo.estado`.
  final String estado;

  /// La moneda de la entrega; el bruto, cada descuento y el neto ya se validaron contra ella.
  final String moneda;
  final Importe bruto;
  final List<LineaDeDeduccion> deducciones;
  final Importe totalDeducciones;
  final Importe neto;

  /// Fecha de calendario (`format: date`), sin hora.
  final DateTime? fechaProgramada;
  final DateTime? fechaEntrega;

  EtapaDeEntrega get etapa => etapaDesde(estado);
  DesvioDeEntrega? get desvio => desvioDesde(estado);

  /// Pasó el día previsto (el de Bolivia, UTC-4 todo el año) y sigue sin acreditarse. Las que se
  /// cerraron o esperan que se complete el pozo ya tienen su propio aviso.
  bool atrasada(DateTime ahora) {
    final prevista = fechaProgramada;
    if (prevista == null ||
        etapa == EtapaDeEntrega.entregada ||
        (desvio != null && desvio != DesvioDeEntrega.enRevision)) {
      return false;
    }
    final aca = ahora.toUtc().subtract(const Duration(hours: 4));
    return DateTime.utc(
      prevista.year,
      prevista.month,
      prevista.day,
    ).isBefore(DateTime.utc(aca.year, aca.month, aca.day));
  }
}

/// Todo lo del cobro en un grupo: mi turno, mi cuenta destino y mi entrega (si ya existe).
class MiCobro {
  const MiCobro({
    required this.grupoId,
    this.turnoId,
    this.turnoNumero,
    this.cuenta,
    this.entrega,
    this.enProceso,
  });
  final String grupoId;

  /// Nulo mientras el grupo no tiene orden de cobro: todavía no hay turno que cobrar.
  final String? turnoId;

  /// En 2.4.0 llega SIEMPRE nulo aunque haya `turnoId` (entregas no guarda el número): con
  /// turno y sin número se dice «tenés turno asignado», sin inventar cuál.
  final int? turnoNumero;
  final CuentaDestino? cuenta;
  final MiEntrega? entrega;

  /// 6.3.0: el turno ya llegó y todavía no se pagó. El servidor nunca dice por qué. Nulo si
  /// contesta una versión anterior: ahí decide la fecha ([turnoEnProceso]).
  final bool? enProceso;

  /// Si hay que decir «tu turno está en proceso».
  bool turnoEnProceso(DateTime ahora) =>
      enProceso ?? (entrega?.atrasada(ahora) ?? false);

  bool get sinTurno => turnoId == null && turnoNumero == null;
}
