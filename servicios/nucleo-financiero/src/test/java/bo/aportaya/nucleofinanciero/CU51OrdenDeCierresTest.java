package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.nucleofinanciero.aplicacion.CU51EjecutarCierreDiario.SalidaCierre;
import bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.sql.Connection;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-51 · los dias se cierran de a uno y en orden: los sellos se encadenan (AP-CU51-09). */
class CU51OrdenDeCierresTest extends BaseDeCierreDelLibro {

    @Test
    @DisplayName("rechaza con AP-CU51-09 saltear un dia o volver atras, y dice cual sigue")
    void enOrden() {
        cerrar("2023-02-10");

        for (String fuera : new String[] {"2023-02-12", "2023-02-09"}) {
            var error = catchThrowableOfType(ErrorDeNegocio.class, () -> cerrar(fuera));
            assertThat(error.codigo().valor()).isEqualTo("AP-CU51-09");
            assertThat(error.detalle()).containsEntry("siguiente", "2023-02-11");
        }
        assertThat(dueno.fetchCount(DSL.table("nucleo_financiero.cierre_diario")))
                .isEqualTo(1);
        assertThat(cerrar("2023-02-11").yaExistia()).isFalse();
    }

    @Test
    @DisplayName("concurrencia: dos cierres del mismo dia a la vez dejan uno, y los dos reciben el mismo")
    void dosALaVez() {
        var salidas =
                Stream.generate(() -> CompletableFuture.supplyAsync(() -> cerrar("2023-02-15")))
                        .limit(2)
                        .toList()
                        .stream()
                        .map(CompletableFuture::join)
                        .toList();

        assertThat(salidas)
                .extracting(SalidaCierre::cierreId)
                .containsOnly(salidas.get(0).cierreId());
        assertThat(salidas).extracting(SalidaCierre::yaExistia).containsExactlyInAnyOrder(true, false);
        assertThat(dueno.fetchCount(DSL.table("nucleo_financiero.cierre_diario")))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia: un pago que se esta guardando mientras se cierra no frena el cierre ni entra en ese dia")
    void unPagoMientrasSeCierra() throws Exception {
        var p = personaDesde("2023-02-01T08:00:00");
        entra(p.cuenta(), "20.00", enLaPaz("2023-02-20T10:00:00"));

        try (Connection abierta =
                bo.aportaya.plataforma.pruebas.ComoElServicio.dueno().getConnection()) {
            abierta.setAutoCommit(false);
            DSL.using(abierta, SQLDialect.POSTGRES)
                    .execute(
                            "UPDATE nucleo_financiero.cuenta_billetera SET version = version + 1 WHERE id = ?",
                            p.cuenta());
            cerrar("2023-02-20");
            abierta.rollback();
        }
        entra(p.cuenta(), "5.00", enLaPaz("2023-02-21T00:00:01"));
        assertThat(sellado(p.cuenta(), "2023-02-20")).containsExactly("20.00|0.00|1");
    }

    @Test
    @DisplayName(
            "rechaza cerrar con un asiento sin confirmar de las 21:00 de La Paz, que en hora universal es del dia siguiente")
    void borradorDeLaNoche() {
        // En una sola transaccion que se deshace: un asiento no se puede borrar despues.
        var error = catchThrowableOfType(
                ErrorDeNegocio.class,
                () -> propia.execute(t -> {
                    datos.conContexto(
                            contabilidad,
                            dsl -> dsl.execute(
                                    """
                            INSERT INTO nucleo_financiero.asiento_contable
                                (id, fecha, glosa, origen_tipo, origen_id, estado)
                            VALUES (?, CAST(? AS timestamptz), 'sin confirmar', 'AJUSTE', gen_random_uuid(), 'BORRADOR')
                            """,
                                    UUID.randomUUID(),
                                    enLaPaz("2023-02-25T21:00:00")));
                    return cerrar("2023-02-25");
                }));
        assertThat(error.codigo().valor()).isEqualTo("AP-CU51-03");
    }

    @Test
    @DisplayName("limite: un dia se puede cerrar desde las 00:05 del siguiente, y un segundo antes no")
    void margenDespuesDeMedianoche() {
        LocalDate dia = LocalDate.parse("2023-02-28");
        assertThat(codigoALas("2023-03-01T04:04:59Z", dia)).isEqualTo("AP-CU51-06");
        // Paso la hora: ahora depende de aportes, que en esta prueba no contesta.
        assertThat(codigoALas("2023-03-01T04:05:00Z", dia)).isEqualTo("AP-CU51-08");
    }

    private String codigoALas(String momento, LocalDate dia) {
        Reloj reloj = () -> Instant.parse(momento);
        var desdeContabilidad = new CierreDiarioDesdeContabilidad(fecha -> Optional.empty(), cierre, reloj);
        return catchThrowableOfType(ErrorDeNegocio.class, () -> desdeContabilidad.cerrar(dia, contabilidad))
                .codigo()
                .valor();
    }
}
