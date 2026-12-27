/// Textos de los errores que el backend cataloga desde 2026-10-15: el dato que ya
/// tiene cuenta en CU-01 y las fallas de la base sin regla (`AP-BD-0n`). Aparte de
/// `errores.dart` para que cada archivo siga legible de un vistazo.
library;

import 'errores_de_grupos.dart';
import 'errores_de_la_tienda.dart';
import 'errores_del_dinero.dart';
import 'errores_del_retiro_del_grupo.dart';

/// `AP-CU01-03` es uno solo («la cuenta ya existe») y el backend dice en
/// `detalle.campo` CUÁL dato ya tiene cuenta. Sin esto, un correo repetido se leía
/// como «ya hay una cuenta con ese celular o ese documento» y la persona no tenía
/// cómo corregirlo (2026-10-15).
const Map<String, String> cuentaYaExistePorCampo = {
  'telefono': 'Ese celular ya tiene una cuenta. Si es tuyo, iniciá sesión.',
  'documento':
      'Ese documento ya tiene una cuenta. Si es tuyo, iniciá sesión o recuperá el acceso.',
  'correo':
      'Ese correo ya tiene una cuenta. Volvé atrás y usá otro, o iniciá sesión si es tuyo.',
};

/// Lo que rechaza la base sin una regla de negocio detrás (`AP-BD-0n`, ver
/// `FallaDeLaBase` en `comun-web`). Son códigos estables: el cliente distingue un
/// duplicado de una caída, que antes salían iguales como 500.
const Map<String, String> fallasDeLaBase = {
  'AP-BD-01': 'Ya hay un registro con esos datos. Revisalos antes de seguir.',
  'AP-BD-02':
      'Algo de lo que elegiste ya no existe o cambió. Actualizá y probá de nuevo.',
  'AP-BD-03': 'Uno de los datos no es válido. Revisalos antes de seguir.',
  'AP-BD-04': 'Se cruza con otro registro vigente. Revisá las fechas.',
  'AP-BD-05': 'Alguien cambió esto al mismo tiempo. Probá de nuevo.',
  'AP-BD-06': 'Tardó más de lo normal. Probá de nuevo en un momento.',
};

/// `detalle.campo` del cuerpo de error, si viene y es texto.
String? campoDelDetalle(Object? detalle) => switch (detalle) {
  {'campo': final String campo} => campo,
  _ => null,
};

/// El día en que se abrió la cuenta (AP-CU15-10), tal como lo dice el servidor: ya viene en
/// hora de Bolivia y no se convierte.
DateTime? fechaDelDetalle(Object? detalle) => switch (detalle) {
  {'abiertaEl': final String dia} => DateTime.tryParse(dia),
  _ => null,
};

/// AP-CU15-10 · todo el período pedido es anterior a la cuenta.
String todaviaSinCuenta(DateTime? apertura) {
  const base = 'Todavía no tenías cuenta en esas fechas.';
  if (apertura == null) return '$base Elegí un período más reciente.';
  String dos(int n) => n.toString().padLeft(2, '0');
  return '$base La abriste el ${dos(apertura.day)}/${dos(apertura.month)}/${apertura.year}.';
}

/// `detalle.desde`: cuándo se puede volver a intentar, si el servidor lo dice.
DateTime? desdeDelDetalle(Object? detalle) => switch (detalle) {
  {'desde': final String desde} => DateTime.tryParse(desde),
  _ => null,
};

/// El tope de códigos del alta: el de la conexión (15) y el de todos (16). Una
/// conexión de celular la comparten muchas personas: el texto no dice que fue ella.
String? topeDeCodigosDelAlta(String codigo, DateTime? desde) {
  final cuando = desde == null
      ? 'en unas horas'
      : 'desde el ${_diaYHora(desde.toLocal())}';
  return switch (codigo) {
    'AP-CU01-15' =>
      'Ahora no podemos mandarte el código por esta conexión, que puede ser '
          'compartida con otras personas. Volvé a intentar $cuando, o probá '
          'con otra conexión.',
    'AP-CU01-16' =>
      'Por hoy no podemos mandar más códigos. Volvé a intentar $cuando.',
    _ => null,
  };
}

String _diaYHora(DateTime d) =>
    '${d.day}/${d.month} a las '
    '${d.hour.toString().padLeft(2, '0')}:${d.minute.toString().padLeft(2, '0')}';

/// CU-21 · pagar la cuota con saldo (F1.L1.M11). El monto y el canal los fija el
/// servidor: ninguno de estos textos le pide a la persona que los corrija.
const Map<String, String> pagoDeCuotaConSaldo = {
  'AP-CU21-01':
      'Esta cuota ya no se puede pagar: puede que ya esté pagada. Revisá tu estado.',
  'AP-CU21-02':
      'El monto de la cuota cambió. Volvé a abrir la cuota para ver lo que queda pendiente.',
  'AP-CU21-03':
      'No te alcanza el saldo para esta cuota. Recargá tu billetera e intentá de nuevo.',
  'AP-CU21-04':
      'El período de esta cuota ya cerró y no admite pagos. En el estado del grupo ves qué cuotas te quedan abiertas.',
  'AP-CU21-06': 'Esta cuota no es tuya.',
  'AP-CU21-07':
      'No pudimos confirmar la cuota con el grupo. Esperá un momento y probá de nuevo.',
};

/// CU-18 · cuenta bancaria destino (entregas.yaml). Cada texto dice qué corregir; el
/// formulario de «Cobrar mi turno» lo pega al campo que corresponde.
const Map<String, String> cuentaDestino = {
  'AP-CU18-01':
      'La cuenta tiene que estar a tu nombre. Revisá el titular y el documento.',
  'AP-CU18-03':
      'Ese número no parece de una cuenta. Revisalo: suele tener 10 dígitos o más.',
  'AP-CU18-04': 'No encontramos esa cuenta en el banco. Revisá el número.',
  'AP-CU18-05': 'La moneda no coincide con la de la cuenta. Elegí la correcta.',
  'AP-CU18-06':
      'Ya registraste el máximo de cuentas. Usá una de las que tenés o pedí ayuda a soporte.',
  'AP-CU18-19':
      'Ya lo tenés con otro banco, tipo o moneda. Usá esos datos u otra cuenta. Si la rechazamos, la corregís acá.',
  'AP-CU18-17':
      'Falta confirmar la cuenta con tu código. No cambió nada: guardala de nuevo.',
  'AP-CU18-18':
      'Esa confirmación ya no sirve. No cambió nada: guardá de nuevo y pedí otro código.',
};

/// CU-137 · orden de cobro por la calificación, al iniciar el grupo (grupos 2.0.0,
/// ADR-059). En los dos casos el grupo quedó como estaba: se puede volver a iniciar.
const Map<String, String> ordenDeCobroAlIniciar = {
  'AP-CU137-01':
      'No pudimos calcular el orden de cobro. Probá de nuevo en unos minutos.',
  'AP-CU137-02':
      'Entró alguien al grupo mientras lo iniciabas. Revisá los integrantes y probá de nuevo.',
};

/// CU-10 · recargar por QR (`AP-CU10-01..09` del contrato `nucleo-financiero`). Ninguno muestra
/// el texto crudo del servidor: dicen qué pasó y qué hacer. `AP-CU10-05` no va acá: el mismo código
/// significa cosas distintas según la operación (`contexto_de_error.dart`).
const Map<String, String> recargaPorQr = {
  'AP-CU10-01':
      'Este monto supera el límite de recarga de tu nivel. Probá con un monto menor o subí tu nivel de verificación.',
  'AP-CU10-02':
      'Con esta recarga pasarías el saldo máximo permitido. Probá con un monto menor.',
  'AP-CU10-03':
      'Todavía no verificamos tu medio de pago. Verificalo y probá de nuevo.',
  'AP-CU10-04':
      'Tu billetera no está habilitada para recargar en este momento.',
  'AP-CU10-06':
      'Falta ver el costo de la recarga. Tocá «Ver cuánto se acredita» y confirmá.',
  'AP-CU10-07':
      'El costo que viste ya no vale. Volvé a ver cuánto se acredita y confirmá.',
  'AP-CU10-08':
      'El costo que viste es de otro monto. Volvé a ver cuánto se acredita.',
  'AP-CU10-09':
      'No encontramos esa recarga. Puede que sea de otra persona o que ya no exista.',
};

/// Los catálogos por caso de uso que `errores.dart` suma a su mapa principal.
/// CU-09 · la clave de la cuenta. `-14` es la espera para sacar plata tras recuperarla.
const Map<String, String> claveDeLaCuenta = {
  'AP-CU09-02':
      'Esa contraseña no sirve: es muy corta o usa tu celular. Elegí otra.',
  'AP-CU09-03': 'Ya usaste esa contraseña antes. Elegí una nueva.',
  'AP-CU09-04':
      'Ese código no es correcto o ya no sirve. Revisalo o pedí otro.',
  'AP-CU09-14':
      'Por seguridad, sacar plata y cambiar tu autenticador quedan en pausa por un '
      'tiempo.',
  'AP-CU09-15': 'Ese pedido ya no sirve. Empezá uno nuevo.',
  'AP-CU09-16': 'Faltan fotos: tu carnet por los dos lados y tu cara.',
};

const Map<String, String> catalogadosPorCaso = {
  ...claveDeLaCuenta,
  'AP-CU01-17': 'Esa fecha de nacimiento no puede ser. Revisala.',
  'AP-CU01-18': 'Todavía no tenés la edad para abrir una cuenta.',
  'AP-CU01-19': 'Escribí tu nombre y tu apellido como figuran en tu documento.',
  ...recargaPorQr,
  ...pagoPorQr,
  ...pagoDeCuota,
  ...retiroDeSaldo,
  ...pagoDeCuotaConSaldo,
  ...cuentaDestino,
  ...ordenDeCobroAlIniciar,
  ...erroresDeGrupos,
};

/// Rechazos de negocio que dicen qué pasó **y qué puede hacer la persona** (H7.S1.M1). La
/// pista sale de algo que la app ya dice: la billetera se activa al confirmar la identidad
/// (pantalla de verificación), y un reenvío agotado se vuelve a intentar más tarde.
/// `AP-CU13-01`: con TEST real, la cuenta que la app consulta no existe (422) y se leía como
/// falla del servidor.
const Map<String, String> rechazosConPista = {
  'AP-CU13-01':
      'Tu billetera todavía no está activa. Se activa cuando confirmamos tu identidad.',
  'AP-CU69-04':
      'Ya reenviaste esta invitación demasiadas veces. Probá de nuevo más tarde.',
};

/// Lo que `errores.dart` busca después de su propio catálogo: las fallas de la base, los
/// rechazos con pista y los rechazos de la tienda de aliados (CU-139).
const Map<String, String> catalogoAparte = {
  // CU-134: una ruta que el servidor no abre a una cuenta suspendida. Nunca dice por qué está así.
  'AP-SEG-02':
      'Por ahora no podés hacer esto. En el inicio ves qué podés hacer mientras revisamos tu cuenta.',
  ...fallasDeLaBase,
  ...rechazosConPista,
  ...erroresDeLaTienda,
  ...retiroDelGrupo,
};
