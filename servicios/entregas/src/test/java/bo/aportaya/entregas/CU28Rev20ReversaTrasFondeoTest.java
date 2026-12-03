package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo.Recaudo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REV-20 · R20-01, INVERTIDO por EJEC-20b: una reversa en aportes DESPUES del fondeo deja el periodo con faltante, y
 * CU-28 tiene que volver a preguntarle el recaudo al dueño (regla 98.4.2) y NO emitir la orden. Antes de la correccion
 * esta prueba afirmaba lo contrario (la orden nacia por el pozo entero sin consultar a aportes).
 * Doble de aportes declarado (regla 65): {@link DoblesDelPozo.Aportes}.
 */
class CU28Rev20ReversaTrasFondeoTest extends EscenarioDeDesembolso {

    @Test
    @DisplayName(
            "Rechaza emitir tras una reversa posterior al fondeo: aportes informa faltante 500, CU-28 relee al dueño y no nace la orden (R20-01, AP-CU28-23)")
    void noDesembolsaUnPeriodoQueYaNoEstaRecaudado() {
        Caso c = caso(true, true);
        Recaudo antes = aportesDoble.consultar(UUID.randomUUID()).orElseThrow();

        // La reversa en aportes: el dueño ahora dice que faltan Bs 500.
        aportesDoble.responde(new Recaudo(
                antes.periodoId(),
                antes.grupoId(),
                OffsetDateTime.now(),
                Dinero.de("6000.00", Moneda.BOB),
                Dinero.de("5500.00", Moneda.BOB),
                Dinero.de("0.00", Moneda.BOB)));
        int consultas = aportesDoble.consultas.get();

        assertThatThrownBy(
                        () -> transaccion.execute(t -> desembolsoCU.emitir(orden(c, "rev20-tras-reversa"), tesoreria)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("500.00")
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU28-23");

        assertThat(aportesDoble.consultas.get())
                .as("CU-28 le pregunta el recaudo a aportes justo antes de emitir")
                .isGreaterThan(consultas);
        Integer ordenes = dsl.fetchOne(
                        "SELECT count(*) FROM entregas.orden_desembolso WHERE entrega_id = ?", c.entregaId())
                .get(0, Integer.class);
        assertThat(ordenes)
                .as("ninguna orden de desembolso nace con el periodo sin recaudar")
                .isZero();
    }
}
