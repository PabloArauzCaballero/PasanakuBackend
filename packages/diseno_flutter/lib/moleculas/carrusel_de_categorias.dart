import 'package:flutter/material.dart';

import '../atomos/hundido_al_tocar.dart';
import '../atomos/icono_de_categoria.dart';
import '../atomos/iconos_de_marca.dart';
import '../atomos/movimiento.dart';
import '../atomos/tinte.dart';
import '../tokens/tokens.dart';

/// Una categoría del carrusel: el código que se manda al servidor, el nombre que se lee y
/// la clave del ícono 3D (`assets/categorias/<iconoClave>.webp` de este paquete).
typedef CategoriaDelCarrusel = ({
  String codigo,
  String nombre,
  String iconoClave,
});

/// El carrusel horizontal de categorías de la tienda (CU-140). Molécula tonta: recibe la
/// lista, cuál está elegida y qué hacer al elegir; no sabe de dónde salen.
///
/// - Se desplaza en X **solo con el dedo** (sin desplazamiento automático).
/// - Cada categoría es un botón con su nombre y el estado «seleccionada» anunciado; la
///   elegida se marca con borde grueso, un tilde y el nombre en negrita: no solo con color.
/// - Tocar la elegida la quita (`onSeleccionar(null)`): vuelve a «todas».
/// - El ícono 3D viene del paquete; si el archivo no está (o no se puede leer), se dibuja el
///   ícono plano **de esa categoría** (`iconoDeCategoria`), del mismo tamaño: no empuja nada
///   y dos categorías no se ven iguales.
class CarruselDeCategorias extends StatelessWidget {
  const CarruselDeCategorias({
    super.key,
    required this.categorias,
    required this.seleccionada,
    required this.onSeleccionar,
    this.etiqueta = 'Categorías',
  });

  final List<CategoriaDelCarrusel> categorias;

  /// El `codigo` elegido, o `null` si no hay ninguna (se ven todas).
  final String? seleccionada;
  final ValueChanged<String?> onSeleccionar;

  /// El nombre del grupo para el lector de pantalla.
  final String etiqueta;

  /// Lado del ícono (1x = 48 dp; el asset de 1x mide 96 px, nítido hasta 2x).
  static const ladoDelIcono = Espacio.s7;

  /// Ancho de cada botón: el nombre más largo del catálogo baja a dos renglones.
  static const anchoDelBoton = Espacio.s7 * 2;

  static String rutaDelIcono(String iconoClave) =>
      'assets/categorias/$iconoClave.webp';

  @override
  Widget build(BuildContext context) {
    if (categorias.isEmpty) return const SizedBox.shrink();
    return Semantics(
      container: true,
      label: etiqueta,
      explicitChildNodes: true,
      child: SingleChildScrollView(
        scrollDirection: Axis.horizontal,
        padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            for (final c in categorias)
              Padding(
                padding: const EdgeInsets.only(right: Espacio.s2),
                child: _BotonDeCategoria(
                  key: ValueKey('categoria-${c.codigo}'),
                  categoria: c,
                  elegida: c.codigo == seleccionada,
                  onTap: () =>
                      onSeleccionar(c.codigo == seleccionada ? null : c.codigo),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

class _BotonDeCategoria extends StatelessWidget {
  const _BotonDeCategoria({
    super.key,
    required this.categoria,
    required this.elegida,
    required this.onTap,
  });

  final CategoriaDelCarrusel categoria;
  final bool elegida;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final cambio = duracion(context, Movimiento.cambioDeEstado);
    final tono = tinteDeCategoria(categoria.codigo).coloresDe(t);
    const lado = CarruselDeCategorias.ladoDelIcono;
    return HundidoAlTocar(
      child: Semantics(
        button: true,
        enabled: true,
        selected: elegida,
        label: categoria.nombre,
        child: InkWell(
          onTap: onTap,
          borderRadius: BorderRadius.circular(Radios.lg),
          child: ExcludeSemantics(
            child: SizedBox(
              // Crece con la letra: a 2× «Tecnología» se partía en «Tecnolo-gía».
              width:
                  CarruselDeCategorias.anchoDelBoton *
                  MediaQuery.textScalerOf(context).scale(1).clamp(1, 2),
              child: Padding(
                padding: const EdgeInsets.symmetric(vertical: Espacio.s1),
                child: Column(
                  children: [
                    AnimatedContainer(
                      duration: cambio,
                      curve: Movimiento.llega,
                      padding: const EdgeInsets.all(Espacio.s2),
                      decoration: BoxDecoration(
                        color: tono.$1,
                        borderRadius: BorderRadius.circular(Radios.lg),
                        border: Border.all(
                          color: elegida ? t.verdeSolido : t.fieldBorder,
                          width: elegida ? Borde.foco : Borde.fino,
                        ),
                      ),
                      child: Stack(
                        clipBehavior: Clip.none,
                        children: [
                          Image(
                            image: AssetImage(
                              CarruselDeCategorias.rutaDelIcono(
                                categoria.iconoClave,
                              ),
                              package: 'aportaya_diseno',
                            ),
                            width: lado,
                            height: lado,
                            fit: BoxFit.contain,
                            excludeFromSemantics: true,
                            errorBuilder: (_, _, _) => SizedBox(
                              width: lado,
                              height: lado,
                              child: Icon(
                                iconoDeCategoria(categoria.codigo),
                                color: tono.$2,
                                size: Espacio.s6,
                              ),
                            ),
                          ),
                          if (elegida)
                            Positioned(
                              right: -Espacio.s2,
                              top: -Espacio.s2,
                              child: Icon(
                                IconosDeMarca.listo,
                                size: Espacio.s4,
                                color: t.verdeSolido,
                              ),
                            ),
                        ],
                      ),
                    ),
                    const SizedBox(height: Espacio.s1),
                    Text(
                      categoria.nombre,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      textAlign: TextAlign.center,
                      style: Tipo.cuerpoChico.copyWith(
                        color: elegida ? t.text : t.text2,
                        fontWeight: elegida ? FontWeight.w600 : FontWeight.w400,
                      ),
                    ),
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
