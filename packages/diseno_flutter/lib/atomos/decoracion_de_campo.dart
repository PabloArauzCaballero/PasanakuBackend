import 'package:flutter/material.dart';

import 'iconos_de_marca.dart';

import 'borde_con_halo.dart';
import 'contorno_de_control.dart';
import 'movimiento.dart';
import '../tokens/tokens.dart';

/// La caja de un campo: borde, relleno, adorno, ayuda y error.
///
/// Vive aparte porque la usan dos átomos —el campo de texto y el de selección— y dos
/// copias de la misma decoración divergen al primer retoque: un borde que cambia en
/// uno y no en el otro deja un formulario con dos cajas que no son la misma caja.
abstract final class DecoracionDeCampo {
  static InputDecoration de(
    BuildContext context, {
    String? ayuda,
    int lineasDeAyuda = 2,
    int lineasDeError = 3,
    String? ejemplo,
    int? lineasDeEjemplo,
    String? error,
    bool exito = false,
    bool habilitado = true,
    IconData? icono,
    String? prefijo,
    Widget? sufijo,
  }) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme;
    final colorBorde = error != null
        ? t.err
        : exito
        ? t.ok
        : t.contornoDeControl;
    OutlineInputBorder borde(Color color, double ancho) => OutlineInputBorder(
      borderRadius: BorderRadius.circular(Radios.md),
      borderSide: BorderSide(color: color, width: ancho),
    );
    return InputDecoration(
      filled: true,
      // Relleno suave (H4.S1.M8): el campo se lee como un hueco para escribir, no
      // como otra tarjeta blanca. Deshabilitado se funde con el fondo: se apaga.
      fillColor: habilitado ? t.surface2 : t.bg,
      // El prefijo va DENTRO del adorno, no en `prefixText`: Flutter esconde
      // `prefixText` hasta que el campo tiene foco, y un `+591` que aparece recién al
      // tocar no le sirve a nadie — quien no lo ve lo escribe a mano y termina con
      // `+591+59171000090`.
      prefixIcon: (icono == null && prefijo == null)
          ? null
          : Padding(
              padding: const EdgeInsets.only(
                left: Espacio.s4,
                right: Espacio.s2,
              ),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  if (icono != null) Icon(icono, color: t.text3),
                  if (prefijo != null) ...[
                    if (icono != null) const SizedBox(width: Espacio.s2),
                    Text(
                      prefijo,
                      style: texto.bodyLarge?.copyWith(
                        color: t.text2,
                        fontFamily: Fuente.display,
                      ),
                    ),
                  ],
                ],
              ),
            ),
      prefixIconConstraints: const BoxConstraints(minWidth: 0),
      suffixIcon:
          sufijo ??
          (exito && error == null
              ? TweenAnimationBuilder<double>(
                  tween: Tween(begin: 0.6, end: 1),
                  duration: duracion(context, Movimiento.tildeDeValidez),
                  curve: Movimiento.llega,
                  builder: (context, escala, hijo) =>
                      Transform.scale(scale: escala, child: hijo),
                  child: Icon(IconosDeMarca.tilde, color: t.ok),
                )
              : null),
      contentPadding: const EdgeInsets.symmetric(
        horizontal: Espacio.s4,
        vertical: Espacio.s4,
      ),
      enabledBorder: borde(colorBorde, Borde.fino),
      // Foco: línea de marca de 2 px y anillo suave por fuera; con error, en rojo.
      focusedBorder: BordeConHalo(
        borderRadius: BorderRadius.circular(Radios.md),
        borderSide: BorderSide(
          color: error != null ? t.err : t.brand,
          width: Borde.desfase,
        ),
        halo: error != null ? t.errBg : t.halo,
        anchoDeHalo: Borde.foco,
      ),
      disabledBorder: borde(t.border, Borde.fino),
      errorText: error,
      // El ejemplo se ve pero no se lee como nombre: como `hintText`, Flutter lo
      // fundía en la etiqueta del campo y el lector anunciaba «71234567» en vez de
      // «Celular» (UX-M-06). Quien compone el campo lo anuncia como pista.
      // `hint` no hereda el tope que `TextField` le daba a `hintText` (sus `maxLines`,
      // con elipsis): sin él, con texto grande el ejemplo se partía y el campo crecía
      // (golden `ingreso-360-200-desplazado`). Se lo pasa quien compone el campo.
      hint: ejemplo == null
          ? null
          : ExcludeSemantics(
              child: Text(
                ejemplo,
                style: Tipo.cuerpo.copyWith(color: t.textoDeEjemplo),
                maxLines: lineasDeEjemplo,
                overflow: lineasDeEjemplo == null
                    ? null
                    : TextOverflow.ellipsis,
              ),
            ),
      hintStyle: Tipo.cuerpo.copyWith(color: t.textoDeEjemplo),
      errorStyle: texto.bodySmall?.copyWith(color: t.errTexto),
      helperText: error == null ? ayuda : null,
      helperStyle: texto.bodySmall?.copyWith(color: t.text3),
      // Si no se pide más, dos renglones de ayuda y tres de error: en una fila de dos campos, uno que
      // crece y el otro no desalinea las cajas.
      helperMaxLines: lineasDeAyuda,
      errorMaxLines: lineasDeError,
    );
  }
}
