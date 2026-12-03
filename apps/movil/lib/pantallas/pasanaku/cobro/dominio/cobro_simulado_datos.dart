/// Cuerpos SINTÉTICOS de `GET /entregas/mi-cobro` con la forma REAL de `entregas.yaml` 2.4.0
/// (`MiCobro`): `turnoId` con `turnoNumero` nulo, cuenta solo enmascarada, importes como cadena
/// decimal con su moneda. Ningún importe, cuenta ni persona es real. Los usa el doble.
library;

const _grupoDelDoble = 'c6900000-0000-4000-8000-0000000000f1';
const turnoDelDoble = '00000000-0000-4000-8000-0000000000a1';

Map<String, String> _bs(String monto) => {'monto': monto, 'moneda': 'BOB'};

Map<String, Object?> _linea(String tipo, String descripcion, String monto) => {
  'tipo': tipo,
  'descripcion': descripcion,
  'monto': _bs(monto),
  'esObligatoria': true,
};

Map<String, Object?> cuentaSintetica({
  required String id,
  required String ultimos,
  required String estado,
  String? banco,
  DateTime? disponibleDesde,
}) => {
  'cuentaId': id,
  'numeroEnmascarado': '****$ultimos',
  'entidadFinanciera': banco,
  'estado': estado,
  'disponibleDesde': disponibleDesde?.toUtc().toIso8601String(),
};

/// Correcto: turno sin número (como responde 2.4.0), cuenta verificada y entrega autorizada
/// con dos descuentos.
Map<String, Object?> cobroCorrecto(DateTime ahora) => {
  'grupoId': _grupoDelDoble,
  'turnoId': turnoDelDoble,
  'turnoNumero': null,
  'cuentaDestino': cuentaSintetica(
    id: '00000000-0000-4000-8000-0000000000c1',
    ultimos: '4821',
    estado: 'VERIFICADA',
    banco: 'Banco de prueba',
    disponibleDesde: ahora.subtract(const Duration(days: 2)),
  ),
  'entrega': {
    'entregaId': '00000000-0000-4000-8000-0000000000e1',
    'estado': 'AUTORIZADA',
    'fechaProgramada': '2026-12-05',
    'fechaEntrega': null,
    'moneda': 'BOB',
    'bruto': _bs('6000.00'),
    'deducciones': [
      _linea(
        'APORTE_PROPIO_DEL_PERIODO',
        'Tu aporte de este periodo',
        '500.00',
      ),
      _linea(
        'COSTO_TRANSFERENCIA',
        'Costo de la transferencia a tu banco',
        '5.00',
      ),
    ],
    'totalDeducciones': _bs('505.00'),
    'neto': _bs('5495.00'),
  },
};

/// Límite: turno con número (el contrato lo admite), sin cuenta todavía y el importe mínimo
/// sin descuentos. `cuenta` es la que se registró en esta visita, si hubo.
Map<String, Object?> cobroLimite(Map<String, Object?>? cuenta) => {
  'grupoId': _grupoDelDoble,
  'turnoId': turnoDelDoble,
  'turnoNumero': 1,
  'cuentaDestino': cuenta,
  'entrega': {
    'entregaId': '00000000-0000-4000-8000-0000000000e2',
    'estado': 'PROGRAMADA',
    'fechaProgramada': '2026-12-05',
    'moneda': 'BOB',
    'bruto': _bs('0.10'),
    'deducciones': const <Object>[],
    'totalDeducciones': _bs('0.00'),
    'neto': _bs('0.10'),
  },
};

/// Límite: los descuentos se llevan todo el pozo y la cuenta sigue en espera.
Map<String, Object?> cobroNetoCero(DateTime ahora) => {
  'grupoId': _grupoDelDoble,
  'turnoId': turnoDelDoble,
  'turnoNumero': 8,
  'cuentaDestino': cuentaSintetica(
    id: '00000000-0000-4000-8000-0000000000c2',
    ultimos: '0007',
    estado: 'VERIFICADA',
    disponibleDesde: ahora.add(const Duration(hours: 20)),
  ),
  'entrega': {
    'entregaId': '00000000-0000-4000-8000-0000000000e3',
    'estado': 'BLOQUEADA_POR_FONDO_INCOMPLETO',
    'moneda': 'BOB',
    'bruto': _bs('1200.00'),
    'deducciones': [
      _linea(
        'DEUDA_VENCIDA_PROPIA',
        'Cuotas tuyas que quedaron sin pagar',
        '1200.00',
      ),
    ],
    'totalDeducciones': _bs('1200.00'),
    'neto': _bs('0.00'),
  },
};

/// Vacío: sin turno, sin cuenta y sin entrega (200, no 404).
Map<String, Object?> cobroSinTurno(Map<String, Object?>? cuenta) => {
  'grupoId': _grupoDelDoble,
  'turnoId': null,
  'turnoNumero': null,
  'cuentaDestino': cuenta,
  'entrega': null,
};

/// Límite: cuenta registrada que AportaYa todavía no verificó.
Map<String, Object?> cobroCuentaPendiente() => {
  ...cobroSinTurno(
    cuentaSintetica(
      id: '00000000-0000-4000-8000-0000000000c3',
      ultimos: '1111',
      estado: 'PENDIENTE',
    ),
  ),
  'turnoId': turnoDelDoble,
};

/// Inválido (R3-02): la entrega llega sin `neto`.
Map<String, Object?> cobroSinNeto(DateTime ahora) {
  final c = cobroCorrecto(ahora);
  final en = Map<String, Object?>.of(c['entrega']! as Map<String, Object?>)
    ..remove('neto');
  return {...c, 'entrega': en};
}

/// Inválido (R3-26): un descuento en otra moneda que la entrega.
Map<String, Object?> cobroMonedaMezclada(DateTime ahora) {
  final c = cobroCorrecto(ahora);
  final en = Map<String, Object?>.of(c['entrega']! as Map<String, Object?>);
  en['neto'] = {'monto': '5495.00', 'moneda': 'USD'};
  return {...c, 'entrega': en};
}
