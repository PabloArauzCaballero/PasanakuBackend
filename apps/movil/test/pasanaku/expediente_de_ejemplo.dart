/// Un caso SINTÉTICO con la forma propuesta de `MiExpediente` (garantia).
const idDelCaso = 'e4000000-0000-4000-8000-000000000001';
const otroCaso = 'e4000000-0000-4000-8000-000000000002';
const idDeLaCuota = 'e4000000-0000-4000-8000-0000000000c1';

Map<String, dynamic> expediente({
  String id = idDelCaso,
  String situacion = 'EN_PLAZO_DE_DESCARGO',
  String hasta = '2026-12-30T14:00:00Z',
  Map<String, dynamic>? descargo,
}) => {
  'expedienteId': id,
  'codigoExpediente': 'EXP-SINT-0001',
  'tipo': 'APORTE_IMPAGO',
  'montoInvolucrado': {'monto': '200.00', 'moneda': 'BOB'},
  'notificadoEn': '2026-12-25T14:00:00Z',
  'obligacionId': idDeLaCuota,
  'situacion': situacion,
  'descargoHasta': hasta,
  'apelarHasta': situacion == 'EN_PLAZO_DE_APELACION'
      ? '2027-01-04T14:00:00Z'
      : null,
  'evidencias': [
    {
      'tipo': 'LOG_SISTEMA',
      'descripcion': 'Cuota del periodo 3 sin registrar',
      'fechaHora': '2026-12-25T14:00:00Z',
    },
  ],
  'descargo': descargo,
  'apelacion': null,
};

Map<String, dynamic> rechazado() => {
  'argumento': 'Pagué el lunes por transferencia',
  'estado': 'RECHAZADO',
  'presentadoEn': '2026-12-26T14:00:00Z',
  'resolucion': 'No figura el pago en el extracto',
  'resueltoEn': '2026-12-30T14:00:00Z',
};
