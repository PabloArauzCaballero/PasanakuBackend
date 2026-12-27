package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador.Entrada;
import bo.aportaya.entregas.infraestructura.PedidoDeRevision;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-18 · quien revisa ve por que se rechazo y que corrigio el titular. Base real, rol {@code svc_entregas}. */
class CU18QueCambioDesdeElRechazoTest extends BaseDeCorreccion {

    @Test
    @DisplayName(
            "Dada una cuenta rechazada que su titular corrigió · Cuando otro operador la mira · Entonces ve el motivo del"
                    + " rechazo y los datos que se habían rechazado · Y ningún número completo")
    void veQueCambio() {
        var conNumero = con("Banco 4055566677", "AHORRO", "BOB");
        UUID titular = fixtura.usuario();
        UUID id = comoServicio(() -> cuentaCU.registrar(conNumero, contextoDe(titular)))
                .cuentaId();
        var c = new Cuenta(id, titular);
        var op = operador();
        assertThat(ver(id, op).rechazo()).isEmpty();
        var rechazo = new Entrada(
                "RECHAZADA", "El extracto de la cuenta 4055566677 es de otro banco", evidencia(op, id), huella(id));
        comoServicio(() -> verificacionCU.decidir(id, rechazo, "r-" + id, op));
        registrar(c, CORREGIDA, confirmar(c, CORREGIDA));

        var vista = ver(id, operador());

        assertThat(vista.cuenta().entidad()).isEqualTo("Otro banco");
        assertThat(vista.rechazo()).hasValueSatisfying(r -> {
            assertThat(r.motivo()).startsWith("El extracto de la cuenta").endsWith("es de otro banco");
            assertThat(r.entidad()).startsWith("Banco ");
            assertThat(r.tipo()).isEqualTo("AHORRO");
            assertThat(r.moneda()).isEqualTo("BOB");
            assertThat(r.toString()).doesNotContain("4055566677").doesNotContain("Sintetico");
        });
        assertThat(contar(
                        """
                        SELECT count(*) FROM entregas.verificacion_cuenta_destino WHERE cuenta_destino_id = ?
                        AND entidad_decidida LIKE '%4055566677%'""",
                        id))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza · solo una RECHAZADA se vuelve a pedir: la escritura no toca una PENDIENTE, EN_REVISION ni VERIFICADA")
    void laEscrituraSoloTocaUnaRechazada() {
        Cuenta c = pendiente();
        UUID id = c.cuentaId();
        nadaQuePedir(c);
        var op = operador();
        decidir(id, "RECHAZADA", evidencia(op, id), "r-" + id, op);
        reRegistrar(c);
        nadaQuePedir(c);
        var otro = operador();
        decidir(id, "VERIFICADA", evidencia(otro, id), "v-" + id, otro);
        nadaQuePedir(c);
    }

    private void nadaQuePedir(Cuenta c) {
        String antes = datos(c.cuentaId());
        var quedo = comoServicio(() -> new bo.aportaya.plataforma.datos.Datos(dsl)
                .conContexto(
                        contextoDe(c.titularId()),
                        d -> PedidoDeRevision.aplicar(
                                d,
                                c.cuentaId(),
                                new PedidoDeRevision.Datos("Otro banco", "CORRIENTE", "USD"),
                                java.time.OffsetDateTime.now())));
        assertThat(quedo).isEmpty();
        assertThat(datos(c.cuentaId())).isEqualTo(antes);
    }
}
