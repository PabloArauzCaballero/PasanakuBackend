/// Las preguntas del plan del grupo (cupos, día de cobro, inicio), su resumen y los
/// motivos de rechazo que se señalan en el campo (auditoría UX-M-03, UX-M-05, UX-M-15).
abstract final class TextosCrearGrupo {
  static const cuposEtiqueta = 'Cuántas personas';
  static const cuposAyuda = 'Es también la cantidad de turnos. Sugerimos 10.';
  static String cuposOpcion(int n) => '$n personas';

  static const diaEtiqueta = 'Día de cobro';
  static const diaAyuda =
      'Día del mes en que vence cada aporte (hasta el 28). Sugerimos el 5.';
  static String diaOpcion(int n) => 'El $n';

  static const inicioEtiqueta = 'Cuándo empieza';
  static const inicioAyuda =
      'Sugerimos dentro de una semana, para que te dé tiempo a sumar a tu gente.';

  static const resumenTitulo = 'Así queda tu grupo';

  // H6.S2.M3 · el formulario como asistente de tres pasos (BarraDePasos).
  static const pasos = [
    'Nombre y aporte',
    'Cuándo y cuántas personas',
    'Revisá y creá',
  ];
  static const continuar = 'Continuar';
  static const atras = 'Volver al paso anterior';
  static const continuarBloqueado =
      'Escribí un nombre de 3 letras o más y el monto de cada aporte para seguir.';
  static const aportePorPeriodo = 'Aporte de cada persona';

  // R-GRP-24 · el tope del recargo por atraso, opcional, que fija cada grupo al crearse.
  static const topeEtiqueta = 'Tope del recargo por atraso (opcional)';
  static const topeAyuda =
      'El recargo por atraso nunca pasa de este monto ni de la cuota. '
      'Si no ponés nada, el máximo es 100.';
  static const topeNoEsMonto = 'Escribí un monto como 35,50 o dejalo vacío.';
  static const topeEnCero = 'Escribí un monto mayor que cero o dejalo vacío.';
  static String topeExcedido(String maximo) =>
      'El máximo es $maximo. Bajá el monto o dejalo vacío.';
  static const topeBloqueado =
      'Corregí el tope del recargo o dejalo vacío para seguir.';
  static String topeResumen(String tope) =>
      'Recargo por atraso: como máximo $tope, y nunca más que la cuota.';

  // AP-CU20-07, señalado en el campo que se pasó del tope de la etapa.
  static String cuposExcedidos(int maximo) =>
      'Tu etapa permite grupos de hasta $maximo personas. Elegí $maximo o menos.';
  static String montoExcedido(String maximo) =>
      'Tu etapa permite aportes de hasta $maximo. Bajá el monto.';
  static const etapaSinTopes =
      'Tu etapa todavía no permite este aporte con esta cantidad de personas. '
      'Bajá el monto o la cantidad.';
  static const revisaLoMarcado =
      'Revisá lo marcado en el formulario: tu etapa todavía no permite un grupo así.';
  static const revisaElCampo = 'Revisá lo marcado en el formulario.';
}
