/// Los textos de la racha, las insignias y el avance del grupo, en voz de AportaYa.
///
/// Nada promete plata ni castiga por pronóstico: la racha se mide con pagos confirmados y
/// el avance es lo que ya pasó (H3.S7.M4).
abstract final class TextosDeRacha {
  static const titulo = 'Tu racha y tu grupo';
  static const cargando = 'Cargando tu racha…';

  static const tituloVacio = 'Todavía no hay nada que mostrar';
  static const vacio =
      'Tu racha empieza con tu primera cuota confirmada. Cuando pagues, acá vas '
      'a ver cuántos meses llevás al día y cómo va tu grupo.';

  static const seccionInsignias = 'Tus insignias';
  static const conseguida = 'Conseguida';
  static const pendiente = 'Todavía no';

  static const seccionAvance = 'Tu grupo este periodo';
  static String pagaron(int pagaron, int total) => '$pagaron de $total pagaron';
  static const completo = 'Pagó todo el grupo.';
  static String falta(int cuantos) => cuantos == 1
      ? 'Falta 1 cuota por confirmar.'
      : 'Faltan $cuantos cuotas por confirmar.';
  static const faltanTitulo = 'Quiénes faltan';
  static const faltanOculto =
      'El reglamento que aceptaron no muestra quién falta: ves cuántos, no quiénes.';
  static const etiquetaProgreso = 'Cuotas confirmadas del grupo';
}
