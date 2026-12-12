/// Textos de la inscripción del segundo factor (es-BO, voseo). Ninguno trae la semilla ni un código.
abstract final class TextosSegundoFactor {
  static const titulo = 'Activá tu segundo factor';
  static const explicacion =
      'Es un código de 6 números que cambia cada 30 segundos. Lo vas a pedir cada vez que retires plata.';
  static const empezar = 'Empezar';
  static const preparando = 'Preparando tu clave…';
  static const paso1 = '1. Cargá esta clave en tu app de autenticación';
  static const paso1Detalle =
      'Abrí tu app (Google Authenticator, Authy u otra), elegí «Agregar cuenta» e ingresá esta clave. La ves una sola vez.';
  static const etiquetaClave = 'Clave de tu segundo factor';
  static const copiarClave = 'Copiar clave';
  static const claveCopiada = 'Clave copiada';
  static const abrirApp = 'Abrir mi app de autenticación';
  static const paso2 = '2. Escribí el código que muestra tu app';
  static const etiquetaCodigo = 'Código de tu app de autenticación';
  static const confirmar = 'Activar segundo factor';
  static const confirmando = 'Activando…';
  static const listoTitulo = 'Tu segundo factor está activo';
  static const listoDetalle =
      'Ya podés confirmar retiros con el código de tu app. Volvé a tu retiro: lo que escribiste se mantiene.';
  static const volver = 'Volver';

  static const tituloYaInscripto = 'Ya tenés un segundo factor';
  static const detalleYaInscripto =
      'Para cambiarlo hablá con soporte desde Ayuda: por seguridad no se cambia desde acá.';
  static const tituloCodigoIncorrecto = 'Ese código no es el correcto';
  static const detalleCodigoIncorrecto =
      'Mirá el código actual de tu app (cambia cada 30 segundos) y escribilo de nuevo.';
  static const tituloEnrolamientoVencido = 'Este paso ya no sirve';
  static const detalleEnrolamientoVencido =
      'Empezá de nuevo para recibir una clave nueva.';
  static const tituloSinConexion = 'Sin conexión';
  static const detalleSinConexion =
      'No pudimos completar el paso. Cuando vuelva la señal, probá de nuevo.';
  static const tituloOtra = 'No pudimos activar tu segundo factor';
  static const detalleOtra =
      'Probá de nuevo en un momento. Si sigue igual, escribinos desde Ayuda.';
}
