import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'accesos_a_soporte.dart' show rutaNuevoReclamo;
import 'textos_de_tickets.dart';

/// El pie de un formulario: el botón y, pegado encima, por qué no salió. Así el error se
/// ve sin buscarlo aunque el formulario esté desplazado, y el lector lo anuncia.
class PieConError extends StatelessWidget {
  const PieConError({
    super.key,
    required this.texto,
    required this.onPressed,
    this.cargando = false,
    this.error,
  });
  final String texto;
  final VoidCallback onPressed;
  final bool cargando;
  final ErrorPresentable? error;

  @override
  Widget build(BuildContext context) => BarraDeAccion(
    hijo: Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (error case final e?) ...[
          Semantics(
            liveRegion: true,
            child: Alerta(titulo: e.mensaje, tono: Tono.error),
          ),
          const SizedBox(height: Espacio.s3),
        ],
        Boton(
          texto: texto,
          variante: BotonVariante.primario,
          expandido: true,
          cargando: cargando,
          onPressed: onPressed,
        ),
      ],
    ),
  );
}

/// La otra puerta: del ticket al reclamo formal y del reclamo al ticket, con la
/// diferencia dicha en una línea.
class OtraPuerta extends StatelessWidget {
  const OtraPuerta({
    super.key,
    required this.titulo,
    required this.detalle,
    required this.accion,
    required this.ruta,
  });
  const OtraPuerta.alReclamo({super.key})
    : titulo = TextosDeTickets.prefieroReclamar,
      detalle = TextosDeTickets.prefieroReclamarDetalle,
      accion = TextosDeTickets.reclamar,
      ruta = rutaNuevoReclamo;
  final String titulo;
  final String detalle;
  final String accion;
  final String ruta;

  @override
  Widget build(BuildContext context) => Alerta(
    titulo: titulo,
    detalle: detalle,
    tono: Tono.neutro,
    accion: Boton(
      texto: accion,
      variante: BotonVariante.enlace,
      onPressed: () => context.push(ruta),
    ),
  );
}

/// La operación desde la que se pide ayuda, y la salida si era por otra cosa.
class SobreQueOperacion extends StatelessWidget {
  const SobreQueOperacion({
    super.key,
    required this.tipo,
    required this.alQuitar,
  });
  final String tipo;
  final VoidCallback alQuitar;

  @override
  Widget build(BuildContext context) => Alerta(
    titulo: TextosDeTickets.sobre(tipo),
    detalle: TextosDeTickets.sobreDetalle,
    accion: Boton(
      texto: TextosDeTickets.quitarReferencia,
      variante: BotonVariante.enlace,
      onPressed: alQuitar,
    ),
  );
}

/// Debajo del formulario: la foto va después, y la otra puerta es un reclamo.
class LoDemasDelTicket extends StatelessWidget {
  const LoDemasDelTicket({super.key});

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      const SizedBox(height: Espacio.s2),
      Text(
        TextosDeTickets.fotoDespues,
        style: Tipo.cuerpoChico.copyWith(color: Tokens.of(context).text2),
      ),
      const SizedBox(height: Espacio.s4),
      const OtraPuerta.alReclamo(),
    ],
  );
}
