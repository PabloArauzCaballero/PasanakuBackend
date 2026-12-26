import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu15_emitir_extracto.dart';
import '../../dominio/errores.dart';
import '../../dominio/proteccion_de_pantalla_dinero.dart';
import '../../proveedores/sesion.dart' show relojDeSesionProvider;
import 'eleccion_de_periodo.dart';
import 'hoy_en_la_paz.dart';
import 'recargable.dart';
import 'resultado_del_extracto.dart';
import 'textos.dart';
import 'textos_del_extracto.dart';
import 'package:aportaya_diseno/moviles/anclas_de_tutorial.dart';

/// CU-15 — extracto y certificado de saldo del período elegido. El importe final se
/// pinta con el átomo `Monto`, nunca con formato implementado localmente.
class PantallaExtracto extends ConsumerStatefulWidget {
  const PantallaExtracto({
    super.key,
    required this.cuentaId,
    this.rangoInicial,
  });
  final String cuentaId;

  /// El período con el que abre; sin él, la pantalla pide elegirlo.
  final DateTimeRange? rangoInicial;

  @override
  ConsumerState<PantallaExtracto> createState() => _PantallaExtractoState();
}

class _PantallaExtractoState extends ConsumerState<PantallaExtracto>
    with ConProteccionDePantalla<PantallaExtracto> {
  late DateTimeRange? _rango = widget.rangoInicial;

  DateTime get _hoy => hoyEnLaPaz(ref.read(relojDeSesionProvider)());

  Future<void> _elegirPeriodo() async {
    final hoy = _hoy;
    final elegido = await showDateRangePicker(
      context: context,
      firstDate: hoy.subtract(const Duration(days: 365 * 5)),
      lastDate: hoy,
      // Sin esto usa la fecha del teléfono: si allá ya es mañana, abre en el primer mes, cinco años atrás.
      currentDate: hoy,
    );
    if (elegido != null) setState(() => _rango = elegido);
  }

  /// Lo que se arregla con otras fechas y no reintentando: el botón de arriba las cambia.
  Widget? _delPeriodo(DateTimeRange rango) {
    final extracto = ref.watch(
      extractoProvider(
        ParametrosExtracto(
          cuentaId: widget.cuentaId,
          desde: rango.start,
          hasta: rango.end,
        ),
      ),
    );
    final mensaje = switch (extracto.error) {
      _ when extracto.isLoading => null,
      ErrorDeApi(codigo: 'AP-CU15-04') =>
        TextosDelExtracto.extractoRangoInvalido,
      final ErrorDeApi e when e.codigo == 'AP-CU15-10' => e.mensaje,
      _ => null,
    };
    return mensaje == null
        ? null
        : EstadoVacio(icono: IconosDeMarca.periodo, mensaje: mensaje);
  }

  /// La acción de elegir fechas. Sin período es la única acción de la pantalla y va dentro
  /// del vacío que la explica; con período pasa arriba, en tono menor. La guía la señala
  /// en los dos casos.
  Widget _botonDePeriodo({String? texto}) => MarcaDeTutorial(
    id: 'billetera.extracto',
    hijo: Boton(
      texto: texto ?? TextosBilletera.elegirOtroPeriodo,
      variante: BotonVariante.secundario,
      expandido: true,
      onPressed: _elegirPeriodo,
    ),
  );

  @override
  Widget build(BuildContext context) {
    final rango = _rango;
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const CabeceraDeSeccion(titulo: TextosBilletera.extracto),
              if (rango != null) ...[
                const SizedBox(height: Espacio.s2),
                _botonDePeriodo(),
              ],
              const SizedBox(height: Espacio.s4),
              // Deslizar hacia abajo vuelve a pedir el extracto elegido (2026-10-19).
              Expanded(
                child: Recargable(
                  alineacion: rango == null
                      ? Alignment.center
                      : Alignment.topCenter,
                  alRecargar: () async {
                    if (rango == null) return;
                    final parametros = ParametrosExtracto(
                      cuentaId: widget.cuentaId,
                      desde: rango.start,
                      hasta: rango.end,
                    );
                    ref.invalidate(extractoProvider(parametros));
                    try {
                      await ref.read(extractoProvider(parametros).future);
                    } on Object {
                      // El error ya lo pinta la pantalla.
                    }
                  },
                  hijo: rango == null
                      ? EstadoVacio(
                          icono: IconosDeMarca.periodo,
                          titulo: TextosBilletera.elegiUnPeriodo,
                          mensaje: TextosBilletera.sinExtractoDetalle,
                          accion: EleccionDePeriodo(
                            hoy: _hoy,
                            alElegir: (r) => setState(() => _rango = r),
                            otrasFechas: _botonDePeriodo(
                              texto: TextosDelExtracto.elegirFechas,
                            ),
                          ),
                        )
                      : _delPeriodo(rango) ??
                            EstadoDePantalla(
                              valor: ref.watch(
                                extractoProvider(
                                  ParametrosExtracto(
                                    cuentaId: widget.cuentaId,
                                    desde: rango.start,
                                    hasta: rango.end,
                                  ),
                                ),
                              ),
                              etiquetaDeCarga:
                                  TextosBilletera.generandoExtracto,
                              // Un mes quieto también tiene su saldo y se puede bajar: lo vacío
                              // es solo la lista, que ya lo dice.
                              mensajeVacio:
                                  TextosBilletera.sinMovimientosEnElPeriodo,
                              vacio: (_) => false,
                              reintentar: () => ref.invalidate(
                                extractoProvider(
                                  ParametrosExtracto(
                                    cuentaId: widget.cuentaId,
                                    desde: rango.start,
                                    hasta: rango.end,
                                  ),
                                ),
                              ),
                              exito: (e) => e.emitido
                                  ? ResultadoDelExtracto(
                                      cuentaId: widget.cuentaId,
                                      rango: rango,
                                      extracto: e,
                                    )
                                  : const EstadoVacio(
                                      icono: IconosDeMarca.sinDatos,
                                      mensaje: TextosDelExtracto
                                          .extractoNoDisponible,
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
