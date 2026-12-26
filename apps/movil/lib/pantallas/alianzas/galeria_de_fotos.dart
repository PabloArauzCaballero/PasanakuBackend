import 'package:aportaya_diseno/atomos/boton_icono.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/movimiento.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'foto_de_la_oferta.dart';
import 'textos_de_la_tienda.dart';

/// Las fotos de la oferta: se pasan con el dedo o con los botones (un gesto nunca es la única
/// forma), y un contador dice cuál es. Nunca se pasa sola (regla 95.5.2). Con una foto, solo la
/// foto.
class GaleriaDeFotos extends StatefulWidget {
  const GaleriaDeFotos({super.key, required this.fotos, this.categoria});
  final List<String> fotos;

  /// Para el respaldo de una foto que falta (`FotoDeLaOferta.categoria`).
  final String? categoria;

  @override
  State<GaleriaDeFotos> createState() => _GaleriaDeFotosState();
}

class _GaleriaDeFotosState extends State<GaleriaDeFotos> {
  final _paginas = PageController();
  int _actual = 0;

  @override
  void dispose() {
    _paginas.dispose();
    super.dispose();
  }

  void _ir(int a) {
    if (reducirMovimiento(context)) return _paginas.jumpToPage(a);
    _paginas.animateToPage(
      a,
      duration: Movimiento.pagina,
      curve: Movimiento.llega,
    );
  }

  @override
  Widget build(BuildContext context) {
    final fotos = widget.fotos;
    final total = fotos.length;
    if (total < 2) {
      return FotoDeLaOferta(
        url: fotos.firstOrNull,
        categoria: widget.categoria,
      );
    }
    return AspectRatio(
      aspectRatio: 1,
      child: Stack(
        fit: StackFit.expand,
        children: [
          PageView.builder(
            key: const ValueKey('galeria'),
            controller: _paginas,
            itemCount: total,
            onPageChanged: (i) => setState(() => _actual = i),
            itemBuilder: (_, i) => FotoDeLaOferta(
              url: fotos[i],
              categoria: widget.categoria,
              etiqueta: TextosDeLaTienda.fotoDe(i + 1, total),
            ),
          ),
          if (_actual > 0)
            Align(
              alignment: Alignment.centerLeft,
              child: Padding(
                padding: const EdgeInsets.all(Espacio.s2),
                child: BotonIcono(
                  icono: IconosDeMarca.volver,
                  etiqueta: TextosDeLaTienda.fotoAnterior,
                  onPressed: () => _ir(_actual - 1),
                ),
              ),
            ),
          if (_actual < total - 1)
            Align(
              alignment: Alignment.centerRight,
              child: Padding(
                padding: const EdgeInsets.all(Espacio.s2),
                child: BotonIcono(
                  icono: IconosDeMarca.siguiente,
                  etiqueta: TextosDeLaTienda.fotoSiguiente,
                  onPressed: () => _ir(_actual + 1),
                ),
              ),
            ),
          Align(
            alignment: Alignment.bottomRight,
            child: Padding(
              padding: const EdgeInsets.all(Espacio.s3),
              child: ExcludeSemantics(
                child: _Contador('${_actual + 1}/$total'),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _Contador extends StatelessWidget {
  const _Contador(this.texto);
  final String texto;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return DecoratedBox(
      decoration: BoxDecoration(
        color: t.surface,
        borderRadius: BorderRadius.circular(Radios.pill),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(
          horizontal: Espacio.s3,
          vertical: Espacio.s1,
        ),
        child: Text(texto, style: Tipo.cuerpoChico.copyWith(color: t.text)),
      ),
    );
  }
}
