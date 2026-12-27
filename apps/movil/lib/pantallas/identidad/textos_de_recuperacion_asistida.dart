import 'dominio/recuperacion_asistida.dart' show FotoDeRecuperacion;

/// Los textos de recuperar la cuenta con ayuda (CU-09 §4b). Como en la clave olvidada, nunca se
/// afirma que la cuenta existe: el servidor tampoco lo dice.
abstract final class TextosDeAsistida {
  static const cabecera = 'Recuperar con ayuda';
  static const abriendo = 'Buscando tu pedido…';

  static const datosTitulo = 'Te ayudamos a volver';
  static const datosExplicacion =
      'Si cambiaste de teléfono o perdiste tu correo, revisamos tu identidad. '
      'Vas a necesitar tu carnet y un correo que puedas abrir ahora.';
  static const correoNuevo = 'Tu correo de ahora';
  static const correoNuevoAyuda = 'Ahí te mandamos los códigos.';
  static const sinAutenticador = 'También perdí mi aplicación de códigos';
  static const seguir = 'Mandarme el código';
  static const siguiendo = 'Mandando el código…';
  static const datosBloqueo =
      'Completá tu celular o correo de siempre y tu correo de ahora.';

  static const codigoTitulo = 'Revisá tu correo';
  static String codigoExplicacion(String correo) =>
      'Mandamos un código de 8 dígitos a $correo. Mirá también en Spam.';
  static const codigo = 'Código de 8 dígitos';
  static const confirmar = 'Confirmar mi correo';
  static const confirmando = 'Confirmando…';
  static const codigoBloqueo = 'Escribí los 8 números del código.';
  static const otroCorreo = 'Usar otro correo';

  static const fotosTitulo = 'Mostranos que sos vos';
  static const fotosExplicacion =
      'Son tres fotos. Solo las ve el equipo que revisa tu identidad.';
  static String foto(FotoDeRecuperacion f) => switch (f) {
    FotoDeRecuperacion.anverso => 'Carnet, adelante',
    FotoDeRecuperacion.reverso => 'Carnet, atrás',
    FotoDeRecuperacion.selfie => 'Tu cara',
  };
  static String consejo(FotoDeRecuperacion f) => switch (f) {
    FotoDeRecuperacion.anverso => 'Que se lean tu nombre y tu número.',
    FotoDeRecuperacion.reverso => 'Sin reflejos y entera.',
    FotoDeRecuperacion.selfie => 'De frente, con luz y sin lentes.',
  };
  static const recibida = 'Recibida';
  static const tomar = 'Tomar foto';
  static const cambiar = 'Cambiar';
  static const enviar = 'Mandar a revisión';
  static const enviando = 'Mandando…';
  static const fotosBloqueo = 'Faltan fotos.';

  static const actualizar = 'Ver si hay novedades';
  static const actualizando = 'Consultando…';
  static const pedirCodigo = 'Elegir mi contraseña nueva';
  static const empezar = 'Empezar de nuevo';

  static (String, String) seguimiento(
    String estado,
    String? cuando, {
    String? equipoHasta,
    int? faltanVerla,
  }) => switch (estado) {
    'EN_REVISION' => (
      'Estamos revisando tu pedido',
      'Dos personas del equipo miran tus fotos. Volvé a esta pantalla para ver '
          'cómo sigue: no hace falta que mandes otro pedido.',
    ),
    'EN_VIVO' => (
      'Tenemos que verte',
      'Alguien con acceso a la cuenta frenó tu pedido más de una vez. '
          '${faltanVerla == 1 ? 'Falta que te vea una persona más' : 'Falta que te vean dos personas'} '
          'del equipo, por videollamada o en una oficina: te escriben a tu correo de ahora. '
          'Tienen ${equipoHasta == null ? 'siete días' : 'hasta el $equipoHasta'}. Tené tu carnet a mano.',
    ),
    'EN_ESPERA' => (
      'Tu pedido está aprobado',
      'Por seguridad hay que esperar. Vas a poder elegir tu contraseña desde el '
          '${cuando ?? 'final de la espera'}.',
    ),
    'LISTA' => (
      'Ya podés volver a tu cuenta',
      'Te mandamos un código a tu correo de ahora para elegir la contraseña.',
    ),
    'COMPLETADA' => (
      'Recuperaste tu cuenta',
      'Ingresá con tu contraseña nueva.',
    ),
    'RECHAZADA' => (
      'No pudimos confirmar que sos vos',
      'Podés empezar de nuevo con fotos más claras, o escribirnos por soporte.',
    ),
    'FRENADA' => (
      'El pedido se frenó',
      'Alguien con acceso a la cuenta lo detuvo. Escribinos por soporte.',
    ),
    _ => ('El pedido venció', 'Pasó demasiado tiempo. Empezá uno nuevo.'),
  };

  // La dueña, con su sesión.
  static const frenoCabecera = 'Recuperación de tu cuenta';
  static const frenoTitulo = '¿Fuiste vos?';
  static String frenoExplicacion(String cuando) =>
      'Alguien pidió recuperar tu cuenta con otro correo. Si no lo frenás, va a poder '
      'entrar desde el $cuando.';
  static const noFuiYo = 'No fui yo: frenarla';
  static const frenando = 'Frenando…';
  static const fuiYo = 'Fui yo';
  static const frenada = 'Listo, la frenamos';
  static const frenadaDetalle =
      'Nadie va a entrar con ese pedido. Cambiá tu contraseña si creés que alguien la sabe.';
  static const enManosDelEquipo = 'Lo va a resolver el equipo';
  static String enManosDelEquipoDetalle(String? cuando) =>
      'Es la segunda vez que se frena. Falta que dos personas comprueben en vivo quién es: '
      'tienen ${cuando == null ? 'siete días' : 'hasta el $cuando'}. Podés seguir usando tu '
      'cuenta. Mientras la revisan, sacar plata puede quedar en pausa: ver, cargar saldo y '
      'pagar tu cuota, no. Si sos vos, escribinos por soporte.';
  static const cambiarClave = 'Cambiar mi contraseña';
  static const nadaTitulo = 'Tu cuenta está tranquila';
  static const nadaDetalle = 'Nadie está pidiendo recuperarla con otro correo.';
  static const reintentar = 'Probar de nuevo';
}
