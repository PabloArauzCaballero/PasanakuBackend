part of 'barra_pestanas.dart';

/// La píldora de la pestaña activa: un óvalo de marca detrás del ícono.
const double _anchoDePildora = Tactil.minimo + Espacio.s4;
const double _altoDePildora = Tactil.minimo - Espacio.s3;

/// Cuánto mide cada casillero, en partes del ancho. Sin botón central, todos igual. Con
/// botón central, el círculo queda en el centro exacto aunque los destinos sean impares
/// (REV-C R-C-02): las dos mitades miden lo mismo y cada una se reparte entre sus
/// destinos. Con 4 destinos los pesos dan iguales y la barra no cambia.
List<int> pesosDeCasilleros(int destinos, {required bool conCentral}) {
  if (!conCentral) return List.filled(destinos, 1);
  final izquierda = (destinos / 2).ceil();
  final derecha = destinos - izquierda;
  return [
    for (var i = 0; i < izquierda; i++) destinos * derecha,
    2 * izquierda * derecha,
    for (var i = 0; i < derecha; i++) destinos * izquierda,
  ];
}

/// El centro del casillero [posicion] (puede ser fraccionaria mientras el resorte la
/// mueve), en píxeles desde la izquierda de una barra de [ancho].
double centroDeCasillero(double posicion, List<int> pesos, double ancho) {
  final total = pesos.fold<int>(0, (a, b) => a + b);
  final centros = <double>[];
  var acumulado = 0;
  for (final p in pesos) {
    centros.add((acumulado + p / 2) / total * ancho);
    acumulado += p;
  }
  final ultimo = centros.length - 1;
  final base = posicion.floor().clamp(0, ultimo > 0 ? ultimo - 1 : 0);
  final siguiente = ultimo > 0 ? base + 1 : base;
  final paso = centros[siguiente] - centros[base];
  return centros[base] + (posicion - base) * paso;
}

/// La píldora que se desliza detrás de los íconos. [posicion] está en casilleros (0 = el
/// primero) y la mueve el resorte de la barra; acá solo se dibuja.
class _Pildora extends StatelessWidget {
  const _Pildora({
    required this.posicion,
    required this.pesos,
    required this.color,
  });

  final Animation<double> posicion;
  final List<int> pesos;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return Positioned.fill(
      child: LayoutBuilder(
        builder: (context, caja) {
          return AnimatedBuilder(
            animation: posicion,
            builder: (context, _) => Align(
              alignment: Alignment.topLeft,
              child: Transform.translate(
                offset: Offset(
                  centroDeCasillero(posicion.value, pesos, caja.maxWidth) -
                      _anchoDePildora / 2,
                  Espacio.s2,
                ),
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    color: color,
                    borderRadius: BorderRadius.circular(Radios.pill),
                  ),
                  child: const SizedBox(
                    width: _anchoDePildora,
                    height: _altoDePildora,
                  ),
                ),
              ),
            ),
          );
        },
      ),
    );
  }
}
