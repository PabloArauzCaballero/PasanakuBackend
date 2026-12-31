import 'dominio/mi_cobro.dart';
import 'dominio/puerto_del_cobro.dart';

/// Textos de «Cobrar mi turno» (M-01). Sin jerga contable: la persona ve «pozo»,
/// «descuentos» y «te llega», no «bolsa bruta» ni «deducción».
abstract final class TextosDelCobro {
  static const titulo = 'Cobrar mi turno';
  static const accionDesdeElGrupo = 'Cobrar mi turno';
  static const cargando = 'Buscando tu cobro';

  static const sinTurnoTitulo = 'Todavía no hay turnos';
  static const sinTurno =
      'Tu turno aparece cuando el grupo tenga su orden de cobro. '
      'Mientras tanto, dejá lista la cuenta donde vas a cobrar.';

  static String tuTurno(int n) => 'Tu turno es el $n';

  /// `entregas` 2.4.0 manda `turnoId` sin `turnoNumero`: hay turno, pero el número no se inventa.
  static const turnoAsignado = 'Tenés turno asignado';

  // Lo que la lectura no pudo dar (cada uno dice qué pasó y qué hacer, regla 95.2.3).
  static const lecturaNoDisponible =
      'Todavía no podemos mostrarte el detalle de tu cobro ni la cuenta que registraste. '
      'Tu turno y tu entrega siguen su curso.';
  static const lecturaNoDisponibleDetalle =
      'No registres otra cuenta mientras tanto: cambiarla reinicia la espera de seguridad. '
      'Probá de nuevo en un rato.';
  static const reintentar = 'Volver a intentar';
  static const soloIntegrantesTitulo = 'No podés ver este cobro';
  static const soloIntegrantes = 'Solo los integrantes del grupo ven su cobro.';
  static const pertenenciaNoConfirmada =
      'No pudimos confirmar que sos parte de este grupo. No es tu conexión ni tus datos: '
      'probá de nuevo en unos minutos.';
  static const cobroIlegible =
      'No pudimos leer tu cobro. Probá de nuevo en un momento; si sigue igual, '
      'escribinos desde Ayuda con la referencia.';

  // Cuenta destino.
  static const tuCuenta = 'Dónde vas a cobrar';
  static const sinCuentaTitulo = 'Todavía no tenés una cuenta para cobrar';
  static const sinCuenta =
      'Registrá una cuenta a tu nombre. Te depositamos ahí el pozo de tu turno.';
  static const pendiente = 'Pendiente de verificación';
  static const pendienteDetalle =
      'La verifica AportaYa con tu banco; después hay una espera de seguridad.';
  static const enRevision = 'En revisión';
  static const enRevisionDetalle =
      'Pediste revisar esta cuenta. La revisa otra persona de AportaYa y te avisamos.';
  static const rechazada = 'No pudimos validar esa cuenta';
  static const rechazadaDetalle =
      'Si algún dato estaba mal, corregilo y guardala de nuevo. También podés registrar otra cuenta a tu nombre.';
  static const disponible = 'Lista para recibir';
  static const comprobandoDisponibilidad =
      'Comprobando si tu cuenta ya puede recibir';
  static const disponibilidadNoLeida =
      'No pudimos comprobar si tu cuenta ya puede recibir';
  static const disponibilidadNoLeidaDetalle =
      'Tu cuenta sigue registrada. Probá de nuevo en un momento.';
  static const enEspera = 'Espera de seguridad';
  static const esperaPorque =
      'Cuando una cuenta se registra o se cambia, esperamos antes de depositar. '
      'Así, si alguien toma tu cuenta, tenés tiempo de enterarte.';
  static const disponibleDesde = 'Va a poder recibir desde';

  // CORR-A H2 · validación simulada (solo la build de TEST) y cambio de cuenta.
  static const validarDePrueba = 'Validar mi cuenta';
  static const validandoDePrueba = 'Validando tu cuenta…';
  static const validacionDePruebaDetalle =
      'Versión de prueba: la validación es simulada y no consulta a ningún banco.';
  static const cambiarCuenta = 'Cambiar de cuenta';
  static const cambiarCuentaTitulo = 'Vas a cambiar tu cuenta de cobro';
  static const cambiarCuentaDetalle =
      'La cuenta nueva también se valida y tiene su propia espera de seguridad antes de recibir.';
  static const seguirConMiCuenta = 'Seguir con mi cuenta';

  // CORR-A H2 · «Mi cuenta de cobro» en el perfil.
  static const seccionDelPerfil = 'Tu cobro';
  static const tituloMiCuenta = 'Mi cuenta de cobro';
  static const pistaMiCuenta = 'Dónde te depositamos el pozo de tu turno';
  static const cargandoMiCuenta = 'Buscando tu cuenta de cobro';
  static const miCuentaExplicacion =
      'Es la cuenta donde cobrás en todos tus grupos. «Cobrar mi turno» usa esta misma.';

  // Formulario.
  static const tipo = 'Tipo de cuenta';
  static String tipoTexto(TipoDeCuenta t) => switch (t) {
    TipoDeCuenta.ahorro => 'Caja de ahorro',
    TipoDeCuenta.corriente => 'Cuenta corriente',
    TipoDeCuenta.billetera => 'Billetera móvil',
  };
  static const banco = 'Banco o billetera';
  static const bancoEjemplo = 'Ej.: el nombre de tu banco';
  static const numero = 'Número de cuenta';
  static const numeroAyuda =
      'Solo vemos los últimos 4 dígitos después de guardarla.';
  static const titular = 'Nombre del titular';
  static const titularAyuda =
      'Tiene que ser el tuyo, como figura en tu carnet.';
  static const documento = 'Carnet del titular';
  static const moneda = 'Moneda de la cuenta';
  static const monedaBob = 'Bolivianos (Bs)';
  static const monedaUsd = 'Dólares (US\$)';
  static const guardarCuenta = 'Guardar cuenta';
  static const falta = 'Completá este dato.';
  static const numeroCorto = 'El número tiene que tener al menos 6 dígitos.';
  static const bloqueoGuardando = 'Guardando la cuenta…';

  // Entrega.
  static const tuEntrega = 'Tu entrega';
  static String sinEntrega(int? n) =>
      'Cuando llegue ${n == null ? 'tu turno' : 'el turno $n'}, '
      'acá vas a ver cuánto te llega y cada descuento.';
  static const pozo = 'Pozo de tu turno';
  static const descuentos = 'Descuentos';
  static const sinDescuentos = 'Sin descuentos: te llega el pozo entero.';
  static String programadaPara(String fecha) => 'Programada para el $fecha';
  static String estabaPrevista(String fecha) =>
      'Estaba prevista para el $fecha';

  // Un solo texto para cualquier demora: no se dice ni se insinúa el motivo.
  static const enProceso = 'En proceso';
  static const enProcesoTitulo = 'Tu turno está en proceso';
  static const enProcesoDetalle =
      'Ya llegó tu turno y estamos preparando tu depósito. Volvé a mirar mañana; '
      'si sigue igual, escribinos desde Ayuda.';
  static const enProcesoFaltaCuenta =
      'Ya llegó tu turno. Para depositarte hace falta que tu cuenta de cobro esté '
      'lista: fijate más arriba qué le falta.';

  static const pasos = ['Programada', 'Autorizada', 'Depositando', 'Entregada'];
  static const envioRechazado = 'No pudimos enviar tu entrega';
  static const envioRechazadoDetalle =
      'El banco no aceptó tu cuenta. El dinero no se perdió: sigue guardado para vos. '
      'Corregí o cambiá tu cuenta de cobro. Después nuestro equipo tiene que '
      'volver a enviar tu entrega.';
  static const cuentaNoAceptada = 'El banco no aceptó esta cuenta';

  static String desvioTitulo(DesvioDeEntrega d) => switch (d) {
    DesvioDeEntrega.faltaPlata => 'Falta completar el pozo',
    DesvioDeEntrega.enRevision => 'Tu entrega está en revisión',
    DesvioDeEntrega.rechazada => 'Rechazaste esta entrega',
    DesvioDeEntrega.anulada => 'Esta entrega se anuló',
    DesvioDeEntrega.reversada => 'Esta entrega se revirtió',
  };

  static String desvioDetalle(DesvioDeEntrega d) => switch (d) {
    DesvioDeEntrega.faltaPlata =>
      'Algún aporte del periodo no llegó. Tu entrega espera hasta que se complete.',
    DesvioDeEntrega.enRevision =>
      'Estamos revisando un dato antes de depositarte. No tenés que hacer nada; te avisamos.',
    DesvioDeEntrega.rechazada =>
      'Si no fue tu intención, escribinos desde Ayuda y lo revisamos.',
    DesvioDeEntrega.anulada || DesvioDeEntrega.reversada =>
      'Si tenés dudas, escribinos desde Ayuda con la referencia de tu entrega.',
  };

  static const netoCero =
      'Los descuentos cubren todo el pozo, así que esta vez no te llega dinero. '
      'Cada descuento está detallado arriba.';

  // Compartir «Mi turno llegó» (H7.S2.M3). El importe sale oculto por defecto.
  static const compartirTarjeta = 'Compartir mi tarjeta';
  static const compartirTitulo = 'Compartir tu tarjeta';
  static const compartirExplicacion =
      'Esto es lo que se va a mandar. Elegís vos a quién, y el importe sale oculto '
      'salvo que lo muestres.';
  static const mostrarImporte = 'Mostrar el importe';
  static const mostrarImporteDetalle =
      'Quien la reciba va a ver cuánto cobraste.';
  static const compartir = 'Compartir';
  static const mensajeDeLaTarjeta = 'Recibí mi entrega en AportaYa.';
  static const noSePudoArmarLaTarjeta =
      'No pudimos armar la imagen de tu tarjeta. Probá de nuevo en un momento.';
  static const noSePudoCompartir =
      'No se pudo abrir la app para compartir. Probá con otra.';
}
