/// Los textos de los pasos del alta (CU-01) y de la consulta de contratos de CU-05.
///
/// Viven aparte de [TextosIdentidad] y no por gusto: ese archivo junta los textos de
/// las trece pantallas del dominio y ya pasaba las doscientas líneas que el gate del
/// frontend permite. El corte no es arbitrario — lo que está acá es lo que se lee
/// mientras se crea una cuenta, y solo lo leen los pasos del asistente.
class TextosDelAlta {
  // «Saltar por ahora» en el paso del carnet (2026-10-17).
  static const saltarTitulo = '¿Preferís verificar tu identidad después?';
  static const saltarDetalle =
      'Podés crear tu cuenta ahora y conocer AportaYa. Te vamos a pedir tu carnet '
      'cuando quieras mover dinero o entrar a un pasanaku.';
  static const saltarBoton = 'Saltar por ahora';

  TextosDelAlta._();

  // Una línea de contexto por paso (H6.S3.M4). Solo dice lo que el paso hace de verdad:
  // el carnet se puede dejar para después y el monto estimado se puede dejar vacío.
  static const introDocumento =
      'Te pedimos el número de tu carnet y una foto de los dos lados, más una foto de tu '
      'cara. Si no lo tenés a mano, lo podés dejar para después.';
  static const introDatos =
      'Escribilos como figuran en tu carnet: en el paso siguiente los revisás.';
  static const introActividad =
      'Contanos de dónde sale la plata y a qué te dedicás. Con una línea alcanza.';

  // Paso 2: la contraseña. Las reglas son las que aplica el servidor
  // (`PoliticaDeClave`), no unas inventadas acá.
  static const claveIntro =
      'Con esta contraseña vas a entrar a tu billetera. Elegí una que puedas '
      'recordar y que no uses en otro lado.';
  static const claveNueva = 'Contraseña';
  static const claveAyuda = 'Ocho caracteres o más.';
  // H6 (2026-12-04): Pablo pide repetirla para validar que es la correcta.
  static const claveRepetida = 'Repetí la contraseña';
  static const claveRepetidaAyuda = 'Escribila igual que arriba.';
  // Nombre accesible del ojo del segundo campo: «Mostrar la contraseña repetida».
  static const claveRepetidaOjo = 'la contraseña repetida';
  static const claveRepetidaFalta = 'Repetí la contraseña para confirmarla.';
  static const claveNoCoincide =
      'No coincide con la de arriba. Revisá las dos con el ojo.';
  static const ejemploPrimerNombre = 'Ej.: María';
  static const ejemploSegundoNombre = 'Ej.: Fernanda';
  static const ejemploApellidoPaterno = 'Ej.: Mendoza';
  static const ejemploApellidoMaterno = 'Ej.: Quispe';
  static const ejemploTelefono = '71234567';
  static const ejemploCorreo = 'tu@correo.com';
  static const ejemploContrasena = 'Mínimo 8 caracteres';
  static const ejemploNumeroDocumento = 'Ej.: 8452136';
  static const ejemploCodigo = '6 dígitos';
  static const claveCorta = 'Todavía es corta: tienen que ser ocho o más.';
  static const claveConTelefono =
      'No uses tu celular adentro de la contraseña.';
  static const claveConDocumento =
      'No uses tu número de documento adentro de la contraseña.';
  static const claveAvisoTitulo = 'Nadie de AportaYa te la va a pedir';
  static const claveAvisoDetalle =
      'Ni por teléfono, ni por correo, ni por WhatsApp. Quien te la pida está '
      'intentando estafarte.';

  static const origenDeFondos = 'Origen de los fondos';
  static const origenDeFondosAyuda =
      'De dónde sale la plata que vas a mover por acá.';
  static const origenFalta = 'Elegí de dónde salen tus fondos.';
  static const origenDetalle = 'Contanos de dónde';
  static const origenDetalleAyuda =
      'Una línea alcanza: «venta de mi moto», «premio de una rifa».';
  static const origenDetalleFalta = 'Escribí de dónde salen tus fondos.';
  static const actividadEconomica = 'Actividad económica';
  static const actividadEconomicaAyuda = 'A qué te dedicás hoy.';
  static const actividadFalta = 'Elegí a qué te dedicás.';
  static const actividadDetalle = '¿Cuál?';
  static const actividadDetalleAyuda = 'Escribila en pocas palabras.';
  static const actividadDetalleFalta = 'Escribí a qué te dedicás.';
  static const elegirOpcion = 'Elegir';
  static const montoMensualEstimado = 'Monto mensual estimado';
  static const montoMensualAyuda =
      'Cuánto calculás mover por mes. Es una estimación, no un límite: '
      'podés dejarlo vacío si todavía no sabés.';
  static const montoInvalido = 'Escribí un monto mayor a cero, o dejalo vacío.';

  static const contratosCargando = 'Buscando el contrato vigente…';
  static const contratosSinRespuesta =
      'No pudimos traer el contrato vigente. Sin él no se puede abrir la cuenta: '
      'revisá tu conexión y volvé a intentar.';
  static const contratosIncompletos =
      'El servidor no está publicando los tres documentos que hay que aceptar. '
      'No es algo que puedas resolver desde acá: escribinos a soporte.';
  static const reintentar = 'Volver a intentar';
  static const altaEnviando = 'Creando tu cuenta…';
  static const avisoLeerContrato = 'Deslizá hasta el final para poder aceptar.';
  static const contratoLeido =
      'Leíste el contrato completo. Ya podés aceptarlo.';
  static const aceptoContrato = 'Acepto el contrato de adhesión';
  static const aceptoTarifario = 'Acepto el tarifario vigente';
  static const aceptoTratamientoDatos =
      'Acepto el tratamiento de mis datos personales';
  static const aceptarYContinuar = 'Aceptar y continuar';
}

/// El paso del código. La app no sabe, ni debe decir, si el correo ya tiene cuenta:
/// estos textos se muestran igual en los dos casos y no afirman que el código salió.
/// El celular confirmado por WhatsApp (ADR-100).
class TextosDelCelular {
  static const opcion = 'Celular (WhatsApp)';
  static const opcionCorreo = 'Correo';
  static const solo = 'Te mandamos el código por WhatsApp a ese número.';
  static const titulo = 'Revisá tu WhatsApp';
  static const buscaEn = 'Te mandamos un código de seis dígitos al';
  static const usarCorreo = 'Usar mi correo';
  static const confirmado = 'Celular confirmado.';
  static const sinEnvio = 'No pudimos enviar el código. Probá de nuevo.';
  static const sinComprobar = 'No pudimos comprobar el código. Probá de nuevo.';
  static String reenviarEn(int segundos) =>
      'Podés pedir otro código en $segundos segundos';
}

class TextosDelCodigoDeAlta {
  static const confirmacionVencida =
      'La confirmación del código venció. Pedí uno nuevo y seguí: lo que '
      'cargaste se conserva.';
  static const titulo = 'Revisá tu correo';
  static const buscaEn = 'Buscá el código de seis dígitos en';
  static const buscaEnSms = 'Buscá el código de seis dígitos en el SMS al';
  static const revisaSpam = 'Revisá también spam o correo no deseado.';
  static const yaTenesCuenta = '¿Ya tenés cuenta con este correo?';
  static const sinConexion =
      'No hay conexión. Revisá tu señal y probá de nuevo.';
}
