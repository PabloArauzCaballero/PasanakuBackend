import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/campo_monto_grande.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/moleculas/pregunta.dart';
import 'package:aportaya_diseno/atomos/selector_segmentado.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu10_seguimiento_de_recarga.dart' show ahoraProvider;
import '../../dominio/cu12_transferir_saldo.dart';
import '../../dominio/pago_igual_reciente.dart';
import '../../dominio/proteccion_de_pantalla_dinero.dart';
import '../../dominio/transferencia_igual.dart';
import 'comprobar_duda_anterior.dart';
import 'confirmar_operacion.dart';
import 'contacto_de_transferencia.dart';
import 'fallo_del_pago.dart' show pagoEnDuda;
import 'hoja_de_pago_igual.dart';
import 'hoja_de_transferencia.dart';
import 'pie_de_transferir.dart';
import 'motivo_de_transferencia.dart';
import 'textos.dart';
import 'transferencia_hecha.dart';

part 'pantalla_transferir_flujo.dart';

/// CU-12 — transferir saldo. El botón queda `cargando` mientras viaja: un doble toque no repite.
class PantallaTransferir extends ConsumerStatefulWidget {
  const PantallaTransferir({super.key, required this.cuentaOrigenId});
  final String cuentaOrigenId;

  @override
  ConsumerState<PantallaTransferir> createState() => _PantallaTransferirState();
}

class _PantallaTransferirState extends ConsumerState<PantallaTransferir>
    with ConProteccionDePantalla<PantallaTransferir>, _FlujoDeTransferir {
  @override
  Widget build(BuildContext context) {
    final estado = ref.watch(transferirSaldoProvider);
    // Solo hay duda si se llegó a mandar: que falle consultar el destino no movió nada.
    final enDuda =
        _enviada != null && estado.hasError && pagoEnDuda(estado.error!);
    final buscando = ref.watch(buscadorDePagoIgualProvider);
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
                    ? TransferenciaHecha(resultado: resultado)
                    : ComprobarDudaAnterior(
                        hijo: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            Expanded(
                              child: _formulario(estado, enDuda, buscando),
                            ),
                            PieDeTransferir(
                              enDuda: enDuda,
                              ocupado: estado.isLoading || buscando,
                              motivoDeBloqueo: _motivo,
                              alComprobar: _mandar,
                              alTransferir: _confirmarYEnviar,
                            ),
                          ],
                        ),
                      ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _formulario(AsyncValue<Object?> estado, bool enDuda, bool buscando) =>
      IgnorePointer(
        // En duda no se cambia nada: con otros datos sería OTRA transferencia.
        ignoring: enDuda || estado.isLoading || buscando,
        child: SingleChildScrollView(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Pregunta(
                etiqueta: TextosBilletera.tipoDeDestino,
                control:
                    SelectorSegmentado<EntradaTransferenciaDestinoTipoEnum>(
                      opciones: tiposDeDestino,
                      valor: _tipo,
                      onChanged: (v) => setState(() => _tipo = v),
                    ),
              ),
              const SizedBox(height: Espacio.s3),
              CampoMontoGrande(
                etiqueta: TextosBilletera.montoATransferir,
                tecladoPropio: true,
                onChanged: (v) => setState(() => _monto = v),
              ),
              const SizedBox(height: Espacio.s6),
              Campo(
                etiqueta: _tipo == EntradaTransferenciaDestinoTipoEnum.GRUPO
                    ? TextosBilletera.grupoQueRecibe
                    : TextosBilletera.aliasDeQuienRecibe,
                onChanged: (v) => setState(() => _destino = v),
              ),
              const SizedBox(height: Espacio.s3),
              ContactoDeTransferencia(destino: _destino, tipo: _tipo),
              const SizedBox(height: Espacio.s3),
              Campo(
                etiqueta: TextosBilletera.concepto,
                onChanged: (v) => setState(() => _concepto = v),
              ),
              const SizedBox(height: Espacio.s4),
              AvisoDeTransferencia(
                error: estado.error,
                enDuda: enDuda,
                alReintentar: () => ref.invalidate(transferirSaldoProvider),
              ),
            ],
          ),
        ),
      );
}
