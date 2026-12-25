package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.CU56EjecutarPruebaDeContinuidad.EntradaPrueba;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-56 · la moneda de la perdida cuantificada (EJEC-7b, B-10, regla 91.1.2), contra la base real.
 *
 * <p>La entrada trae {@code moneda} OPCIONAL; viaja en el evento {@code cumplimiento.prueba_continuidad_registrada}
 * junto a {@code perdidaBruta}. Ausente, el evento no lleva la clave: no se supone BOB.
 */
class CU56MonedaTest extends BaseDeCumplimiento {

    private UUID planId;
    private UUID ejecutor;
    private ContextoSesion ctx;
    private LocalDate hoy;

    @BeforeEach
    void escenario() {
        hoy = LocalDate.now(ZoneOffset.UTC);
        planId = gobiernoFixtura.planDeContinuidad(
                "PROC-" + UUID.randomUUID().toString().substring(0, 8), 60, 15, 6, hoy.plusMonths(3));
        ejecutor = fixtura.usuario();
        ctx = ContextoSesion.de(
                ejecutor, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private UUID conmutacionConPerdida(String moneda) {
        UUID acta = gobiernoFixtura.actaMinima();
        return transaccion
                .execute(t -> continuidadCU.registrar(
                        new EntradaPrueba(
                                planId,
                                "CONMUTACION_REAL",
                                hoy,
                                ejecutor,
                                acta,
                                45,
                                10,
                                "https://evidencia.bo/3",
                                true,
                                "1250.00",
                                moneda),
                        ctx))
                .pruebaId();
    }

    private String delEvento(UUID pruebaId, String clave) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT payload->>? FROM cumplimiento.evento_dominio
                         WHERE tipo = 'cumplimiento.prueba_continuidad_registrada' AND agregado_id = ?
                        """,
                        clave,
                        pruebaId)
                .get(0, String.class);
    }

    private boolean eventoTieneClave(UUID pruebaId, String clave) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT jsonb_exists(payload, ?) FROM cumplimiento.evento_dominio
                         WHERE tipo = 'cumplimiento.prueba_continuidad_registrada' AND agregado_id = ?
                        """,
                        clave,
                        pruebaId)
                .get(0, Boolean.class);
    }

    @Test
    @DisplayName(
            "Dada una conmutación real con impacto en clientes y pérdida declarada en USD · Cuando se registra su resultado · Entonces el evento lleva la pérdida bruta junto a su moneda USD")
    void perdidaConMoneda() {
        UUID prueba = conmutacionConPerdida("USD");

        assertThat(delEvento(prueba, "perdidaBruta")).isEqualTo("1250.00");
        assertThat(delEvento(prueba, "moneda")).isEqualTo("USD");
    }

    @Test
    @DisplayName(
            "Dada una conmutación real con impacto en clientes y pérdida declarada sin moneda · Cuando se registra su resultado · Entonces el evento lleva la pérdida bruta sin moneda y no supone BOB")
    void perdidaSinMoneda() {
        UUID prueba = conmutacionConPerdida(null);

        assertThat(delEvento(prueba, "perdidaBruta")).isEqualTo("1250.00");
        assertThat(eventoTieneClave(prueba, "moneda")).isFalse();
    }
}
