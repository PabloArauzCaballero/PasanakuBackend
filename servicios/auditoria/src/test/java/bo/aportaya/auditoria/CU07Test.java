package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.dominio.RespuestaFija;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-07 · Ejercer derechos sobre datos personales.
 *
 * <p>La tension del caso de uso puesta a prueba: el derecho de borrar es real y la obligacion de conservar tambien. Lo que se
 * comprueba es que el reparto sea correcto, que lo decidan dos personas y que a la persona no se le diga de mas.
 */
class CU07Test extends BaseDeDerechos {

    private static final LocalDate HACE_MUCHO = LocalDate.now().minusYears(40);
    private static final LocalDate AYER = LocalDate.now().minusDays(1);

    @Test
    @DisplayName(
            "Dado un titular sin relación vigente y con retención vencida · Cuando pide borrar sus datos y dos personas lo"
                    + " aprueban · Entonces queda el plan de borrado total y el pedido sigue en proceso hasta que conste que se hizo")
    void criterio1() {
        fixtura.politicaDeRetencion("transaccion_billetera_c1", 12, 108, "Ley 393 art. 87");
        var s = pedir("CANCELACION");

        proponer(s.id(), HACE_MUCHO, una);
        assertThat(plan(s.id())).as("una sola firma no planifica nada").isEqualTo("[]");
        var confirmada = confirmar(s.id(), otra);

        assertThat(plan(s.id())).isEqualTo("[BORRADO_TOTAL PLANIFICADO]");
        assertThat(confirmada.estado()).isEqualTo("EN_PROCESO");
        assertThat(confirmada.respuesta()).as("no se le dice que ya se borro").isEmpty();
        assertThat(fixtura.hayEventoDeTipo("auditoria.anonimizacion_planificada"))
                .isTrue();
    }

    @Test
    @DisplayName(
            "Dado un titular cuya retencion_hasta es futura · Cuando se aprueba su pedido de borrar · Entonces sus datos se"
                    + " seudonimizan · Y datos_retenidos_por_ley enumera lo conservado")
    void criterio2() {
        fixtura.politicaDeRetencion("asiento_contable_c2", 12, 108, "Ley 393 art. 87");
        var s = pedir("CANCELACION");

        proponer(s.id(), AYER, una);
        var detalle = hacer(() -> atenderCU.abrir(s.id(), otra, "127.0.0.1"));
        confirmar(s.id(), otra);

        assertThat(plan(s.id())).contains("SEUDONIMIZACION");
        assertThat(detalle.retenidasPorLey()).anyMatch(d -> d.contains("asiento_contable_c2") && d.contains("Ley 393"));
    }

    @Test
    @DisplayName("Dado una solicitud de acceso · Cuando alguien la abre para atenderla · Entonces existe un"
            + " registro_acceso_datos con justificación")
    void criterio3() {
        var s = pedir("ACCESO");
        assertThat(s.estado()).isEqualTo("RECIBIDA");
        assertThat(s.limite()).isAfter(OffsetDateTime.now().plusDays(14));

        hacer(() -> atenderCU.abrir(s.id(), una, "127.0.0.1"));

        assertThat(dslFixtura
                        .fetchOne(
                                """
                                SELECT count(*)::int FROM comun.registro_acceso_datos
                                 WHERE usuario_consultor_id = ? AND usuario_afectado_id = ? AND length(justificacion) >= 10
                                """,
                                una.usuarioId(),
                                persona.usuarioId())
                        .get(0, Integer.class))
                .isEqualTo(1);
        assertThat(fixtura.hayEventoDeTipo("auditoria.derecho_solicitado")).isTrue();
    }

    @Test
    @DisplayName(
            "Dada una solicitud abierta · Cuando otra persona la contesta · Entonces quien pidió ve la respuesta, y nadie más")
    void respuesta() {
        var s = pedir("RECTIFICACION");
        responder(s.id(), RespuestaFija.CUMPLIDO, una);

        var mios = hacer(() -> derechosCU.mios(persona));
        assertThat(mios.pedidos()).singleElement().satisfies(p -> {
            assertThat(p.estado()).isEqualTo("ATENDIDA");
            assertThat(p.respuesta()).contains("Corregimos lo que pediste.");
        });
        var ajena = sesion(fixtura.usuario(), "PARTICIPANTE");
        assertThat(hacer(() -> derechosCU.mios(ajena)).pedidos()).isEmpty();
    }

    @Test
    @DisplayName("rechaza · un segundo pedido abierto del mismo derecho; repetir la clave devuelve el mismo")
    void unoAbiertoPorDerecho() {
        UUID clave = UUID.randomUUID();
        var s = pedir(persona, "ACCESO", clave);
        assertThat(pedir(persona, "ACCESO", clave).id()).isEqualTo(s.id());
        assertThat(codigoDe(() -> pedir("ACCESO"))).isEqualTo("AP-CU07-04");
        assertThat(codigoDe(() -> pedir(sesion(fixtura.usuario(), "PARTICIPANTE"), "ACCESO", clave)))
                .isEqualTo("AP-CU07-04");
        assertThat(pedir("PORTABILIDAD").estado()).isEqualTo("RECIBIDA");
    }
}
