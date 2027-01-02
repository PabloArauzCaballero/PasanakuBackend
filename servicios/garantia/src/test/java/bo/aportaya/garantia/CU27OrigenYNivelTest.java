package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-27 · lo que puede una persona segun todas sus restricciones y de que expediente nacieron. Datos sinteticos. */
class CU27OrigenYNivelTest extends BaseDePagoDeRestringido {

    private static final String NO_ES_DE_COBRANZA = "USO_INDEBIDO_DE_LA_PLATAFORMA";

    private boolean puedeCrearGrupo(Puesta p) {
        return Boolean.TRUE.equals(
                transaccion.execute(t -> restriccionCU.puede(p.usuario(), "CREAR_GRUPO", p.gestor())));
    }

    private void pagarLasDos(UUID usuario) {
        var cuotas = cuotas(usuario);
        pagar(vuelta(cuotas.get(0), UUID.randomUUID(), "800.00"));
        pagar(vuelta(cuotas.get(1), UUID.randomUUID(), "250.00"));
    }

    @Test
    @DisplayName(
            "Dado un restringido con dos restricciones vigentes · Cuando se pregunta qué puede hacer · Entonces se le niega sin fallar y al pagar todo vuelve a poder")
    void puedeConDosFilas() {
        Puesta p = restringido();
        otraFila(p, true);
        assertThat(puedeCrearGrupo(p)).isFalse();

        pagarTodo(p.usuario());

        assertThat(puedeCrearGrupo(p)).isTrue();
    }

    @Test
    @DisplayName(
            "Dado dos restricciones de distinto nivel · Cuando la más severa es la más antigua o la más nueva · Entonces se informa siempre la más severa")
    void nivelSinImportarElOrden() {
        for (String corrimiento : new String[] {"-1 minute", "1 minute"}) {
            Puesta p = restringido();
            UUID severa = otraFila(p, true);
            dslFixtura.execute(
                    "UPDATE garantia.lista_restriccion_interna SET incluido_en = incluido_en + ?::interval WHERE id = ?",
                    corrimiento,
                    severa);

            assertThat(loQueVe(p.usuario()).nivel()).as(corrimiento).isEqualTo("VETADO");
        }
    }

    @Test
    @DisplayName(
            "Dado una restricción de un expediente que no es de cobranza · Cuando la persona paga toda su deuda · Entonces sigue restringida y pagar no se promete como salida")
    void deOtroExpediente() {
        Deudor d = deudor(true);
        UUID otro = segundaDeuda(new Puesta(d.usuario(), null, d.gestor()), NO_ES_DE_COBRANZA);
        UUID restriccion = restringir(otro, d.gestor());
        assertThat(loQueVe(d.usuario()).pagarLaLevanta()).isFalse();

        pagarLasDos(d.usuario());

        assertThat(sinLevantar(restriccion)).isEqualTo(1);
        assertThat(levantamientos(restriccion)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un expediente que no es de cobranza con la deuda ya pagada · Cuando se restringe · Entonces la restricción se aplica")
    void otroExpedienteYaPagado() {
        Deudor d = deudor(true);
        UUID otro = segundaDeuda(new Puesta(d.usuario(), null, d.gestor()), NO_ES_DE_COBRANZA);
        pagarLasDos(d.usuario());

        restringir(otro, d.gestor());

        assertThat(vigentesDe(d.usuario())).isEqualTo(1);
    }
}
