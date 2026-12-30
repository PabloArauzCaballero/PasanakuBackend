import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/capturas_del_expediente.dart';
import 'dominio/cu02_nivel_completo.dart';
import 'dominio/cu02_subir_foto.dart';
import 'dominio/estado_sesion.dart' show mensajeDeError;
import 'dominio/kyc_del_titular.dart';
import 'fotos_del_pedido.dart';
import 'pasos_alta/sacar_captura.dart';
import 'textos_de_nivel_completo.dart';

/// Pedir el nivel más alto y mandar la prueba de vida nueva. No aprueba nada: eso lo hace una
/// persona de Cumplimiento.
class PantallaNivelCompleto extends ConsumerStatefulWidget {
  const PantallaNivelCompleto({super.key});

  @override
  ConsumerState<PantallaNivelCompleto> createState() =>
      _PantallaNivelCompletoState();
}

class _PantallaNivelCompletoState extends ConsumerState<PantallaNivelCompleto> {
  bool _pidiendo = false;
  final Set<CaraDelCarril> _subiendo = {};
  String? _error;

  Future<void> _intentar(
    Future<void> Function() accion,
    VoidCallback alTerminar,
  ) async {
    setState(() => _error = null);
    try {
      await accion();
      ref.invalidate(nivelCompletoProvider);
    } on Object catch (e) {
      if (!mounted) return;
      setState(
        () => _error = mensajeDeError(
          e,
          mensajeDesconocido: TextosDeNivelCompleto.error,
        ),
      );
    } finally {
      if (mounted) setState(alTerminar);
    }
  }

  Future<void> _pedir() async {
    if (_pidiendo) return;
    setState(() => _pidiendo = true);
    await _intentar(
      ref.read(pedirNivelCompletoProvider),
      () => _pidiendo = false,
    );
  }

  Future<void> _capturar(NivelCompleto pedido, CaraDelCarril cara) async {
    if (_subiendo.contains(cara)) return;
    final resultado = await sacarCaptura(context, cara, listas: {cara});
    if (!mounted || resultado is! Map<CaraDelCarril, Captura>) return;
    final captura = resultado[cara];
    if (captura == null) return;
    setState(() => _subiendo.add(cara));
    await _intentar(() async {
      final usuarioId = await ref.read(usuarioIdDeLaSesionProvider.future);
      await ref
          .read(subidaDeFotosProvider)
          .subir(
            usuarioId: usuarioId!,
            cara: cara,
            rutaLocal: captura.ruta,
            formularioId: 'nivel-${pedido.verificacionId}-${cara.name}',
          );
      await captura.eliminarArchivoLocal();
    }, () => _subiendo.remove(cara));
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    body: PantallaConCabecera(
      titulo: TextosDeNivelCompleto.titulo,
      cuerpo: SafeArea(
        top: false,
        child: EstadoDePantalla<NivelCompleto?>(
          valor: ref.watch(nivelCompletoProvider),
          etiquetaDeCarga: TextosDeNivelCompleto.cargando,
          vacio: (pedido) => pedido == null,
          mensajeVacio: TextosDeNivelCompleto.sinSesion,
          reintentar: () => ref.invalidate(nivelCompletoProvider),
          exito: (pedido) => _contenido(pedido!),
        ),
      ),
    ),
  );

  Widget _contenido(NivelCompleto pedido) => ListView(
    padding: const EdgeInsets.all(Espacio.s4),
    children: [
      const IntroDePantalla(
        icono: IconosDeMarca.expediente,
        titulo: TextosDeNivelCompleto.introTitulo,
        explicacion: TextosDeNivelCompleto.introExplicacion,
      ),
      const SizedBox(height: Espacio.s4),
      if (_error != null) ...[
        Alerta(tono: Tono.error, titulo: _error!),
        const SizedBox(height: Espacio.s3),
      ],
      ..._segun(pedido),
    ],
  );

  List<Widget> _segun(NivelCompleto pedido) => switch (pedido.situacion) {
    SituacionDelNivel.noDisponible => const [
      Alerta(
        tono: Tono.info,
        titulo: TextosDeNivelCompleto.noDisponibleTitulo,
        detalle: TextosDeNivelCompleto.noDisponible,
      ),
    ],
    SituacionDelNivel.requiereVerificacion => const [
      Alerta(
        tono: Tono.aviso,
        titulo: TextosDeNivelCompleto.requiereTitulo,
        detalle: TextosDeNivelCompleto.requiere,
      ),
    ],
    SituacionDelNivel.disponible => [_boton(TextosDeNivelCompleto.pedir)],
    SituacionDelNivel.rechazada => [
      Alerta(
        tono: Tono.error,
        titulo: TextosDeNivelCompleto.rechazadaTitulo,
        detalle: pedido.motivoRechazo,
      ),
      const SizedBox(height: Espacio.s3),
      _boton(TextosDeNivelCompleto.volverAPedir),
    ],
    SituacionDelNivel.enRevision =>
      pedido.faltan.isEmpty
          ? const [
              Alerta(
                tono: Tono.info,
                titulo: TextosDeNivelCompleto.enRevisionTitulo,
                detalle: TextosDeNivelCompleto.enRevision,
              ),
            ]
          : [
              FotosDelPedido(
                faltan: pedido.faltan,
                subiendo: _subiendo,
                onCapturar: (cara) => _capturar(pedido, cara),
              ),
            ],
    SituacionDelNivel.aprobada => const [
      Alerta(
        tono: Tono.ok,
        titulo: TextosDeNivelCompleto.aprobadaTitulo,
        detalle: TextosDeNivelCompleto.aprobada,
      ),
    ],
  };

  Widget _boton(String texto) => Boton(
    texto: texto,
    variante: BotonVariante.primario,
    expandido: true,
    cargando: _pidiendo,
    onPressed: _pidiendo ? null : _pedir,
  );
}
