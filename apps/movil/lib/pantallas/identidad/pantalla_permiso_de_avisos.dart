import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:aportaya_diseno/atomos/icono_en_disco.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/interruptor.dart';
import 'package:aportaya_diseno/atomos/tinte.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/permiso_de_avisos.dart';
import 'textos_del_permiso_de_avisos.dart';

/// CU-181 · dar y retirar el permiso de avisos comerciales, con un solo interruptor: se
/// apaga con el mismo toque con que se enciende (App Review 4.5.4).
class PantallaPermisoDeAvisos extends ConsumerStatefulWidget {
  const PantallaPermisoDeAvisos({super.key});

  @override
  ConsumerState<PantallaPermisoDeAvisos> createState() => _Estado();
}

class _Estado extends ConsumerState<PantallaPermisoDeAvisos> {
  bool _guardando = false;
  ResultadoDelPermiso? _resultado;

  Future<void> _cambiar(bool permitir) async {
    if (_guardando) return;
    setState(() {
      _guardando = true;
      _resultado = null;
    });
    final r = await ref
        .read(permisoDeAvisosProvider.notifier)
        .cambiar(permitir: permitir);
    if (!mounted) return;
    setState(() {
      _guardando = false;
      _resultado = r;
    });
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDelPermisoDeAvisos.titulo,
        cuerpo: SafeArea(
          top: false,
          child: EstadoDePantalla<PermisoDeAvisos>(
            valor: ref.watch(permisoDeAvisosProvider),
            mensajeVacio: '',
            reintentar: () => ref.invalidate(permisoDeAvisosProvider),
            exito: _contenido,
          ),
        ),
      ),
    );
  }

  Widget _contenido(PermisoDeAvisos permiso) {
    final t = Tokens.of(context);
    return SingleChildScrollView(
      padding: const EdgeInsets.all(Espacio.s4),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          // El texto del servidor, tal cual: es lo que la persona acepta.
          IntroDePantalla(
            icono: IconosDeMarca.avisos,
            titulo: TextosDelPermisoDeAvisos.intro,
            explicacion: permiso.texto,
          ),
          const TituloDeSeccion(titulo: TextosDelPermisoDeAvisos.seEligen),
          Tarjeta(
            nivel: NivelDeTarjeta.plana,
            child: Row(
              children: [
                const IconoEnDisco(icono: IconosDeMarca.novedades),
                const SizedBox(width: Espacio.s3),
                Expanded(
                  child: Interruptor(
                    etiqueta: TextosDelPermisoDeAvisos.interruptor,
                    detalle: _guardando
                        ? TextosDelPermisoDeAvisos.guardando
                        : permiso.otorgado
                        ? TextosDelPermisoDeAvisos.permitido
                        : TextosDelPermisoDeAvisos.apagado,
                    valor: permiso.otorgado,
                    onChanged: _guardando ? null : _cambiar,
                  ),
                ),
              ],
            ),
          ),
          if (_resultado != null) ...[
            const SizedBox(height: Espacio.s3),
            Semantics(liveRegion: true, child: _aviso(permiso)),
          ],
          const SizedBox(height: Espacio.s5),
          const TituloDeSeccion(titulo: TextosDelPermisoDeAvisos.llegan),
          Tarjeta(
            nivel: NivelDeTarjeta.plana,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                for (final (icono, tinte, texto) in const [
                  (
                    IconosDeMarca.billetera,
                    Tinte.cielo,
                    TextosDelPermisoDeAvisos.deLaCuenta,
                  ),
                  (
                    IconosDeMarca.aportar,
                    Tinte.miel,
                    TextosDelPermisoDeAvisos.deLosAportes,
                  ),
                  (
                    IconosDeMarca.custodia,
                    Tinte.uva,
                    TextosDelPermisoDeAvisos.deLaSeguridad,
                  ),
                ])
                  Padding(
                    padding: const EdgeInsets.only(bottom: Espacio.s3),
                    child: Row(
                      children: [
                        IconoEnDisco(icono: icono, tinte: tinte),
                        const SizedBox(width: Espacio.s3),
                        Expanded(
                          child: Text(
                            texto,
                            style: Tipo.cuerpoFuerte.copyWith(color: t.text),
                          ),
                        ),
                      ],
                    ),
                  ),
                Text(
                  TextosDelPermisoDeAvisos.loOtro,
                  style: Tipo.cuerpoChico.copyWith(color: t.text2),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _aviso(PermisoDeAvisos permiso) => switch (_resultado!) {
    ResultadoDelPermiso.guardado => Alerta(
      tono: Tono.ok,
      titulo: permiso.otorgado
          ? TextosDelPermisoDeAvisos.guardadoSi
          : TextosDelPermisoDeAvisos.guardadoNo,
    ),
    ResultadoDelPermiso.textoNuevo => const Alerta(
      titulo: TextosDelPermisoDeAvisos.textoNuevo,
      detalle: TextosDelPermisoDeAvisos.textoNuevoDetalle,
    ),
    ResultadoDelPermiso.sinGuardar => const Alerta(
      tono: Tono.error,
      titulo: TextosDelPermisoDeAvisos.sinGuardar,
      detalle: TextosDelPermisoDeAvisos.sinGuardarDetalle,
    ),
  };
}
