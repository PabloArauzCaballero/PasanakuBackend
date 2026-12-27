/// La entrada de las pantallas de trámite del perfil (`IntroDePantalla`, ADR-053), el
/// botón principal de cada una y el motivo de cada botón apagado. Cada texto describe
/// lo que la pantalla ya hace: no promete nada que el servidor no confirme.
abstract final class TextosDeTramites {
  static const contrasenaTitulo = 'Elegí una contraseña nueva';
  static const contrasenaExplicacion =
      'Primero escribí la que usás hoy. La nueva necesita 10 caracteres o más, '
      'al menos un número y ningún espacio.';
  static const contrasenaBloqueo =
      'Escribí tu contraseña actual y una nueva que cumpla las reglas.';
  static const contrasenaGuardar = 'Guardar contraseña nueva';
  static const contrasenaCorta = 'Diez caracteres como mínimo.';
  static const contrasenaActualNoCoincide =
      'No es la actual. ¿Ya usás la nueva?';
  static const contrasenaServidorOcupado =
      'No se guardó: hay mucha gente a la vez. Probá de nuevo en unos segundos.';
  static String contrasenaEspera(String? desde) =>
      'Probaste varias veces con otra contraseña. Volvé a intentar '
      '${desde == null ? 'más tarde' : 'desde el $desde'}.';
  static const contrasenaEsperaDetalle =
      'Si no recordás la actual, cerrá la sesión desde tu perfil y tocá «¿Olvidaste tu contraseña?». '
      'Por ahí no hay que esperar para entrar, pero por seguridad las salidas de dinero quedan '
      'en pausa unas 24 horas.';
  static const contrasenaLista = 'Tu contraseña cambió';
  static const contrasenaListaDetalle =
      'Desde ahora entrás con la nueva. En tus otros dispositivos se cerró la sesión.';
  static const contrasenaListaCierraEsta =
      'Se cierra la sesión en todos tus dispositivos, también en este. Volvé a entrar con la nueva.';
  static const contrasenaVolverAEntrar = 'Volver a entrar';
  static const contrasenaVolver = 'Volver a mi perfil';
  static const contrasenaEnDuda = 'No sabemos si se guardó';
  static const contrasenaEnDudaDetalle =
      'No nos llegó la respuesta. Tu contraseña puede ser la de antes o la nueva: '
      'cuando vuelvas a ingresar, probá las dos.';

  // La baja se cuenta sin culpa y sin esconder la salida: qué pasa, qué hace falta
  // antes, y un botón que dice exactamente lo que hace. Se confirma una vez más en la
  // hoja, con «Cancelar» al lado.
  static const bajaTitulo = 'Antes de dar de baja tu cuenta';
  static const bajaExplicacion =
      'Revisá qué pasa con tu cuenta. Después lo confirmás una vez más.';
  static const bajaConsecuencia = 'Tu cuenta queda inhabilitada';
  static const bajaCondicion =
      'Si tenés saldo o cupos activos, primero hay que resolverlos.';
  static const bajaBoton = 'Dar de baja mi cuenta';
  static const bajaEnviando = 'Enviando tu pedido…';
  static const bajaListaTitulo = 'Recibimos tu pedido de baja';
  static const bajaListaDetalle =
      'Tu cuenta queda inhabilitada. Si cambiás de idea, escribinos a soporte.';
  static const bajaSaldoTitulo = 'Todavía tenés saldo en tu billetera';
  static const bajaSaldoDetalle =
      'Retirá o transferí el saldo y volvé a pedir la baja.';
  static const bajaCuposTitulo = 'Todavía tenés cupos activos';
  static const bajaCuposDetalle = 'Terminá tus grupos y volvé a pedir la baja.';
  static const bajaNoDisponibleTitulo =
      'La baja todavía no se puede pedir desde la app';
  static const bajaNoDisponibleDetalle =
      'Escribinos desde Ayuda y lo resolvemos con vos. No se cambió nada en tu cuenta.';
  static const bajaFalloTitulo = 'No pudimos enviar tu pedido';
  static const bajaFalloDetalle =
      'No se cambió nada en tu cuenta. Revisá tu conexión y probá de nuevo.';
  static const bajaReintentar = 'Probar de nuevo';
  static const bajaVolver = 'Volver al perfil';

  static const dispositivosTitulo = '¿No fuiste vos?';
  static const dispositivosExplicacion =
      'Si no reconocés un ingreso o un dispositivo, cambiá tu contraseña ahora: '
      'eso cierra la sesión en todos los demás dispositivos. Si fuiste vos, no '
      'tenés que hacer nada.';
  static const dispositivosSinLista =
      'La lista de tus dispositivos todavía no se puede ver desde la app.';
  static const dispositivosCambiar = 'Cambiar mi contraseña';
  static const dispositivosSeguir = 'Fui yo, ir al inicio';

  static const pepCabecera = 'Verificación adicional';
  static const pepTitulo = 'Una pregunta de cumplimiento';
  static const pepExplicacion = 'Respondé lo que corresponda a tu caso.';
  static const pepNo = 'No';
  static const pepSi = 'Sí';
  static const pepBloqueo = 'Elegí «Sí» o «No» para seguir.';
  static const pepFaltaDetalle = 'Completá el cargo y la institución.';
  static const pepConfirmar = 'Confirmar respuesta';
  static const pepCargo = 'Cargo';
  static const pepInstitucion = 'Institución';
  static const pepDeQuien = 'Tuyo o de tu familiar o allegado.';
  static const pepLista = 'Registramos tu respuesta';
  static const pepListaDetalle =
      'Registrarla no sube tu nivel de verificación.';
  static const pepOtraVez = 'Mi situación cambió';
  static const pepVolver = 'Listo';
  static const pepEnDuda = 'No sabemos si tu respuesta quedó registrada';
  static const pepEnDudaDetalle =
      'No nos llegó la confirmación. Volvé a confirmarla: mandar lo mismo dos '
      'veces no cambia nada en tu cuenta.';
  static const pepSinSesion =
      'Tu sesión se cerró. Volvé a entrar y probá de nuevo.';
}
