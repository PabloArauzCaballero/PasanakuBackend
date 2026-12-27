import '../../dominio/errores.dart';
import '../pasanaku/expediente/dominio/responder_el_caso.dart';
import 'dominio/mi_medida.dart';

/// Los textos de una cuenta suspendida. Cuentan qué pasa y qué se puede hacer. Sin un expediente que
/// mostrar se dice siempre lo mismo, y nunca que hay algo que no se cuenta.
abstract final class TextosDeCuentaSuspendida {
  static const titulo = 'Tu cuenta';
  static const cargando = 'Buscando el estado de tu cuenta';

  // Sin expediente: idéntico siempre.
  static const neutroTitulo = 'Tu cuenta está en revisión';
  static const neutro =
      'Por ahora no podés usar todas las funciones. Tu saldo y tus grupos siguen a tu nombre. Te '
      'avisamos cuando termine.';

  /// El motivo, si el servidor manda uno que se puede decir. Uno desconocido no se nombra.
  static String? motivo(String causal) => switch (causal) {
    'CUENTA_COMPROMETIDA' =>
      'Vimos señales de que otra persona pudo entrar a tu cuenta y la limitamos para cuidar tu plata.',
    'FRAUDE_CON_EVIDENCIA' =>
      'Hay operaciones de tu cuenta que necesitamos aclarar con vos.',
    'ABUSO_CONTRA_PARTICIPANTES' =>
      'Recibimos avisos de otras personas sobre el uso de tu cuenta y queremos escucharte.',
    'CUENTA_DUPLICADA_O_DE_TERCERO' =>
      'Necesitamos confirmar que esta cuenta es tuya y que es la única que tenés.',
    _ => null,
  };

  static String estado(MomentoDeLaMedida m) => switch (m) {
    MomentoDeLaMedida.puedeResponder => 'Podés contarnos qué pasó',
    MomentoDeLaMedida.puedeApelar => 'Podés pedir otra revisión',
    MomentoDeLaMedida.revisando => 'Lo estamos revisando',
    MomentoDeLaMedida.firme => 'Terminó la revisión',
    MomentoDeLaMedida.terminada => 'Tu cuenta ya no está limitada',
    MomentoDeLaMedida.otro => neutroTitulo,
  };

  static String explicacion(
    MomentoDeLaMedida m, {
    required bool yaRespondio,
  }) => switch (m) {
    MomentoDeLaMedida.puedeResponder when yaRespondio =>
      'Recibimos lo que nos contaste. Si te falta algo, podés agregarlo mientras dure el plazo.',
    MomentoDeLaMedida.puedeResponder =>
      'Nadie decide sin leer lo que tengas para decir. Una persona de nuestro equipo lo va a revisar.',
    MomentoDeLaMedida.puedeApelar =>
      'Se decidió mantener los límites de tu cuenta. Si no estás de acuerdo, lo revisa otra persona, '
          'distinta de la que decidió.',
    MomentoDeLaMedida.revisando =>
      'No tenés que hacer nada más. Te avisamos cuando haya una respuesta.',
    MomentoDeLaMedida.firme => 'Los límites de tu cuenta siguen vigentes.',
    MomentoDeLaMedida.terminada =>
      'Actualizá para volver a usar todas las funciones.',
    MomentoDeLaMedida.otro => neutro,
  };

  static String vigenteHasta(String fecha) => 'Siguen hasta el $fecha.';
  static const limiteRespuesta = 'Fecha límite para responder';
  static const limiteApelacion = 'Fecha límite para pedir otra revisión';
  static const sinFecha =
      'Podés responder desde ahora. La fecha límite va a aparecer acá cuando empiece el plazo.';

  static const responder = 'Contar qué pasó';
  static const agregar = 'Agregar algo más';
  static const apelar = 'Pedir otra revisión';
  static const actualizar = 'Actualizar mi cuenta';
  static const actualizando = 'Actualizando…';
  static const sigueIgual =
      'Tu cuenta sigue igual por ahora. Podés volver a mirar más tarde.';

  // Cuotas
  static const cuotas = 'Tus cuotas';
  static const cargandoCuotas = 'Buscando tus cuotas';
  static const alDia = 'No tenés cuotas por pagar.';
  static const cuotasCerradas =
      'Por ahora no se puede pagar desde acá. Mientras tanto, una cuota que no puedas pagar por esto '
      'no te suma una restricción.';
  static String pagar(String importe, String fecha) =>
      'Pagar $importe · vence el $fecha';
  static String pagarVencida(String importe, String fecha) =>
      'Pagar $importe · venció el $fecha';

  static String enProceso(String importe) =>
      'Tu pago de $importe está en proceso.';
  static const verComoVa = 'Ver cómo va';

  // Soporte: se ofrece solo si el servidor lo abre para una cuenta suspendida.
  static const ayudaTitulo = '¿Necesitás ayuda?';
  static const ayudaDetalle = 'Escribinos y seguí la respuesta acá mismo.';
  static const escribir = 'Escribirle a soporte';

  static const casos = 'Tus casos por cuotas';
  static const verCasos = 'Ver tus casos';
  static const casosDetalle =
      'Si una cuota quedó sin registrar, también podés responder.';
  static const salir = 'Cerrar sesión';
  static const saliendo = 'Cerrando sesión…';

  // Escribir
  static String tituloDelEscrito(TipoDeEscrito t) =>
      t == TipoDeEscrito.descargo ? responder : apelar;
  static String campo(TipoDeEscrito t) =>
      t == TipoDeEscrito.descargo ? 'Qué pasó' : 'Por qué no estás de acuerdo';
  static String ayuda(TipoDeEscrito t) => t == TipoDeEscrito.descargo
      ? 'Contalo con tus palabras: qué hiciste, cuándo, y si alguien más usa tu teléfono.'
      : 'Contá qué falta tener en cuenta.';
  static String nota(TipoDeEscrito t) => t == TipoDeEscrito.descargo
      ? 'No escribas claves ni códigos.'
      : 'Se manda una sola vez: leelo antes de enviarlo. No escribas claves ni códigos.';
  static const corto =
      'Contanos un poco más, por lo menos $minimoLegible letras, para poder revisarlo.';
  static const minimoLegible = 20;
  static const enviado = 'Listo, lo recibimos.';

  static String fallo(Object error) => switch (error) {
    ErrorDeApi(codigo: 'AP-CU134-09') =>
      'Ya habías pedido otra revisión. La estamos leyendo.',
    ErrorDeApi(codigo: 'AP-CU134-10') =>
      'El plazo ya terminó y no pudimos recibirlo.',
    ErrorDeApi(:final mensaje) => mensaje,
    _ => 'No pudimos enviarlo. Lo que escribiste sigue acá: probá de nuevo.',
  };
}
