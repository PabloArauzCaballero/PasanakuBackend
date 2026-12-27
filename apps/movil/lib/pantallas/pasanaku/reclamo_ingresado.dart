import 'package:aportaya_cliente_cumplimiento/aportaya_cliente_cumplimiento.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/moleculas/fila_de_dato.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';

import 'textos_del_reclamo.dart';

/// CU-52 · La constancia: número, plazo y qué hacer si la respuesta no convence. Los dos
/// primeros los fija el servidor; la app no calcula ningún plazo.
class ReclamoIngresado extends StatelessWidget {
  const ReclamoIngresado({super.key, required this.reclamo});
  final SalidaReclamoPropio reclamo;

  Future<void> _copiar(BuildContext context) async {
    await Clipboard.setData(ClipboardData(text: reclamo.codigo));
    if (context.mounted) mostrarSnackbar(context, TextosDelReclamo.copiado);
  }

  @override
  Widget build(BuildContext context) {
    final r = reclamo;
    final plazo = Fecha.formatear(
      r.plazoRespuesta.toIso8601String(),
      conHora: false,
    );
    return Scaffold(
      bottomNavigationBar: BarraDeAccion(
        hijo: Boton(
          texto: TextosDelReclamo.volver,
          variante: BotonVariante.primario,
          expandido: true,
          onPressed: () => context.go('/soporte/ayuda'),
        ),
      ),
      body: PantallaConCabecera(
        titulo: TextosDelReclamo.titulo,
        cuerpo: SingleChildScrollView(
          padding: const EdgeInsets.all(Espacio.s4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Semantics(
                liveRegion: true,
                child: const EstadoDeTramite(
                  icono: IconosDeMarca.tramiteListo,
                  tono: Tono.ok,
                  titulo: TextosDelReclamo.listoTitulo,
                  detalle: TextosDelReclamo.guardalo,
                ),
              ),
              const SizedBox(height: Espacio.s4),
              Tarjeta(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    FilaDeDato(
                      etiqueta: TextosDelReclamo.numero,
                      valor: r.codigo,
                    ),
                    FilaDeDato(
                      etiqueta: TextosDelReclamo.plazo,
                      valor:
                          '$plazo (${TextosDelReclamo.dias(r.diasHabilesPlazo)})',
                    ),
                    const SizedBox(height: Espacio.s2),
                    Boton(
                      texto: TextosDelReclamo.copiar,
                      icono: IconosDeMarca.copiar,
                      onPressed: () => _copiar(context),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: Espacio.s4),
              const Alerta(
                titulo: TextosDelReclamo.segundaInstanciaTitulo,
                detalle: TextosDelReclamo.segundaInstancia,
                tono: Tono.neutro,
              ),
            ],
          ),
        ),
      ),
    );
  }
}
