import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'boton_consultar_estado.dart';
import 'dominio/verificacion_diferida.dart';
import 'lo_que_falta.dart';
import 'textos_de_verificacion.dart';

/// Qué se le dice a la persona según el estado de su cuenta: qué quería hacer, qué le falta y el
/// único paso que la acerca. Presentacional: los datos y la navegación se los pasan.
class ContenidoDeIdentidadRequerida extends StatelessWidget {
  const ContenidoDeIdentidadRequerida({
    super.key,
    required this.cuenta,
    required this.onCerrar,
    required this.onVerificar,
    required this.onVerEstado,
    required this.onActivar,
    required this.onContinuar,
    required this.onCompletar,
    required this.operacion,
    required this.faltan,
  });
  final EstadoDeCuenta cuenta;
  final String? operacion;
  final List<String> faltan;
  final VoidCallback onCompletar;
  final VoidCallback onCerrar;
  final VoidCallback onVerificar;
  final VoidCallback onVerEstado;
  final VoidCallback onActivar;
  final VoidCallback onContinuar;

  @override
  Widget build(BuildContext context) {
    final incompleta = cuenta == EstadoDeCuenta.enRevision && faltan.isNotEmpty;
    final (icono, titulo, detalle, accion, alTocar) = switch (cuenta) {
      EstadoDeCuenta.enRevision when incompleta => (
        IconosDeMarca.identidadVerificada,
        TextosDeVerificacion.cuentaEnVerificacionTitulo,
        TextosDeVerificacion.requeridaIncompletaDetalle,
        TextosDeVerificacion.completarLoQueFalta,
        onCompletar,
      ),
      EstadoDeCuenta.sinVerificar => (
        IconosDeMarca.identidadVerificada,
        TextosDeVerificacion.requeridaTitulo,
        TextosDeVerificacion.requeridaDetalle,
        TextosDeVerificacion.requeridaVerificar,
        onVerificar,
      ),
      EstadoDeCuenta.enRevision => (
        IconosDeMarca.enEspera,
        TextosDeVerificacion.cuentaEnVerificacionTitulo,
        TextosDeVerificacion.requeridaEnRevisionDetalle,
        TextosDeVerificacion.requeridaVerEstado,
        onVerEstado,
      ),
      EstadoDeCuenta.verificada => (
        IconosDeMarca.listo,
        TextosDeVerificacion.requeridaVerificadaTitulo,
        TextosDeVerificacion.requeridaVerificadaDetalle,
        TextosDeVerificacion.activarCuenta,
        onActivar,
      ),
      EstadoDeCuenta.otro => (
        IconosDeMarca.estadoInfo,
        TextosDeVerificacion.requeridaTitulo,
        TextosDeVerificacion.requeridaNoDisponible,
        null,
        null,
      ),
    };
    final t = Tokens.of(context);
    final columna = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Icon(icono, size: Espacio.s7, color: t.brand),
        const SizedBox(height: Espacio.s4),
        if (operacion case final operacion?)
          Text(
            operacion,
            style: Tipo.cuerpoFuerte.copyWith(color: t.brandTexto),
          ),
        Semantics(
          header: true,
          child: Text(titulo, style: Tipo.titulo2.copyWith(color: t.text)),
        ),
        const SizedBox(height: Espacio.s2),
        Text(detalle, style: Tipo.cuerpo.copyWith(color: t.text2)),
        if (faltan.isNotEmpty) ...[
          const SizedBox(height: Espacio.s5),
          LoQueFalta(pasos: faltan),
        ],
        const Spacer(),
        // En revisión, lo útil es preguntar si ya la aprobaron, ahí mismo: si la
        // aprobaron, la cuenta se activa y se sigue con la operación (2026-10-19).
        if (cuenta == EstadoDeCuenta.enRevision && !incompleta) ...[
          BotonConsultarEstado(expandido: true, alActivar: onContinuar),
          const SizedBox(height: Espacio.s2),
        ] else if (accion != null && alTocar != null) ...[
          Boton(
            key: const ValueKey('identidad-requerida-accion'),
            texto: accion,
            variante: BotonVariante.primario,
            expandido: true,
            onPressed: alTocar,
          ),
          const SizedBox(height: Espacio.s2),
        ],
        Boton(
          texto: cuenta == EstadoDeCuenta.sinVerificar
              ? TextosDeVerificacion.requeridaAhoraNo
              : TextosDeVerificacion.volver,
          variante: BotonVariante.fantasma,
          expandido: true,
          onPressed: onCerrar,
        ),
      ],
    );

    // Con letra grande el contenido no entra en el alto: se desplaza (y la cabecera
    // grande se compacta), y con letra normal el botón sigue abajo gracias al Spacer.
    return LayoutBuilder(
      builder: (context, caja) => SingleChildScrollView(
        child: ConstrainedBox(
          constraints: BoxConstraints(minHeight: caja.maxHeight),
          child: IntrinsicHeight(child: columna),
        ),
      ),
    );
  }
}
