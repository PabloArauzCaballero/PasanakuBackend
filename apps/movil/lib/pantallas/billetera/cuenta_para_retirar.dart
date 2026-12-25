import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/atomos/esqueleto_brillante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu11_cuenta_de_retiro.dart';
import 'tarjeta_de_cuenta_destino.dart';
import 'textos.dart';
import 'textos_de_retiro.dart';

/// Adónde va el retiro, en sus cuatro estados: buscando la cuenta, la cuenta guardada, sin cuenta
/// (registrarla) y no se pudo leer. **Nunca pide un identificador.**
class CuentaParaRetirar extends StatelessWidget {
  const CuentaParaRetirar({
    super.key,
    required this.cuenta,
    required this.ahora,
    required this.alIrAMiCuenta,
    required this.alReintentar,
  });
  final AsyncValue<CuentaDeRetiro?> cuenta;
  final DateTime ahora;

  /// Abre la pantalla de la cuenta (registrar, ver en qué está o cambiarla) y vuelve acá.
  final VoidCallback alIrAMiCuenta;
  final VoidCallback alReintentar;

  @override
  Widget build(BuildContext context) => cuenta.when(
    skipLoadingOnRefresh: true,
    loading: () => const Tarjeta(
      etiqueta: TextosDeRetiro.leyendoCuenta,
      child: EsqueletoBrillante(child: Esqueleto(filas: 2)),
    ),
    error: (_, _) => Alerta(
      titulo: TextosDeRetiro.cuentaNoLeida,
      detalle: TextosDeRetiro.cuentaNoLeidaDetalle,
      tono: Tono.aviso,
      accion: Boton(
        texto: TextosBilletera.reintentar,
        icono: IconosDeMarca.reintentar,
        variante: BotonVariante.secundario,
        onPressed: alReintentar,
      ),
    ),
    data: (c) => c == null
        ? Alerta(
            titulo: TextosDeRetiro.sinCuenta,
            detalle: TextosDeRetiro.sinCuentaDetalle,
            accion: Boton(
              key: const ValueKey('registrar-cuenta'),
              texto: TextosDeRetiro.registrarCuenta,
              variante: BotonVariante.secundario,
              onPressed: alIrAMiCuenta,
            ),
          )
        : Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              TarjetaDeCuentaDestino(cuenta: c, ahora: ahora),
              const SizedBox(height: Espacio.s1),
              Align(
                alignment: Alignment.centerRight,
                child: Boton(
                  key: const ValueKey('ver-mi-cuenta'),
                  texto: c.estado == EstadoDeInstrumento.verificado
                      ? TextosDeRetiro.cambiarCuenta
                      : TextosDeRetiro.verMiCuenta,
                  variante: BotonVariante.enlace,
                  onPressed: alIrAMiCuenta,
                ),
              ),
            ],
          ),
  );
}
