package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarConBilletera.Resultado;
import bo.aportaya.nucleofinanciero.dominio.HechoConBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoRepositorio;
import bo.aportaya.nucleofinanciero.trabajos.CompletarBilleteras;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * La cobertura saca plata de la billetera del fondo y la pone en la del grupo, en la misma transaccion que su asiento. Sin
 * eso, una entrega con parte cubierta no encontraba el pozo completo y se frenaba (hallazgo de R1). Datos sinteticos.
 */
class CU24CoberturaEnBilleteraTest extends BaseDeEntregas {

    /** Cuota de 450 pagada, y un fondo con 80 para cubrir los 50 que faltan. */
    private Aporte grupoConFaltante() {
        var a = aporte("1000.00");
        procesar(cobrado(a, "450.00"));
        alFondo(a, "80.00");
        return a;
    }

    private BigDecimal mayorDelGrupo(UUID grupo) {
        return (BigDecimal) dsl.fetchOne(
                        """
                        SELECT COALESCE(sum(m.haber - m.debe), 0) FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE a.grupo_id = ? AND c.codigo = ?
                        """,
                        grupo,
                        MAPEO.get("POZO_GRUPO.BOB"))
                .get(0);
    }

    @Test
    @DisplayName(
            "cuadre: cuota, cobertura, entrega y reembolso: billetera y mayor quedan en cero y el reembolso no se paga")
    void cuotaCoberturaEntregaReembolso() {
        var a = aporte("1000.00");
        var cobro = cobrado(a, "450.00");
        procesar(cobro);
        alFondo(a, "80.00");
        UUID id = UUID.randomUUID();

        assertThat(entregar(cobertura(id, a.grupo(), "50.00")).resultado()).isEqualTo(Resultado.APLICADA);
        assertThat(saldoDelLibro(a.billeteraDelGrupo()))
                .isEqualByComparingTo("500.00")
                .isEqualByComparingTo(mayorDelGrupo(a.grupo()));
        assertThat(saldoDelFondo(a.grupo())).isEqualByComparingTo("30.00");
        // El mismo hecho con otro mensaje no cubre dos veces.
        assertThat(entregar(cobertura(id, a.grupo(), "50.00")).resultado()).isEqualTo(Resultado.YA_APLICADA);
        assertThat(asientosDe(id)).isEqualTo(1);

        assertThat(entregar(entrega(UUID.randomUUID(), a.grupo(), "500.00", "0.00"))
                        .resultado())
                .isEqualTo(Resultado.APLICADA);
        assertThat(saldoDelLibro(a.billeteraDelGrupo()))
                .isEqualByComparingTo("0.00")
                .isEqualByComparingTo(mayorDelGrupo(a.grupo()));
        Throwable rechazo =
                catchThrowable(() -> transaccion.execute(t -> reembolsos.procesar(reembolso(cobro, "10.00"))));
        assertThat(codigo(rechazo)).isEqualTo("AP-CU12-01");
    }

    @Test
    @DisplayName(
            "fuera de orden: la entrega llega antes que la cobertura: espera sin dejar rastro, y el reintento entra")
    void enOrdenInverso() {
        var a = grupoConFaltante();
        UUID id = UUID.randomUUID();
        var evento = entrega(id, a.grupo(), "500.00", "0.00");

        assertThat(codigo(catchThrowable(() -> entregar(evento)))).isEqualTo("AP-CU12-01");
        assertThat(asientosDe(id)).isZero();

        entregar(cobertura(UUID.randomUUID(), a.grupo(), "50.00"));
        assertThat(entregar(evento).resultado()).isEqualTo(Resultado.APLICADA);
        assertThat(saldoDelLibro(a.billeteraDelGrupo()))
                .isEqualByComparingTo("0.00")
                .isEqualByComparingTo(mayorDelGrupo(a.grupo()));
    }

    @Test
    @DisplayName("rechaza: un fondo sin plata no cubre: no queda ni asiento ni movimiento")
    void fondoSinPlata() {
        var a = conPozo("450.00");
        UUID id = UUID.randomUUID();
        assertThat(codigo(catchThrowable(() -> entregar(cobertura(id, a.grupo(), "50.00")))))
                .isEqualTo("AP-CU12-01");
        assertThat(asientosDe(id)).isZero();
    }

    @Test
    @DisplayName("cuadre: el trabajo completa primero la cobertura vieja y despues la entrega que dependia de ella")
    void completaLasViejasEnOrden() {
        var a = grupoConFaltante();
        // La entrega se asento antes que la cobertura: por numero de asiento iria primero.
        UUID deLaEntrega = soloAsentar(entrega(UUID.randomUUID(), a.grupo(), "500.00", "0.00"));
        UUID deLaCobertura = soloAsentar(cobertura(UUID.randomUUID(), a.grupo(), "50.00"));
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("450.00");

        new CompletarBilleteras(enTransaccion()).correr();

        assertThat(sinBilletera(HechoConBilletera.COBERTURA)).doesNotContain(deLaCobertura);
        assertThat(sinBilletera(HechoConBilletera.ENTREGA)).doesNotContain(deLaEntrega);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        assertThat(saldoDelFondo(a.grupo())).isEqualByComparingTo("30.00");
    }

    @Test
    @DisplayName("concurrencia: el evento repetido y el trabajo sobre la misma entrega no se traban")
    void eventoYTrabajoALaVez() {
        for (int ronda = 0; ronda < 20; ronda++) {
            var a = conPozo("500.00");
            UUID id = UUID.randomUUID();
            UUID asiento = soloAsentar(entrega(id, a.grupo(), "300.00", "0.00"));
            var fallos = IntStream.range(0, 4)
                    .mapToObj(i -> CompletableFuture.supplyAsync(() -> catchThrowable(() -> {
                        if (i % 2 == 0) {
                            entregar(entrega(id, a.grupo(), "300.00", "0.00"));
                        } else {
                            conRolReal(() -> entregas.completar(HechoConBilletera.ENTREGA, asiento));
                        }
                    })))
                    .toList()
                    .stream()
                    .map(CompletableFuture::join)
                    .filter(Objects::nonNull)
                    .toList();
            assertThat(fallos).isEmpty();
            assertThat(asientosDe(id)).isEqualTo(1);
            assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("200.00");
        }
    }

    @Test
    @DisplayName(
            "cuadre: una cobertura guardada con la clave vieja no cubre otra vez cuando su aviso se repite con otro mensaje")
    void conLaClaveVieja() {
        var a = grupoConFaltante();
        UUID id = UUID.randomUUID();
        UUID fondo = new DestinoRepositorio()
                .cuentaDelFondoDelGrupoEn(dsl, a.grupo(), "BOB")
                .orElseThrow();
        UUID vieja = movidaConLaClaveVieja(
                HechoConBilletera.COBERTURA,
                cobertura(id, a.grupo(), "50.00"),
                id,
                fondo,
                a.billeteraDelGrupo(),
                "50.00");

        var repetida = entregar(cobertura(id, a.grupo(), "50.00"));

        assertThat(repetida.resultado()).isEqualTo(Resultado.YA_APLICADA);
        assertThat(repetida.transaccionId()).contains(vieja);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("500.00");
        assertThat(saldoDelFondo(a.grupo())).isEqualByComparingTo("30.00");
        assertThat(movimientosDe(HechoConBilletera.COBERTURA, id)).isEqualTo(1);
        assertThat(asientosDe(id)).isEqualTo(1);
    }
}
