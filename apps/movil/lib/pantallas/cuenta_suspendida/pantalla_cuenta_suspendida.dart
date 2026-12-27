import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/moviles/lista_con_refresco_de_marca.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../proveedores/renovar_acceso.dart';
import '../../proveedores/sesion.dart';
import '../identidad/dominio/estado_sesion.dart';
import '../pasanaku/expediente/rutas_del_expediente.dart';
import 'ayuda_de_la_cuenta.dart';
import 'cuotas_de_la_cuenta.dart';
import 'detalle_de_la_medida.dart';
import 'dominio/mi_medida.dart';
import 'dominio/mis_cuotas.dart';
import 'dominio/soporte_abierto.dart';
import 'textos_de_cuenta_suspendida.dart';

/// El inicio de una cuenta suspendida (CU-134): alcanza sola. Al volver la cuenta, renovar la sesión
/// saca a la persona de acá.
class PantallaCuentaSuspendida extends ConsumerStatefulWidget {
  const PantallaCuentaSuspendida({super.key});

  @override
  ConsumerState<PantallaCuentaSuspendida> createState() => _Estado();
}

class _Estado extends ConsumerState<PantallaCuentaSuspendida> {
  bool _actualizando = false;
  bool _saliendo = false;

  Future<void> _actualizar() async {
    if (_actualizando) return;
    setState(() => _actualizando = true);
    await ref.read(renovarAccesoProvider)();
    if (!mounted) return;
    setState(() => _actualizando = false);
    ref
      ..invalidate(miMedidaProvider)
      ..invalidate(misCuotasProvider)
      ..invalidate(soporteAbiertoProvider);
    if (ref.read(sesionProvider).limitada) {
      mostrarSnackbar(context, TextosDeCuentaSuspendida.sigueIgual);
    }
  }

  Future<void> _salir() async {
    if (_saliendo) return;
    setState(() => _saliendo = true);
    await ref.read(sesionIdentidadProvider.notifier).cerrarSesion();
  }

  @override
  Widget build(BuildContext context) {
    const aire = SizedBox(height: Espacio.s6);
    return Scaffold(
      body: PantallaConCabecera(
        titulo: TextosDeCuentaSuspendida.titulo,
        conVolver: false,
        cuerpo: SafeArea(
          top: false,
          child: ListaConRefrescoDeMarca(
            alRefrescar: _actualizar,
            padding: const EdgeInsets.all(Espacio.s4),
            children: [
              EstadoDePantalla<MiMedida?>(
                valor: ref.watch(miMedidaProvider),
                etiquetaDeCarga: TextosDeCuentaSuspendida.cargando,
                mensajeVacio: '',
                reintentar: () => ref.invalidate(miMedidaProvider),
                exito: (m) => DetalleDeLaMedida(
                  medida: m,
                  ahora: ref.watch(relojDeSesionProvider)(),
                ),
              ),
              aire,
              const CuotasDeLaCuenta(),
              aire,
              const TituloDeSeccion(titulo: TextosDeCuentaSuspendida.casos),
              Text(
                TextosDeCuentaSuspendida.casosDetalle,
                style: Tipo.cuerpo.copyWith(color: Tokens.of(context).text2),
              ),
              const SizedBox(height: Espacio.s2),
              Boton(
                key: const ValueKey('cuenta-casos'),
                texto: TextosDeCuentaSuspendida.verCasos,
                variante: BotonVariante.secundario,
                expandido: true,
                onPressed: () => context.push(rutaDeMisExpedientes),
              ),
              aire,
              const AyudaDeLaCuenta(),
              Boton(
                key: const ValueKey('cuenta-actualizar'),
                texto: _actualizando
                    ? TextosDeCuentaSuspendida.actualizando
                    : TextosDeCuentaSuspendida.actualizar,
                variante: BotonVariante.secundario,
                expandido: true,
                cargando: _actualizando,
                onPressed: _actualizando ? null : _actualizar,
              ),
              const SizedBox(height: Espacio.s2),
              Boton(
                key: const ValueKey('cuenta-salir'),
                texto: _saliendo
                    ? TextosDeCuentaSuspendida.saliendo
                    : TextosDeCuentaSuspendida.salir,
                variante: BotonVariante.secundario,
                expandido: true,
                cargando: _saliendo,
                onPressed: _saliendo ? null : _salir,
              ),
            ],
          ),
        ),
      ),
    );
  }
}
