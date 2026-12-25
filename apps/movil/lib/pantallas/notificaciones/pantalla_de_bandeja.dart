import 'dart:async';

import 'package:aportaya_diseno/atomos/boton_icono.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/selector_segmentado.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/item_de_notificacion.dart';
import 'package:aportaya_diseno/moviles/anclas_de_tutorial.dart';
import 'package:aportaya_diseno/moviles/lista_con_refresco_de_marca.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../navegacion/abrir_destino.dart';
import '../../navegacion/ruta_del_aviso.dart';
import '../alianzas/pie_del_catalogo.dart';
import 'dominio.dart';
import 'dominio/mis_avisos.dart';
import 'icono_de_aviso.dart';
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

/// Los avisos agrupados por día, con el pie que trae los más viejos.
class ListaDeAvisos extends StatelessWidget {
  const ListaDeAvisos({
    super.key,
    required this.pagina,
    required this.alAbrir,
    required this.alRefrescar,
    required this.cargarMas,
  });

  final PaginaDeAvisos pagina;
  final void Function(Notificacion) alAbrir;
  final Future<void> Function() alRefrescar;
  final Future<bool> Function() cargarMas;

  @override
  Widget build(BuildContext context) => ListaConRefrescoDeMarca(
    alRefrescar: alRefrescar,
    padding: const EdgeInsets.only(bottom: Espacio.s6),
    children: [
      for (final grupo in agruparPorDia(pagina.avisos)) ...[
        _EncabezadoDeDia(
          texto: etiquetaDeDia(grupo.dia, DateTime.now()),
          sinLeer: grupo.avisos.where((n) => !n.leida).length,
        ),
        for (final a in grupo.avisos)
          ItemDeNotificacion(
            titulo: a.titulo,
            detalle: a.detalle,
            cuando: _cuandoLegible(a.cuando.toLocal()),
            tono: _tonoDesde(a.tono),
            leida: a.leida,
            icono: iconoDeAviso(rutaDelAviso(a.ruta)),
            onTap: () => alAbrir(a),
          ),
      ],
      if (pagina.siguiente != null)
        PieDelCatalogo(
          key: ValueKey(pagina.siguiente),
          cargarMas: cargarMas,
          cargando: TextosNotificaciones.cargandoMas,
          textoDeFallo: TextosNotificaciones.masFallo,
        ),
    ],
  );

  static Tono _tonoDesde(String valor) => switch (valor) {
    'ok' => Tono.ok,
    'aviso' => Tono.aviso,
    'error' => Tono.error,
    // Una novedad de producto no es un estado de éxito; evita convertir marca en
    // verde semántico dentro de la bandeja.
    'marca' => Tono.neutro,
    _ => Tono.info,
  };

  /// Sin `intl` (no está en `pubspec.yaml`, congelado para este carril): una fecha
  /// relativa simple alcanza para la bandeja y no agrega dependencia.
  static String _cuandoLegible(DateTime cuando) {
    final diferencia = DateTime.now().difference(cuando);
    if (diferencia.inMinutes < 1) return TextosNotificaciones.ahora;
    if (diferencia.inMinutes < 60) {
      return TextosNotificaciones.haceMinutos(diferencia.inMinutes);
    }
    if (diferencia.inHours < 24) {
      return TextosNotificaciones.haceHoras(diferencia.inHours);
    }
    return '${cuando.day.toString().padLeft(2, '0')}/${cuando.month.toString().padLeft(2, '0')}';
  }
}

/// «Hoy · 2 sin leer»: el día en que llegaron y cuántos faltan por abrir. El conteo va
/// en palabras, no solo en el punto de color.
class _EncabezadoDeDia extends StatelessWidget {
  const _EncabezadoDeDia({required this.texto, required this.sinLeer});

  final String texto;
  final int sinLeer;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Semantics(
      header: true,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(
          Espacio.s4,
          Espacio.s4,
          Espacio.s4,
          Espacio.s2,
        ),
        child: Text(
          sinLeer == 0
              ? texto
              : '$texto · ${TextosNotificaciones.sinLeer(sinLeer)}',
          style: Theme.of(
            context,
          ).textTheme.labelLarge?.copyWith(color: t.text2),
        ),
      ),
    );
  }
}
