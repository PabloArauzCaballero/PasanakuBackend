/// Los códigos con que un servicio dice «no lo hice» (contratos OpenAPI y `comun-web`, relevados
/// el 2026-12-25). **Lista cerrada a propósito:** solo estos sueltan la clave de idempotencia.
/// Un código nuevo o desconocido se trata como duda, que es el error barato: repetir con la misma
/// clave no duplica; soltarla de más puede cobrar dos veces.
///
/// Quedan AFUERA, porque puede haber una operación hecha o en camino con esa clave:
/// - `AP-CU00-02`: la misma operación sigue en proceso;
/// - `AP-CU00-01`, `AP-CU11-13`, `AP-CU12-06`, `AP-CU139-08`, `AP-CU141-06`, `AP-CU142-02`: la
///   clave ya identifica otra operación;
/// - `AP-BD-*`: choque en la base (un duplicado puede ser el primer intento);
/// - los de [codigosQueNoResuelven];
/// - `AP-CU139-09`: la billetera no respondió; `AP-SES-*`, `AP-SEG-*` y `AP-LIM-*`: no hablan de
///   la operación.
/// - los de [codigosDelDesafio]: hablan del código que se escribió, no de la operación.
const codigosDeRechazoDefinitivo = <String>{
  // Lo que mandó la app no pasó la validación: no llegó a ejecutarse.
  'AP-VAL-01', 'AP-VAL-02', 'AP-VAL-03', 'AP-VAL-04',
  // La clave se cerró al preguntar por ella: no se hizo y ya no se va a hacer.
  'AP-CU00-06',
  // Cargar saldo.
  'AP-CU10-01', 'AP-CU10-02', 'AP-CU10-03', 'AP-CU10-04', 'AP-CU10-05',
  'AP-CU10-06', 'AP-CU10-07', 'AP-CU10-08',
  // Retirar.
  'AP-CU11-01', 'AP-CU11-02', 'AP-CU11-03', 'AP-CU11-04', 'AP-CU11-05',
  'AP-CU11-06',
  'AP-CU11-07',
  'AP-CU11-10',
  'AP-CU11-11',
  'AP-CU11-12',
  'AP-CU11-25',
  // De esa billetera no sale dinero por ahora: no se hizo nada y repetir no lo cambia.
  'AP-CU11-22', 'AP-CU13-20',
  'AP-CU24-02',
  // Transferir y pagar por QR.
  'AP-CU12-01', 'AP-CU12-02', 'AP-CU12-03', 'AP-CU12-04', 'AP-CU12-05',
  'AP-CU12-07',
  'AP-CU12-08',
  'AP-CU12-09',
  'AP-CU12-10',
  'AP-CU12-11',
  'AP-CU12-13',
  'AP-CU12-15',
  'AP-CU12-16',
  'AP-CU12-20',
  'AP-CU12-21',
  'AP-CU12-22',
  'AP-CU12-23',
  'AP-CU12-24',
  // Pagar una cuota.
  'AP-CU21-01', 'AP-CU21-02', 'AP-CU21-03', 'AP-CU21-04', 'AP-CU21-05',
  'AP-CU21-06', 'AP-CU21-10',
  'AP-CU21-11', 'AP-CU21-21',
  // Comprar en la tienda, calificar y sugerir.
  'AP-CU139-01', 'AP-CU139-02', 'AP-CU139-03', 'AP-CU139-04', 'AP-CU139-05',
  'AP-CU139-06', 'AP-CU139-10', 'AP-CU139-11',
  // Contestar el reclamo del comercio: ya hay otra respuesta, ya se decidió o vino vacío.
  'AP-CU162-11', 'AP-CU162-12', 'AP-CU162-13',
  // La compra, rechazada por el segundo factor: no se apartó saldo.
  'AP-CU13-12', 'AP-CU13-13',
  'AP-CU141-01', 'AP-CU141-02', 'AP-CU141-03',
  'AP-CU142-01', 'AP-CU142-03',
  // Invitar a un número: no se creó nada y el enlace emitido con esa clave se anuló, así que
  // repetirla no sirve. Queda AFUERA -06: la clave ya es de otra invitación.
  'AP-CU69-01', 'AP-CU69-03', 'AP-CU69-05', 'AP-CU69-07', 'AP-CU69-08',
  'AP-CU69-09', 'AP-CU69-17',
  // Mis datos: ya hay un pedido abierto de ese derecho.
  'AP-CU07-04',
  // Soporte: llegó al máximo de tickets sin cerrar.
  'AP-CU160-01',
  // Vacío, ticket cerrado, foto que no sirve o ya usada, identificador de otro ticket. Quedan AFUERA -04 (muchos
  // envíos seguidos) y -07 (el almacén no contestó): se repiten tal cual.
  'AP-CU160-02', 'AP-CU160-03', 'AP-CU160-05', 'AP-CU160-06', 'AP-CU160-08',
};

/// «No pude verificarlo»: ese intento no hizo nada, pero algunos servicios lo dicen ANTES de mirar
/// si la operación ya estaba hecha (`aportes` consulta a `grupos` primero). Por eso no sueltan la
/// clave ni sacan de una duda anterior.
const codigosQueNoResuelven = <String>{
  'AP-CU11-15',
  'AP-CU11-18',
  'AP-CU12-12',
  'AP-CU12-14',
  'AP-CU21-07',
  'AP-CU21-08',
  'AP-CU21-09',
  'AP-CU21-12',
  // No se pudo leer el saldo, o ya hay un pago en proceso (de esta cuota o de otra).
  'AP-CU21-15',
  'AP-CU21-18',
  'AP-CU21-19',
};

/// Rechazos del segundo factor (identidad). El desafío consumido no se reusa y suelta SU clave,
/// pero un código mal escrito no dice nada de un pago anterior: nunca resuelven una operación.
const codigosDelDesafio = <String>{
  'AP-CU04-02',
  'AP-CU04-04',
  'AP-CU04-05',
  'AP-CU04-06',
  'AP-CU04-08',
  'AP-CU04-11',
  'AP-CU04-12',
  'AP-CU04-16',
  'AP-CU04-17',
};
