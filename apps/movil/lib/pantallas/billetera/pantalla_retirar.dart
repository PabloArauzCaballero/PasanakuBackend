import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/campo_monto_grande.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu11_cuenta_de_retiro.dart';
import '../../dominio/cu11_retirar_saldo.dart';
import '../../proveedores/sesion.dart';
import '../../dominio/proteccion_de_pantalla_dinero.dart';
import 'comprobante_de_retiro.dart';
import 'tarjeta_de_cuenta_destino.dart';
import 'textos.dart';

/// CU-11 — retirar saldo. **Hueco declarado:** CU-18 (registrar y verificar cuenta
/// bancaria de destino) no está construido en este carril — el destino se pide como
/// texto libre en vez de un selector de cuentas verificadas; ver informe del carril.
///
/// El botón se bloquea con `cargando` mientras el retiro viaja, con la misma clave
/// de idempotencia en cada intento (invariante 7, gate propio del carril).
class PantallaRetirar extends ConsumerStatefulWidget {
  const PantallaRetirar({super.key, required this.cuentaId});
  final String cuentaId;

  @override
  ConsumerState<PantallaRetirar> createState() => _PantallaRetirarState();
}

class _PantallaRetirarState extends ConsumerState<PantallaRetirar>
    with ConProteccionDePantalla<PantallaRetirar> {
  String? _monto;
  String _instrumentoDestinoId = '';
  String _factorMfa = '';

  /// H6.S1.M3: con una cuenta conocida, el destino sale de ella; sin contrato de cuenta
  /// (`PuertoCuentaDeRetiro`) se sigue pidiendo el identificador.
  CuentaDeRetiro? _cuenta;

  String get _destino => _cuenta?.instrumentoId ?? _instrumentoDestinoId;

  bool get _cuentaUsable =>
      _cuenta == null || _cuenta!.estado == EstadoDeInstrumento.verificado;

  bool get _puedeEnviar =>
      _monto != null &&
      _destino.isNotEmpty &&
      _cuentaUsable &&
      _factorMfa.length == 6;

  @override
  Widget build(BuildContext context) {
    final estado = ref.watch(retirarSaldoProvider);
    final notifier = ref.read(retirarSaldoProvider.notifier);
    final resultado = estado.value;
    _cuenta = ref.watch(cuentaDeRetiroProvider).value;
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const CabeceraDeSeccion(titulo: TextosBilletera.retirar),
              Expanded(
                child: resultado != null
                    ? Center(child: ComprobanteDeRetiro(resultado: resultado))
                    : SingleChildScrollView(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            const SizedBox(height: Espacio.s5),
                            CampoMontoGrande(
                              etiqueta: TextosBilletera.montoARetirar,
                              tecladoPropio: true,
                              onChanged: (v) => setState(() => _monto = v),
                            ),
                            const SizedBox(height: Espacio.s6),
                            if (_cuenta != null) ...[
                              TarjetaDeCuentaDestino(
                                cuenta: _cuenta!,
                                ahora: ref.watch(relojDeSesionProvider)(),
                              ),
                              const SizedBox(height: Espacio.s3),
                            ],
                            Tarjeta(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.stretch,
                                children: [
                                  if (_cuenta == null) ...[
                                    Campo(
                                      etiqueta: TextosBilletera.cuentaDestino,
                                      ayuda: TextosBilletera.ayudaCuentaDestino,
                                      onChanged: (v) => setState(
                                        () => _instrumentoDestinoId = v,
                                      ),
                                    ),
                                    const SizedBox(height: Espacio.s3),
                                  ],
                                  Campo(
                                    etiqueta: TextosBilletera.factorMfa,
                                    ayuda: TextosBilletera.ayudaFactorMfa,
                                    tipoDeTeclado: TextInputType.number,
                                    onChanged: (v) =>
                                        setState(() => _factorMfa = v),
                                  ),
                                ],
                              ),
                            ),
                            const SizedBox(height: Espacio.s4),
                            const Alerta(
                              titulo: TextosBilletera.comoSigueElRetiro,
                              detalle: TextosBilletera.comoSigueElRetiroDetalle,
                            ),
                            const SizedBox(height: Espacio.s4),
                            if (estado.hasError)
                              EstadoError(
                                error: estado.error!,
                                reintentar: () =>
                                    ref.invalidate(retirarSaldoProvider),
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
                    texto: TextosBilletera.retirar,
                    variante: BotonVariante.primario,
                    expandido: true,
                    cargando: estado.isLoading,
                    motivoDeBloqueo: !_cuentaUsable
                        ? TextosBilletera.motivoCuentaSinVerificar
                        : TextosBilletera.motivoRetiro(
                            hayMonto: _monto != null,
                            hayCuenta: _destino.isNotEmpty,
                            factorCompleto: _factorMfa.length == 6,
                          ),
                    onPressed: _puedeEnviar
                        ? () => notifier.enviar(
                            cuentaId: widget.cuentaId,
                            monto: _monto!,
                            instrumentoDestinoId: _destino,
                            factorMfa: _factorMfa,
                          )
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
