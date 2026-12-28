import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_tamano.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/moviles/mostrar_hoja_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'textos_de_tickets.dart';

const rutaMisTickets = '/soporte/tickets';
const rutaNuevoTicket = '/soporte/tickets/nuevo';
const rutaNuevoReclamo = '/pasanaku/reclamos/nuevo';
const rutaMisReclamos = '/pasanaku/reclamos';

/// La puerta a una persona desde Ayuda, en la cabecera: siempre a la vista y sin empujar
/// los tutoriales (va dentro del `Row` de `CabeceraDeInicio`). La elección con su explicación va en la hoja que abre.
class AccesosASoporte extends StatelessWidget {
  const AccesosASoporte({super.key});

  Future<void> _elegir(BuildContext context) async {
    final ruta = await mostrarHojaDeMarca<String>(
      context,
      useSafeArea: true,
      builder: (hoja) => const _OpcionesDeSoporte(),
    );
    if (ruta != null && context.mounted) await context.push(ruta);
  }

  @override
  Widget build(BuildContext context) => Flexible(
    // Cede ante el título con la letra grande del sistema; si no, queda al borde.
    child: Align(
      alignment: AlignmentDirectional.centerEnd,
      child: Boton(
        texto: TextosDeTickets.escribinos,
        icono: IconosDeMarca.chat,
        tamano: BotonTamano.sm,
        onPressed: () => _elegir(context),
      ),
    ),
  );
}

/// Las cuatro opciones, cada una con lo que la distingue: un ticket se conversa; un
/// reclamo formal lleva número y plazo.
class _OpcionesDeSoporte extends StatelessWidget {
  const _OpcionesDeSoporte();

  @override
  Widget build(BuildContext context) => SafeArea(
    child: SingleChildScrollView(
      padding: const EdgeInsets.only(bottom: Espacio.s4),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const Padding(
            padding: EdgeInsets.symmetric(horizontal: Espacio.s4),
            child: TituloDeSeccion(titulo: TextosDeTickets.hablar),
          ),
          for (final (icono, titulo, detalle, ruta) in const [
            (
              IconosDeMarca.chat,
              TextosDeTickets.pedirAyuda,
              TextosDeTickets.pedirAyudaDetalle,
              rutaNuevoTicket,
            ),
            (
              IconosDeMarca.lista,
              TextosDeTickets.misTickets,
              TextosDeTickets.misTicketsDetalle,
              rutaMisTickets,
            ),
            (
              IconosDeMarca.expediente,
              TextosDeTickets.reclamar,
              TextosDeTickets.reclamarDetalle,
              rutaNuevoReclamo,
            ),
            (
              IconosDeMarca.lista,
              TextosDeTickets.misReclamos,
              TextosDeTickets.misReclamosDetalle,
              rutaMisReclamos,
            ),
          ])
            AccesoDeAyuda(
              icono: icono,
              titulo: titulo,
              detalle: detalle,
              onTap: () => Navigator.pop(context, ruta),
            ),
        ],
      ),
    ),
  );
}

/// Un renglón que lleva a otra pantalla: ícono, qué es y para qué sirve.
class AccesoDeAyuda extends StatelessWidget {
  const AccesoDeAyuda({
    super.key,
    required this.icono,
    required this.titulo,
    required this.detalle,
    required this.onTap,
  });
  final IconData icono;
  final String titulo;
  final String detalle;
  final VoidCallback onTap;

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
            onTap: onTap,
          ),
        ),
      ),
    );
  }
}
