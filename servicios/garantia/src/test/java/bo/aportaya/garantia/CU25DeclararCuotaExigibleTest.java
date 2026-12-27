package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.SalidaDeclaracion;
import bo.aportaya.garantia.aplicacion.DeclararConLaObligacionDeSuDueno;
import bo.aportaya.garantia.aplicacion.DeclararConLaObligacionDeSuDueno.Declaracion;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora.Lectura;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora.Resultado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * CU-25, precondicion 1 · por una cuota atrasada solo se abre un expediente si su gracia termino y queda saldo. PostgreSQL
 * real con el rol del servicio; {@code aportes} es un doble declarado de su puerto (regla 65). La cuota de estas pruebas
 * vence el 7 de diciembre y su gracia termina el 10; Bolivia va cuatro horas detras de UTC.
 */
class CU25DeclararCuotaExigibleTest extends BaseDeGarantia {

    private static final LocalDate FIN_DE_GRACIA = LocalDate.of(2026, 12, 10);
    private static final Instant DIA_SIGUIENTE = Instant.parse("2026-12-11T04:00:00Z");

    private boolean pagoEnProceso;

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private SalidaDeclaracion declarar(Caso c, String saldo, Instant ahora, String tipo, String origen) {
        var e = c.escenario();
        ObligacionesEnMora aportes = id -> Resultado.de(new Lectura(
                id,
                e.grupoId(),
                e.periodoId(),
                e.cupoId(),
                e.participanteId(),
                Dinero.de(saldo, Moneda.BOB),
                0,
                FIN_DE_GRACIA,
                pagoEnProceso));
        var proveedor = new StaticListableBeanFactory();
        proveedor.addBean("duenos", aportes);
        var servicio = new DeclararConLaObligacionDeSuDueno(
                expedienteCU,
                proveedor.getBeanProvider(ObligacionesEnMora.class),
                Reloj.fijo(ahora),
                new bo.aportaya.garantia.aplicacion.ExpedienteDeLaCuota(
                        new bo.aportaya.plataforma.datos.Datos(dsl),
                        new bo.aportaya.garantia.infraestructura.ExpedienteRepositorio()));
        var pedido = new Declaracion(
                "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                c.usuario(),
                e.participanteId(),
                e.grupoId(),
                e.periodoId(),
                e.cupoId(),
                e.obligacionId(),
                tipo,
                "GRAVE",
                origen,
                false,
                "LOG_SISTEMA",
                "La cuota figura sin pagar",
                null,
                null);
        return transaccion.execute(
                t -> servicio.declarar(pedido, ComoElServicio.operador(contextoDe(fixtura.usuario()))));
    }

    private record Caso(UUID usuario, FixturaDeGarantia.Escenario escenario) {}

    private Caso caso() {
        UUID usuario = fixtura.usuario();
        return new Caso(usuario, fixtura.escenario(usuario));
    }

    private void nadieQuedaSenalado(Caso c) {
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                        c.escenario().obligacionId()))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.incumplimiento_declarado' AND payload->>'usuarioId' = ?",
                        c.usuario().toString()))
                .isZero();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "antes de vencer, 2026-12-01T12:00:00Z",
        "el dia del vencimiento, 2026-12-07T12:00:00Z",
        "el ultimo dia de gracia, 2026-12-10T12:00:00Z",
        "el ultimo minuto de gracia en Bolivia (en UTC ya es el dia siguiente), 2026-12-11T03:59:59Z"
    })
    @DisplayName(
            "Dada una cuota cuya gracia no terminó o que ya no tiene saldo · Cuando se la declara por atraso · Entonces se rechaza con "
                    + "AP-CU25-16 y no se abre ningún expediente")
    void laGraciaNoTermino(String cuando, Instant ahora) {
        for (String tipo : new String[] {"APORTE_ATRASADO", "APORTE_IMPAGO", "APORTE_PARCIAL"}) {
            var c = caso();
            assertThatThrownBy(() -> declarar(c, "790.00", ahora, tipo, "REPORTE_DE_ORGANIZADOR"))
                    .as("%s, %s", cuando, tipo)
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            x -> assertThat(x.codigo().toString()).contains("AP-CU25-16"));
            nadieQuedaSenalado(c);
        }
    }

    @Test
    @DisplayName("rechaza el origen por vencimiento antes de tiempo, sea cual sea el tipo")
    void origenPorVencimiento() {
        var c = caso();
        assertThatThrownBy(() -> declarar(
                        c, "790.00", DIA_SIGUIENTE.minusSeconds(1), "ABANDONO_DE_GRUPO", "AUTOMATICO_VENCIMIENTO"))
                .isInstanceOf(ErrorDeNegocio.class);
        nadieQuedaSenalado(c);
    }

    @Test
    @DisplayName("rechaza declarar una cuota vencida que ya no tiene saldo: AP-CU25-16 y nadie queda señalado")
    void yaSePago() {
        var c = caso();
        assertThatThrownBy(() -> declarar(c, "0.00", DIA_SIGUIENTE, "APORTE_IMPAGO", "AUDITORIA_INTERNA"))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        x -> assertThat(x.codigo().toString()).contains("AP-CU25-16"));
        nadieQuedaSenalado(c);
    }

    @Test
    @DisplayName("rechaza declarar mientras un pago se está confirmando: 409 AP-CU25-17; si el pago falla, se declara")
    void hayUnPagoEnProceso() {
        var c = caso();
        pagoEnProceso = true;
        assertThatThrownBy(() -> declarar(c, "790.00", DIA_SIGUIENTE, "APORTE_IMPAGO", "AUDITORIA_INTERNA"))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, x -> {
                    assertThat(x.codigo().toString()).isEqualTo("AP-CU25-17");
                    assertThat(x.estadoHttp()).isEqualTo(409);
                });
        nadieQuedaSenalado(c);

        pagoEnProceso = false;
        assertThat(declarar(c, "790.00", DIA_SIGUIENTE, "APORTE_IMPAGO", "AUDITORIA_INTERNA")
                        .esNuevo())
                .isTrue();
    }

    @Test
    @DisplayName(
            "cuadre (limite) · el primer minuto despues de la gracia, en Bolivia, con un centavo de saldo, se declara")
    void elDiaSiguiente() {
        var c = caso();
        var salida = declarar(c, "0.01", DIA_SIGUIENTE, "APORTE_IMPAGO", "AUTOMATICO_VENCIMIENTO");
        assertThat(salida.esNuevo()).isTrue();
    }

    @Test
    @DisplayName(
            "cuadre (limite) · lo que no es un atraso no espera a la gracia: un comprobante falso se declara igual")
    void loQueNoEsUnAtraso() {
        var c = caso();
        var salida =
                declarar(c, "790.00", Instant.parse("2026-12-01T12:00:00Z"), "COMPROBANTE_FALSO", "AUDITORIA_INTERNA");
        assertThat(salida.esNuevo()).isTrue();
    }
}
