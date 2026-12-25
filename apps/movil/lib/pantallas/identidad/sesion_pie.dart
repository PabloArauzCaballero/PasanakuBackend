import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../navegacion/acceso_a_rutas.dart';
import 'textos.dart';

/// «¿Olvidaste tu contraseña?», alineado a la derecha debajo del campo — donde la
/// mano ya está cuando la contraseña no entra.
/// Lleva a recuperar la clave con un código al correo confirmado (CU-09 §4).
class SesionOlvide extends StatelessWidget {
  const SesionOlvide({super.key});

  @override
  Widget build(BuildContext context) => Align(
    alignment: Alignment.centerRight,
    child: TextButton(
      onPressed: () => context.push(rutaDeClaveOlvidada),
      child: const Text(TextosIdentidad.sesionOlvide),
    ),
  );
}

/// La salida hacia el alta, para quien llegó al login por error. Va en la barra de
/// acciones, debajo del botón: es la segunda opción, no compite con ingresar.
class SesionSinCuenta extends StatelessWidget {
  const SesionSinCuenta({super.key});

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    // `Wrap` y no `Row`: una fila con dos textos que no pueden achicarse se desborda
    // en cuanto alguien sube el tamaño de letra del sistema, y el desbordamiento
    // recorta justo el enlace de salida. Acá pasa a dos líneas y se sigue leyendo.
    return Wrap(
      alignment: WrapAlignment.center,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        Text(
          TextosIdentidad.sesionSinCuenta,
          style: Tipo.cuerpoChico.copyWith(color: t.text2),
        ),
        TextButton(
          onPressed: () => context.push('/registro'),
          child: const Text(TextosIdentidad.portadaCrearCuenta),
        ),
      ],
    );
  }
}
