package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.ConsultarObligacionesPorVencer;
import bo.aportaya.aportes.dominio.ObligacionPorVencer;
import bo.aportaya.aportes.infraestructura.ObligacionesPorVencerRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** D-16 · que cuotas recordar, sobre PostgreSQL real y con el rol {@code svc_aportes}. Datos sinteticos. */
class ObligacionesPorVencerRepositorioTest extends BaseDeAportes {

    /** Vencimientos lejanos: solo las cuotas de esta prueba caen en el rango. */
    private static final int LEJOS = 900;

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private ConsultarObligacionesPorVencer.Pagina pagina(Optional<ObligacionPorVencer.Cursor> despues, int limite) {
        var fuente = ComoElServicio.conRol("svc_aportes");
        var delServicio = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        var consulta =
                new ConsultarObligacionesPorVencer(new Datos(delServicio), new ObligacionesPorVencerRepositorio());
        LocalDate hoy = LocalDate.now(ZoneId.of("America/La_Paz"));
        return new TransactionTemplate(new DataSourceTransactionManager(fuente))
                .execute(s -> consulta.entre(
                        hoy.plusDays(LEJOS), hoy.plusDays(LEJOS + 2), despues, limite, contextoDe(UUID.randomUUID())));
    }

    @Test
    @DisplayName("correcto y limite · las abiertas del rango, paginadas por vencimiento; la pagada y la de afuera no")
    void abiertasDelRango() {
        var primera = fixtura.obligacion(fixtura.usuario(), "500.00", LEJOS);
        var segunda = fixtura.obligacion(fixtura.usuario(), "300.00", LEJOS + 2);
        var pagada = fixtura.obligacion(fixtura.usuario(), "200.00", LEJOS + 1);
        fixtura.obligacion(fixtura.usuario(), "100.00", LEJOS + 3);
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET estado = 'PAGADO', monto_pagado = monto_esperado WHERE id = ?",
                pagada.id());

        var una = pagina(Optional.empty(), 1);
        var dos = pagina(una.siguiente(), 1);

        assertThat(una.obligaciones())
                .extracting(ObligacionPorVencer::obligacionId)
                .containsExactly(primera.id());
        assertThat(dos.obligaciones())
                .extracting(ObligacionPorVencer::obligacionId)
                .containsExactly(segunda.id());
        assertThat(dos.obligaciones().getFirst().saldo()).isEqualByComparingTo("300.00");
        assertThat(dos.siguiente()).isEmpty();
    }

    @Test
    @DisplayName("rechaza · quien ya mando a pagar, o cuya plata llego sin aplicarse, no entra a recordatorios")
    void sinPlataEnCamino() {
        var enProceso = fixtura.obligacion(fixtura.usuario(), "500.00", LEJOS);
        var sinAplicar = fixtura.obligacion(fixtura.usuario(), "400.00", LEJOS);
        var debe = fixtura.obligacion(fixtura.usuario(), "300.00", LEJOS);
        dslFixtura.execute(
                """
                INSERT INTO aportes.pago (id, obligacion_id, clave_idempotencia, monto, moneda,
                                          monto_comision_proveedor, monto_neto_acreditado, canal,
                                          referencia_proveedor, estado, fecha_hora_pago)
                VALUES (gen_random_uuid(), ?, 'rec-proceso', 500.00, 'BOB', 0, 500.00, 'BILLETERA_MOVIL',
                        'ref-sintetica', 'EN_PROCESO', now())
                """,
                enProceso.id());
        dslFixtura.transaction(tx -> {
            // Sin webhook ni proveedor reales: solo importa la fila pendiente.
            tx.dsl().execute("SET LOCAL session_replication_role = replica");
            tx.dsl()
                    .execute(
                            """
                            INSERT INTO aportes.pago_sin_aplicar
                                (id, webhook_id, proveedor_id, orden_cobro_id, obligacion_id, monto, moneda, motivo, estado)
                            VALUES (gen_random_uuid(), gen_random_uuid(), gen_random_uuid(), gen_random_uuid(), ?, 400.00, 'BOB',
                                    'PAGO_EN_PROCESO', 'PENDIENTE')
                            """,
                            sinAplicar.id());
        });

        assertThat(pagina(Optional.empty(), 10).obligaciones())
                .extracting(ObligacionPorVencer::obligacionId)
                .containsExactly(debe.id());
    }
}
