package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo.Recaudo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REV-20 · DEMOSTRACION de hallazgo (no es un criterio del producto): una reversa en aportes DESPUES del fondeo deja
 * el periodo con faltante, y aun asi CU-28 emite la orden de desembolso sin volver a preguntar el recaudo al dueño
 * (regla 98.4.2). La prueba afirma el comportamiento OBSERVADO hoy; con la correccion debe invertirse.
 * Doble de aportes declarado (regla 65): {@link DoblesDelPozo.Aportes}.
 */
class CU28Rev20ReversaTrasFondeoTest extends EscenarioDeDesembolso {

    @Test
    @DisplayName("R20 hallazgo: tras fondeo y autorizacion, aportes informa faltante 500 (reversa) y CU-28 igual emite la orden sin consultar a aportes")
    void desembolsaUnPeriodoQueYaNoEstaRecaudado() {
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

        SalidaOrden orden = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "rev20-tras-reversa"), c.ctx()));

        assertThat(orden.esNueva()).as("la orden de desembolso nace pese al faltante").isTrue();
        assertThat(aportesDoble.consultas.get()).as("CU-28 no le pregunta el recaudo a aportes").isEqualTo(consultas);
        String monto = dsl.fetchOne("SELECT monto::text FROM entregas.orden_desembolso WHERE id = ?", orden.ordenId())
                .get(0, String.class);
        assertThat(monto).as("la orden sale por el pozo entero del fondeo viejo").isEqualTo("6000.00");
    }
}
