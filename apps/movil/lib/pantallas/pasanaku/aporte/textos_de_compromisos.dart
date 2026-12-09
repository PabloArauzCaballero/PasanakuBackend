/// H6.S1.M1 / H6.S2.M1: textos del «próximo aporte» (Inicio) y del resumen de compromisos
/// (Mi estado).
abstract final class TextosDeCompromisos {
  static const proximoAporte = 'Tu próximo aporte';
  static const cargando = 'Buscando tu próximo aporte';
  static const alDiaTitulo = 'No tenés aportes pendientes';
  static const alDiaDetalle =
      'Cuando se abra una cuota nueva, te la mostramos acá con su fecha.';
  static const noSeLeyo = 'No pudimos leer tus aportes';
  static const noSeLeyoDetalle =
      'No es que no debas nada: no pudimos consultarlo. Probá de nuevo en un momento.';
  static const reintentar = 'Volver a intentar';
  static const aportar = 'Aportar';
  static const pagarAhora = 'Pagar ahora';
  static const resumenTitulo = 'Lo que te toca pagar';
  static String cuotas(int n) =>
      n == 1 ? '1 cuota abierta' : '$n cuotas abiertas';
  static String enGrupo(String nombre) => 'en $nombre';
  static String masProxima(String fecha) => 'La primera vence el $fecha';
  static String primeraVencida(String fecha) => 'La primera venció el $fecha';
}
