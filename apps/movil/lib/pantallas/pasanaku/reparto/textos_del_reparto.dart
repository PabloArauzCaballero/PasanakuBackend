import 'dominio/lo_que_me_corresponde.dart';

/// «Lo que te toca»: qué recibe cada uno al terminar un grupo, y por qué (CU-215).
abstract final class TextosDelReparto {
  static const titulo = 'Lo que te toca';
  static const explicacion =
      'Cuando un grupo termina, repartimos lo que quedó: primero se completan las bolsas que '
      'salieron incompletas y después se devuelve lo que aportó quien se retiró sin cobrar. '
      'Se paga solo, a tu saldo: no tenés que pedir nada.';
  static const cargando = 'Buscando lo que te toca';
  static const vacioTitulo = 'No te queda nada por recibir';
  static const vacio =
      'Si un grupo termina y te falta cobrar algo, o si te retirás sin haber cobrado, lo vas a ver acá.';
  static const grupoSinNombre = 'Un grupo del que participaste';

  static const acceso = 'Lo que te toca al terminar un grupo';
  static String faltan(int n) => n == 1
      ? 'Hay 1 pago que todavía no llegó'
      : 'Hay $n pagos que todavía no llegaron';
  static const alDia = 'No falta ningún pago';
  static const noSeLeyo = 'No pudimos revisarlo ahora. Tocá para volver a ver.';

  static String porQue(PorQue p) => switch (p) {
    PorQue.completaBolsa => 'Lo que faltaba de tu bolsa',
    PorQue.devolucion => 'Lo que aportaste antes de retirarte',
  };

  static String estado(EnQueEsta e) => switch (e) {
    EnQueEsta.esperaBilletera => 'Falta tu billetera',
    EnQueEsta.esperaPlata => 'Esperando al grupo',
    EnQueEsta.enCamino => 'En camino',
    EnQueEsta.esperaAlCierre => 'Cuando termine el grupo',
    EnQueEsta.pagado => 'En tu saldo',
    EnQueEsta.sinDevolucion => 'Sin devolución',
  };

  /// [fecha] ya formateada, si el servidor la mandó.
  static String detalle(EnQueEsta e, {String? fecha}) => switch (e) {
    EnQueEsta.esperaBilletera =>
      'Todavía no podemos acreditártelo porque tu billetera no está activa. Se activa cuando confirmamos tu identidad, y ahí se paga solo.',
    EnQueEsta.esperaPlata =>
      'En el grupo todavía no hay plata suficiente para este pago. Se paga solo apenas entre.',
    EnQueEsta.enCamino =>
      'Ya está calculado. Puede tardar unos minutos; te avisamos cuando entre a tu saldo.',
    EnQueEsta.esperaAlCierre =>
      'Te lo devolvemos cuando el grupo termine'
          '${fecha == null ? '' : ', previsto para el $fecha; si alguien se atrasa, se corre'}. '
          'El importe final puede ser menor, nunca mayor.',
    EnQueEsta.pagado =>
      fecha == null ? 'Ya entró a tu saldo.' : 'Entró a tu saldo el $fecha.',
    EnQueEsta.sinDevolucion =>
      'Al retirarte no quedó nada a tu favor en este grupo.',
  };

  static String hasta(String importe) => 'Hasta $importe';
}
