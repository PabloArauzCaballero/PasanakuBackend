import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'aviso_de_fallo.dart';
import 'dominio/estado_sesion.dart' show mensajeDeError, trazaDeError;
import 'dominio/recuperacion_asistida.dart';
import 'textos_de_recuperacion_asistida.dart';

/// Desde cuándo podría entrar quien está recuperando MI cuenta. `null` si nadie.
final recuperacionEnEsperaProvider = FutureProvider.autoDispose<DateTime?>(
  (ref) => ref.watch(recuperacionConAyudaProvider).enEspera(),
);

/// CU-09 §4b — la dueña, con su sesión, frena una recuperación que no pidió. Llega desde el aviso.
class PantallaDeFrenarRecuperacion extends ConsumerStatefulWidget {
  const PantallaDeFrenarRecuperacion({super.key});

  @override
  ConsumerState<PantallaDeFrenarRecuperacion> createState() =>
      _PantallaDeFrenarRecuperacionState();
}

class _PantallaDeFrenarRecuperacionState
    extends ConsumerState<PantallaDeFrenarRecuperacion> {
  var _frenando = false;
  FrenoHecho? _hechoAsi;
  Object? _fallo;

  Future<void> _frenar() async {
    if (_frenando) return;
    setState(() {
      _frenando = true;
      _fallo = null;
    });
    try {
      final hecho = await ref.read(recuperacionConAyudaProvider).frenar();
      if (mounted) setState(() => _hechoAsi = hecho);
    } on Object catch (e) {
      if (mounted) setState(() => _fallo = e);
    } finally {
      if (mounted) setState(() => _frenando = false);
    }
  }

  void _salir() => context.canPop() ? context.pop() : context.go('/ingreso');

  @override
  Widget build(BuildContext context) {
    final espera = ref.watch(recuperacionEnEsperaProvider);
    return Scaffold(
      key: const Key('pantalla-frenar-recuperacion'),
      body: PantallaConCabecera(
        titulo: TextosDeAsistida.frenoCabecera,
        alVolver: _salir,
        cuerpo: ListView(
          padding: const EdgeInsets.all(Espacio.s4),
          children: [
            if (_hechoAsi case final hecho?)
              ..._hecho(hecho)
            else
              ...espera.when(
                loading: () => const [
                  Center(child: CircularProgressIndicator()),
                ],
                error: (e, _) => [
                  _aviso(e),
                  Boton(
                    texto: TextosDeAsistida.reintentar,
                    icono: IconosDeMarca.reintentar,
                    variante: BotonVariante.secundario,
                    onPressed: () =>
                        ref.invalidate(recuperacionEnEsperaProvider),
                  ),
                ],
                data: (desde) => desde == null ? _nada() : _pregunta(desde),
              ),
          ],
        ),
      ),
    );
  }

  List<Widget> _pregunta(DateTime desde) => [
    if (_fallo case final fallo?) _aviso(fallo),
    EstadoDeTramite(
      icono: IconosDeMarca.estadoAviso,
      tono: Tono.aviso,
      titulo: TextosDeAsistida.frenoTitulo,
      detalle: TextosDeAsistida.frenoExplicacion(
        Fecha.formatear(desde.toIso8601String()),
      ),
    ),
    const SizedBox(height: Espacio.s4),
    Boton(
      texto: _frenando ? TextosDeAsistida.frenando : TextosDeAsistida.noFuiYo,
      icono: IconosDeMarca.candado,
      variante: BotonVariante.peligro,
      expandido: true,
      cargando: _frenando,
      onPressed: _frenar,
    ),
    const SizedBox(height: Espacio.s2),
    TextButton(
      onPressed: _frenando ? null : _salir,
      child: const Text(TextosDeAsistida.fuiYo),
    ),
  ];

  List<Widget> _hecho(FrenoHecho hecho) => [
    Semantics(
      liveRegion: true,
      child: hecho.alEquipo
          ? EstadoDeTramite(
              icono: IconosDeMarca.estadoAviso,
              tono: Tono.aviso,
              titulo: TextosDeAsistida.enManosDelEquipo,
              detalle: TextosDeAsistida.enManosDelEquipoDetalle(
                _fecha(hecho.resuelvenAntesDe),
              ),
            )
          : const EstadoDeTramite(
              icono: IconosDeMarca.listo,
              tono: Tono.ok,
              titulo: TextosDeAsistida.frenada,
              detalle: TextosDeAsistida.frenadaDetalle,
            ),
    ),
    const SizedBox(height: Espacio.s4),
    Boton(
      texto: TextosDeAsistida.cambiarClave,
      icono: IconosDeMarca.contrasena,
      variante: BotonVariante.primario,
      expandido: true,
      onPressed: () => context.push('/identidad/contrasena'),
    ),
  ];

  String? _fecha(DateTime? d) =>
      d == null ? null : Fecha.formatear(d.toIso8601String());

  List<Widget> _nada() => const [
    EstadoDeTramite(
      icono: IconosDeMarca.listo,
      tono: Tono.ok,
      titulo: TextosDeAsistida.nadaTitulo,
      detalle: TextosDeAsistida.nadaDetalle,
    ),
  ];

  Widget _aviso(Object e) => AvisoDeFallo(
    error: mensajeDeError(
      e,
      mensajeDesconocido: 'No pudimos consultarlo. Probá de nuevo.',
    ),
    trazaId: trazaDeError(e),
  );
}
