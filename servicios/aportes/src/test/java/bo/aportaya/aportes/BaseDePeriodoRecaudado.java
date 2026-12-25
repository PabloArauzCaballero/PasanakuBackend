package bo.aportaya.aportes;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.SalidaCobro;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * EJEC-20 · un periodo con varias cuotas periodicas de 500 BOB, cobradas de verdad con {@code CU21CobrarAporte}, y la
 * lectura de los avisos {@code aportes.periodo_recaudado} que quedaron en el outbox. Datos sinteticos.
 */
abstract class BaseDePeriodoRecaudado extends BaseDeReversaDeAporte {

    protected static final String TIPO = "aportes.periodo_recaudado";

    protected record Periodo(UUID grupoId, UUID periodoId, List<UUID> obligaciones, ContextoSesion ctx) {}

    /** Un periodo ABIERTO con {@code cuotas} obligaciones APORTE_PERIODICO de 500 BOB, todas pendientes. */
    protected Periodo periodoCon(int cuotas) {
        UUID usuario = fixtura.usuario();
        var primera = fixtura.obligacion(usuario, "500.00", 10);
        UUID periodo = dslFixtura
                .fetchOne("SELECT periodo_id FROM aportes.obligacion_aporte WHERE id = ?", primera.id())
                .get(0, UUID.class);
        List<UUID> obligaciones = new ArrayList<>(List.of(primera.id()));
        for (int i = 1; i < cuotas; i++) {
            obligaciones.add(otraCuota(primera.grupoId(), periodo, (short) (i + 1)));
        }
        return new Periodo(primera.grupoId(), periodo, List.copyOf(obligaciones), contextoDe(usuario));
    }

    private UUID otraCuota(UUID grupo, UUID periodo, short numero) {
        UUID participante = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.participante
                    (id, grupo_id, usuario_id, estado, es_organizador, fecha_ingreso,
                     reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                VALUES (?, ?, ?, 'ACTIVO', false, now(), 50, 0, 0)
                """,
                participante,
                grupo,
                fixtura.usuario());
        UUID cupo = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.cupo (id, grupo_id, numero, participante_id, estado, fraccion, asignado_en)
                VALUES (?, ?, ?, ?, 'OCUPADO', 1.0, now())
                """,
                cupo,
                grupo,
                numero,
                participante);
        UUID obligacion = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO aportes.obligacion_aporte
                    (id, grupo_id, periodo_id, cupo_id, participante_id, tipo, monto_esperado,
                     moneda, monto_pagado, monto_recargo, monto_condonado, monto_cubierto_garantia,
                     estado, fecha_vencimiento, fecha_fin_gracia, dias_mora, version)
                VALUES (?, ?, ?, ?, ?, 'APORTE_PERIODICO', 500.00, 'BOB', 0, 0, 0, 0,
                        'PENDIENTE', current_date + 10, current_date + 10, 0, 0)
                """,
                obligacion,
                grupo,
                periodo,
                cupo,
                participante);
        return obligacion;
    }

    protected SalidaCobro pagarCon(UUID obligacion, ContextoSesion ctx, String monto, String clave) {
        return transaccion.execute(t -> cobroCU.acreditar(
                new EntradaCobro(
                        clave,
                        obligacion,
                        bob(monto),
                        bob("0.00"),
                        "BILLETERA_MOVIL",
                        "ref-" + clave,
                        Optional.empty(),
                        true),
                ctx));
    }

    protected int avisos(UUID periodo) {
        return contar(
                "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = ? AND agregado_id = ?", TIPO, periodo);
    }

    protected String payloadDelAviso(UUID periodo) {
        return dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM aportes.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        TIPO,
                        periodo)
                .get(0, String.class);
    }

    protected BigDecimal faltante(UUID periodo) {
        return (BigDecimal) dslFixtura
                .fetchOne(
                        """
                        SELECT sum(monto_esperado - least(monto_pagado, monto_esperado) - monto_cubierto_garantia)
                          FROM aportes.obligacion_aporte
                         WHERE periodo_id = ? AND tipo = 'APORTE_PERIODICO' AND estado <> 'ANULADO'
                        """,
                        periodo)
                .get(0);
    }
}
