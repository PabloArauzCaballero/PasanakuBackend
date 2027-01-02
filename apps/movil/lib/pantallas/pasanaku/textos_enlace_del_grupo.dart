/// Textos del enlace del grupo (CU-69, 2026-10-19): el organizador comparte un enlace
/// —o su QR— y cada persona pide unirse; el organizador la acepta o la rechaza.
class TextosEnlaceDelGrupo {
  TextosEnlaceDelGrupo._();

  // Organizador
  static const titulo = 'Invitar al grupo';
  static const sinEnlaceTitulo = 'Un enlace para todo el grupo';
  static const sinEnlaceDetalle =
      'Compartilo por WhatsApp o mostrá su QR. Sirve 7 días o hasta que se llene el grupo.';
  static const crearEnlace = 'Crear enlace del grupo';
  static const preparando = 'Preparando la invitación…';
  static const qrEtiqueta = 'Código QR para unirse al grupo';
  static const porQr = 'Por QR';
  static const porQrDetalle =
      'Mandá esta imagen al grupo de WhatsApp. Quien la reciba la guarda y la sube '
      'en Aporteo: Grupos → Unirse a un grupo.';
  static const compartirQr = 'Compartir QR por WhatsApp';
  static const porEnlaceTitulo = 'Por enlace';
  static const porEnlaceDetalle =
      'Quien lo reciba lo copia y lo pega en Aporteo: Grupos → Unirse a un grupo.';
  static const compartirEnlace = 'Compartir enlace por WhatsApp';
  static const noSePudoArmarQr =
      'No pudimos preparar la imagen del QR. Compartí el enlace.';
  static String mensajeDelQr(String? nombreDelGrupo) {
    final grupo = nombreDelGrupo == null || nombreDelGrupo.trim().isEmpty
        ? 'mi pasanaku'
        : 'mi pasanaku «${nombreDelGrupo.trim()}»';
    return 'Te invito a $grupo en Aporteo. Guardá esta imagen y subila en '
        'Grupos → Unirse a un grupo.';
  }

  static String vence(String cuando) =>
      'Sirve hasta el $cuando o hasta que se llene el grupo.';
  static const compartirPorWhatsApp = 'Compartir por WhatsApp';
  static const compartirConOtraApp = 'Compartir con otra app';
  static const copiarEnlace = 'Copiar enlace';
  static const enlaceCopiado = 'Enlace copiado.';
  static const verSolicitudes = 'Ver quién pidió unirse';
  static const generarOtro = 'Crear un enlace nuevo';
  static const generarOtroConfirmar =
      'El enlace anterior deja de servir. Quien lo tenga ya no va a poder pedir unirse.';
  static const anular = 'Anular el enlace';
  static const anularConfirmar =
      'Nadie más va a poder pedir unirse con este enlace. Podés crear otro cuando quieras.';
  static const confirmar = 'Sí, seguir';
  static const cancelar = 'Cancelar';
  static const anulado = 'Listo, el enlace ya no sirve.';
  static const invitarAUnNumero = 'Invitar a un número en particular';
  static const noSePudoAbrir =
      'No pudimos abrir esa app. Copiá el enlace y pegalo en el chat que quieras.';

  // Solicitudes
  static const tituloSolicitudes = 'Quién pidió unirse';
  static const tituloSinSolicitudes = 'Nadie pidió unirse todavía';

  /// El servidor manda la compatibilidad con el grupo, de 0 a 1: no es la reputación de la
  /// persona. Fuera de ese rango no se sabe qué es y no se muestra.
  static String? compatibilidad(String? p) {
    final v = double.tryParse(p ?? '');
    return v == null || v < 0 || v > 1
        ? null
        : 'Coincide con el grupo en un ${(v * 100).round()} %';
  }

  static String cuposPedidos(int n) => n == 1 ? '1 cupo' : '$n cupos';
  static const sinSolicitudes =
      'Cuando alguien abra el enlace o el QR del grupo y pida unirse, aparece acá para que decidas.';
  static const sinNombre = 'Persona todavía sin nombre';
  static const porEnlace = 'Pidió con el enlace del grupo';
  static String pidioEl(String cuando) => 'Pidió el $cuando';
  static const aceptar = 'Aceptar';
  static const rechazar = 'Rechazar';

  /// Con varios pedidos en la lista, el lector de pantalla dice a quién.
  static String aceptarA(String nombre) => 'Aceptar a $nombre';
  static String rechazarA(String nombre) => 'Rechazar a $nombre';
  static const aceptada = 'Aceptada: ya tiene su cupo en el grupo.';
  static const rechazada = 'Solicitud rechazada.';

  // Admisión humana obligatoria: quien organiza recomienda y el equipo resuelve.
  static const decideElEquipo =
      'En este grupo el ingreso lo decide el equipo de Aporteo. Mandales tu recomendación.';
  static const recomendarAceptar = 'Recomendar';
  static const recomendarRechazar = 'No recomendar';
  static String recomendarA(String nombre) => 'Recomendar a $nombre';
  static String noRecomendarA(String nombre) => 'No recomendar a $nombre';
  static const recomendacionEnviada = 'Listo. El equipo revisa y decide.';
  static const yaHayRecomendacion =
      'Ya hay una recomendación enviada. Ahora lo decide el equipo.';
  static String yaRecomendaste({required bool aceptar}) => aceptar
      ? 'Recomendaste aceptar. Ahora lo decide el equipo.'
      : 'Recomendaste no aceptar. Ahora lo decide el equipo.';

  // Quien recibe el enlace
  static const tituloUnirse = 'Te invitaron a un pasanaku';
  static String aporte(String monto, String periodicidad) =>
      'Aporte de $monto · ${periodicidad.toLowerCase()}';
  static String cuposLibres(int n) =>
      n == 1 ? 'Queda 1 cupo libre' : 'Quedan $n cupos libres';
  static const grupoLleno =
      'Este grupo ya está completo. Pedile al organizador que te avise si se libera un cupo.';
  static const pedirUnirme = 'Pedir unirme';
  static const avisoDeDatos =
      'El organizador ve tu nombre completo para saber quién sos, y decide si te acepta.';
  // Sin «le avisamos»: el pedido queda en la lista del organizador, nadie lo notifica.
  static const pedidoEnviado =
      'Listo, tu pedido está en la lista del organizador';
  static const pedidoEnviadoDetalle =
      'Lo ve en «Quién pidió unirse» y decide si te acepta. Cuando te acepte, el grupo '
      'aparece en «Grupos».';
  static const yaPediste = 'Ya pediste unirte a este grupo';
  static const yaPedisteDetalle =
      'Tu pedido está esperando la respuesta de quien organiza. No hace falta que pidas de nuevo.';
  static const verMisGrupos = 'Ir a mis grupos';
  static const verificarPrimero =
      'Para pedir unirte a un grupo con plata necesitamos verificar tu identidad.';
  static const verificarMiIdentidad = 'Verificar mi identidad';
  static const enlaceInvalido =
      'Este enlace ya no sirve: venció o el organizador lo cambió. Pedile uno nuevo.';
  static const pedidoNoEnviado = 'No pudimos enviar tu pedido. Probá de nuevo.';
  static const pedidoNoAceptado =
      'Este grupo no acepta tu pedido por ahora. Preguntale a quien organiza qué te falta para entrar.';

  // El enlace que venció o anularon (UX-M-05): no se reintenta, se pide otro.
  static const enlaceYaNoSirveTitulo = 'Este enlace ya no sirve';
  static const enlaceYaNoSirveDetalle = 'Pedile uno nuevo a quien organiza.';
  static const escanearOtroQr = 'Escanear otro QR';

  // Lo que la invitación dice y lo que no (UX-M-13).
  static String invitacionSirveHasta(String cuando) =>
      'Esta invitación sirve hasta el $cuando.';
  static const loQueFaltaSaber =
      'La invitación no dice cuántos turnos tiene el grupo, cuándo empieza, qué día se '
      'cobra ni quién lo organiza. Preguntáselo a quien te mandó el enlace antes de pedir.';
}

/// «Unirse a un grupo» (2026-10-20): con la imagen del QR que llegó por WhatsApp o con
/// el enlace pegado. La app valida el código con el servidor antes de pedir unirse.
class TextosUnirseAUnGrupo {
  TextosUnirseAUnGrupo._();

  static const titulo = 'Unirse a un grupo';
  static const ayuda =
      'Pedile al organizador el QR o el enlace del grupo. Después él decide si te acepta.';
  static const conQr = 'Con el QR';
  static const conQrDetalle =
      'Elegí de tu galería la imagen del QR que te mandaron por WhatsApp.';
  static const subirQr = 'Subir la imagen del QR';
  static const conEnlace = 'Con el enlace';
  static const enlaceEtiqueta = 'Enlace del grupo';
  static const buscar = 'Buscar el grupo';
  static const usarCamara = 'Escanear con la cámara';
  static const sinQr =
      'No encontramos un QR en esa imagen. Probá con otra o pegá el enlace.';
  static const qrAjeno = 'Ese QR no es de un grupo de Aporteo.';
  static const enlaceVacio = 'Pegá el enlace que te mandó el organizador.';
  static const enlaceAjeno =
      'Ese enlace no es de un grupo de Aporteo. Copialo entero del mensaje del organizador.';
}
