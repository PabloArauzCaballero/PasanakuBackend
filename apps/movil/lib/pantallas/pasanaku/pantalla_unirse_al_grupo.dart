import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../navegacion/acceso_a_rutas.dart';
import '../../proveedores/sesion.dart';
import 'dominio/enlace_del_grupo.dart';
import 'dominio/enlace_para_compartir.dart';
import 'dominio/mis_grupos.dart';
import 'enlace_que_ya_no_sirve.dart';
import 'enlace_resumen_del_grupo.dart';
import 'textos_de_conversion.dart';
import 'textos_enlace_del_grupo.dart';

/// Quien abre el enlace del grupo (o escanea su QR) ve el grupo —sin datos de sus
/// integrantes— y pide unirse; el organizador decide (CU-69, 2026-10-19). Sin la
/// identidad verificada, se la pide primero: el servidor la exige igual (AP-CU68-02).
class PantallaUnirseAlGrupo extends ConsumerStatefulWidget {
  const PantallaUnirseAlGrupo({super.key, required this.codigo});
  final String codigo;

  @override
  ConsumerState<PantallaUnirseAlGrupo> createState() =>
      _PantallaUnirseAlGrupoState();
}

class _PantallaUnirseAlGrupoState extends ConsumerState<PantallaUnirseAlGrupo> {
  bool _pidiendo = false;
  bool _pedido = false;
  bool _enlaceVencido = false;
  String? _error;

  Future<void> _pedir() async {
    if (_pidiendo) return;
    setState(() {
      _pidiendo = true;
      _error = null;
    });
    try {
      await ref.read(pedirUnirseProvider)(widget.codigo);
      ref.invalidate(misGruposProvider);
      if (mounted) setState(() => _pedido = true);
    } on Object catch (e) {
      if (mounted) {
        setState(() {
          // Venció mientras la persona leía: el mismo estado que al abrirlo vencido.
          _enlaceVencido = esEnlaceQueYaNoSirve(e);
          _error = textoDelPedidoRechazado(e);
        });
      }
    } finally {
      if (mounted) setState(() => _pidiendo = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    // Un código con otra forma no se consulta: el servidor diría lo mismo (UX-M-05).
    if (_enlaceVencido || !esCodigoDeEnlaceDelGrupo(widget.codigo)) {
      return _conMarco(const [EnlaceQueYaNoSirve()]);
    }
    final detalle = ref.watch(detalleDelEnlaceProvider(widget.codigo));
    final requiereVerificacion = ref.watch(sesionProvider).requiereVerificacion;
    final error = _error;
    // Vencido o anulado al abrirlo: sin «Volver a intentar». Un 5xx sí lo ofrece.
    if (esEnlaceQueYaNoSirve(detalle.error)) {
      return _conMarco(const [EnlaceQueYaNoSirve()]);
    }
    return _conMarco([
      if (_pedido)
        ..._pedidoEnviado(context)
      else
        EstadoDePantalla<DetalleEnlaceDelGrupo>(
          valor: detalle,
          mensajeVacio: '',
          reintentar: () =>
              ref.invalidate(detalleDelEnlaceProvider(widget.codigo)),
          exito: (d) => Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              ResumenDelEnlace(detalle: d),
              const SizedBox(height: Espacio.s4),
              if (error != null) ...[
                Alerta(titulo: error, tono: Tono.error),
                const SizedBox(height: Espacio.s3),
              ],
              // Primero: ni un grupo lleno ni la identidad cambian que el pedido ya está.
              if (d.yaPediste ?? false) ...[
                const Alerta(
                  titulo: TextosEnlaceDelGrupo.yaPediste,
                  detalle: TextosEnlaceDelGrupo.yaPedisteDetalle,
                  tono: Tono.info,
                ),
                const SizedBox(height: Espacio.s4),
                ..._irAMisGrupos(context),
              ] else if (d.cuposLibres == 0)
                const Alerta(
                  titulo: TextosEnlaceDelGrupo.grupoLleno,
                  tono: Tono.aviso,
                )
              else if (requiereVerificacion) ...[
                const Alerta(
                  titulo: TextosEnlaceDelGrupo.verificarPrimero,
                  tono: Tono.info,
                ),
                const SizedBox(height: Espacio.s3),
                Boton(
                  texto: TextosEnlaceDelGrupo.verificarMiIdentidad,
                  variante: BotonVariante.primario,
                  expandido: true,
                  onPressed: () => context.push(rutaDeVerificarIdentidad),
                ),
              ] else ...[
                const Alerta(
                  titulo: TextosDeConversion.alPedirTitulo,
                  detalle: TextosEnlaceDelGrupo.avisoDeDatos,
                  tono: Tono.info,
                ),
                const SizedBox(height: Espacio.s3),
                Boton(
                  key: const ValueKey('pedir-unirme'),
                  texto: TextosEnlaceDelGrupo.pedirUnirme,
                  variante: BotonVariante.primario,
                  expandido: true,
                  cargando: _pidiendo,
                  onPressed: _pedir,
                ),
              ],
            ],
          ),
        ),
    ]);
  }

  Widget _conMarco(List<Widget> hijos) => Scaffold(
    body: SafeArea(
      child: ListView(
        padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
        children: [
          const CabeceraDeSeccion(titulo: TextosEnlaceDelGrupo.tituloUnirse),
          ...hijos,
        ],
      ),
    ),
  );

  List<Widget> _pedidoEnviado(BuildContext context) => [
    const Alerta(
      titulo: TextosEnlaceDelGrupo.pedidoEnviado,
      detalle: TextosEnlaceDelGrupo.pedidoEnviadoDetalle,
      tono: Tono.ok,
    ),
    const SizedBox(height: Espacio.s4),
    ..._irAMisGrupos(context),
  ];

  List<Widget> _irAMisGrupos(BuildContext context) => [
    Boton(
      texto: TextosEnlaceDelGrupo.verMisGrupos,
      variante: BotonVariante.primario,
      expandido: true,
      onPressed: () => context.go('/pasanaku/mi-estado'),
    ),
  ];
}
