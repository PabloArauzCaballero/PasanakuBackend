/// Corre [tarea] para cada elemento, con [tope] a la vez como máximo. Termina cuando terminaron
/// todas. Un error de [tarea] corta y se propaga: quien quiera tolerar fallos parciales los
/// atrapa adentro.
Future<void> enParalelo<T>(
  Iterable<T> elementos,
  int tope,
  Future<void> Function(T) tarea,
) async {
  assert(tope > 0, 'el tope tiene que ser positivo');
  final pendientes = elementos.iterator;
  Future<void> trabajador() async {
    while (pendientes.moveNext()) {
      await tarea(pendientes.current);
    }
  }

  await Future.wait([for (var i = 0; i < tope; i++) trabajador()]);
}
