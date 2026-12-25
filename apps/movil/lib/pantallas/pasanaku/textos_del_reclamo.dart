/// CU-52 · Los textos del reclamo formal, en voz de marca.
abstract final class TextosDelReclamo {
  static const titulo = 'Hacer un reclamo';
  static const queEs =
      'Un reclamo formal queda registrado con un número, y tenemos un plazo para responderte que fija la norma.';
  static const prefieroConsultar = '¿Es una consulta o necesitás una mano?';
  static const prefieroConsultarDetalle =
      'Escribile a soporte y lo conversamos en la app. Podés reclamar igual después.';
  static const consultar = 'Pedir ayuda';
  static const motivo = '¿Qué querés reclamar?';
  static const motivoEjemplo = 'Elegí el motivo';
  static const producto = '¿Sobre qué es?';
  static const productoEjemplo = 'Mi billetera, un pago con QR…';
  static const descripcion = 'Contanos qué pasó';
  static const descripcionAyuda =
      'Cuándo fue, qué esperabas y qué te gustaría que hagamos. No escribas tu contraseña ni códigos.';
  static const monto = 'Importe que reclamás (opcional)';
  static const enviar = 'Enviar reclamo';
  static const faltaMotivo = 'Elegí el motivo.';
  static const faltaProducto = 'Contanos sobre qué es.';
  static const faltaDescripcion = 'Contanos qué pasó.';
  static const listoTitulo = 'Registramos tu reclamo';
  static const numero = 'Número de reclamo';
  static const plazo = 'Te respondemos hasta el';
  static const guardalo =
      'El número identifica tu reclamo. Lo encontrás en «Mis reclamos», con la respuesta.';
  static const segundaInstanciaTitulo = 'Si la respuesta no te convence';
  static const segundaInstancia =
      'Podés pedir una segunda instancia, y después acudir a la ASFI.';
  static const copiar = 'Copiar el número';
  static const copiado = 'Número copiado';
  static const volver = 'Volver a Ayuda';

  // Mis reclamos
  static const mios = 'Mis reclamos';
  static const cargandoMios = 'Cargando tus reclamos';
  static const sinReclamosTitulo = 'Todavía no hiciste ningún reclamo';
  static const sinReclamos =
      'Cuando hagas uno, acá vas a ver su número, el plazo y la respuesta.';
  static const verMas = 'Ver más reclamos';
  static const sinMas = 'No pudimos traer más reclamos. Probá de nuevo.';
  static const ingresado = 'Lo hiciste el';
  static const importe = 'Importe que reclamás:';
  static const respondido = 'Te respondimos el';
  static const respuesta = 'Nuestra respuesta';
  static const prorrogado = 'Necesitamos más tiempo: esta es la fecha nueva.';
  static const vencidoTitulo = 'Se pasó el plazo para responderte';
  static const vencido =
      'Tu reclamo sigue abierto. Podés pedir una segunda instancia, y después acudir a la ASFI.';
  static String dias(int n) => n == 1 ? '1 día hábil' : '$n días hábiles';
}
