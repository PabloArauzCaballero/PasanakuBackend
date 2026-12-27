import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/campo_monto_grande.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/cu11_cotizar_retiro.dart';
import '../../dominio/cu11_cuenta_de_retiro.dart';
import '../../dominio/cu11_mis_retiros.dart';
import '../../dominio/cu11_retirar_saldo.dart';
import '../../dominio/cu11_segundo_factor_de_retiro.dart';
import '../../dominio/pago_igual_reciente.dart';
import '../../dominio/proteccion_de_pantalla_dinero.dart';
import '../../proveedores/sesion.dart';
import '../pasanaku/cobro/dominio/proveedores_del_cobro.dart';
import '../pasanaku/cobro/pantalla_mi_cuenta_de_cobro.dart';
import 'a_la_vista.dart';
import 'aviso_de_retiro_igual.dart';
import 'aviso_del_retiro.dart';
import 'comprobar_duda_anterior.dart';
import 'cuenta_para_retirar.dart';
import 'desglose_de_cotizacion.dart';
import 'fallo_del_pago.dart' show pagoEnDuda;
import 'hoja_de_pago_igual.dart';
import 'lo_que_se_retira.dart';
import 'panel_del_segundo_factor.dart';
import 'retiros_recientes.dart';
import 'seguimiento_de_retiro.dart';
import 'textos.dart';
import 'textos_de_retiro.dart';

part 'pantalla_retirar_flujo.dart';

/// CU-11 — retirar saldo **a la cuenta guardada**, la misma donde se cobra. Nunca se pide un
/// identificador: sin cuenta, se registra y se vuelve acá con el monto como estaba.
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
  /// Un código o una evidencia de una visita anterior no autorizan nada en esta.
  @override
  void initState() {
    super.initState();
    final factor = ref.read(segundoFactorDeRetiroProvider.notifier);
    Future.microtask(factor.reiniciar);
  }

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
                    : ComprobarDudaAnterior(hijo: _formulario()),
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
    final enDuda = envio.hasError && pagoEnDuda(envio.error!);
    return CuerpoConPie(
      cuerpo: [
        const SizedBox(height: Espacio.s3),
        // En duda no se cambia nada: con otros datos sería OTRO retiro.
        IgnorePointer(
          ignoring: enDuda || envio.isLoading,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              CuentaParaRetirar(
                cuenta: cuenta,
                ahora: ahora(),
                alIrAMiCuenta: _irAMiCuenta,
                alReintentar: _releerCuenta,
              ),
              const SizedBox(height: Espacio.s4),
              CampoMontoGrande(
                etiqueta: TextosBilletera.montoARetirar,
                tecladoPropio: true,
                onChanged: _cambioElMonto,
              ),
            ],
          ),
        ),
        if (_cotizada case final c?) ...[
          const SizedBox(height: Espacio.s4),
          ALaVista(
            key: ValueKey(c.contenido),
            child: DesgloseDeCotizacion(
              cotizacion: c.cotizacion,
              base: TextosDeRetiro.retiras,
              comision: TextosDeRetiro.comision,
              impuesto: TextosDeRetiro.impuesto,
              sinCosto: TextosDeRetiro.sinCosto,
            ),
          ),
        ],
        const SizedBox(height: Espacio.s4),
        if (enCurso) ...[
          KeyedSubtree(
            key: _panel,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                LoQueSeRetira(cotizada: _cotizada, cuenta: _cuenta),
                const SizedBox(height: Espacio.s3),
                PanelDelSegundoFactor(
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
                  alCambiarElRetiro: _desistir,
                  alActivarElFactor: () =>
                      context.push('/identidad/segundo-factor'),
                ),
              ],
            ),
          ),
          const SizedBox(height: Espacio.s4),
        ],
        AvisoDelRetiro(
          error: envio.error ?? cotizando.error,
          alReintentar: () => ref
            ..invalidate(retirarSaldoProvider)
            ..invalidate(cotizarRetiroProvider),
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
                  ? ReintentarElRetiro(
                      cargando: envio.isLoading,
                      alReintentar: envio.hasError && factor.evidencia != null
                          ? () => _enviarConEvidencia(factor.evidencia!)
                          : null,
                    )
                  : _continuar(cuenta, cotizando.isLoading, ahora()),
            ),
    );
  }
}
