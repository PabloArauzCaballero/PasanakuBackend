package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU211FijarTopeDeCompra.Tope;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-211 · el tope de la segunda aprobacion se cambia entre dos personas (R-CTB-56). */
class CU211TopeDeCompraTest extends EscenarioDeCompraGrande {

    private static final Optional<UUID> NADA = Optional.empty();

    @Test
    @DisplayName(
            "Dado un tope propuesto por Ana · Cuando lo confirma Ana · Entonces el sistema devuelve MISMA_PERSONA; con"
                    + " otra persona rige, y no cambia lo que ya estaba en curso")
    void cambiarElTope() {
        UUID enCurso = cargada("6000.00");
        primera(enCurso);
        var ana = contextoDe(fixtura.usuario());
        var hoy = Reloj.delSistema().hoy();

        UUID nuevo = transaccion.execute(t -> topes.proponer(new BigDecimal("8000.00"), hoy, "Mas agil", NADA, ana));
        assertThat(vigente()).contains(new BigDecimal("5000.00"));
        rechazaCon(
                "AP-CU211-02",
                () -> transaccion.execute(
                        t -> topes.proponer(new BigDecimal("9000.00"), hoy, "Otro", NADA, direccion)));
        rechazaCon("AP-CU211-03", () -> transaccion.executeWithoutResult(t -> topes.resolver(nuevo, true, ana)));
        transaccion.executeWithoutResult(t -> topes.resolver(nuevo, true, direccion));
        rechazaCon("AP-CU211-04", () -> transaccion.executeWithoutResult(t -> topes.resolver(nuevo, false, direccion)));
        assertThat(vigente()).contains(new BigDecimal("8000.00"));

        assertThat(enLista(enCurso).esperaSegunda())
                .as("la que ya estaba en curso")
                .isTrue();
        // La de antes se anula para que la nueva no cuente como compra partida (R-CTB-55).
        anular(bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo.FACTURA, enCurso);
        assertThat(primera(cargada("6000.00"))).isFalse();
        assertThat(primera(cargada("8000.00"))).isTrue();

        UUID futuro = transaccion.execute(
                t -> topes.proponer(new BigDecimal("100.00"), hoy.plusDays(30), "A futuro", NADA, ana));
        transaccion.executeWithoutResult(t -> topes.resolver(futuro, true, direccion));
        assertThat(vigente()).as("todavia no empezo").contains(new BigDecimal("8000.00"));
        assertThat(transaccion.execute(t -> topes.consultar(ana)).ultimos())
                .extracting(Tope::estado)
                .containsExactly("PROGRAMADO", "CONFIRMADO", "PROVISORIO");
    }

    @Test
    @DisplayName(
            "Dado un tope programado para dentro de diez días · Cuando se confirma otro · Entonces el programado queda"
                    + " cancelado, en el historial, y no vuelve en su día")
    void laUltimaDecisionManda() {
        var ana = contextoDe(fixtura.usuario());
        var hoy = Reloj.delSistema().hoy();
        UUID programado = confirmado("9000.00", hoy.plusDays(10), NADA, ana);

        rechazaCon(
                "AP-CU211-05",
                () -> transaccion.execute(t -> topes.proponer(new BigDecimal("1000.00"), hoy, "Sin mirar", NADA, ana)));
        rechazaCon(
                "AP-CU211-05",
                () -> transaccion.execute(t -> topes.proponer(
                        new BigDecimal("1000.00"), hoy, "Otro id", Optional.of(UUID.randomUUID()), ana)));
        UUID ultimo = transaccion.execute(
                t -> topes.proponer(new BigDecimal("1000.00"), hoy, "Baja", Optional.of(programado), ana));
        assertThat(estadoDe(programado)).as("proponer no cancela").isEqualTo("PROGRAMADO");
        transaccion.executeWithoutResult(t -> topes.resolver(ultimo, true, direccion));

        assertThat(estadoDe(programado)).isEqualTo("CANCELADO");
        assertThat(vigente()).contains(new BigDecimal("1000.00"));
        assertThat(dslFixtura
                        .fetchOne("SELECT erp.fn_ctb_tope_vigente('BOB', ?::date)", hoy.plusDays(10))
                        .get(0, BigDecimal.class))
                .as("en su dia no vuelve")
                .isEqualByComparingTo("1000.00");
        UUID siguiente = transaccion.execute(t -> topes.proponer(new BigDecimal("2000.00"), hoy, "Sigue", NADA, ana));
        assertThat(siguiente).as("ya no hay nada que cancelar").isNotNull();
    }

    @Test
    @DisplayName("rechaza por R-CTB-56 confirmar si lo programado empezo a regir desde que se propuso: AP-CU211-05")
    void cambioEntreMedio() {
        var ana = contextoDe(fixtura.usuario());
        var hoy = Reloj.delSistema().hoy();
        UUID programado = confirmado("9000.00", hoy.plusDays(1), NADA, ana);
        UUID otro = transaccion.execute(
                t -> topes.proponer(new BigDecimal("1000.00"), hoy, "Baja", Optional.of(programado), ana));
        // Paso la medianoche: el programado ya rige.
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            dslFixtura.execute("UPDATE erp.tope_de_compra SET vigente_desde = ?::date WHERE id = ?", hoy, programado);
        });

        rechazaCon("AP-CU211-05", () -> transaccion.executeWithoutResult(t -> topes.resolver(otro, true, direccion)));
        assertThat(vigente()).contains(new BigDecimal("9000.00"));
        transaccion.executeWithoutResult(t -> topes.resolver(otro, false, direccion));
        assertThat(estadoDe(programado)).isEqualTo("CONFIRMADO");
    }

    private UUID confirmado(
            String monto,
            java.time.LocalDate desde,
            Optional<UUID> cancela,
            bo.aportaya.plataforma.dominio.ContextoSesion quien) {
        UUID id = transaccion.execute(t -> topes.proponer(new BigDecimal(monto), desde, "Prueba", cancela, quien));
        transaccion.executeWithoutResult(t -> topes.resolver(id, true, direccion));
        return id;
    }

    private String estadoDe(UUID tope) {
        return transaccion.execute(t -> topes.consultar(direccion)).ultimos().stream()
                .filter(t -> t.id().equals(tope))
                .findFirst()
                .orElseThrow()
                .estado();
    }

    private Optional<BigDecimal> vigente() {
        return transaccion.execute(t -> topes.consultar(direccion)).vigente();
    }

    @Test
    @DisplayName(
            "Dado un tope en cero o desde ayer · Cuando se propone · Entonces el sistema devuelve TOPE_NO_ADMITIDO")
    void noAdmitidos() {
        var hoy = Reloj.delSistema().hoy();
        rechazaCon(
                "AP-CU211-01",
                () -> transaccion.execute(t -> topes.proponer(BigDecimal.ZERO, hoy, "Cero", NADA, direccion)));
        rechazaCon(
                "AP-CU211-01",
                () -> transaccion.execute(t -> topes.proponer(BigDecimal.TEN, hoy, "  ", NADA, direccion)));
        rechazaCon(
                "AP-CU211-01",
                () -> transaccion.execute(
                        t -> topes.proponer(BigDecimal.TEN, hoy.minusDays(1), "Ayer", NADA, direccion)));
    }

    @Test
    @DisplayName(
            "Dado que no hay ningún tope · Cuando se aprueba una compra de cualquier importe · Entonces alcanza con"
                    + " una aprobación")
    void sinTope() {
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            dslFixtura.execute("DELETE FROM erp.tope_de_compra");
        });
        assertThat(vigente()).isEmpty();
        assertThat(primera(cargada("900000.00"))).isFalse();
    }

    @Test
    @DisplayName("rechaza por R-CTB-56 un tope provisorio escrito por el servicio: solo se siembra")
    void provisorioDelServicio() {
        assertThatThrownBy(
                        () -> transaccion.execute(
                                t -> new Datos(dsl)
                                        .conContexto(
                                                direccion,
                                                d -> d.execute(
                                                        """
                        INSERT INTO erp.tope_de_compra
                            (monto, moneda, vigente_desde, provisorio, motivo, propuesto_en)
                        VALUES (1, 'BOB', CURRENT_DATE, TRUE, 'x', now())
                        """))))
                .satisfies(e -> assertThat(raizDe(e)).contains("R-CTB-56"));
    }
}
