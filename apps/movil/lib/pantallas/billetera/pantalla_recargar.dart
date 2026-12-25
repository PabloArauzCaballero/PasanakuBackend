import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo_monto_grande.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu10_cotizar_recarga.dart';
import '../../dominio/cu10_recargar_saldo.dart';
import '../../dominio/proteccion_de_pantalla_dinero.dart';
import '../../proveedores/pagos_de_prueba.dart';
import 'cobro_de_recarga.dart';
import 'desglose_de_cotizacion.dart';
import 'simular_carga.dart';
import 'textos.dart';
import 'subir_de_nivel.dart';
import 'textos_de_recarga.dart';

/// CU-10 — recargar saldo. El importe se escribe con `CampoMonto` (nunca `double`);
/// el botón queda `cargando` mientras la orden viaja, así que un doble toque en mala
/// señal no puede crear dos órdenes: la MISMA clave de idempotencia viaja en las dos
/// (`proveedores/idempotencia.dart`), y mientras `state.isLoading` el notifier ignora
/// una segunda llamada aunque el botón, por algún motivo, se tocara igual.
class PantallaRecargar extends ConsumerStatefulWidget {
  const PantallaRecargar({super.key, required this.cuentaId});
  final String cuentaId;

  @override
  ConsumerState<PantallaRecargar> createState() => _PantallaRecargarState();
}

class _PantallaRecargarState extends ConsumerState<PantallaRecargar>
    with ConProteccionDePantalla<PantallaRecargar> {
  String? _monto;

  @override
  Widget build(BuildContext context) {
    final estado = ref.watch(recargarSaldoProvider);
    final notifier = ref.read(recargarSaldoProvider.notifier);
    final cotizando = ref.watch(cotizarRecargaProvider);
    // La cotización vale solo para el importe que se cotizó (H5.S1.M5).
    final cotizada = cotizando.value?.monto == _monto ? cotizando.value : null;
    final error = estado.hasError ? estado.error : cotizando.error;
    final orden = estado.value;
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const CabeceraDeSeccion(titulo: TextosBilletera.recargar),
              Expanded(
                child: orden != null
                    ? orden.cobroQr != null
                          ? CobroDeRecarga(
                              orden: orden,
                              cuentaId: widget.cuentaId,
                              generarOtro: () => ref
                                ..invalidate(recargarSaldoProvider)
                                ..invalidate(cotizarRecargaProvider),
                            )
                          : Center(child: _Confirmacion(orden: orden))
                    // UX-M-14: con texto > 1,3× el botón entra al desplazamiento.
                    : CuerpoConPie(
                        cuerpo: [
                          const SizedBox(height: Espacio.s3),
                          // Atajos de importe: comodidad de la pantalla, no un parámetro
                          // del negocio (no hay mínimo ni tope inferidos).
                          CampoMontoGrande(
                            etiqueta: TextosBilletera.montoARecargar,
                            sugeridos: const [50, 100, 200, 500],
                            tecladoPropio: true,
                            onChanged: (v) => setState(() => _monto = v),
                          ),
                          const SizedBox(height: Espacio.s6),
                          if (cotizada != null) ...[
                            DesgloseDeCotizacion(
                              cotizacion: cotizada.cotizacion,
                              base: TextosDeRecarga.aPagar,
                              comision: TextosDeRecarga.comision,
                              impuesto: TextosDeRecarga.impuesto,
                              sinCosto: TextosDeRecarga.sinCosto,
                            ),
                            const SizedBox(height: Espacio.s4),
                          ],
                          if (pagosDePruebaCompilados &&
                              ref.watch(pagosDePruebaProvider)) ...[
                            SimularCarga(
                              cuentaId: widget.cuentaId,
                              monto: _monto,
                              cotizada: cotizada,
                            ),
                            const SizedBox(height: Espacio.s4),
                          ],
                          const Alerta(
                            titulo: TextosBilletera.comoSigueLaRecarga,
                            detalle: TextosBilletera.comoSigueLaRecargaDetalle,
                          ),
                          const SizedBox(height: Espacio.s4),
                          if (error != null) ...[
                            EstadoError(
                              error: error,
                              reintentar: () => ref
                                ..invalidate(recargarSaldoProvider)
                                ..invalidate(cotizarRecargaProvider),
                            ),
                            SalidaPorLimite(error: error),
                          ],
                        ],
                        pie: Padding(
                          padding: const EdgeInsets.only(
                            top: Espacio.s3,
                            bottom: Espacio.s4,
                          ),
                          child: Boton(
                            texto: cotizada == null
                                ? TextosDeRecarga.verElCosto
                                : TextosBilletera.generarQr,
                            variante: BotonVariante.primario,
                            expandido: true,
                            cargando: estado.isLoading || cotizando.isLoading,
                            motivoDeBloqueo: TextosBilletera.motivoRecarga,
                            onPressed: _monto == null
                                ? null
                                : cotizada == null
                                ? () => ref
                                      .read(cotizarRecargaProvider.notifier)
                                      .cotizar(
                                        cuentaId: widget.cuentaId,
                                        monto: _monto!,
                                      )
                                : () => notifier.enviar(
                                    cuentaId: widget.cuentaId,
                                    monto: _monto!,
                                    cotizacionId: cotizada.cotizacionId,
                                  ),
                          ),
                        ),
                      ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _Confirmacion extends StatelessWidget {
  const _Confirmacion({required this.orden});
  final SalidaRecarga orden;

  /// La plata no está en la cuenta hasta que el banco confirma (regla 91.3): el trámite lo
  /// dice y no muestra una etapa «Acreditada» como cumplida.
  @override
  Widget build(BuildContext context) {
    return EstadoDeTramite(
      icono: IconosDeMarca.enEspera,
      tono: Tono.info,
      titulo: TextosBilletera.recargaPendiente,
      detalle: TextosBilletera.recargaPendienteDetalle,
      // Lo que el servidor dice que se va a acreditar (puede descontar el costo del proveedor).
      extra: Monto(
        monto: orden.acreditara.monto,
        moneda: orden.acreditara.moneda.value,
        etiqueta: TextosBilletera.montoAAcreditar,
        estilo: Tipo.cifraGrande.copyWith(color: Tokens.of(context).text),
      ),
      pasos: const [
        TextosBilletera.pasoPedida,
        TextosBilletera.pasoConfirmaElBanco,
        TextosBilletera.pasoAcreditada,
      ],
      pasoActual: 1,
    );
  }
}
