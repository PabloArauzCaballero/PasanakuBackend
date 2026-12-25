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

    @Test
    @DisplayName(
            "Dado un tope propuesto por Ana · Cuando lo confirma Ana · Entonces el sistema devuelve MISMA_PERSONA; con"
                    + " otra persona rige, y no cambia lo que ya estaba en curso")
    void cambiarElTope() {
        UUID enCurso = cargada("6000.00");
        primera(enCurso);
        var ana = contextoDe(fixtura.usuario());
        var hoy = Reloj.delSistema().hoy();

        UUID nuevo = transaccion.execute(t -> topes.proponer(new BigDecimal("8000.00"), hoy, "Mas agil", ana));
        assertThat(vigente()).contains(new BigDecimal("5000.00"));
        rechazaCon(
                "AP-CU211-02",
                () -> transaccion.execute(t -> topes.proponer(new BigDecimal("9000.00"), hoy, "Otro", direccion)));
        rechazaCon("AP-CU211-03", () -> transaccion.executeWithoutResult(t -> topes.resolver(nuevo, true, ana)));
        transaccion.executeWithoutResult(t -> topes.resolver(nuevo, true, direccion));
        rechazaCon("AP-CU211-04", () -> transaccion.executeWithoutResult(t -> topes.resolver(nuevo, false, direccion)));
        assertThat(vigente()).contains(new BigDecimal("8000.00"));

        assertThat(enLista(enCurso).esperaSegunda())
                .as("la que ya estaba en curso")
                .isTrue();
        assertThat(primera(cargada("6000.00"))).isFalse();
        assertThat(primera(cargada("8000.00"))).isTrue();

        UUID futuro =
                transaccion.execute(t -> topes.proponer(new BigDecimal("100.00"), hoy.plusDays(30), "A futuro", ana));
        transaccion.executeWithoutResult(t -> topes.resolver(futuro, true, direccion));
        assertThat(vigente()).as("todavia no empezo").contains(new BigDecimal("8000.00"));
        assertThat(transaccion.execute(t -> topes.consultar(ana)).ultimos())
                .extracting(Tope::estado)
                .containsExactly("CONFIRMADO", "CONFIRMADO", "PROVISORIO");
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
                "AP-CU211-01", () -> transaccion.execute(t -> topes.proponer(BigDecimal.ZERO, hoy, "Cero", direccion)));
        rechazaCon("AP-CU211-01", () -> transaccion.execute(t -> topes.proponer(BigDecimal.TEN, hoy, "  ", direccion)));
        rechazaCon(
                "AP-CU211-01",
                () -> transaccion.execute(t -> topes.proponer(BigDecimal.TEN, hoy.minusDays(1), "Ayer", direccion)));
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
