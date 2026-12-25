import '../../../dominio/errores.dart';
import 'dominio/mi_expediente.dart';
import 'dominio/responder_el_caso.dart';

/// Los textos de un caso por mora. Cuentan hechos y qué se puede hacer: nadie es culpable de nada
/// mientras se revisa.
abstract final class TextosDelExpediente {
  static const titulo = 'Tus casos';
  static const caso = 'Tu caso';
  static const cargando = 'Cargando tus casos';
  static const vacioTitulo = 'No tenés ningún caso abierto';
  static const vacio =
      'Si alguna vez una cuota queda sin registrar, acá vas a poder contarnos qué pasó.';
  static const noEsta =
      'No encontramos este caso. Volvé a «Tus casos» para ver los que tenés.';
  static const verCasos = 'Ver tus casos';
  static const verCaso = 'Ver el caso';
  static String numero(String codigo) => 'Caso $codigo';

  /// Por qué se abrió. Un tipo que esta versión no conoce se dice en general.
  static String motivo(String tipo) => switch (tipo) {
    'APORTE_ATRASADO' => 'Una cuota quedó atrasada',
    'APORTE_IMPAGO' => 'Una cuota figura sin pagar',
    'APORTE_PARCIAL' => 'Una cuota figura pagada en parte',
    'BENEFICIARIO_NO_CONTINUA_APORTANDO' =>
      'Hay cuotas sin registrar después de tu turno',
    'PAGO_RECHAZADO_O_REVERSADO' => 'Un pago fue rechazado o devuelto',
    _ => 'Hay algo de tu grupo por aclarar',
  };

  static String estado(SituacionDelCaso s) => switch (s) {
    SituacionDelCaso.puedeResponder => 'Podés responder',
    SituacionDelCaso.revisando => 'Lo estamos revisando',
    SituacionDelCaso.puedeApelar => 'Podés pedir otra revisión',
    SituacionDelCaso.apelando => 'En segunda revisión',
    SituacionDelCaso.cerrado => 'Cerrado',
    SituacionDelCaso.firme => 'Terminó el plazo',
    SituacionDelCaso.desconocida => 'En curso',
  };

  /// El título del caso. Firme tras una apelación no es un plazo vencido: la persona respondió a
  /// tiempo y le contestaron.
  static String estadoDe(MiExpediente e) =>
      _seReviso(e) ? 'Terminó la revisión' : estado(e.situacion);

  static String explicacionDe(MiExpediente e) => _seReviso(e)
      ? 'Dos personas distintas leyeron lo que nos contaste y el resultado no cambió. Puede haber '
            'límites en tu cuenta hasta que se regularice. Pagar la cuota siempre está disponible. Si '
            'algo no está bien, escribinos.'
      : explicacion(e.situacion);

  static bool _seReviso(MiExpediente e) =>
      e.situacion == SituacionDelCaso.firme && e.apelacion?.aceptado == false;

  static String explicacion(SituacionDelCaso s) => switch (s) {
    SituacionDelCaso.puedeResponder =>
      'Contanos qué pasó. Mientras dure el plazo no se te aplica ninguna restricción por este caso. '
          'Si no respondés, sigue con lo que está registrado.',
    SituacionDelCaso.revisando =>
      'Recibimos lo que nos contaste. Una persona de nuestro equipo lo está leyendo. Mientras tanto '
          'no se te aplica ninguna restricción por este caso.',
    SituacionDelCaso.puedeApelar =>
      'Leé la respuesta más abajo. Si no estás de acuerdo, podés pedir que lo revise otra persona.',
    SituacionDelCaso.apelando =>
      'Lo está revisando una persona distinta de la que respondió la primera vez. Mientras tanto no '
          'se te aplica ninguna restricción por este caso.',
    SituacionDelCaso.cerrado => 'No tenés que hacer nada más.',
    SituacionDelCaso.firme =>
      'Ya no se puede responder desde acá, y puede haber límites en tu cuenta hasta que se '
          'regularice. Pagar la cuota siempre está disponible. Si algo no está bien, escribinos.',
    SituacionDelCaso.desconocida =>
      'Actualizá la app para ver todo el detalle de este caso.',
  };

  static String respondeHasta(String fecha) => 'Tenés tiempo hasta el $fecha.';
  static const sinFechaTodavia =
      'Podés responder desde ahora. El plazo empieza cuando recibas el aviso, y la fecha límite va a '
      'aparecer acá.';
  static const limiteDescargo = 'Fecha límite para responder';
  static const limiteApelacion = 'Fecha límite para pedir otra revisión';
  static const responderAntes = 'Te respondemos antes del';

  static const montoDelCaso = 'Monto de la cuota';
  static const enQueSeBasa = 'En qué se basa';
  static const loQueContaste = 'Lo que nos contaste';
  static const loQuePediste = 'Tu pedido de otra revisión';
  static String enviadoEl(String fecha) => 'Enviado el $fecha';
  static const aceptado = 'Te dimos la razón';
  static const rechazado = 'No cambió el resultado';
  static const sinDetalle = 'No dejaron un detalle escrito.';

  static const responder = 'Contar qué pasó';
  static const apelar = 'Pedir otra revisión';
  static const pagar = 'Pagar la cuota';
  static const ayuda = 'Escribir a soporte';

  // Escribir
  static String tituloDelEscrito(TipoDeEscrito t) =>
      t == TipoDeEscrito.descargo ? responder : apelar;
  static String campo(TipoDeEscrito t) =>
      t == TipoDeEscrito.descargo ? 'Qué pasó' : 'Por qué no estás de acuerdo';
  static String ayudaDelCampo(TipoDeEscrito t) => t == TipoDeEscrito.descargo
      ? 'Por ejemplo: cuándo pagaste, con qué medio o qué te impidió pagar.'
      : 'Contá qué falta tener en cuenta de lo que ya explicaste.';
  static const comprobante = 'Número de comprobante (opcional)';
  static const comprobanteAyuda =
      'Si pagaste, el número que figura en tu banco.';
  static const unaVez =
      'Se manda una sola vez: leelo antes de enviarlo. No escribas claves ni códigos.';
  static const vacioElCampo = 'Contanos qué pasó para poder revisarlo.';
  static const enviar = 'Enviar';
  static const enviado = 'Listo, lo recibimos. Vas a ver la respuesta acá.';
  static const valeElAnterior = 'Ya habíamos recibido lo que mandaste antes';
  static const valeElAnteriorDetalle =
      'Vale aquel primer envío y se manda uno solo, así que este texto no se guardó. Copialo y '
      'mandáselo a soporte si agrega algo.';
  static const verLoRecibido = 'Ver lo que recibimos';
  static String contador(int van, int maximo) => '$van de $maximo';

  /// Por qué no se pudo mandar. AP-CU25-02 llega como 404 (no existe) y como 422 (venció el plazo).
  static String fallo(Object error) => switch (error) {
    ErrorDeApi(codigo: 'AP-CU25-02', estado: 404) => noEsta,
    ErrorDeApi(codigo: 'AP-CU25-02' || 'AP-CU25-07') =>
      'El plazo ya terminó y no pudimos recibirlo. Escribinos a soporte y contanos tu caso.',
    ErrorDeApi(codigo: 'AP-CU25-03') =>
      'Solo puede responder la persona a la que se le abrió el caso.',
    ErrorDeApi(codigo: 'AP-CU25-13') =>
      'No pudimos leer el número de comprobante. Revisalo o borralo y volvé a enviar.',
    ErrorDeApi(:final mensaje) => mensaje,
    _ => 'No pudimos enviarlo. Lo que escribiste sigue acá: probá de nuevo.',
  };
}
