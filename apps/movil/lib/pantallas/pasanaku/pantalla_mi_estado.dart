import 'package:aportaya_diseno/moviles/fondo_de_marca.dart';
import 'package:aportaya_diseno/moviles/lista_con_refresco_de_marca.dart';
import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:go_router/go_router.dart';
import 'acciones_de_grupo.dart';
import 'aporte/dominio/obligacion_abierta.dart';
import 'aporte/acceso_al_aporte.dart';
import 'aporte/dominio/proveedores_de_obligaciones.dart';
import 'pantalla_mis_grupos.dart';
import 'tarjeta_de_aporte.dart';
import 'dominio/estado_de_mora.dart';
import 'textos.dart';
import 'package:aportaya_diseno/moviles/anclas_de_tutorial.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';

/// Estado del aporte y restricción vigente, **solo con hechos guardados**. Ni
/// `EstadoDelParticipante` ni `RestriccionVigente` traen días de mora ni fecha
/// límite por persona (huecos declarados: `docs/planes/informes/carril-M3.md`); esta
/// pantalla nunca inventa un número de días — muestra `alDia`, `deudaVigente` y
/// lo que la levanta (`porMoneda`) tal como el backend los guarda. Cumple el gate propio de F5:
/// la mora se comunica en hechos, nunca en probabilidad.
/// El importe con espacio sin corte entre la moneda y la cifra: en una frase, «Bs» no puede
/// quedar solo al final de una línea y «4,44» en la siguiente.
String _importe(String monto, String moneda) =>
    formatearMonto(monto: monto, moneda: moneda).replaceAll(' ', '\u00A0');

class PantallaMiEstado extends ConsumerWidget {
  const PantallaMiEstado({
    super.key,
    required this.participanteId,
    required this.usuarioId,
    this.grupoId,
    this.nombreDelGrupo,
  });
  final String participanteId;
  final String usuarioId;
  final String? grupoId;

  /// El nombre del grupo, para que el título diga de qué grupo es este estado.
  final String? nombreDelGrupo;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final estado = ref.watch(estadoDelParticipanteProvider(participanteId));
    final restriccion = ref.watch(restriccionVigenteProvider(usuarioId));
    final nombre = nombreDelGrupo;
    // H6.S2.M1: la cuota que vence primero, para ofrecerla en la alerta de restricción.
    final cuotaAbierta = participanteId.isEmpty
        ? null
        : ref
              .watch(obligacionesAbiertasProvider(participanteId))
              .value
              ?.firstOrNull;
    // R3-14: mientras «Aportar» puede ser la acción principal (cargando, con cuota o apagado
    // con motivo), «Invitar» va como secundario; solo sin cuotas vuelve a ser el primario.
    final sinCuotas =
        participanteId.isEmpty ||
        switch (ref.watch(obligacionesAbiertasProvider(participanteId))) {
          AsyncData(value: final l) => l.isEmpty,
          _ => false,
        };
    return Scaffold(
      // Cabecera grande que se compacta al desplazar (ADR-053, H4.S2.M6).
      body: FondoDeMarca.raiz(
        hijo: PantallaConCabecera(
          titulo: nombre == null || nombre.isEmpty
              ? TextosPasanaku.tituloMora
              : nombre,
          cuerpo: SafeArea(
            top: false,
            // Deslizar hacia abajo vuelve a pedir el estado del aporte, la restricción y la
            // cuota (R3-27: sin la cuota, «Pagar mi cuota» seguía apagado tras recargar).
            child: ListaConRefrescoDeMarca(
              alRefrescar: () async {
                ref.invalidate(estadoDelParticipanteProvider(participanteId));
                ref.invalidate(restriccionVigenteProvider(usuarioId));
                _volverAPedirLaCuota(ref);
                await Future.wait<void>([
                  ref
                      .read(
                        estadoDelParticipanteProvider(participanteId).future,
                      )
                      .then((_) {}, onError: (Object _) {}),
                  if (participanteId.isNotEmpty)
                    ref
                        .read(
                          obligacionesAbiertasProvider(participanteId).future,
                        )
                        .then((_) {}, onError: (Object _) {}),
                ]);
              },
              padding: const EdgeInsets.all(Espacio.s4),
              // Un solo hijo: la pantalla es corta y el contenido se construye entero, como
              // cuando era un `SingleChildScrollView` (la lectura del lector de pantalla y las
              // pruebas ven todo sin tener que desplazarse).
              children: [
                Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    MarcaDeTutorial(
                      id: 'pasanaku.mi-estado',
                      hijo: EstadoDePantalla<EstadoDelParticipante>(
                        valor: estado,
                        etiquetaDeCarga: TextosPasanaku.cargando,
                        mensajeVacio: TextosPasanaku.alDia,
                        // R3-27: el estado y la cuota caen juntos cuando cae `aportes`;
                        // reintentar uno solo dejaba «Pagar mi cuota» apagado.
                        reintentar: () {
                          ref.invalidate(
                            estadoDelParticipanteProvider(participanteId),
                          );
                          _volverAPedirLaCuota(ref);
                        },
                        exito: (e) => TarjetaDeAporte(e: e),
                      ),
                    ),
                    const SizedBox(height: Espacio.s4),
                    // UX-M-01/M-10: pagar es la acción principal cuando hay cuota.
                    AccesoAlAporte(
                      participanteId: participanteId,
                      // Con el estado caído, su «Volver a intentar» ya vuelve a pedir la
                      // cuota (R3-27): no se repite el botón.
                      conReintentoPropio: !estado.hasError,
                    ),
                    const SizedBox(height: Espacio.s2),
                    EstadoDePantalla(
                      valor: restriccion,
                      etiquetaDeCarga: TextosPasanaku.cargando,
                      mensajeVacio: TextosPasanaku.sinRestriccion,
                      reintentar: () =>
                          ref.invalidate(restriccionVigenteProvider(usuarioId)),
                      exito: (r) => AvisoDeRestriccion(
                        vigente: r.vigente,
                        accion: _pagarParaLevantar(context, cuotaAbierta),
                        // Garantía 1.5.0: lo que la levanta viene por moneda, cada suma con la
                        // suya; nunca se suman monedas distintas (regla 91.1.2). Vacío: no hay
                        // deudas vivas, y la pantalla no inventa un monto ni una moneda.
                        montoQueLaLevanta: r.porMoneda.isEmpty
                            ? null
                            : r.porMoneda
                                  .map((d) => _importe(d.monto, d.moneda.value))
                                  .join(' y '),
                      ),
                    ),
                    const SizedBox(height: Espacio.s5),
                    AccionesDeGrupo(
                      grupoId: grupoId,
                      hayAccionPrincipal: !sinCuotas,
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  Widget? _pagarParaLevantar(BuildContext context, ObligacionAbierta? cuota) =>
      cuota == null
      ? null
      : Boton(
          key: const ValueKey('restriccion-pagar'),
          texto: TextosPasanaku.pagarParaLevantar,
          // Secundario: «Aportar» de arriba ya es el único naranja de la pantalla (A2).
          variante: BotonVariante.secundario,
          onPressed: () => context.push(
            '/pasanaku/obligaciones/${cuota.obligacionId}/aportar',
          ),
        );

  void _volverAPedirLaCuota(WidgetRef ref) {
    if (participanteId.isEmpty) return;
    ref.invalidate(obligacionesAbiertasProvider(participanteId));
  }
}

/// La pestaña «Grupos». Con `participante` y `usuario` en la ruta (al tocar una tarjeta o
/// desde un aviso) abre el estado de ESE grupo; sin ellos muestra la lista de mis grupos,
/// una tarjeta por grupo (B36: antes pedía ids vacíos y mostraba solo el primero).
class PantallaMiEstadoDeLaSesion extends StatelessWidget {
  const PantallaMiEstadoDeLaSesion({
    super.key,
    this.participanteId,
    this.usuarioId,
    this.grupoId,
    this.nombreDelGrupo,
  });
  final String? participanteId;
  final String? usuarioId;
  final String? grupoId;
  final String? nombreDelGrupo;

  @override
  Widget build(BuildContext context) {
    final p = participanteId;
    final u = usuarioId;
    if (p != null && p.isNotEmpty && u != null && u.isNotEmpty) {
      return PantallaMiEstado(
        participanteId: p,
        usuarioId: u,
        grupoId: grupoId,
        nombreDelGrupo: nombreDelGrupo,
      );
    }
    return const PantallaMisGrupos();
  }
}
