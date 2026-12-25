import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/esqueleto_brillante.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/icono_en_disco.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tinte.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'aporte/dominio/obligacion_abierta.dart';
import 'aporte/dominio/proxima_cuota.dart';
import 'aporte/dominio/totales_por_moneda.dart';
import 'aporte/textos_de_compromisos.dart';
import 'dominio/mis_grupos.dart';

/// H6.S2.M1 · el resumen de compromisos de TODOS mis grupos arriba de «Mis grupos»: cuánto se
/// debe (una suma por moneda, nunca mezcladas), cuántas cuotas y cuándo vence la primera, con
/// el botón que lleva a pagarla. Cuatro estados; sin grupos no se dibuja.
class ResumenDeCompromisos extends ConsumerWidget {
  const ResumenDeCompromisos({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final grupos = ref.watch(misGruposProvider).value;
    if (grupos == null || grupos.isEmpty) return const SizedBox.shrink();
    final cuotas = ref.watch(misCuotasAbiertasProvider);
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s4),
      child: cuotas.when(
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
        data: (l) => l.isEmpty
            ? const Alerta(
                titulo: TextosDeCompromisos.alDiaTitulo,
                detalle: TextosDeCompromisos.alDiaDetalle,
                tono: Tono.ok,
              )
            : _Compromisos(cuotas: l),
      ),
    );
  }
}

class _Compromisos extends StatelessWidget {
  const _Compromisos({required this.cuotas});
  final List<ObligacionAbierta> cuotas;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final primera = cuotas.first;
    final fecha = Fecha.formatearDia(primera.vence);
    final totales = totalesPorMoneda(
      cuotas,
    ).map((x) => formatearMonto(monto: x.monto, moneda: x.moneda)).join(' + ');
    final cuando = primera.vencida
        ? TextosDeCompromisos.primeraVencida(fecha)
        : TextosDeCompromisos.masProxima(fecha);
    return Tarjeta(
      etiqueta:
          '${TextosDeCompromisos.resumenTitulo}: $totales, '
          '${TextosDeCompromisos.cuotas(cuotas.length)}. $cuando',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              IconoEnDisco(
                icono: primera.vencida
                    ? IconosDeMarca.estadoAviso
                    : IconosDeMarca.vencimiento,
                tinte: Tinte.miel,
              ),
              const SizedBox(width: Espacio.s3),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      TextosDeCompromisos.resumenTitulo,
                      style: Tipo.etiqueta.copyWith(color: t.text3),
                    ),
                    Text(totales, style: Tipo.cifra.copyWith(color: t.text)),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: Espacio.s2),
          Text(
            '${TextosDeCompromisos.cuotas(cuotas.length)} · $cuando',
            style: Tipo.cuerpoChico.copyWith(
              color: primera.vencida ? t.errTexto : t.text2,
            ),
          ),
          const SizedBox(height: Espacio.s3),
          Boton(
            key: const ValueKey('compromisos-pagar'),
            texto: TextosDeCompromisos.pagarAhora,
            icono: IconosDeMarca.aportar,
            variante: BotonVariante.urgencia,
            expandido: true,
            onPressed: () => context.push(
              '/pasanaku/obligaciones/${primera.obligacionId}/aportar',
            ),
          ),
        ],
      ),
    );
  }
}
