package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.aportes.aplicacion.CU173ResolverPagoSinAplicar.Accion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-173 · Tesoreria resuelve un pago sin aplicar: dos personas, una sola vez, contra PostgreSQL real. */
class CU173ResolucionEntreDosPersonasTest extends BaseDePagosSinAplicar {

    private static final String MOTIVO = "Lo confirme con el extracto del banco de hoy";

    private ContextoSesion tesoreria() {
        return ContextoSesion.de(
                fixtura.usuario(), "TESORERIA", new Traza(UUID.randomUUID().toString()));
    }

    private UUID unico() {
        return dslFixtura.fetchOne("SELECT id FROM aportes.pago_sin_aplicar").get(0, UUID.class);
    }

    private UUID proponer(UUID pago, Accion accion, ContextoSesion quien) {
        return proponer(pago, accion, UUID.randomUUID(), quien);
    }

    private UUID proponer(UUID pago, Accion accion, UUID clave, ContextoSesion quien) {
        return transaccion
                .execute(t -> cu173.proponer(pago, accion, MOTIVO, clave, quien))
                .id();
    }

    private Throwable aprobar(UUID propuesta, ContextoSesion quien) {
        return catchThrowable(() -> transaccion.executeWithoutResult(t -> cu173.aprobar(propuesta, quien)));
    }

    private static String codigo(Throwable e) {
        return ((ErrorDeNegocio) e).codigo().valor();
    }

    private String estado(UUID pago) {
        return dslFixtura
                .fetchOne("SELECT estado FROM aportes.pago_sin_aplicar WHERE id = ?", pago)
                .get(0, String.class);
    }

    @Test
    @DisplayName(
            "Dado un pago por menos que la cuota · Cuando una persona propone acreditarlo y otra lo aprueba · Entonces entra a la cuota tal cual y se deshace el asiento provisorio")
    void acreditarLoQueEntro() {
        var c = cuota("250.00");
        qr(c, "ref-1", "250.00");
        aviso("e-1", "ref-1", "100.00", T0);
        UUID pago = unico();
        var ana = tesoreria();
        var beto = tesoreria();

        UUID clave = UUID.randomUUID();
        UUID propuesta = proponer(pago, Accion.APLICAR_A_LA_CUOTA, clave, ana);
        assertThat(proponer(pago, Accion.APLICAR_A_LA_CUOTA, clave, ana)).isEqualTo(propuesta);
        assertThat(pagado(c)).as("proponer no mueve nada").isZero();

        assertThat(codigo(aprobar(propuesta, ana))).isEqualTo("AP-CU173-03");
        assertThat(pagado(c)).isZero();

        assertThat(aprobar(propuesta, beto)).isNull();
        assertThat(pagado(c)).isEqualByComparingTo("100.00");
        assertThat(estado(pago)).isEqualTo("APLICADO");
        assertThat(eventos("aportes.pago_por_aplicar_reversada")).isEqualTo(1);
        assertThat(eventos("aportes.pago_sin_aplicar_resuelto")).isEqualTo(1);
        assertThat(eventos("aportes.aporte_cobrado")).isEqualTo(1);
        assertThat(codigo(aprobar(propuesta, tesoreria()))).isEqualTo("AP-CU173-02");
        assertThat(pagado(c)).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName(
            "Dado un aviso repetido de una orden ya pagada · Cuando dos personas confirman que esa plata no entró · Entonces se deshace su asiento y no se le avisa a nadie que se resolvió")
    void anularUnRepetido() {
        var c = cuota("250.00");
        qr(c, "ref-2", "250.00");
        aviso("e-2", "ref-2", "250.00", T0);
        aviso("e-2-bis", "ref-2", "250.00", T0);
        assertThat(motivos()).containsExactly("ORDEN_YA_PAGADA");

        assertThat(aprobar(proponer(unico(), Accion.ANULAR, tesoreria()), tesoreria()))
                .isNull();

        assertThat(estado(unico())).isEqualTo("ANULADO");
        assertThat(pagado(c)).isEqualByComparingTo("250.00");
        assertThat(eventos("aportes.pago_por_aplicar_reversada")).isEqualTo(1);
        assertThat(eventos("aportes.pago_sin_aplicar_resuelto")).isZero();
    }

    @Test
    @DisplayName(
            "rechaza acreditar lo que la cuota no admite (AP-CU173-04): el pago sigue pendiente y la propuesta sin revisar")
    void laCuotaNoLoAdmite() {
        var c = cuota("250.00");
        qr(c, "ref-3", "250.00");
        qr(c, "ref-4", "250.00");
        aviso("e-3", "ref-3", "250.00", T0);
        aviso("e-4", "ref-4", "250.00", T0);
        UUID pago = unico();
        UUID propuesta = proponer(pago, Accion.APLICAR_A_LA_CUOTA, tesoreria());

        assertThat(codigo(aprobar(propuesta, tesoreria()))).isEqualTo("AP-CU173-04");

        assertThat(estado(pago)).isEqualTo("PENDIENTE");
        assertThat(pagado(c)).isEqualByComparingTo("250.00");
        var beto = tesoreria();
        transaccion.executeWithoutResult(t -> cu173.rechazar(propuesta, "La cuota ya estaba pagada", beto));
        assertThat(proponer(pago, Accion.ANULAR, tesoreria())).isNotEqualTo(propuesta);
    }

    @Test
    @DisplayName(
            "rechaza una segunda propuesta sobre el mismo pago, y acreditar uno sin orden (AP-CU173-02, AP-CU173-04)")
    void propuestasQueNoVan() {
        aviso("e-5", "ref-nadie", "80.00", T0);
        UUID pago = unico();
        assertThat(codigo(catchThrowable(() -> proponer(pago, Accion.APLICAR_A_LA_CUOTA, tesoreria()))))
                .isEqualTo("AP-CU173-04");
        proponer(pago, Accion.ANULAR, tesoreria());
        assertThat(codigo(catchThrowable(() -> proponer(pago, Accion.ANULAR, tesoreria()))))
                .isEqualTo("AP-CU173-02");
        assertThat(codigo(catchThrowable(() -> proponer(UUID.randomUUID(), Accion.ANULAR, tesoreria()))))
                .isEqualTo("AP-CU173-01");
    }

    @Test
    @DisplayName("concurrencia: dos personas aprueban la misma propuesta a la vez: se acredita una sola vez")
    void dosAprobacionesALaVez() {
        for (int i = 0; i < 10; i++) {
            var c = cuota("250.00");
            qr(c, "rc-" + i, "250.00");
            aviso("ec-" + i, "rc-" + i, "100.00", T0);
            UUID pago = dslFixtura
                    .fetchOne("SELECT id FROM aportes.pago_sin_aplicar WHERE obligacion_id = ?", c.id())
                    .get(0, UUID.class);
            UUID propuesta = proponer(pago, Accion.APLICAR_A_LA_CUOTA, tesoreria());
            var beto = tesoreria();
            var caro = tesoreria();
            var uno = CompletableFuture.supplyAsync(() -> Optional.ofNullable(aprobar(propuesta, beto)));
            var otro = CompletableFuture.supplyAsync(() -> Optional.ofNullable(aprobar(propuesta, caro)));

            var rechazos = Stream.of(uno.join(), otro.join())
                    .map(o -> o.orElse(null))
                    .filter(Objects::nonNull)
                    .toList();
            assertThat(rechazos).singleElement().satisfies(e -> assertThat(codigo(e))
                    .isEqualTo("AP-CU173-02"));
            assertThat(pagado(c)).isEqualByComparingTo("100.00");
        }
    }

    @Test
    @DisplayName("cuadre: la bandeja muestra la propuesta sin revisar y pagina sin repetir ni saltar")
    void bandeja() {
        for (int i = 0; i < 5; i++) {
            aviso("eb-" + i, "ref-nadie-" + i, "10.00", T0);
        }
        var quien = tesoreria();
        var primera = transaccion.execute(t -> cu173.listar("PENDIENTE", Optional.empty(), 3, quien));
        UUID ultimo = primera.get(2).pago().id();
        var segunda = transaccion.execute(t -> cu173.listar("PENDIENTE", Optional.of(ultimo), 3, quien));
        assertThat(Stream.concat(primera.stream(), segunda.stream())
                        .map(e -> e.pago().id()))
                .hasSize(5)
                .doesNotHaveDuplicates();

        proponer(ultimo, Accion.ANULAR, quien);
        assertThat(transaccion.execute(t -> cu173.listar("PENDIENTE", Optional.empty(), 10, quien)).stream()
                        .filter(e -> e.propuesta().isPresent())
                        .map(e -> e.pago().id()))
                .containsExactly(ultimo);
        assertThat(transaccion
                        .execute(t -> cu173.listar("ANULADO", Optional.empty(), 10, quien))
                        .size())
                .isZero();
    }
}
