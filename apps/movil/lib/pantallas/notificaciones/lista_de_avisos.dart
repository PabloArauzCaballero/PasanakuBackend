import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/item_de_notificacion.dart';
import 'package:aportaya_diseno/moviles/lista_con_refresco_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../navegacion/ruta_del_aviso.dart';
import '../alianzas/pie_del_catalogo.dart';
import 'dominio.dart';
import 'dominio/mis_avisos.dart';
import 'icono_de_aviso.dart';
import 'textos.dart';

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
