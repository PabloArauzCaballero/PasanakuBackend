import 'package:aportaya_diseno/organismos/chat/selector_de_reacciones.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';

import '../dominio/api_de_conversaciones.dart';
import '../textos.dart';
import 'reacciones.dart';

/// Lo que la persona eligió en la hoja de acciones de un mensaje.
sealed class AccionSobreMensaje {
  const AccionSobreMensaje();
}

class Reaccionar extends AccionSobreMensaje {
  const Reaccionar(this.reaccion);
  final Reaccion reaccion;
}

class Borrar extends AccionSobreMensaje {
  const Borrar(this.alcance);
  final AlcanceDeBorrado alcance;
}

class Denunciar extends AccionSobreMensaje {
  const Denunciar();
}

/// «Borrar para todos» vale una hora desde el envío (D16, A2; brecha B5: si el
/// servidor dice `AP-CU157-01`, manda el servidor).
const ventanaDeBorrado = Duration(hours: 1);

int? minutosParaBorrar(Mensaje m, DateTime ahora) {
  if (!m.esMio) return null;
  final resto = ventanaDeBorrado - ahora.difference(m.enviadoEn);
  if (resto <= Duration.zero) return null;
  return (resto.inSeconds + 59) ~/ 60;
}

/// Hoja modal (rol, foco dentro, Escape la cierra y el foco vuelve al hilo: lo
/// hace la ruta modal de Flutter) con reacciones y acciones según quién escribió.
Future<AccionSobreMensaje?> elegirAccion(
  BuildContext context,
  Mensaje m, {
  DateTime? ahora,
}) {
  final minutos = minutosParaBorrar(m, ahora ?? DateTime.now());
  return showModalBottomSheet<AccionSobreMensaje>(
    context: context,
    showDragHandle: true,
    builder: (context) => Semantics(
      scopesRoute: true,
      explicitChildNodes: true,
      namesRoute: true,
      label: TextosDelChat.acciones,
      child: SafeArea(
        child: Padding(
          padding: const EdgeInsets.only(bottom: Espacio.s4),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              SelectorDeReacciones(
                opciones: opcionesPara(m),
                onElegir: (i) =>
                    Navigator.pop(context, Reaccionar(Reaccion.values[i])),
              ),
              const SizedBox(height: Espacio.s3),
              ListTile(
                leading: const Icon(IconosDeMarca.eliminar),
                title: const Text(TextosDelChat.borrarParaMi),
                onTap: () => Navigator.pop(
                  context,
                  const Borrar(AlcanceDeBorrado.paraMi),
                ),
              ),
              if (minutos != null)
                ListTile(
                  leading: const Icon(IconosDeMarca.eliminarParaSiempre),
                  title: const Text(TextosDelChat.borrarParaTodos),
                  subtitle: Text(TextosDelChat.quedan(minutos)),
                  onTap: () => Navigator.pop(
                    context,
                    const Borrar(AlcanceDeBorrado.paraTodos),
                  ),
                ),
              if (!m.esMio)
                ListTile(
                  leading: const Icon(IconosDeMarca.bandera),
                  title: const Text(TextosDelChat.denunciar),
                  onTap: () => Navigator.pop(context, const Denunciar()),
                ),
            ],
          ),
        ),
      ),
    ),
  );
}
