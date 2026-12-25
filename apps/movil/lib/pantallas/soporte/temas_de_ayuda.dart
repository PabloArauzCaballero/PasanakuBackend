import 'package:aportaya_diseno/atomos/hundido_al_tocar.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos.dart';

/// Los temas del centro de ayuda como **tarjetas** (H6.S4.M5): cada categoría del
/// catálogo que de verdad hay para esta persona, con cuántos tutoriales tiene. Tocar una
/// la elige; tocarla otra vez, o «Todos los temas», vuelve a mostrar todo. Van en una fila
/// que se desliza hacia el costado.
///
/// Presentacional: recibe los temas con su conteo y avisa cuál se eligió. Lo elegido no va
/// solo por color: lleva borde, tilde y `selected` para el lector. Cada tarjeta mide al
/// menos 48 dp.
class TemasDeAyuda extends StatelessWidget {
  const TemasDeAyuda({
    super.key,
    required this.temas,
    required this.valor,
    required this.onChanged,
  });

  /// Cada tema con la cantidad de tutoriales que tiene para esta persona.
  final List<({String nombre, int cantidad})> temas;

  /// El tema elegido, o `null` para todos.
  final String? valor;
  final ValueChanged<String?> onChanged;

  static const _anchoDeTarjeta = 156.0;

  @override
  Widget build(BuildContext context) {
    final total = temas.fold<int>(0, (suma, tema) => suma + tema.cantidad);
    final todos = [
      (nombre: null, texto: TextosSoporte.todosLosTemas, cantidad: total),
      for (final tema in temas)
        (nombre: tema.nombre, texto: tema.nombre, cantidad: tema.cantidad),
    ];
    return Semantics(
      container: true,
      label: TextosSoporte.temaDelTutorial,
      // Una sola fila que se desliza hacia el costado: con cuatro o cinco temas, dos
      // columnas empujaban los tutoriales fuera de la primera pantalla. La tarjeta que
      // asoma al borde avisa que hay más.
      child: SingleChildScrollView(
        scrollDirection: Axis.horizontal,
        child: IntrinsicHeight(
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              for (final (i, tema) in todos.indexed) ...[
                if (i > 0) const SizedBox(width: Espacio.s2),
                SizedBox(
                  width: _anchoDeTarjeta,
                  child: _TarjetaDeTema(
                    texto: tema.texto,
                    cantidad: tema.cantidad,
                    elegido: valor == tema.nombre,
                    onTap: () =>
                        onChanged(valor == tema.nombre ? null : tema.nombre),
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}

class _TarjetaDeTema extends StatelessWidget {
  const _TarjetaDeTema({
    required this.texto,
    required this.cantidad,
    required this.elegido,
    required this.onTap,
  });

  final String texto;
  final int cantidad;
  final bool elegido;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final radio = BorderRadius.circular(Radios.md);
    return Semantics(
      button: true,
      selected: elegido,
      label: '$texto, ${TextosSoporte.cantidadDeTutoriales(cantidad)}',
      excludeSemantics: true,
      child: HundidoAlTocar(
        child: Material(
          color: elegido ? t.brandBg : t.surface,
          shape: RoundedRectangleBorder(
            borderRadius: radio,
            side: BorderSide(
              color: elegido ? t.brand : t.border,
              width: elegido ? Borde.fino * 2 : Borde.fino,
            ),
          ),
          child: InkWell(
            onTap: onTap,
            borderRadius: radio,
            child: ConstrainedBox(
              constraints: const BoxConstraints(minHeight: Tactil.minimo),
              child: Padding(
                padding: const EdgeInsets.symmetric(
                  horizontal: Espacio.s3,
                  vertical: Espacio.s2,
                ),
                child: Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            texto,
                            style: Tipo.cuerpoFuerte.copyWith(
                              color: elegido ? t.brandTexto : t.text,
                            ),
                          ),
                          Text(
                            TextosSoporte.cantidadDeTutoriales(cantidad),
                            style: Tipo.cuerpoChico.copyWith(color: t.text2),
                          ),
                        ],
                      ),
                    ),
                    if (elegido) ...[
                      const SizedBox(width: Espacio.s2),
                      Icon(
                        IconosDeMarca.listo,
                        size: Espacio.s5,
                        color: t.brand,
                      ),
                    ],
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
