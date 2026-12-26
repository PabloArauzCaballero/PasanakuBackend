import 'dart:async';

import 'package:aportaya_diseno/atomos/boton_icono.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/selector_segmentado.dart';
import 'package:aportaya_diseno/moviles/anclas_de_tutorial.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../navegacion/abrir_destino.dart';
import '../../navegacion/ruta_del_aviso.dart';
import 'dominio.dart';
import 'dominio/mis_avisos.dart';
import 'lista_de_avisos.dart';
import 'proveedor_bandeja.dart';
import 'textos.dart';

/// `/notificaciones/bandeja` (CU-184): lo que se le avisó a la persona, aunque el teléfono no
/// haya sonado. La publicidad va en su propia pestaña.
class PantallaDeBandeja extends ConsumerStatefulWidget {
  const PantallaDeBandeja({super.key});

  @override
  ConsumerState<PantallaDeBandeja> createState() => _PantallaDeBandejaState();
}

class _PantallaDeBandejaState extends ConsumerState<PantallaDeBandeja> {
  GrupoDeAvisos _grupo = GrupoDeAvisos.cuenta;
  bool _marcando = false;

  @override
  void initState() {
    super.initState();
    // La campana pudo leerla hace rato: al abrirla se pone al día, sin tapar lo que ya se ve.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && !ref.read(bandejaProvider(_grupo)).isLoading) {
        ref.invalidate(bandejaProvider);
      }
    });
  }

  Future<void> _marcarTodos() async {
    if (_marcando) return;
    setState(() => _marcando = true);
    final bien = await ref.read(bandejaProvider(_grupo).notifier).marcarTodas();
    if (!mounted) return;
    setState(() => _marcando = false);
    if (bien) {
      ref.invalidate(bandejaProvider);
    } else {
      mostrarSnackbar(context, TextosNotificaciones.noSePudoMarcar);
    }
  }

  void _abrir(Notificacion a) {
    unawaited(ref.read(bandejaProvider(_grupo).notifier).marcarLeida(a.id));
    final ruta = rutaDelAviso(a.ruta);
    if (ruta != null) abrirDestino(GoRouter.of(context), ruta);
  }

  @override
  Widget build(BuildContext context) {
    final deCuenta = ref.watch(sinLeerProvider(GrupoDeAvisos.cuenta));
    final dePublicidad = ref.watch(sinLeerProvider(GrupoDeAvisos.publicidad));
    final faltan = _grupo == GrupoDeAvisos.cuenta ? deCuenta : dePublicidad;
    return Scaffold(
      // Cabecera grande que se compacta al desplazar (ADR-053, H4.S2.M6).
      body: PantallaConCabecera(
        titulo: TextosNotificaciones.titulo,
        accion: faltan == 0
            ? null
            : BotonIcono(
                icono: Icons.done_all,
                etiqueta: TextosNotificaciones.marcarTodos,
                onPressed: _marcando ? null : _marcarTodos,
              ),
        cuerpo: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(
                Espacio.s4,
                Espacio.s2,
                Espacio.s4,
                Espacio.s2,
              ),
              child: SelectorSegmentado<GrupoDeAvisos>(
                opciones: {
                  GrupoDeAvisos.cuenta: TextosNotificaciones.pestana(
                    TextosNotificaciones.deCuenta,
                    deCuenta,
                  ),
                  GrupoDeAvisos.publicidad: TextosNotificaciones.pestana(
                    TextosNotificaciones.publicidad,
                    dePublicidad,
                  ),
                },
                valor: _grupo,
                onChanged: (g) => setState(() => _grupo = g),
              ),
            ),
            Expanded(child: _lista()),
          ],
        ),
      ),
    );
  }

  Widget _lista() {
    final proveedor = bandejaProvider(_grupo);
    final esCuenta = _grupo == GrupoDeAvisos.cuenta;
    return EstadoDePantalla<PaginaDeAvisos>(
      valor: ref.watch(proveedor),
      etiquetaDeCarga: TextosNotificaciones.cargando,
      iconoVacio: IconosDeMarca.avisos,
      tituloVacio: esCuenta
          ? TextosNotificaciones.tituloVacio
          : TextosNotificaciones.tituloVacioPublicidad,
      mensajeVacio: esCuenta
          ? TextosNotificaciones.sinAvisos
          : TextosNotificaciones.sinPublicidad,
      vacio: (p) => p.avisos.isEmpty,
      reintentar: () => ref.invalidate(proveedor),
      exito: (p) => MarcaDeTutorial(
        id: 'notificaciones.bandeja',
        hijo: ListaDeAvisos(
          pagina: p,
          alAbrir: _abrir,
          alRefrescar: () => ref.refresh(proveedor.future),
          cargarMas: ref.read(proveedor.notifier).cargarMas,
        ),
      ),
    );
  }
}
