import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/esqueleto_brillante.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../pasanaku/aporte/dominio/obligacion_abierta.dart';
import '../pasanaku/aporte/dominio/proxima_cuota.dart';
import '../pasanaku/aporte/textos_de_compromisos.dart';
import '../pasanaku/dominio/mis_grupos.dart';

/// H6.S1.M1 · «Tu próximo aporte» en Inicio: la cuota que vence primero entre todos mis
/// grupos, con su importe del servidor, su fecha y el botón que lleva a pagarla. Resuelve los
/// cuatro estados (cargando, con cuota, sin cuotas, error). Sin grupos no se dibuja: el vacío
/// de «Tus pasanakus» ya vende la primera acción.
class TarjetaDeProximoAporte extends ConsumerWidget {
  const TarjetaDeProximoAporte({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final grupos = ref.watch(misGruposProvider).value;
    if (grupos == null || grupos.isEmpty) return const SizedBox.shrink();
    final cuota = ref.watch(proximaCuotaProvider);
    String? nombreDe(String grupoId) =>
        grupos.where((g) => g.grupoId == grupoId).firstOrNull?.nombre;
    return Padding(
      padding: const EdgeInsets.only(top: Espacio.s5),
      child: cuota.when(
        skipLoadingOnRefresh: true,
        loading: () => const Tarjeta(
          etiqueta: TextosDeCompromisos.cargando,
          child: EsqueletoBrillante(child: Esqueleto(filas: 2)),
        ),
        error: (_, _) => Alerta(
          titulo: TextosDeCompromisos.noSeLeyo,
          detalle: TextosDeCompromisos.noSeLeyoDetalle,
          tono: Tono.aviso,
          accion: Boton(
            texto: TextosDeCompromisos.reintentar,
            icono: IconosDeMarca.reintentar,
            variante: BotonVariante.secundario,
            onPressed: () => ref.invalidate(misCuotasAbiertasProvider),
          ),
        ),
        data: (o) => o == null
            ? const Alerta(
                titulo: TextosDeCompromisos.alDiaTitulo,
                detalle: TextosDeCompromisos.alDiaDetalle,
                tono: Tono.ok,
              )
            : _ConCuota(
                o: o,
                grupo: nombreDe(o.grupoId),
                alVolver: () {
                  if (context.mounted) {
                    ref.invalidate(misCuotasAbiertasProvider);
                  }
                },
              ),
      ),
    );
  }
}

class _ConCuota extends StatelessWidget {
  const _ConCuota({
    required this.o,
    required this.grupo,
    required this.alVolver,
  });
  final ObligacionAbierta o;
  final String? grupo;
  final VoidCallback alVolver;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final vence = Fecha.formatearDia(o.vence);
    final importe = formatearMonto(
      monto: o.pendiente.monto,
      moneda: o.pendiente.moneda,
    );
    final cuando = o.vencida ? 'Venció el $vence' : 'Vence el $vence';
    return Tarjeta(
      etiqueta: '${TextosDeCompromisos.proximoAporte}: $importe. $cuando',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            TextosDeCompromisos.proximoAporte,
            style: Tipo.etiqueta.copyWith(color: t.text3),
          ),
          const SizedBox(height: Espacio.s1),
          Text(importe, style: Tipo.cifra.copyWith(color: t.text)),
          Text(
            grupo == null
                ? cuando
                : '$cuando · ${TextosDeCompromisos.enGrupo(grupo!)}',
            style: Tipo.cuerpoChico.copyWith(
              color: o.vencida ? t.errTexto : t.text2,
            ),
          ),
          const SizedBox(height: Espacio.s3),
          Boton(
            key: const ValueKey('inicio-aportar'),
            texto: TextosDeCompromisos.aportar,
            variante: BotonVariante.urgencia,
            expandido: true,
            onPressed: () async {
              await context.push(
                '/pasanaku/obligaciones/${o.obligacionId}/aportar',
              );
              // Pudo haberla pagado: se vuelve a leer en vez de seguir pidiéndola.
              alVolver();
            },
          ),
        ],
      ),
    );
  }
}
