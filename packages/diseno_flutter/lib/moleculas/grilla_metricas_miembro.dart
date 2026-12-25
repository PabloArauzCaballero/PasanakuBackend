import 'package:flutter/material.dart';

import '../atomos/iconos_de_marca.dart';

import '../tokens/tokens.dart';

part 'grilla_metricas_miembro_partes.dart';

/// Grilla ultra estética de tarjetas métricas (KPIs) de participación y
/// comportamiento financiero de un miembro en la mesa de juego:
/// - Grupos activos actuales
/// - Grupos históricos participados
/// - Total dinero depositado / puesto en juego
/// - Ciclos completos completados
/// - Turnos jugados / cobrados
/// - Días de retraso histórico
/// - Impagos registrados
class GrillaMetricasMiembro extends StatelessWidget {
  const GrillaMetricasMiembro({
    super.key,
    this.gruposActivos = 2,
    this.gruposHistoricos = 5,
    this.dineroDepositado = 'Bs 24.800',
    this.ciclosCompletos = 5,
    this.turnosJugados = 14,
    this.diasRetraso = 0,
    this.impagos = 0,
  });

  final int gruposActivos;
  final int gruposHistoricos;
  final String dineroDepositado;
  final int ciclosCompletos;
  final int turnosJugados;
  final int diasRetraso;
  final int impagos;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);

    final metricas = [
      _DatoMetrica(
        titulo: 'Grupos Activos',
        valor: '$gruposActivos',
        icono: IconosDeMarca.grupos,
        colorAcento: Paleta.ok,
        subtitulo: 'En juego ahora',
      ),
      _DatoMetrica(
        titulo: 'Grupos Pasados',
        valor: '$gruposHistoricos',
        icono: IconosDeMarca.historial,
        colorAcento: Paleta.info,
        subtitulo: 'Completados',
      ),
      _DatoMetrica(
        titulo: 'Dinero Depositado',
        valor: dineroDepositado,
        icono: IconosDeMarca.billetera,
        colorAcento: Paleta.warn,
        subtitulo: 'Total en la mesa',
        anchoCompleto: true,
      ),
      _DatoMetrica(
        titulo: 'Ciclos Completos',
        valor: '$ciclosCompletos',
        icono: IconosDeMarca.ciclo,
        colorAcento: Paleta.ok,
        subtitulo: 'De inicio a fin',
      ),
      _DatoMetrica(
        titulo: 'Turnos Jugados',
        valor: '$turnosJugados',
        icono: IconosDeMarca.turnos,
        colorAcento: Paleta.pii,
        subtitulo: 'Cobrados y al día',
      ),
      _DatoMetrica(
        titulo: 'Días de Retraso',
        valor: diasRetraso == 0 ? '0 días' : '$diasRetraso d',
        icono: IconosDeMarca.reloj,
        colorAcento: diasRetraso == 0 ? Paleta.ok : Paleta.err,
        subtitulo: diasRetraso == 0 ? 'Puntualidad 100%' : 'Atraso promedio',
      ),
      _DatoMetrica(
        titulo: 'Impagos',
        valor: impagos == 0 ? '0' : '$impagos',
        icono: IconosDeMarca.verificada,
        colorAcento: impagos == 0 ? Paleta.ok : Paleta.err,
        subtitulo: impagos == 0 ? 'Récord limpio' : 'Incumplimientos',
      ),
    ];

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          'HISTORIAL Y MÉTRICAS DE JUEGO',
          style: Tipo.etiqueta.copyWith(
            color: t.text2,
            fontWeight: FontWeight.w700,
            letterSpacing: 1.1,
          ),
        ),
        const SizedBox(height: Espacio.s3),
        LayoutBuilder(
          builder: (context, constraints) {
            final anchoTarjeta = (constraints.maxWidth - Espacio.s3) / 2;
            return Wrap(
              spacing: Espacio.s3,
              runSpacing: Espacio.s3,
              children: metricas.map((m) {
                return SizedBox(
                  width: m.anchoCompleto ? constraints.maxWidth : anchoTarjeta,
                  child: _TarjetaMetricaIndividual(metrica: m),
                );
              }).toList(),
            );
          },
        ),
      ],
    );
  }
}
