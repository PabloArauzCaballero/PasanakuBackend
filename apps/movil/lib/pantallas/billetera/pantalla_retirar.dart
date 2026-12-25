import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo_monto_grande.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cu11_cotizar_retiro.dart';
import '../../dominio/cu11_cuenta_de_retiro.dart';
import '../../dominio/cu11_mis_retiros.dart';
import '../../dominio/cu11_retirar_saldo.dart';
import '../../dominio/cu11_segundo_factor_de_retiro.dart';
import '../../dominio/proteccion_de_pantalla_dinero.dart';
import '../../proveedores/sesion.dart';
import '../pasanaku/cobro/dominio/proveedores_del_cobro.dart';
import '../pasanaku/cobro/pantalla_mi_cuenta_de_cobro.dart';
import 'cuenta_para_retirar.dart';
import 'desglose_de_cotizacion.dart';
import 'panel_del_segundo_factor.dart';
import 'retiros_recientes.dart';
import 'seguimiento_de_retiro.dart';
import 'textos.dart';
import 'textos_de_retiro.dart';
import 'textos_del_segundo_factor_de_retiro.dart';

part 'pantalla_retirar_flujo.dart';

/// CU-11 — retirar saldo **a la cuenta guardada**, la misma donde se cobra. Nunca se pide un
/// identificador: sin cuenta, se registra y se vuelve acá con el monto como estaba.
///
/// Los pasos: monto → cuánto recibís (lo cotiza el servidor) → el código del segundo factor,
/// ligado a ESTE retiro → el seguimiento. Cambiar el monto o la cuenta descarta la cotización y el
/// código. El botón se bloquea mientras viaja y todos los pasos llevan la misma clave de
/// idempotencia.
class PantallaRetirar extends ConsumerStatefulWidget {
  const PantallaRetirar({super.key, required this.cuentaId});
  final String cuentaId;

  @override
  ConsumerState<PantallaRetirar> createState() => _PantallaRetirarState();
}

class _PantallaRetirarState extends ConsumerState<PantallaRetirar>
    with ConProteccionDePantalla<PantallaRetirar>, _FlujoDelRetiro {
  @override
  Widget build(BuildContext context) {
    final resultado = ref.watch(retirarSaldoProvider).value;
    _escucharElFactor();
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
                    ? SeguimientoDeRetiroVista(
                        retiro: (
                          cuentaId: widget.cuentaId,
                          ordenId: resultado.ordenRetiroId,
                        ),
                        recienPedido: RetiroPropio.recienPedido(resultado),
                      )
                    : _formulario(),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _formulario() {
    final envio = ref.watch(retirarSaldoProvider);
    final factor = ref.watch(segundoFactorDeRetiroProvider);
    final ahora = ref.watch(relojDeSesionProvider);
    final cuenta = ref.watch(cuentaDeRetiroProvider);
    final cotizando = ref.watch(cotizarRetiroProvider);
    _cuenta = cuenta.value;
    _cotizada = _vigente(cotizando.value);
    final verificado = factor.fase == FaseDelSegundoFactor.verificado;
    // El panel del código está en pantalla mientras se abre, se escribe o se verifica, y
    // cuando algo falló.
    final enCurso =
        !verificado &&
        (factor.fase != FaseDelSegundoFactor.reposo || factor.falla != null);
    final error = envio.error ?? cotizando.error;
    return CuerpoConPie(
      cuerpo: [
        const SizedBox(height: Espacio.s3),
        CampoMontoGrande(
          etiqueta: TextosBilletera.montoARetirar,
          tecladoPropio: true,
          onChanged: (v) {
            setState(() => _monto = v);
            _cambioElRetiro();
          },
        ),
        const SizedBox(height: Espacio.s5),
        CuentaParaRetirar(
          cuenta: cuenta,
          ahora: ahora(),
          alIrAMiCuenta: _irAMiCuenta,
          alReintentar: _releerCuenta,
        ),
        if (_cotizada case final c?) ...[
          const SizedBox(height: Espacio.s4),
          DesgloseDeCotizacion(
            cotizacion: c.cotizacion,
            base: TextosDeRetiro.retiras,
            comision: TextosDeRetiro.comision,
            impuesto: TextosDeRetiro.impuesto,
            sinCosto: TextosDeRetiro.sinCosto,
          ),
        ],
        const SizedBox(height: Espacio.s4),
        if (enCurso) ...[
          KeyedSubtree(
            key: _panel,
            child: PanelDelSegundoFactor(
              estado: factor,
              ahora: ahora,
              alConfirmar: (codigo) => ref
                  .read(segundoFactorDeRetiroProvider.notifier)
                  .verificar(
                    cuentaId: widget.cuentaId,
                    codigo: codigo,
                    ahora: ahora(),
                  ),
              alPedirOtroCodigo: _pedirCodigo,
              alCambiarElRetiro: ref
                  .read(segundoFactorDeRetiroProvider.notifier)
                  .reiniciar,
              alActivarElFactor: () =>
                  context.push('/identidad/segundo-factor'),
            ),
          ),
          const SizedBox(height: Espacio.s4),
        ],
        if (error != null)
          EstadoError(
            error: error,
            reintentar: () => ref
              ..invalidate(retirarSaldoProvider)
              ..invalidate(cotizarRetiroProvider),
          )
        else
          const Alerta(
            titulo: TextosBilletera.comoSigueElRetiro,
            detalle: TextosBilletera.comoSigueElRetiroDetalle,
          ),
        RetirosRecientes(cuentaId: widget.cuentaId),
        const SizedBox(height: Espacio.s4),
      ],
      pie: enCurso
          ? const SizedBox.shrink()
          : Padding(
              padding: const EdgeInsets.only(
                top: Espacio.s3,
                bottom: Espacio.s4,
              ),
              child: verificado
                  ? _reintentar(envio, factor.evidencia)
                  : _continuar(cuenta, cotizando.isLoading, ahora()),
            ),
    );
  }

  /// Primero ver cuánto llega; recién con eso a la vista, confirmar.
  Widget _continuar(
    AsyncValue<CuentaDeRetiro?> cuenta,
    bool cotizando,
    DateTime ahora,
  ) {
    final motivo = _motivoDeBloqueo(cuenta, ahora);
    return Boton(
      texto: _cotizada == null
          ? TextosDeRetiro.verCuantoRecibis
          : TextosBilletera.enviarConMfa,
      variante: BotonVariante.primario,
      expandido: true,
      cargando: cotizando,
      motivoDeBloqueo: motivo,
      onPressed: motivo != null
          ? null
          : _cotizada == null
          ? _cotizar
          : _pedirCodigo,
    );
  }
}
