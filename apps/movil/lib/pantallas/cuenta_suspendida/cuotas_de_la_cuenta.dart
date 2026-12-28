import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../pasanaku/aporte/dominio/obligacion_abierta.dart';
import '../pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import '../pasanaku/dominio/mis_grupos.dart';
import 'dominio/mis_cuotas.dart';
import 'textos_de_cuenta_suspendida.dart';

/// Las cuotas que se pueden pagar. Si el servidor no lo abre, lo dice sin parecer un error.
class CuotasDeLaCuenta extends ConsumerWidget {
  const CuotasDeLaCuenta({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final chico = Tipo.cuerpo.copyWith(color: Tokens.of(context).text2);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const TituloDeSeccion(titulo: TextosDeCuentaSuspendida.cuotas),
        EstadoDePantalla<List<ObligacionAbierta>?>(
          valor: ref.watch(misCuotasProvider),
          etiquetaDeCarga: TextosDeCuentaSuspendida.cargandoCuotas,
          mensajeVacio: '',
          reintentar: () => ref
            ..invalidate(misGruposProvider)
            ..invalidate(obligacionesAbiertasProvider)
            ..invalidate(misCuotasProvider),
          exito: (cuotas) => switch (cuotas) {
            null => Text(TextosDeCuentaSuspendida.cuotasCerradas, style: chico),
            [] => Text(TextosDeCuentaSuspendida.alDia, style: chico),
            final abiertas => Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [for (final o in abiertas) _Pagar(o)],
            ),
          },
        ),
      ],
    );
  }
}

class _Pagar extends ConsumerWidget {
  const _Pagar(this.o);
  final ObligacionAbierta o;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final grupo = [
      for (final g in ref.watch(misGruposProvider).value ?? const <GrupoMio>[])
        if (g.grupoId == o.grupoId) g.nombre,
    ].nonNulls.firstOrNull;
    final importe = formatearMonto(
      monto: o.pendiente.monto,
      moneda: o.pendiente.moneda,
    );
    final fecha = Fecha.formatearDia(o.vence);
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s2),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (grupo != null) ...[
            Text(grupo, style: Tipo.cuerpoFuerte),
            const SizedBox(height: Espacio.s1),
          ],
          if (o.pagoEnProceso) ...[
            Text(TextosDeCuentaSuspendida.enProceso(importe)),
            const SizedBox(height: Espacio.s1),
          ],
          Boton(
            key: ValueKey('cuota-${o.obligacionId}'),
            texto: o.pagoEnProceso
                ? TextosDeCuentaSuspendida.verComoVa
                : o.vencida
                ? TextosDeCuentaSuspendida.pagarVencida(importe, fecha)
                : TextosDeCuentaSuspendida.pagar(importe, fecha),
            variante: BotonVariante.secundario,
            expandido: true,
            onPressed: () => context.push(
              '/pasanaku/obligaciones/${o.obligacionId}/aportar',
            ),
          ),
        ],
      ),
    );
  }
}
