package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.ListarRestriccionesDeCobranza;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-27 · lo que Cobranza ve y puede levantar desde su pantalla. */
class CU27CobranzaTest extends BaseDeCobranza {

    @Test
    @DisplayName(
            "Dada una restricción vigente por una deuda · Cuando Cobranza la levanta con un motivo · Entonces queda levantada a su nombre y deja de listarse")
    void listarYLevantar() {
        Puesta p = restringido();

        assertThat(listar(p.gestor()).items())
                .extracting(ListarRestriccionesDeCobranza.Restringido::restriccionId)
                .contains(p.restriccionId());
        assertThat(levantar(p.restriccionId(), p.gestor())).isTrue();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.lista_restriccion_interna
                         WHERE id = ? AND retirado_por = ? AND motivo_retiro = 'Pago verificado'
                        """,
                        p.restriccionId(),
                        p.gestor().usuarioId()))
                .isEqualTo(1);
        assertThat(listar(p.gestor()).items())
                .extracting(ListarRestriccionesDeCobranza.Restringido::restriccionId)
                .doesNotContain(p.restriccionId());
    }

    @Test
    @DisplayName(
            "Dada una restricción fuera del alcance de cobranza · Cuando Cobranza pide levantarla · Entonces no se lista y responde igual que una inexistente")
    void fueraDelAlcance() {
        Puesta p = restringido();
        dslFixtura.execute(
                "UPDATE garantia.lista_restriccion_interna SET registro_origen_id = NULL WHERE id = ?",
                p.restriccionId());

        assertThat(listar(p.gestor()).items())
                .extracting(ListarRestriccionesDeCobranza.Restringido::restriccionId)
                .doesNotContain(p.restriccionId());
        assertThat(levantar(p.restriccionId(), p.gestor()))
                .isEqualTo(levantar(UUID.randomUUID(), p.gestor()))
                .isFalse();
        assertThat(sinLevantar(p.restriccionId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una restricción propia · Cuando la persona con permiso de cobranza la consulta o pide levantarla · Entonces no la ve ni la levanta")
    void laPropiaNo() {
        Puesta p = restringido();
        ContextoSesion suyo = contextoDe(p.usuario());

        assertThat(listar(suyo).items())
                .extracting(ListarRestriccionesDeCobranza.Restringido::restriccionId)
                .doesNotContain(p.restriccionId());
        assertThat(levantar(p.restriccionId(), suyo)).isFalse();
        assertThat(sinLevantar(p.restriccionId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una restricción ya vencida · Cuando Cobranza pide levantarla · Entonces no la levanta ni avisa un levantamiento")
    void vencidaNo() {
        Puesta p = restringido();
        dslFixtura.execute(
                """
                UPDATE garantia.lista_restriccion_interna
                   SET incluido_en = now() - interval '30 days', vigente_hasta = now() - interval '1 day'
                 WHERE id = ?
                """,
                p.restriccionId());

        assertThat(levantar(p.restriccionId(), p.gestor())).isFalse();
        assertThat(sinLevantar(p.restriccionId())).isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.evento_dominio
                         WHERE tipo = 'garantia.restriccion_levantada' AND agregado_id = ?
                        """,
                        p.restriccionId()))
                .isZero();
    }
}
