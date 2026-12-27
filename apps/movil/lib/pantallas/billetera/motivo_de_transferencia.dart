/// El tope del contrato (`EntradaTransferencia.concepto`).
const maximoDelConcepto = 140;

/// Lo primero que impide transferir, o `null` si está todo. Se dice antes de mandar: el servidor
/// también lo rechaza.
String? motivoDeTransferencia({
  required String? monto,
  required String destino,
  required String concepto,
}) => switch (concepto.trim()) {
  _ when monto == null => 'Escribí cuánto querés transferir.',
  _ when !monto.contains(RegExp('[1-9]')) =>
    'El importe tiene que ser mayor que cero.',
  _ when destino.trim().isEmpty => 'Indicá a quién le transferís.',
  '' => 'Escribí un concepto.',
  _ when concepto.length > maximoDelConcepto =>
    'El concepto puede tener hasta $maximoDelConcepto caracteres.',
  _ when concepto.contains(RegExp(r'[\x00-\x1F]')) =>
    'El concepto tiene un carácter que no se puede mandar. Escribilo de nuevo.',
  _ => null,
};
