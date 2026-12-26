import 'package:aportaya_diseno/moviles/lista_con_refresco_de_marca.dart';
import 'package:aportaya_diseno/moviles/fondo_de_marca.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/moviles/anclas_de_tutorial.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../anuncios/anuncio_del_lugar.dart';
import '../anuncios/dominio/anuncio.dart';
import 'acciones_de_grupo.dart';
import 'aviso_de_revision_en_grupos.dart';
import 'aporte/dominio/proxima_cuota.dart';
import 'dominio/mis_grupos.dart';
import 'dominio/mis_limites.dart';
import 'expediente/acceso_a_los_expedientes.dart';
import 'expediente/dominio/mis_expedientes.dart';
import 'reparto/acceso_a_lo_que_me_corresponde.dart';
import 'reparto/dominio/proveedor_de_repartos.dart';
import 'resumen_de_compromisos.dart';
import 'secciones_de_mis_grupos.dart';
import 'textos.dart';

/// La pestaña «Grupos»: una tarjeta por cada grupo en el que participo (`TarjetaDeMiGrupo`).
/// Tocar una abre el estado del aporte de ESE grupo.
class PantallaMisGrupos extends ConsumerWidget {
  const PantallaMisGrupos({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final grupos = ref.watch(misGruposProvider);
    final limites = ref.watch(misLimitesProvider).value;
    return Scaffold(
      body: FondoDeMarca.raiz(
        hijo: SafeArea(
          // Deslizar hacia abajo vuelve a pedir los grupos: después de crear uno o de que
          // te acepten en otro, la lista se pone al día sin salir de la pestaña.
          child: ListaConRefrescoDeMarca(
            alRefrescar: () {
              ref.invalidate(misCuotasAbiertasProvider);
              ref.invalidate(misExpedientesProvider);
              ref.invalidate(loQueMeCorrespondeProvider);
              return ref.refresh(misGruposProvider.future);
            },

            padding: const EdgeInsets.all(Espacio.s4),
            children: [
              // Título grande como Inicio (ADR-053): las pestañas de primer nivel no
              // llevan barra de fábrica.
              const CabeceraDeInicio(
                saludo: TextosPasanaku.saludoMisGrupos,
                titulo: TextosPasanaku.tituloMisGrupos,
              ),
              const SizedBox(height: Espacio.s4),
              const AvisoDeRevisionEnGrupos(),
              const AccesoALosExpedientes(aunSinLeer: false),
              const ResumenDeCompromisos(),
              MarcaDeTutorial(
                id: 'pasanaku.mi-estado',
                hijo: EstadoDePantalla<List<GrupoMio>>(
                  valor: grupos,
                  etiquetaDeCarga: TextosPasanaku.cargando,
                  mensajeVacio: TextosPasanaku.sinParticipacion,
                  vacio: (l) => l.isEmpty,
                  reintentar: () => ref.invalidate(misGruposProvider),
                  exito: (lista) =>
                      SeccionesDeMisGrupos(grupos: lista, limites: limites),
                ),
              ),
              const AccesoALoQueMeCorresponde(),
              const SizedBox(height: Espacio.s4),
              AccionesDeGrupo(limites: limites),
              const AnuncioDelLugar(LugarDeAnuncio.grupos, alFinal: true),
            ],
          ),
        ),
      ),
    );
  }
}
