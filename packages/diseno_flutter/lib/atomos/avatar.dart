import 'package:flutter/material.dart';

import '../tokens/tokens.dart';
import 'contorno_de_control.dart';
import 'tinte.dart';
import 'tono.dart';

/// Grosor del anillo de estado y del borde que separa avatares apilados (no hay token propio).
const double _grosorDeAnillo = Borde.desfase;

/// Avatar con iniciales; 24/32/40/56. Con `estado` lleva un anillo del tono (al día, en
/// mora…); el anillo nunca va solo: `descripcionDeEstado` lo dice con palabras al lector de
/// pantalla (regla 95.4.6).
class Avatar extends StatelessWidget {
  const Avatar({
    super.key,
    required this.nombre,
    this.tamano = Espacio.s7 - Espacio.s2,
    this.imagen,
    this.estado,
    this.descripcionDeEstado,
    this.tinte,
  }) : assert(
         estado == null || descripcionDeEstado != null,
         'Un anillo de estado exige su descripción en palabras.',
       );

  final String nombre;
  final double tamano;
  final ImageProvider? imagen;

  /// Tono del anillo; `null` = sin anillo.
  final Tono? estado;

  /// Qué significa el anillo, dicho con palabras («Al día»).
  final String? descripcionDeEstado;

  /// El tono de las iniciales de un **negocio**, para reconocerlo de un vistazo. Una persona no
  /// lleva: su avatar es neutro, porque ahí el color dice su estado.
  final Tinte? tinte;

  String get _iniciales {
    final partes = nombre
        .trim()
        .split(RegExp(r'\s+'))
        .where((p) => p.isNotEmpty)
        .toList();
    if (partes.isEmpty) return '?';
    return partes.take(2).map((p) => p[0].toUpperCase()).join();
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final anillo = estado;
    final (fondo, tinta) = tinte?.coloresDe(t) ?? (t.surface2, t.text);
    final grosor = anillo == null ? 0.0 : _grosorDeAnillo;
    // El anillo se dibuja hacia adentro: el avatar mide siempre `tamano`.
    final hueco = anillo == null ? 0.0 : Espacio.s1 / 2;
    final interior = tamano - 2 * (grosor + hueco);
    final circulo = CircleAvatar(
      radius: interior / 2,
      backgroundColor: fondo,
      foregroundColor: tinta,
      // UX-M-25: la foto va ADELANTE de las iniciales y no en su lugar. Si no se puede
      // decodificar (bytes vacíos o que no son imagen), quedan las iniciales a la vista
      // en vez de un círculo vacío.
      foregroundImage: imagen,
      onForegroundImageError: imagen == null ? null : (_, _) {},
      child: Text(
        _iniciales,
        style: TextStyle(
          fontFamily: Fuente.display,
          fontWeight: FontWeight.w600,
          fontSize: tamano * 0.4,
        ),
      ),
    );
    // Contorno propio, también sobre la foto: un logo blanco en una tarjeta blanca se perdía.
    final cara = DecoratedBox(
      position: DecorationPosition.foreground,
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        border: Border.all(
          color: t.contornoDeControl.withValues(alpha: 0.5),
          width: Borde.fino,
        ),
      ),
      child: circulo,
    );
    return Semantics(
      label: descripcionDeEstado == null
          ? nombre
          : '$nombre, $descripcionDeEstado',
      image: imagen != null,
      excludeSemantics: true,
      child: anillo == null
          ? cara
          : Container(
              width: tamano,
              height: tamano,
              padding: EdgeInsets.all(hueco),
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                border: Border.all(
                  color: anillo.coloresDe(t).$2,
                  width: grosor,
                ),
              ),
              child: cara,
            ),
    );
  }
}

/// Avatares encimados: los primeros `maximo` y un «+N» con el resto. Para saber de un vistazo
/// quiénes están en un grupo. Lee como una sola frase, no como N elementos sueltos.
class AvataresApilados extends StatelessWidget {
  const AvataresApilados({
    super.key,
    required this.nombres,
    this.maximo = 4,
    this.tamano = Espacio.s6,
  }) : assert(maximo > 0, 'Hay que mostrar al menos un avatar.');

  final List<String> nombres;
  final int maximo;
  final double tamano;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    if (nombres.isEmpty) return const SizedBox.shrink();
    final visibles = nombres.take(maximo).toList();
    final resto = nombres.length - visibles.length;
    final solape = tamano * 0.3;
    final cantidad = visibles.length + (resto > 0 ? 1 : 0);
    final ancho = tamano + (cantidad - 1) * (tamano - solape);
    final porta = Border.all(color: t.surface, width: _grosorDeAnillo);
    return Semantics(
      label: resto > 0
          ? '${nombres.length} personas: ${visibles.join(', ')} y $resto más'
          : '${nombres.length} ${nombres.length == 1 ? 'persona' : 'personas'}: '
                '${visibles.join(', ')}',
      excludeSemantics: true,
      child: SizedBox(
        width: ancho,
        height: tamano,
        child: Stack(
          children: [
            for (var i = 0; i < visibles.length; i += 1)
              Positioned(
                left: i * (tamano - solape),
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    border: porta,
                  ),
                  child: Avatar(
                    nombre: visibles[i],
                    tamano: tamano - 2 * _grosorDeAnillo,
                  ),
                ),
              ),
            if (resto > 0)
              Positioned(
                left: visibles.length * (tamano - solape),
                child: Container(
                  width: tamano,
                  height: tamano,
                  alignment: Alignment.center,
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    color: t.surface2,
                    border: porta,
                  ),
                  child: Text(
                    '+$resto',
                    style: TextStyle(
                      fontFamily: Fuente.display,
                      fontWeight: FontWeight.w600,
                      fontSize: tamano * 0.34,
                      color: t.text2,
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
