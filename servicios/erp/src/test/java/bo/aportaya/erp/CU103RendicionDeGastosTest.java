package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.RendirGastos;
import bo.aportaya.erp.dominio.GastoDeRendicion;
import bo.aportaya.erp.infraestructura.RendicionesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-CTB-63 · quien rinde no aprueba, se resuelve una vez y resuelta no admite gastos. */
class CU103RendicionDeGastosTest extends BaseDeErp {

    private RendirGastos rendiciones() {
        return new RendirGastos(
                new Datos(dsl), new RendicionesRepositorio(), Reloj.fijo(Instant.parse("2026-12-20T12:00:00Z")));
    }

    private static GastoDeRendicion gasto(String monto) {
        return new GastoDeRendicion(
                LocalDate.of(2026, 12, 10), "Radio Taxi", "Taxi", "C-" + UUID.randomUUID(), new BigDecimal(monto));
    }

    private UUID rendir(ContextoSesion quien) {
        return transaccion.execute(
                t -> rendiciones().rendir("Visita", "BOB", List.of(gasto("10.00"), gasto("2.50")), quien));
    }

    private void resolver(UUID id, boolean aprobar, ContextoSesion quien) {
        transaccion.executeWithoutResult(t -> rendiciones().resolver(id, aprobar, "revisado", quien));
    }

    @Test
    @DisplayName("rechaza que apruebe quien rindió y una segunda resolución")
    void dosPersonas() {
        var rinde = contextoDe(fixtura.usuario());
        var aprueba = contextoDe(fixtura.usuario());
        UUID id = rendir(rinde);

        assertThatThrownBy(() -> resolver(id, true, rinde))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("otra persona");
        resolver(id, true, aprueba);
        assertThatThrownBy(() -> resolver(id, false, aprueba))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("ya se resolvio");

        var vista = transaccion.execute(t -> rendiciones().ultimas(aprueba)).stream()
                .filter(r -> r.id().equals(id))
                .findFirst()
                .orElseThrow();
        assertThat(vista.estado()).isEqualTo("APROBADA");
        assertThat(vista.total()).isEqualByComparingTo("12.50");
        assertThat(vista.propia()).isFalse();
    }

    @Test
    @DisplayName("rechaza por SQL al que rindió y los gastos agregados después")
    void laBaseLoSostiene() {
        var rinde = contextoDe(fixtura.usuario());
        UUID id = rendir(rinde);

        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.resolucion_de_rendicion
                            (rendicion_de_gastos_id, resultado, resuelta_por, resuelta_en)
                        VALUES (?::uuid, 'APROBADA', ?::uuid, now())
                        """,
                        id,
                        rinde.usuarioId()))
                .contains("R-CTB-63");
        resolver(id, false, contextoDe(fixtura.usuario()));
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.gasto_de_rendicion
                            (rendicion_de_gastos_id, fecha, descripcion, numero_comprobante, monto, moneda)
                        VALUES (?::uuid, '2026-12-10', 'x', 'y', 1, 'BOB')
                        """,
                        id))
                .contains("R-CTB-63");
    }

    @Test
    @DisplayName("rechaza la rendición sin gastos, con importe cero o fecha futura")
    void datosNoValidos() {
        var quien = contextoDe(fixtura.usuario());
        var futuro = new GastoDeRendicion(LocalDate.of(2026, 12, 21), "Radio Taxi", "Taxi", "C-2", BigDecimal.ONE);
        for (var malos : List.of(
                List.<GastoDeRendicion>of(),
                List.of(gasto("0.00")),
                List.of(gasto("1000000000000.00")),
                List.of(futuro))) {
            assertThatThrownBy(() -> transaccion.execute(t -> rendiciones().rendir("Visita", "BOB", malos, quien)))
                    .isInstanceOf(ErrorDeNegocio.class);
        }
    }

    @Test
    @DisplayName("rechaza el mismo comprobante dos veces (R-CTB-65); tras un rechazo se puede volver a rendir")
    void comprobanteRepetido() {
        var quien = contextoDe(fixtura.usuario());
        var uno = gasto("10.00");
        var otraVez = new GastoDeRendicion(
                uno.fecha(),
                " radio TAXI ",
                "Otro texto",
                uno.numeroComprobante().toLowerCase(),
                uno.monto());
        UUID primera = transaccion.execute(t -> rendiciones().rendir("Visita", "BOB", List.of(uno), quien));

        assertThatThrownBy(
                        () -> transaccion.execute(t -> rendiciones().rendir("Visita", "BOB", List.of(otraVez), quien)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("ya se rindio");
        resolver(primera, false, contextoDe(fixtura.usuario()));
        assertThat(transaccion.<UUID>execute(t -> rendiciones().rendir("Visita", "BOB", List.of(otraVez), quien)))
                .isNotNull();
    }
}
