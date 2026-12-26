import 'package:aportaya_diseno/atomos/cuenta_enmascarada.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../billetera/confirmar_operacion.dart';
import 'dominio/mi_cobro.dart';
import 'dominio/proveedores_del_cobro.dart';
import 'dominio/puerto_del_cobro.dart';

/// Guardar la cuenta donde se cobra (CU-18, condiciones 65 y 208): el servidor dice qué hay que
/// confirmar, la persona escribe el código viendo la cuenta, y recién entonces se registra.
/// `null` = no confirmó: no cambió nada.
///
/// Repetir tras perder la respuesta es la misma operación: si la cuenta ya quedó, el servidor lo
/// dice al preparar, no se pide otro código y devuelve la MISMA (AP-CU18-02).
///
/// En TEST la cuenta pendiente se valida en el mismo paso, de forma simulada.
Future<CuentaDestino?> guardarCuenta(
  BuildContext context,
  WidgetRef ref,
  DatosDeCuenta datos,
) async {
  final cobro = ref.read(puertoDelCobroProvider);
  final validar = ref.read(validarCuentaDePruebaProvider);

  final alta = await cobro.prepararCuenta(datos);
  if (!context.mounted) return null;
  final permiso = await _confirmar(context, alta);
  if (!permiso.sigue) return null;
  final cuenta = await cobro.registrarCuenta(
    datos,
    evidenciaMfa: permiso.evidencia,
  );
  if (cuenta.estado == EstadoDeCuenta.pendiente && validar != null) {
    return await validar(cuenta.cuentaId) ?? cuenta;
  }
  if (cuenta.estado != EstadoDeCuenta.verificada) return cuenta;

  // Ya la tenía verificada: registrarla de nuevo no la vuelve la cuenta donde se cobra. Decir que
  // cambió sin designarla sería mentir.
  final eleccion = await cobro.prepararPrincipal(cuenta.cuentaId);
  if (!eleccion.hayQueConfirmar) return cuenta;
  if (!context.mounted) return null;
  final otro = await _confirmar(context, eleccion);
  if (!otro.sigue) return null;
  await cobro.designarPrincipal(cuenta.cuentaId, evidenciaMfa: otro.evidencia);
  return cuenta;
}

Future<({bool sigue, String? evidencia})> _confirmar(
  BuildContext context,
  CuentaPorConfirmar que,
) async {
  if (!que.hayQueConfirmar) return (sigue: true, evidencia: null);
  final evidencia = await confirmarOperacion(
    context,
    operacion: que.operacion,
    // Lo que dice el servidor, no lo escrito: es la cuenta a la que va a ir la plata.
    destinatario: [
      ?que.entidadFinanciera,
      CuentaEnmascarada.enmascarar(que.numeroEnmascarado),
    ].join(' · '),
    textos: TextosDeLoQueSeConfirma.cuentaDestino,
  );
  return (sigue: evidencia != null, evidencia: evidencia);
}
