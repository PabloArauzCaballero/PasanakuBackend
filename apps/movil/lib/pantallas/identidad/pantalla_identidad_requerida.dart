import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../navegacion/acceso_a_rutas.dart';
import '../../proveedores/renovar_acceso.dart';
import '../../proveedores/sesion.dart';
import 'contenido_de_identidad_requerida.dart';
import 'dominio/kyc_del_titular.dart';
import 'dominio/verificacion_diferida.dart';
import 'lo_que_falta.dart';
import 'textos_de_verificacion.dart';

/// Se interpone cuando una cuenta sin la identidad verificada intenta mover dinero o
/// entrar a un pasanaku (2026-10-17). Según el estado de la cuenta ofrece verificarse,
/// ver en qué va la revisión, o activar la cuenta si ya la aprobaron. [volver] es la
/// operación que la persona quería hacer.
class PantallaIdentidadRequerida extends ConsumerWidget {
  const PantallaIdentidadRequerida({super.key, this.volver});
  final String? volver;

  void _cerrar(BuildContext context) {
    if (context.canPop()) {
      context.pop();
    } else {
      context.go('/billetera/inicio');
    }
  }

  /// Lo que le falta a la persona. En revisión se mira el expediente: si ya mandó todo no falta
  /// nada suyo, y si no se pudo leer tampoco se inventa.
  List<String> _faltan(WidgetRef ref, EstadoDeCuenta cuenta) {
    if (cuenta == EstadoDeCuenta.sinVerificar) {
      return TextosDeVerificacion.pasosDeVerificacion;
    }
    final usuarioId = ref.read(sesionProvider).usuarioIdActual;
    if (cuenta != EstadoDeCuenta.enRevision || usuarioId == null) {
      return const [];
    }
    final expediente = ref.watch(kycDelTitularProvider(usuarioId)).value;
    return expediente == null || !kycAdmiteCorreccion(expediente)
        ? const []
        : pendientesDeKyc(expediente);
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final estado = ref.watch(estadoDeCuentaProvider);
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDeVerificacion.requeridaCabecera,
        alVolver: () => _cerrar(context),
        cuerpo: SafeArea(
          top: false,
          child: Padding(
            padding: const EdgeInsets.all(Espacio.s4),
            child: EstadoDePantalla<EstadoDeCuenta>(
              valor: estado,
              mensajeVacio: '',
              reintentar: () => ref.invalidate(estadoDeCuentaProvider),
              exito: (cuenta) => ContenidoDeIdentidadRequerida(
                cuenta: cuenta,
                operacion: operacionPedida(volver),
                faltan: _faltan(ref, cuenta),
                onCompletar: () =>
                    context.pushReplacement('/identidad/perfil/verificacion'),
                onCerrar: () => _cerrar(context),
                onVerificar: () =>
                    context.pushReplacement(rutaDeVerificarIdentidad),
                onVerEstado: () =>
                    context.pushReplacement(rutaDeVerificacionDeSesion),
                onContinuar: () => context.go(volver ?? '/billetera/inicio'),
                onActivar: () async {
                  final listo = await ref.read(renovarAccesoProvider)();
                  if (!context.mounted) return;
                  if (listo) {
                    context.go(volver ?? '/billetera/inicio');
                  } else {
                    ScaffoldMessenger.of(context).showSnackBar(
                      const SnackBar(
                        content: Text(TextosDeVerificacion.noSePudoActivar),
                      ),
                    );
                  }
                },
              ),
            ),
          ),
        ),
      ),
    );
  }
}
