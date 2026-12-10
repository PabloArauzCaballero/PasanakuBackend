import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu11_cuenta_de_retiro.dart';
import '../../dominio/cu11_retirar_saldo.dart';
import '../../dominio/cu11_segundo_factor_de_retiro.dart';
import '../../dominio/proteccion_de_pantalla_dinero.dart';
import 'comprobante_de_retiro.dart';
import 'campos_del_retiro.dart';
import 'pie_del_retiro.dart';
import 'panel_del_retiro_conectado.dart';
import 'textos.dart';
import 'textos_del_retiro.dart';

/// CU-11 — retirar saldo. **Hueco declarado:** CU-18 (registrar y verificar cuenta
/// bancaria de destino) no está construido en este carril — el destino se pide como
/// texto libre en vez de un selector de cuentas verificadas; ver informe del carril.
///
/// El botón se bloquea con `cargando` mientras el retiro viaja, con la misma clave
/// de idempotencia en cada intento (invariante 7, gate propio del carril).
///
/// **Segundo factor (dec11 lote8):** la persona NO escribe el código junto con el monto. Al confirmar se abre el
/// desafío ligado a este retiro, recién entonces se pide el código, se verifica y con la evidencia que devuelve
/// `identidad` se envía el retiro. Si cambia el monto o el destino, el desafío abierto se descarta.
class PantallaRetirar extends ConsumerStatefulWidget {
  const PantallaRetirar({super.key, required this.cuentaId});
  final String cuentaId;

  @override
  ConsumerState<PantallaRetirar> createState() => _PantallaRetirarState();
}

class _PantallaRetirarState extends ConsumerState<PantallaRetirar>
    with ConProteccionDePantalla<PantallaRetirar> {
  String? _monto;

  /// Para llevar el panel del código a la vista cuando se abre: queda debajo del teclado de importe.
  final _panel = GlobalKey();
  String _instrumentoDestinoId = '';

  /// H6.S1.M3: con una cuenta conocida, el destino sale de ella; sin contrato de cuenta
  /// (`PuertoCuentaDeRetiro`) se sigue pidiendo el identificador.
  CuentaDeRetiro? _cuenta;

  String get _destino => _cuenta?.instrumentoId ?? _instrumentoDestinoId;

  bool get _cuentaUsable =>
      _cuenta == null || _cuenta!.estado == EstadoDeInstrumento.verificado;

  bool get _puedeEnviar =>
      _monto != null && _destino.isNotEmpty && _cuentaUsable;

  /// Abre el desafío ligado a lo que está en pantalla.
  Future<void> _pedirCodigo() => ref
      .read(segundoFactorDeRetiroProvider.notifier)
      .abrir(
        cuentaId: widget.cuentaId,
        monto: _monto!,
        instrumentoDestinoId: _destino,
      );

  /// Con la evidencia en mano se pide el retiro: la MISMA clave de idempotencia con que se ligó.
  void _enviarConEvidencia(String evidencia) => ref
      .read(retirarSaldoProvider.notifier)
      .enviar(
        cuentaId: widget.cuentaId,
        monto: _monto!,
        instrumentoDestinoId: _destino,
        evidenciaMfa: evidencia,
      );

  void _cambioElRetiro() => ref
      .read(segundoFactorDeRetiroProvider.notifier)
      .siCambioElRetiro(monto: _monto, destino: _destino);

  @override
  Widget build(BuildContext context) {
    final estado = ref.watch(retirarSaldoProvider);
    final factor = ref.watch(segundoFactorDeRetiroProvider);
    ref.listen<EstadoDelSegundoFactor>(segundoFactorDeRetiroProvider, (
      anterior,
      actual,
    ) {
      if (actual.fase != anterior?.fase || actual.falla != anterior?.falla) {
        llevarAlaVista(_panel, () => mounted);
      }
      // Verificado el código: se pide el retiro con la evidencia, una sola vez.
      if (actual.fase == FaseDelSegundoFactor.verificado &&
          anterior?.fase != FaseDelSegundoFactor.verificado &&
          actual.evidencia != null &&
          _monto != null) {
        _enviarConEvidencia(actual.evidencia!);
      }
    });
    final verificado = factor.fase == FaseDelSegundoFactor.verificado;
    // El panel del código está en pantalla mientras se abre, se escribe o se verifica, y cuando algo falló.
    final enCurso =
        !verificado &&
        (factor.fase != FaseDelSegundoFactor.reposo || factor.falla != null);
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
                            CamposDelRetiro(
                              cuenta: _cuenta,
                              alCambiarMonto: (v) {
                                setState(() => _monto = v);
                                _cambioElRetiro();
                              },
                              alCambiarDestino: (v) {
                                setState(() => _instrumentoDestinoId = v);
                                _cambioElRetiro();
                              },
                            ),
                            const SizedBox(height: Espacio.s4),
                            if (enCurso) ...[
                              KeyedSubtree(
                                key: _panel,
                                child: PanelDelRetiroConectado(
                                  cuentaId: widget.cuentaId,
                                  estado: factor,
                                  alPedirOtroCodigo: _pedirCodigo,
                                ),
                              ),
                              const SizedBox(height: Espacio.s4),
                            ],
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
              if (resultado == null && !enCurso && !verificado)
                PieDelRetiro(
                  texto: TextosBilletera.enviarConMfa,
                  cargando: estado.isLoading,
                  motivoDeBloqueo: !_cuentaUsable
                      ? TextosBilletera.motivoCuentaSinVerificar
                      : TextosBilletera.motivoRetiro(
                          hayMonto: _monto != null,
                          hayCuenta: _destino.isNotEmpty,
                        ),
                  onPressed: _puedeEnviar ? _pedirCodigo : null,
                ),
              // La evidencia ya se verificó pero el retiro no confirmó (timeout o 5xx): se reintenta con la
              // MISMA evidencia y la MISMA clave, sin pedir otro código.
              if (resultado == null && verificado)
                PieDelRetiro(
                  texto: TextosRetiro.reintentarRetiro,
                  cargando: estado.isLoading,
                  motivoDeBloqueo: estado.isLoading
                      ? null
                      : TextosRetiro.reintentarRetiroDetalle,
                  onPressed: estado.hasError
                      ? () => _enviarConEvidencia(factor.evidencia!)
                      : null,
                ),
            ],
          ),
        ),
      ),
    );
  }
}
