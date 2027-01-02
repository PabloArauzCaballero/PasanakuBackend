package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.AnotarElAporteAlFondo;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo.Resultado;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo.Vuelta;
import bo.aportaya.garantia.infraestructura.AporteDelFondoRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaDeLaCuotaRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-27 criterio 3 · la restriccion se levanta sola al acreditarse el ultimo pago. Datos sinteticos. */
class CU27LevantamientoAlPagarTest extends BaseDeCobranza {

    private record Cuota(UUID grupo, UUID obligacion, UUID participante) {}

    private ReintegrarAlFondo reintegros() {
        var porCuota = new DeudaDeLaCuotaRepositorio();
        var anotador = new AnotarElAporteAlFondo(
                new Datos(dsl), new FondoRepositorio(), new AporteDelFondoRepositorio(), porCuota, Reloj.delSistema());
        return new ReintegrarAlFondo(
                new Datos(dsl),
                new DeudaRepositorio(),
                porCuota,
                new FondoRepositorio(),
                new Outbox("garantia"),
                Reloj.delSistema(),
                anotador);
    }

    /** La cuota cubierta de esa persona, una por grupo, la mas antigua primero. */
    private List<Cuota> cuotas(UUID usuario) {
        return dslFixtura
                .fetch(
                        """
                        SELECT d.grupo_id, c.obligacion_id, d.participante_id
                          FROM garantia.deuda_participante d
                          JOIN garantia.cobertura_incumplimiento c ON c.id = d.cobertura_id
                         WHERE d.usuario_id = ? ORDER BY c.solicitada_en
                        """,
                        usuario)
                .map(f -> new Cuota(f.get(0, UUID.class), f.get(1, UUID.class), f.get(2, UUID.class)));
    }

    private static Vuelta vuelta(Cuota c, UUID transaccionId, String monto) {
        return new Vuelta(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.grupo(),
                c.obligacion(),
                transaccionId,
                c.participante(),
                Dinero.de(monto, Moneda.BOB));
    }

    private Resultado pagar(Vuelta v) {
        return transaccion.execute(t -> reintegros().reposicion(v));
    }

    private int eventos(Puesta p) {
        return contar(
                """
                SELECT count(*)::int FROM garantia.evento_dominio
                 WHERE tipo = 'garantia.restriccion_levantada' AND agregado_id = ?
                   AND payload->>'levantadaPor' = 'SISTEMA'
                """,
                p.restriccionId());
    }

    private Puesta conDosDeudas() {
        Puesta p = restringido();
        otroExpedienteAbierto(p);
        UUID otro = dslFixtura
                .fetchOne(
                        "SELECT id FROM garantia.registro_incumplimiento WHERE usuario_id = ? AND monto_involucrado = 250",
                        p.usuario())
                .get(0, UUID.class);
        UUID grupo = dslFixtura
                .fetchOne("SELECT grupo_id FROM garantia.registro_incumplimiento WHERE id = ?", otro)
                .get(0, UUID.class);
        fixtura.fondo(grupo, "50000.00");
        fixturaDeDeudor.cubiertoPorElFondo(otro, "250.00", p.gestor().usuarioId(), true);
        return p;
    }

    @Test
    @DisplayName(
            "Dado un usuario restringido que paga la totalidad de su deuda · Cuando se acredita el último pago · Entonces la lista queda con retirado_en y motivo_retiro en la misma transacción · Y sus restricciones dejan de estar vigentes")
    void criterio3() {
        Puesta p = restringido();

        assertThat(pagar(vuelta(cuotas(p.usuario()).getFirst(), UUID.randomUUID(), "800.00")))
                .isEqualTo(Resultado.ABONADO);

        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.lista_restriccion_interna
                         WHERE id = ? AND retirado_en IS NOT NULL AND retirado_por IS NULL
                           AND motivo_retiro = 'CU-27: se acredito el ultimo pago de la deuda'
                        """,
                        p.restriccionId()))
                .isEqualTo(1);
        assertThat(loQueVe(p.usuario()).vigente()).isFalse();
        assertThat(eventos(p)).isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.historial_estado_incumplimiento h
                          JOIN garantia.lista_restriccion_interna l ON l.registro_origen_id = h.registro_id
                         WHERE l.id = ? AND h.motivo LIKE 'Se levanto la restriccion.%'
                        """,
                        p.restriccionId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un restringido que paga una parte de su deuda · Cuando después completa el saldo y el evento del último pago llega dos veces · Entonces se levanta recién al completar y sale un solo aviso")
    void parcialYDuplicado() {
        Puesta p = restringido();
        Cuota c = cuotas(p.usuario()).getFirst();

        pagar(vuelta(c, UUID.randomUUID(), "300.00"));
        assertThat(sinLevantar(p.restriccionId())).isEqualTo(1);

        Vuelta ultimo = vuelta(c, UUID.randomUUID(), "500.00");
        assertThat(pagar(ultimo)).isEqualTo(Resultado.ABONADO);
        assertThat(pagar(ultimo)).isEqualTo(Resultado.DUPLICADO);

        assertThat(sinLevantar(p.restriccionId())).isZero();
        assertThat(eventos(p)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un restringido con dos deudas vivas · Cuando los dos últimos pagos se acreditan a la vez · Entonces se levanta exactamente una vez")
    void dosPagosALaVez() {
        for (int vez = 0; vez < 10; vez++) {
            Puesta p = conDosDeudas();
            var cuotas = cuotas(p.usuario());
            var uno = vuelta(cuotas.get(0), UUID.randomUUID(), "800.00");
            var dos = vuelta(cuotas.get(1), UUID.randomUUID(), "250.00");

            CompletableFuture.allOf(
                            CompletableFuture.runAsync(() -> pagar(uno)),
                            CompletableFuture.runAsync(() -> pagar(dos)))
                    .join();

            assertThat(sinLevantar(p.restriccionId())).isZero();
            assertThat(eventos(p)).isEqualTo(1);
        }
    }

    @Test
    @DisplayName(
            "Dado un restringido con otra deuda viva u otro expediente abierto · Cuando paga una de sus deudas · Entonces sigue restringido")
    void quedaAlgo() {
        Puesta conOtraDeuda = conDosDeudas();
        pagar(vuelta(cuotas(conOtraDeuda.usuario()).getFirst(), UUID.randomUUID(), "800.00"));
        assertThat(sinLevantar(conOtraDeuda.restriccionId())).isEqualTo(1);

        Puesta conOtroExpediente = restringido();
        otroExpedienteAbierto(conOtroExpediente);
        pagar(vuelta(cuotas(conOtroExpediente.usuario()).getFirst(), UUID.randomUUID(), "800.00"));
        assertThat(sinLevantar(conOtroExpediente.restriccionId())).isEqualTo(1);
        assertThat(eventos(conOtroExpediente)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un pago de la deuda revertido · Cuando la reversa llega antes o después del abono · Entonces antes no levanta, y después la deuda vuelve sin restricción nueva")
    void reversas() {
        Puesta antes = restringido();
        UUID revertida = UUID.randomUUID();
        transaccion.execute(t -> reintegros().reversar(UUID.randomUUID(), UUID.randomUUID(), revertida));
        assertThat(pagar(vuelta(cuotas(antes.usuario()).getFirst(), revertida, "800.00")))
                .isEqualTo(Resultado.REVERSADO_ANTES);
        assertThat(sinLevantar(antes.restriccionId())).isEqualTo(1);

        Puesta despues = restringido();
        UUID transaccionId = UUID.randomUUID();
        pagar(vuelta(cuotas(despues.usuario()).getFirst(), transaccionId, "800.00"));
        transaccion.execute(t -> reintegros().reversar(UUID.randomUUID(), UUID.randomUUID(), transaccionId));

        comprobarLoQueQueda(despues);
    }

    private void comprobarLoQueQueda(Puesta p) {
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.deuda_participante WHERE usuario_id = ? AND saldo_actual = 800",
                        p.usuario()))
                .isEqualTo(1);
        assertThat(sinLevantar(p.restriccionId())).isZero();
        assertThat(eventos(p)).isEqualTo(1);
    }
}
