import '../../proveedores/pagos_de_prueba.dart';
import 'dart:async';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../navegacion/escritorio/corte.dart';
import '../../proveedores/haptica.dart';
import '../../dominio/cu13_consultar_saldo.dart';
import '../../dominio/errores.dart';
import '../../dominio/operacion_sin_respuesta.dart';
import 'aporte/acceso_a_la_cuota_por_qr.dart';
import 'aporte/cuota_a_pagar.dart';
import 'aporte/dominio/motivos_del_aporte.dart';
import 'aporte/dominio/proveedores_de_obligaciones.dart';
import 'aporte/dominio/saldo_para_la_cuota.dart';
import 'aporte/fallo_del_aporte.dart';
import 'aporte/seccion_de_desglose.dart';
import 'aporte/textos_del_aporte.dart';
import 'aporte_registrado.dart';
import 'dominio/cu21_pagar_cuota_con_saldo.dart';
import 'panel_de_pago_simulado.dart';
import 'textos.dart';
import 'textos_de_conversion.dart';

/// CU-21 · aportar con el saldo de la billetera (F1.L1.M11, P-06). La app no elige canal,
/// no escribe referencia y no dicta el monto: lee la cuota del servidor POR ID (UX-M-02,
/// regla 91.1.5; nada de importes en la URL, 90.2.2) y el servidor cobra su pendiente.
/// Sin cuota válida, sin saldo suficiente o tras un rechazo de regla (R3-12) el botón queda
/// apagado con su motivo; los rechazos de regla no ofrecen «Volver a intentar».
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
      final e = siguiente.error;
      if (anterior?.error == e) return;
      // R3-12: tras AP-CU21-01/02/04 lo que la app sabía de la cuota ya no vale.
      if (invalidaLaCuota(e) || e is PagoQueNoSalio) {
        ref.invalidate(obligacionProvider(id));
      }
      if (e is ErrorDeApi && e.codigo == 'AP-CU21-03') {
        ref.invalidate(saldoProvider);
      }
    });
    final estado = ref.watch(cobrar);
    final resultado = estado.value;
    final cuota = ref.watch(obligacionProvider(id));
    final c = cuota.value;
    final saldo = c == null
        ? null
        : saldoParaLaCuota(ref.watch(billeteraParaPagarProvider), c.pendiente);
    final motivo = motivoParaNoPagar(
      cuota: cuota,
      errorDelPago: estado.error,
      saldo: saldo,
    );
    final importe = c == null
        ? null
        : formatearMonto(monto: c.pendiente.monto, moneda: c.pendiente.moneda);
    final errorDelPago = estado.error;
    // En duda no se apaga: comprobar es el mismo pago, no otro.
    final enDuda = errorDelPago is ErrorEnDuda;
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const CabeceraDeSeccion(titulo: TextosPasanaku.tituloAportar),
              // H7 (R-D-07): en escritorio el botón va debajo del contenido, no al pie
              // de la ventana; en el celular sigue al pie (tight = `Expanded`).
              Flexible(
                fit: esEscritorio(context) ? FlexFit.loose : FlexFit.tight,
                child: resultado != null
                    ? Center(
                        child: SingleChildScrollView(
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              AporteRegistrado(resultado: resultado),
                              const SizedBox(height: Espacio.s4),
                              // EJEC-18: solo existe si el servidor tiene pasarela simulada.
                              if (pagosDePruebaCompilados)
                                PanelDePagoSimulado(pagoId: resultado.pagoId),
                            ],
                          ),
                        ),
                      )
                    : SingleChildScrollView(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            const SizedBox(height: Espacio.s4),
                            LecturaDeLaCuota(
                              cuota: cuota,
                              saldo: saldo ?? const SaldoLeyendo(),
                              reintentar: () =>
                                  ref.invalidate(obligacionProvider(id)),
                            ),
                            SeccionDeDesglose(obligacionId: id),
                            const SizedBox(height: Espacio.s3),
                            Text(
                              TextosPasanaku.seCobraDelSaldo,
                              style: Tipo.cuerpoChico.copyWith(
                                color: Tokens.of(context).text2,
                              ),
                            ),
                            if (!enDuda && !estado.isLoading)
                              AccesoALaCuotaPorQr(obligacionId: id),
                            const SizedBox(height: Espacio.s4),
                            if (errorDelPago != null)
                              FalloDelAporte(
                                error: errorDelPago,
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
                  // Con un pago en proceso no hay nada que pagar: se vuelve a mirar cómo quedó.
                  child: enDuda
                      ? Boton(
                          texto: TextosDelAporte.comprobar,
                          expandido: true,
                          cargando: estado.isLoading,
                          onPressed: () =>
                              ref.read(cobrar.notifier).comprobar(),
                        )
                      : c != null && c.pagoEnProceso
                      ? Boton(
                          texto: TextosDelAporte.verComoQuedo,
                          variante: BotonVariante.secundario,
                          expandido: true,
                          cargando: cuota.isLoading,
                          onPressed: () =>
                              ref.invalidate(obligacionProvider(id)),
                        )
                      : Boton(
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
