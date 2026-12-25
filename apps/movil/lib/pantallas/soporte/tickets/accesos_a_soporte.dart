import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'textos_de_tickets.dart';

const rutaMisTickets = '/soporte/tickets';
const rutaNuevoTicket = '/soporte/tickets/nuevo';
const rutaNuevoReclamo = '/pasanaku/reclamos/nuevo';

/// Las tres maneras de hablar con AportaYa, cada una con lo que la distingue: un ticket
/// se conversa; un reclamo formal lleva número y plazo.
class AccesosASoporte extends StatelessWidget {
  const AccesosASoporte({super.key});

  @override
  Widget build(BuildContext context) => const Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      TituloDeSeccion(titulo: TextosDeTickets.hablarConAlguien),
      Panel(
        relleno: EdgeInsets.zero,
        hijo: Column(
          children: [
            AccesoDeAyuda(
              icono: IconosDeMarca.chat,
              titulo: TextosDeTickets.pedirAyuda,
              detalle: TextosDeTickets.pedirAyudaDetalle,
              ruta: rutaNuevoTicket,
            ),
            AccesoDeAyuda(
              icono: IconosDeMarca.lista,
              titulo: TextosDeTickets.misTickets,
              detalle: TextosDeTickets.misTicketsDetalle,
              ruta: rutaMisTickets,
            ),
            AccesoDeAyuda(
              icono: IconosDeMarca.expediente,
              titulo: TextosDeTickets.reclamar,
              detalle: TextosDeTickets.reclamarDetalle,
              ruta: rutaNuevoReclamo,
            ),
          ],
        ),
      ),
    ],
  );
}

/// Un renglón que lleva a otra pantalla: ícono, qué es y para qué sirve.
class AccesoDeAyuda extends StatelessWidget {
  const AccesoDeAyuda({
    super.key,
    required this.icono,
    required this.titulo,
    required this.detalle,
    required this.ruta,
  });
  final IconData icono;
  final String titulo;
  final String detalle;
  final String ruta;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return MergeSemantics(
      child: Semantics(
        button: true,
        child: Material(
          type: MaterialType.transparency,
          child: ListTile(
            leading: Icon(icono, color: t.brandTexto),
            title: Text(
              titulo,
              style: Tipo.cuerpoFuerte.copyWith(color: t.text),
            ),
            subtitle: Text(
              detalle,
              style: Tipo.cuerpoChico.copyWith(color: t.text2),
            ),
            trailing: Icon(IconosDeMarca.seguir, color: t.text3),
            onTap: () => context.push(ruta),
          ),
        ),
      ),
    );
  }
}
