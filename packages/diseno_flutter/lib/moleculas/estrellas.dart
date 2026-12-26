import 'package:flutter/material.dart';

import '../atomos/iconos_de_marca.dart';

import '../atomos/estrellas_calificacion.dart';
import '../tokens/tokens.dart';

/// La calificación de algo, para **leer**: cinco estrellas (llena, media o vacía), el
/// promedio con un decimal y cuántas reseñas lo forman (CU-140, CU-141).
///
/// El promedio llega como CADENA (`"4.3"`, contrato `^[1-5]\.\d$`) y se lee en décimas
/// enteras: nunca pasa por un `double`. Sin reseñas (o con un promedio fuera del
/// contrato) dice «Sin reseñas todavía» en vez de dibujar cero estrellas, que se leería
/// como una mala nota. La información no depende del color: la forma de cada estrella y
/// el número escrito dicen lo mismo.
class Estrellas extends StatelessWidget {
  const Estrellas({
    super.key,
    required this.promedio,
    required this.cantidad,
    this.compacta = false,
    this.textoSinResenas = 'Sin reseñas todavía',
  });

  final String? promedio;
  final int cantidad;

  /// Una sola estrella + número: para tarjetas donde no entra la fila completa.
  final bool compacta;
  final String textoSinResenas;

  static final _forma = RegExp(r'^([1-5])\.(\d)$');

  /// El promedio en décimas (43 para «4.3»), o `null` si no hay o no cumple el contrato.
  static int? decimasDe(String? promedio) {
    final m = promedio == null ? null : _forma.firstMatch(promedio);
    if (m == null) return null;
    final decimas = int.parse(m.group(1)!) * 10 + int.parse(m.group(2)!);
    return decimas > 50 ? null : decimas;
  }

  static String _conComa(int decimas) => '${decimas ~/ 10},${decimas % 10}';

  static String _resenas(int n) => n == 1 ? '1 reseña' : '$n reseñas';

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final decimas = cantidad > 0 ? decimasDe(promedio) : null;
    final estilo = Tipo.cuerpoChico.copyWith(color: t.text2);
    if (decimas == null) {
      return Semantics(
        label: textoSinResenas,
        excludeSemantics: true,
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(IconosDeMarca.estrellaVacia, size: Espacio.s4, color: t.text3),
            const SizedBox(width: Espacio.s1),
            Flexible(child: Text(textoSinResenas, style: estilo)),
          ],
        ),
      );
    }
    final numero = _conComa(decimas);
    return Semantics(
      label: 'Calificación $numero de 5, ${_resenas(cantidad)}',
      excludeSemantics: true,
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (compacta)
            Icon(IconosDeMarca.estrellaLlena, size: Espacio.s4, color: t.warn)
          else
            for (var i = 1; i <= 5; i += 1)
              Icon(
                switch (decimas - (i - 1) * 10) {
                  >= 8 => IconosDeMarca.estrellaLlena,
                  >= 3 => IconosDeMarca.estrellaMedia,
                  _ => IconosDeMarca.estrellaVacia,
                },
                size: Espacio.s4,
                color: decimas - (i - 1) * 10 >= 3 ? t.warn : t.text3,
              ),
          const SizedBox(width: Espacio.s1),
          Text(numero, style: Tipo.cuerpoFuerte.copyWith(color: t.text)),
          const SizedBox(width: Espacio.s1),
          Flexible(child: Text('(${_resenas(cantidad)})', style: estilo)),
        ],
      ),
    );
  }
}

/// La calificación para **elegir** (1 a 5), con su etiqueta visible y el error debajo,
/// asociado y anunciado. Reusa el átomo [EstrellasCalificacion] (cinco botones de 48 dp,
/// cada uno con su «n de 5»). `onChanged == null` la deja quieta (mientras se envía).
class ElegirEstrellas extends StatelessWidget {
  const ElegirEstrellas({
    super.key,
    required this.etiqueta,
    required this.valor,
    required this.onChanged,
    this.error,
    this.icono,
  });

  final String etiqueta;

  /// 0 = todavía sin elegir.
  final int valor;
  final ValueChanged<int>? onChanged;
  final String? error;

  /// Qué se está calificando, delante de la etiqueta.
  final IconData? icono;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final error = this.error;
    return Semantics(
      container: true,
      label: etiqueta,
      value: valor == 0 ? 'Sin elegir' : '$valor de 5',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          ExcludeSemantics(
            child: Row(
              children: [
                if (icono != null) ...[
                  Icon(icono, size: Espacio.s4, color: t.brandTexto),
                  const SizedBox(width: Espacio.s2),
                ],
                Expanded(
                  child: Text(
                    etiqueta,
                    style: Tipo.campoEtiqueta.copyWith(color: t.text),
                  ),
                ),
              ],
            ),
          ),
          EstrellasCalificacion(valor: valor, onChanged: onChanged),
          if (error != null)
            Semantics(
              liveRegion: true,
              child: Row(
                children: [
                  Icon(
                    IconosDeMarca.falloDeCarga,
                    size: Espacio.s4,
                    color: t.errTexto,
                  ),
                  const SizedBox(width: Espacio.s1),
                  Expanded(
                    child: Text(
                      error,
                      style: Tipo.ayuda.copyWith(color: t.errTexto),
                    ),
                  ),
                ],
              ),
            ),
        ],
      ),
    );
  }
}
