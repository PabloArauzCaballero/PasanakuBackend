import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/item_de_notificacion.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio.dart';
import 'icono_de_aviso.dart';
import 'proveedor_bandeja.dart';
import 'textos.dart';
import 'package:aportaya_diseno/moviles/anclas_de_tutorial.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';

/// `/notificaciones/bandeja`. Compone `ItemDeNotificacion` por cada aviso; la lista
/// vive en Riverpod, no en la pantalla (regla del organismo/molécula: sin lógica).
class PantallaDeBandeja extends ConsumerWidget {
  const PantallaDeBandeja({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final avisos = ref.watch(bandejaProvider);
    return Scaffold(
      // Cabecera grande que se compacta al desplazar (ADR-053, H4.S2.M6).
      body: PantallaConCabecera(
        titulo: TextosNotificaciones.titulo,
        cuerpo: avisos.isEmpty
            ? const EstadoVacio(
                icono: IconosDeMarca.avisos,
                titulo: TextosNotificaciones.tituloVacio,
                mensaje: TextosNotificaciones.sinAvisos,
              )
            : MarcaDeTutorial(
                id: 'notificaciones.bandeja',
                hijo: ListView(
                  children: [
                    for (final grupo in agruparPorDia(avisos)) ...[
                      _EncabezadoDeDia(
                        texto: etiquetaDeDia(grupo.dia, DateTime.now()),
                        sinLeer: grupo.avisos.where((n) => !n.leida).length,
                      ),
                      for (final a in grupo.avisos)
                        ItemDeNotificacion(
                          titulo: a.titulo,
                          detalle: a.detalle,
                          cuando: _cuandoLegible(a.cuando),
                          tono: _tonoDesde(a.tono),
                          leida: a.leida,
                          icono: iconoDeAviso(a.ruta),
                          onTap: () {
                            ref
                                .read(bandejaProvider.notifier)
                                .marcarLeida(a.id);
                            final ruta = a.ruta;
                            if (ruta != null) context.push(ruta);
                          },
                        ),
                    ],
                  ],
                ),
              ),
      ),
    );
  }

  Tono _tonoDesde(String valor) => switch (valor) {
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
  String _cuandoLegible(DateTime cuando) {
    final diferencia = DateTime.now().difference(cuando);
    if (diferencia.inMinutes < 1) return TextosNotificaciones.ahora;
    if (diferencia.inMinutes < 60) {
      return TextosNotificaciones.haceMinutos(diferencia.inMinutes);
    }
    if (diferencia.inHours < 24) {
      return TextosNotificaciones.haceHoras(diferencia.inHours);
    }
    final d = cuando;
    return '${d.day.toString().padLeft(2, '0')}/${d.month.toString().padLeft(2, '0')}';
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
