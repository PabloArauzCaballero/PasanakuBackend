/// «Cobrar mi turno» (M-01): lo que la persona beneficiaria necesita ver de su cobro.
///
/// Son tipos propios de la app y no los del cliente generado porque la LECTURA todavía no
/// existe en `entregas.yaml` 2.2.0 (solo hay registrar, verificar y disponibilidad de la
/// cuenta). La forma sale del contrato de consumidor propuesto en
/// `docs/trabajo/2026-12-01-ejec3-movil-ciclo/evidencia/contrato-propuesto-mi-cobro.yaml`,
/// que copia los nombres de `entrega_fondo` y de `DeduccionEntrega`.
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
enum EstadoDeCuenta { pendiente, verificada, rechazada }

EstadoDeCuenta estadoDeCuentaDesde(String codigo) => switch (codigo) {
  'VERIFICADA' => EstadoDeCuenta.verificada,
  'RECHAZADA' => EstadoDeCuenta.rechazada,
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

  CuentaDestino copiarCon({
    EstadoDeCuenta? estado,
    DateTime? disponibleDesde,
  }) => CuentaDestino(
    cuentaId: cuentaId,
    numeroEnmascarado: numeroEnmascarado,
    estado: estado ?? this.estado,
    entidadFinanciera: entidadFinanciera,
    disponibleDesde: disponibleDesde ?? this.disponibleDesde,
  );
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
    required this.bruto,
    required this.deducciones,
    required this.totalDeducciones,
    required this.neto,
    this.fechaProgramada,
    this.fechaEntrega,
  });
  final String entregaId;

  /// El código tal como lo guarda `entrega_fondo.estado`.
  final String estado;
  final Importe bruto;
  final List<LineaDeDeduccion> deducciones;
  final Importe totalDeducciones;
  final Importe neto;
  final String? fechaProgramada;
  final DateTime? fechaEntrega;

  EtapaDeEntrega get etapa => etapaDesde(estado);
  DesvioDeEntrega? get desvio => desvioDesde(estado);
}

/// Todo lo del cobro en un grupo: mi turno, mi cuenta destino y mi entrega (si ya existe).
class MiCobro {
  const MiCobro({
    required this.grupoId,
    this.turnoNumero,
    this.cuenta,
    this.entrega,
  });
  final String grupoId;

  /// Nulo mientras el grupo no tiene orden de cobro: todavía no hay turno que cobrar.
  final int? turnoNumero;
  final CuentaDestino? cuenta;
  final MiEntrega? entrega;

  bool get sinTurno => turnoNumero == null;
}
