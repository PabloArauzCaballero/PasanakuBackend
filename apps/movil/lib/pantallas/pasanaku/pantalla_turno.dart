import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/rueda.dart';
import 'package:aportaya_diseno/moleculas/riel_de_turnos.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/panel_sorteo.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/paquete_del_sorteo.dart';
import 'textos.dart';
import 'textos_de_verificacion_del_grupo.dart';

/// CU-61 · el turno del grupo, con el sorteo de desempate verificable desde la app
/// (gate propio de F5, P-19).
///
/// Esta pantalla no reproduce el orden: por eso no dice que coincide. La comprobación
/// está en la verificación pública, a un toque (ADR-053).
class PantallaTurno extends ConsumerWidget {
  const PantallaTurno({
    super.key,
    required this.sorteoId,
    required this.total,
    required this.miTurno,
    required this.turnoActual,
  });
  final String sorteoId;
  final int total;
  final int miTurno;
  final int turnoActual;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final paquete = ref.watch(paqueteDelSorteoProvider(sorteoId));
    return Scaffold(
      // Cabecera grande que se compacta al desplazar (ADR-053, H4.S2.M6).
      body: PantallaConCabecera(
        titulo: TextosPasanaku.tituloTurno,
        cuerpo: SafeArea(
          top: false,
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(Espacio.s4),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                if (total > 0) ...[
                  // La rueda es la protagonista: cada tramo es un turno, el tuyo lleva un punto.
                  Center(
                    child: Rueda(
                      turnos: total,
                      cobrados: (turnoActual - 1).clamp(0, total),
                      miTurno: miTurno >= 1 && miTurno <= total
                          ? miTurno - 1
                          : null,
                      turnoActual: turnoActual >= 1 && turnoActual <= total
                          ? turnoActual - 1
                          : null,
                      diametro: 200,
                    ),
                  ),
                  const SizedBox(height: Espacio.s4),
                  // Sin turnos no hay riel que contar: «Turno 0 de 0 · te toca ahora» dice
                  // algo falso (peor caso, H8.S2.M2).
                  Tarjeta(
                    child: RielDeTurnos(
                      total: total,
                      actual: turnoActual,
                      mio: miTurno,
                    ),
                  ),
                  const SizedBox(height: Espacio.s5),
                ],
                Text(
                  TextosPasanaku.sorteoTitulo,
                  style: Tipo.titulo3.copyWith(color: Tokens.of(context).text),
                ),
                const SizedBox(height: Espacio.s1),
                Text(
                  TextosDeVerificacionDelGrupo.turnoSorteoExplicacion,
                  style: Tipo.cuerpoChico.copyWith(
                    color: Tokens.of(context).text2,
                  ),
                ),
                const SizedBox(height: Espacio.s3),
                EstadoDePantalla(
                  valor: paquete,
                  etiquetaDeCarga: TextosPasanaku.cargando,
                  mensajeVacio: 'Todavía no hay sorteo para este grupo.',
                  reintentar: () =>
                      ref.invalidate(paqueteDelSorteoProvider(sorteoId)),
                  exito: (p) => Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Tarjeta(
                        child: PanelSorteo(
                          pasos: [
                            (
                              nombre: 'Compromiso publicado',
                              hash: p.hashComprometido,
                              cuando: 'Antes de sortear',
                            ),
                            if (p.semillaRevelada != null)
                              (
                                nombre: 'Semilla revelada',
                                hash: p.semillaRevelada!,
                                cuando: 'Al revelar',
                              ),
                          ],
                          revelar: p.semillaRevelada != null,
                          coincide: null,
                        ),
                      ),
                      const SizedBox(height: Espacio.s4),
                      Boton(
                        texto: TextosDeVerificacionDelGrupo.comprobarSorteo,
                        variante: BotonVariante.secundario,
                        expandido: true,
                        onPressed: () => context.push(
                          '/pasanaku/sorteos/$sorteoId/verificar',
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
