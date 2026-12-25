import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'textos.dart';
import 'textos_de_tramites.dart';

/// A dónde lleva el aviso de un ingreso o un dispositivo que quizá no es de la persona: ofrece
/// lo que hoy sí la protege, cambiar la contraseña. Listar los dispositivos y revocar uno
/// espera una operación del servidor.
class PantallaDeDispositivos extends StatelessWidget {
  const PantallaDeDispositivos({super.key});

  @override
  Widget build(BuildContext context) => Scaffold(
    // Cabecera grande que se compacta al desplazar (ADR-053, H4.S2.M6).
    body: PantallaConCabecera(
      titulo: TextosIdentidad.tusDispositivos,
      cuerpo: SafeArea(
        top: false,
        // Sin desplazamiento propio, la cabecera no se compactaría y el botón
        // quedaría bajo el pliegue en una pantalla chica.
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(Espacio.s4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const IntroDePantalla(
                icono: IconosDeMarca.custodia,
                titulo: TextosDeTramites.dispositivosTitulo,
                explicacion: TextosDeTramites.dispositivosExplicacion,
              ),
              Boton(
                texto: TextosDeTramites.dispositivosCambiar,
                variante: BotonVariante.primario,
                expandido: true,
                onPressed: () => context.push('/identidad/contrasena'),
              ),
              const SizedBox(height: Espacio.s3),
              Boton(
                texto: TextosDeTramites.dispositivosSeguir,
                variante: BotonVariante.secundario,
                expandido: true,
                onPressed: () => context.go('/billetera/inicio'),
              ),
              const SizedBox(height: Espacio.s4),
              Text(
                TextosDeTramites.dispositivosSinLista,
                style: Tipo.cuerpoChico.copyWith(
                  color: Tokens.of(context).text2,
                ),
              ),
            ],
          ),
        ),
      ),
    ),
  );
}
