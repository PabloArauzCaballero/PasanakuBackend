import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/campo_monto_grande.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/moleculas/pregunta.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/atomos/selector_segmentado.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu12_transferir_saldo.dart';
import '../../dominio/proteccion_de_pantalla_dinero.dart';
import 'contacto_de_transferencia.dart';
import 'hoja_de_transferencia.dart';
import 'textos.dart';

const _tipos = {
  EntradaTransferenciaDestinoTipoEnum.ALIAS: 'Alias',
  EntradaTransferenciaDestinoTipoEnum.GRUPO: 'Grupo',
};

/// CU-12 — transferir saldo. El botón queda `cargando` mientras la transferencia
/// viaja: un doble toque en mala señal reusa la misma clave de idempotencia.
class PantallaTransferir extends ConsumerStatefulWidget {
  const PantallaTransferir({super.key, required this.cuentaOrigenId});
  final String cuentaOrigenId;

  @override
  ConsumerState<PantallaTransferir> createState() => _PantallaTransferirState();
}

class _PantallaTransferirState extends ConsumerState<PantallaTransferir>
    with ConProteccionDePantalla<PantallaTransferir> {
  String? _monto;
  String _destino = '';
  String _concepto = '';
  EntradaTransferenciaDestinoTipoEnum _tipo =
      EntradaTransferenciaDestinoTipoEnum.ALIAS;

  bool get _puedeEnviar =>
      _monto != null && _destino.isNotEmpty && _concepto.isNotEmpty;

  /// H6.S1.M4: el resumen se confirma en una hoja; cerrarla no envía nada.
  Future<void> _confirmarYEnviar(TransferirSaldo notifier) async {
    final monto = _monto!;
    final confirmo = await confirmarTransferencia(
      context,
      monto: monto,
      destino: _destino,
      concepto: _concepto,
      tipo: _tipo,
    );
    if (!confirmo || !mounted) return;
    await notifier.enviar(
      cuentaOrigenId: widget.cuentaOrigenId,
      monto: monto,
      tipoDestino: _tipo,
      valorDestino: _destino,
      concepto: _concepto,
    );
  }

  @override
  Widget build(BuildContext context) {
    final estado = ref.watch(transferirSaldoProvider);
    final notifier = ref.read(transferirSaldoProvider.notifier);
    final resultado = estado.value;
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const CabeceraDeSeccion(titulo: TextosBilletera.transferir),
              Expanded(
                child: resultado != null
                    // La transferencia entre billeteras se asienta en el acto: el servidor
                    // devuelve el saldo que quedó, y eso es lo que se muestra.
                    ? Center(
                        child: EstadoDeTramite(
                          icono: IconosDeMarca.tramiteListo,
                          tono: Tono.ok,
                          titulo: TextosBilletera.transferenciaHecha,
                          extra: Monto(
                            monto: resultado.saldoDespues.monto,
                            moneda: resultado.saldoDespues.moneda.value,
                            etiqueta: TextosBilletera.saldoDespues,
                            estilo: Tipo.cifra.copyWith(
                              color: Tokens.of(context).text,
                            ),
                          ),
                          detalle: TextosBilletera.saldoDespues,
                        ),
                      )
                    : SingleChildScrollView(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            const SizedBox(height: Espacio.s3),
                            Pregunta(
                              etiqueta: TextosBilletera.tipoDeDestino,
                              control:
                                  SelectorSegmentado<
                                    EntradaTransferenciaDestinoTipoEnum
                                  >(
                                    opciones: _tipos,
                                    valor: _tipo,
                                    onChanged: (v) => setState(() => _tipo = v),
                                  ),
                            ),
                            const SizedBox(height: Espacio.s6),
                            CampoMontoGrande(
                              etiqueta: TextosBilletera.montoATransferir,
                              tecladoPropio: true,
                              onChanged: (v) => setState(() => _monto = v),
                            ),
                            const SizedBox(height: Espacio.s6),
                            // El destino cambia de nombre con el tipo: un grupo se identifica
                            // por su id (ResolverDestino en nucleo-financiero), no por un alias.
                            Campo(
                              etiqueta:
                                  _tipo ==
                                      EntradaTransferenciaDestinoTipoEnum.GRUPO
                                  ? TextosBilletera.grupoQueRecibe
                                  : TextosBilletera.aliasDeQuienRecibe,
                              onChanged: (v) => setState(() => _destino = v),
                            ),
                            const SizedBox(height: Espacio.s3),
                            ContactoDeTransferencia(
                              destino: _destino,
                              tipo: _tipo,
                            ),
                            const SizedBox(height: Espacio.s3),
                            Campo(
                              etiqueta: TextosBilletera.concepto,
                              onChanged: (v) => setState(() => _concepto = v),
                            ),
                            const SizedBox(height: Espacio.s4),
                            if (estado.hasError)
                              EstadoError(
                                error: estado.error!,
                                reintentar: () =>
                                    ref.invalidate(transferirSaldoProvider),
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
                  child: Boton(
                    texto: TextosBilletera.transferir,
                    variante: BotonVariante.primario,
                    expandido: true,
                    cargando: estado.isLoading,
                    motivoDeBloqueo: TextosBilletera.motivoTransferencia(
                      hayMonto: _monto != null,
                      hayDestino: _destino.isNotEmpty,
                      hayConcepto: _concepto.isNotEmpty,
                    ),
                    onPressed: _puedeEnviar
                        ? () => _confirmarYEnviar(notifier)
                        : null,
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}
