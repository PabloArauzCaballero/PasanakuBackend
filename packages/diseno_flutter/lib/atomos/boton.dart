import 'dart:async';

import 'package:flutter/material.dart';

import '../atomos/boton_tamano.dart';
import '../atomos/hundido_al_tocar.dart';
import '../atomos/boton_variante.dart';
import '../atomos/superficie_viva.dart';
import '../moviles/alcance_haptica.dart';
import '../tokens/tokens.dart';

/// El botón, con sus siete estados: normal, hover, presionado, foco, deshabilitado,
/// cargando y —para efectos— bloqueado mientras envía. `cargando` deshabilita y
/// muestra progreso: el doble toque no puede duplicar un efecto.
class Boton extends StatelessWidget {
  const Boton({
    super.key,
    required this.texto,
    required this.onPressed,
    this.variante = BotonVariante.secundario,
    this.tamano = BotonTamano.base,
    this.cargando = false,
    this.icono,
    this.expandido = false,
    this.maxLineas = 2,
    this.motivoDeBloqueo,
  });

  final String texto;
  final VoidCallback? onPressed;
  final BotonVariante variante;
  final BotonTamano tamano;
  final bool cargando;
  final IconData? icono;
  final bool expandido;

  /// Cuántas líneas puede ocupar el texto antes de cortarse. Dos por defecto: una
  /// etiqueta honesta como «Ver aportes pendientes» no entra en una sola dentro de
  /// media pantalla, y cortarla con puntos suspensivos esconde justamente el verbo.
  final int maxLineas;

  /// Instrucción visible cuando la acción todavía no se puede realizar.
  final String? motivoDeBloqueo;

  bool get _habilitado => onPressed != null && !cargando;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final (fondo, frente, borde) = switch (variante) {
      BotonVariante.primario => (t.verdeSolido, t.sobreVerdeSolido, null),
      // Pagar o aportar algo que vence: el único naranja de la pantalla.
      BotonVariante.urgencia => (t.accent, t.accentInk, null),
      BotonVariante.secundario => (t.surface, t.text, t.fieldBorder),
      BotonVariante.fantasma => (Colors.transparent, t.text2, t.fieldBorder),
      // Una acción irreversible (dar de baja, rechazar) se pinta en rojo sólido.
      BotonVariante.peligro => (t.rojoSolido, t.sobreRojoSolido, null),
      BotonVariante.enlace => (Colors.transparent, t.brandTexto, null),
    };
    final alto = switch (tamano) {
      // 52 por omisión (ADR-053): el botón de una app de plata se toca con el pulgar.
      BotonTamano.sm => Tactil.minimo - Espacio.s2,
      BotonTamano.base => Tactil.minimo + Espacio.s1,
      BotonTamano.lg => Tactil.minimo + Espacio.s2,
    };
    // Deshabilitado no es «el mismo botón, más pálido»: es otro color. Bajarle la
    // opacidad al naranja da un naranja claro que sigue leyéndose como acción y deja a
    // la persona tocando algo que no responde. Apagado se ve apagado.
    final apagado = !_habilitado && !cargando;
    // Con relleno y vivo: el color lo pinta `SuperficieViva` (relleno plano y
    // sombra mínima) y el `FilledButton` queda transparente encima, sólo para el toque, el
    // foco y el teclado.
    final vivo = !apagado && fondo != Colors.transparent;
    final estilo = ButtonStyle(
      backgroundColor: WidgetStatePropertyAll(
        vivo
            ? Colors.transparent
            : apagado
            ? (fondo == Colors.transparent ? fondo : t.surface2)
            : fondo,
      ),
      elevation: const WidgetStatePropertyAll(0),
      foregroundColor: WidgetStatePropertyAll(apagado ? t.text3 : frente),
      overlayColor: WidgetStatePropertyAll(frente.withValues(alpha: 0.08)),
      minimumSize: WidgetStatePropertyAll(Size(Tactil.minimo, alto)),
      // La bóveda le da al botón 18px de aire a los costados (`.btn`); s4 es el token
      // más cercano. Pero a un botón `expandido` el ancho se lo da el padre, así que
      // ese relleno deja de ser aire y pasa a ser espacio que le falta a su propia
      // palabra: tres botones con ícono en una fila de teléfono cortaban «Recargar»
      // en «Recar…». Expandido, el relleno es apenas un mínimo de cortesía.
      // Arriba y abajo solo se nota con dos renglones: sin él, el texto toca el borde.
      padding: WidgetStatePropertyAll(
        EdgeInsets.symmetric(
          horizontal: expandido ? Espacio.s2 : Espacio.s4,
          vertical: Espacio.s2,
        ),
      ),
      // Píldora. El contorno va en `side` y no en la forma: Material le da prioridad al
      // `side` del tema sobre el de la forma. Apagado conserva el contorno aunque la
      // variante no lo tenga: sin forma, se lee como texto suelto (hallazgo T3).
      shape: const WidgetStatePropertyAll(StadiumBorder()),
      side: WidgetStatePropertyAll(
        apagado && fondo != Colors.transparent
            ? BorderSide(color: t.fieldBorder, width: Borde.fino)
            : borde == null
            ? BorderSide.none
            : BorderSide(color: borde, width: Borde.fino),
      ),
      textStyle: const WidgetStatePropertyAll(Tipo.boton),
    );
    final hijo = Row(
      mainAxisSize: expandido ? MainAxisSize.max : MainAxisSize.min,
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        if (cargando) ...[
          SizedBox(
            width: Espacio.s4,
            height: Espacio.s4,
            child: CircularProgressIndicator(
              strokeWidth: Borde.foco - Borde.fino,
              color: frente,
            ),
          ),
          const SizedBox(width: Espacio.s2),
        ] else if (icono != null) ...[
          // Un ícono de 20 y un respiro de s1: con s5/s2 —lo que había— un botón
          // expandido de una fila de tres se quedaba sin ancho para su palabra.
          Icon(icono, size: Espacio.s5 - Espacio.s1),
          const SizedBox(width: Espacio.s1 + 2),
        ],
        Flexible(
          child: Text(
            texto,
            semanticsLabel: cargando ? '$texto, enviando' : null,
            textAlign: TextAlign.center,
            overflow: TextOverflow.ellipsis,
            maxLines: maxLineas,
          ),
        ),
      ],
    );
    final boton = FilledButton(
      onPressed: _habilitado
          ? () {
              if (variante == BotonVariante.primario ||
                  variante == BotonVariante.urgencia) {
                unawaited(AlcanceHaptica.maybeOf(context)?.botonPrimario());
              }
              onPressed!();
            }
          : null,
      style: estilo,
      child: hijo,
    );
    // Sin un `Semantics(button: true)` propio: el `FilledButton` ya es el botón,
    // con su nombre y su estado. Envolverlo en otro creaba un botón sin nombre que
    // contenía al nombrado («botones anidados», UX-M-06).
    final Widget contenido = vivo
        ? SuperficieViva(
            color: fondo,
            colorDelTexto: frente,
            radio: Radios.pill,
            activo: _habilitado,
            cargando: cargando,
            child: boton,
          )
        : HundidoAlTocar(activo: _habilitado, child: boton);
    final motivo = motivoDeBloqueo?.trim();
    if (motivo == null || motivo.isEmpty || _habilitado || cargando) {
      return contenido;
    }
    return Column(
      crossAxisAlignment: expandido
          ? CrossAxisAlignment.stretch
          : CrossAxisAlignment.center,
      mainAxisSize: MainAxisSize.min,
      children: [
        contenido,
        const SizedBox(height: Espacio.s2),
        Text(
          motivo,
          textAlign: TextAlign.center,
          style: Tipo.ayuda.copyWith(color: t.text2),
        ),
      ],
    );
  }
}
