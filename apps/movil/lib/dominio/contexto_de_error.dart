/// Algunos códigos CU-01 se reutilizan por contrato en operaciones distintas.
/// El endpoint permite traducirlos sin mostrar a la persona un error de otro flujo.
enum ContextoErrorApi {
  general,
  registro,
  verificacionCorreo,

  /// `POST /grupos`: el 403 significa que la cuenta todavía no es organizador.
  crearGrupo,

  /// `GET /usuarios/{id}/verificacion`: el 403 llega mientras la cuenta recién
  /// creada todavía no tiene sesión.
  estadoDeVerificacion,

  /// `POST /recargas-de-prueba/{ordenId}/pago`: el 422 es una orden que no se pudo
  /// confirmar (vencida, ya cerrada o sin QR de prueba).
  pagoDeRecargaDePrueba,

  /// `POST /usuarios/{id}/documentos`: las fotos del expediente. F1.L4.M13: tras un alta con datos que ya tenían
  /// cuenta no hay expediente abierto, y el servidor no lo dice antes; este rechazo es el paso que lo explica.
  /// F1.L4.M20: el 409 es un expediente ya resuelto, cuya evidencia no se reemplaza.
  subidaDeExpediente,

  /// `POST /billetera/transferencias` y su consulta de destino: comparten códigos con pagar por QR, y
  /// ahí `AP-CU12-02` es «no podés pagarte a vos», no «esa persona no está».
  transferencia,
}

/// Campos que el contrato permite deducir sin interpretar el `detalle` opaco.
enum CampoDeErrorApi {
  contrasena,
  fechaExpiracion,
  nombres,
  apellidos,
  fechaNacimiento,
}

/// El texto de un rechazo que depende de dónde ocurrió, o `null` si no hay uno propio.
String? mensajePorContexto(int? estado, ContextoErrorApi contexto) {
  if (contexto == ContextoErrorApi.pagoDeRecargaDePrueba && estado == 422) {
    return 'No pudimos confirmar esta recarga. '
        'Si pasó mucho tiempo, empezá una recarga nueva.';
  }
  if (contexto == ContextoErrorApi.subidaDeExpediente && estado == 422) {
    return 'No pudimos asociar tus fotos a un registro abierto. Si ya tenías '
        'una cuenta con estos datos, ingresá con ella. Si no, escribinos a '
        'soporte y lo resolvemos.';
  }
  if (estado != 403) return null;
  return switch (contexto) {
    ContextoErrorApi.crearGrupo =>
      'Para crear un grupo necesitás estar habilitado como organizador. '
          'Mientras tanto, podés sumarte a un grupo con una invitación.',
    ContextoErrorApi.estadoDeVerificacion =>
      'Tu cuenta está en verificación. Ingresá con tu celular y tu '
          'contraseña para ver cómo avanza.',
    _ => null,
  };
}
