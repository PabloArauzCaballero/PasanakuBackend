import 'dart:async';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../proveedores/haptica.dart';
import 'aporte/dominio/obligacion_abierta.dart';
import 'aporte/dominio/proveedores_de_obligaciones.dart';
import 'aporte/textos_del_aporte.dart';
import 'aporte_registrado.dart';
import 'dominio/cu21_pagar_cuota_con_saldo.dart';
import 'tarjeta_del_monto_del_periodo.dart';
import 'textos.dart';
import 'textos_de_conversion.dart';

/// CU-21 · aportar con el saldo de la billetera (F1.L1.M11, P-06). La app no elige canal,
/// no escribe referencia y no dicta el monto: lee la cuota del servidor POR ID (UX-M-02,
/// regla 91.1.5; nada de importes en la URL, 90.2.2) y el servidor cobra su pendiente.
/// Sin cuota válida el botón queda apagado con su motivo.
class PantallaAportar extends ConsumerStatefulWidget {
  const PantallaAportar({super.key, required this.obligacionId});
  final String obligacionId;

  @override
  ConsumerState<PantallaAportar> createState() => _PantallaAportarState();
}

class _PantallaAportarState extends ConsumerState<PantallaAportar> {
  @override
  Widget build(BuildContext context) {
    final id = widget.obligacionId;
    final cobrar = pagarCuotaConSaldoProvider(id);
    ref.listen(cobrar, (anterior, siguiente) {
      if (anterior?.value == null && siguiente.value != null) {
        unawaited(ref.read(hapticaProvider).exito().catchError((Object _) {}));
      }
    });
    final estado = ref.watch(cobrar);
    final resultado = estado.value;
    final cuota = ref.watch(obligacionProvider(id));
    final c = cuota.value;
    final motivo = switch (cuota) {
      AsyncData(value: final o) when o.pagada => TextosDelAporte.yaPagaste,
      AsyncData() => null,
      AsyncError(error: LecturaDeCuotaNoDisponible()) =>
        TextosDelAporte.sinLectura,
      AsyncError() => TextosDelAporte.noSeLeyo,
      _ => TextosDelAporte.buscando,
    };
    final importe = c == null
        ? null
        : formatearMonto(monto: c.pendiente.monto, moneda: c.pendiente.moneda);
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const CabeceraDeSeccion(titulo: TextosPasanaku.tituloAportar),
              Expanded(
                child: resultado != null
                    ? Center(child: AporteRegistrado(resultado: resultado))
                    : SingleChildScrollView(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            const SizedBox(height: Espacio.s4),
                            if (cuota.error is LecturaDeCuotaNoDisponible)
                              Alerta(
                                titulo:
                                    const LecturaDeCuotaNoDisponible().mensaje,
                                tono: Tono.info,
                              )
                            else
                              EstadoDePantalla<ObligacionAbierta>(
                                valor: cuota,
                                etiquetaDeCarga: TextosDelAporte.buscando,
                                mensajeVacio: '',
                                reintentar: () =>
                                    ref.invalidate(obligacionProvider(id)),
                                exito: (o) => _Cuota(o),
                              ),
                            const SizedBox(height: Espacio.s3),
                            Text(
                              TextosPasanaku.seCobraDelSaldo,
                              style: Tipo.cuerpoChico.copyWith(
                                color: Tokens.of(context).text2,
                              ),
                            ),
                            const SizedBox(height: Espacio.s4),
                            if (estado.hasError)
                              EstadoError(
                                error: estado.error!,
                                reintentar: () => ref.invalidate(cobrar),
                              ),
                          ],
                        ),
                      ),
              ),
              if (resultado == null)
                Padding(
                  padding: const EdgeInsets.only(
                    top: Espacio.s3,
                    bottom: Espacio.s4,
                  ),
                  // «Aportar» es pagar algo que vence: la única acción en naranja (A2).
                  // El verbo con la cifra del SERVIDOR; sin cuota válida, apagado con motivo.
                  child: Boton(
                    texto: c != null && c.pagada
                        ? TextosDelAporte.yaPagaste
                        : (importe == null
                              ? TextosDelAporte.aportarCuota
                              : TextosDeConversion.aportarCon(importe)),
                    variante: BotonVariante.urgencia,
                    expandido: true,
                    cargando: estado.isLoading,
                    motivoDeBloqueo: motivo,
                    onPressed: motivo != null
                        ? null
                        : () => ref.read(cobrar.notifier).pagar(),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}

class _Cuota extends StatelessWidget {
  const _Cuota(this.o);
  final ObligacionAbierta o;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final grupo = o.nombreDelGrupo;
    final vence = o.vence;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (grupo != null && grupo.isNotEmpty) ...[
          Text(
            '${TextosDelAporte.deGrupo} $grupo',
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          const SizedBox(height: Espacio.s2),
        ],
        TarjetaDelMontoDelPeriodo(
          monto: o.pendiente.monto,
          moneda: o.pendiente.moneda,
        ),
        if (vence != null) ...[
          const SizedBox(height: Espacio.s2),
          // Fecha de calendario: `formatearDia`, sin corrimiento de zona.
          Text(
            TextosDelAporte.vence(Fecha.formatearDia(DateTime.parse(vence))),
            style: Tipo.cuerpo.copyWith(color: t.text),
          ),
        ],
      ],
    );
  }
}
