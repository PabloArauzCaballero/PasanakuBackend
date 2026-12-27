package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU19AprobarReembolso;
import bo.aportaya.aportes.aplicacion.CU19RechazarReembolso;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.DevolucionDeUnPago;
import bo.aportaya.aportes.aplicacion.InteresEnElReembolso;
import bo.aportaya.aportes.aplicacion.ReembolsosPendientes;
import bo.aportaya.aportes.aplicacion.TitularDeLaCuota;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.RechazoDeReembolsoRepositorio;
import bo.aportaya.aportes.infraestructura.ReembolsosPendientesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-19 y R-BIL-57, con {@code svc_aportes}: quien pago la cuota no aprueba su reembolso aunque lo pida otra persona. */
class CU19QuienPagoNoApruebaTest extends BaseDeAportes {

    private UUID pago;
    private UUID pagoId;
    private UUID otra;
    private UUID reembolso;

    @BeforeEach
    void escenario() {
        pago = fixtura.usuario();
        otra = fixtura.usuario();
        pagoId = pagar(fixtura.obligacion(pago, "100.00", 10).id(), pago);
        reembolso = pedirPor(otra, pagoId);
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static ContextoSesion delCargo(UUID quien) {
        return ContextoSesion.de(
                quien, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return acto.get();
        });
    }

    private void sigueSinDevolver() {
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.historial_estado_reembolso WHERE reembolso_id = ?",
                        reembolso))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.reembolso_ejecutado' AND agregado_id = ?",
                        reembolso))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado un reembolso pedido por otra persona · Cuando lo quiere aprobar quien pagó la cuota · Entonces se rechaza y no se devuelve nada")
    void quienPago() {
        assertThatThrownBy(() -> comoServicio(() -> aprobacionCU.aprobar(reembolso, delCargo(pago))))
                .extracting("codigo")
                .hasToString("AP-CU19-09");
        sigueSinDevolver();

        UUID tercera = fixtura.usuario();
        assertThat(comoServicio(() -> aprobacionCU.aprobar(reembolso, delCargo(tercera)))
                        .estado())
                .isEqualTo("EJECUTADO");
    }

    @Test
    @DisplayName("rechaza que quien pagó rechace el pedido de otra persona; el propio lo puede retirar")
    void rechazarYRetirar() {
        String motivo = "No corresponde devolver esta cuota.";
        assertThatThrownBy(() -> comoServicio(() -> {
                    rechazoCU().rechazar(reembolso, motivo, true, delCargo(pago));
                    return null;
                }))
                .extracting("codigo")
                .hasToString("AP-CU19-09");
        sigueSinDevolver();

        UUID propio =
                pedirPor(pago, pagar(fixtura.obligacion(pago, "100.00", 20).id(), pago));
        comoServicio(() -> {
            rechazoCU().rechazar(propio, motivo, false, contextoDe(pago));
            return null;
        });
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.historial_estado_reembolso WHERE reembolso_id = ? AND estado_nuevo = 'RECHAZADO'",
                        propio))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza en la base que lo apruebe quien pagó, aunque se escriba sin pasar por el servicio")
    void laBase() {
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO aportes.historial_estado_reembolso
                            (id, reembolso_id, estado_anterior, estado_nuevo, ejecutado_por, fecha_hora)
                        VALUES (gen_random_uuid(), ?, 'SOLICITADO', 'EJECUTADO', ?, now())
                        """,
                        reembolso,
                        pago))
                .hasMessageContaining("R-BIL-57");
        sigueSinDevolver();
    }

    @Test
    @DisplayName("rechaza al titular de la cuota aunque la haya pagado otro, y a los dos si no se sabe de quién es")
    void titular() {
        // La cuota es de `pago`; aca la paga `otra` y la pide una tercera: son dos personas distintas y ninguna decide.
        UUID tercera = fixtura.usuario();
        UUID ajeno =
                pedirPor(tercera, pagar(fixtura.obligacion(pago, "100.00", 20).id(), otra));
        for (UUID quien : new UUID[] {pago, otra}) {
            assertThatThrownBy(() -> comoServicio(() -> aprobacionCU.aprobar(ajeno, delCargo(quien))))
                    .extracting("codigo")
                    .hasToString("AP-CU19-09");
        }
        UUID cuarta = fixtura.usuario();
        assertThatThrownBy(() ->
                        comoServicio(() -> aprobacion(p -> Optional.empty()).aprobar(ajeno, delCargo(cuarta))))
                .extracting("codigo")
                .hasToString("AP-CU21-07");
        assertThat(comoServicio(() -> aprobacionCU.aprobar(ajeno, delCargo(cuarta)))
                        .estado())
                .isEqualTo("EJECUTADO");
        // El reintento de quien ya lo aprobo contesta igual, y no depende de grupos.
        assertThat(comoServicio(() -> aprobacion(p -> Optional.empty()).aprobar(ajeno, delCargo(cuarta)))
                        .estado())
                .isEqualTo("EJECUTADO");
    }

    @Test
    @DisplayName("concurrencia: quien pagó y otra persona aprueban a la vez, y solo vale la de la otra")
    void aLaVez() throws Exception {
        UUID tercera = fixtura.usuario();
        try (var hilos = java.util.concurrent.Executors.newFixedThreadPool(4)) {
            var intentos = new java.util.ArrayList<java.util.concurrent.Callable<Boolean>>();
            for (UUID quien : new UUID[] {pago, tercera, pago, tercera}) {
                intentos.add(() -> {
                    try {
                        comoServicio(() -> aprobacionCU.aprobar(reembolso, delCargo(quien)));
                        return quien.equals(tercera);
                    } catch (bo.aportaya.plataforma.dominio.ErrorDeNegocio no) {
                        return quien.equals(pago);
                    }
                });
            }
            for (var f : hilos.invokeAll(intentos)) {
                assertThat(f.get()).isTrue();
            }
        }
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM aportes.historial_estado_reembolso
                         WHERE reembolso_id = ? AND estado_nuevo = 'EJECUTADO' AND ejecutado_por = ?
                        """,
                        reembolso,
                        tercera))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rls: la lista le dice a quien pagó que tiene parte, y a los demás no")
    void lista() {
        var pendientes = new ReembolsosPendientes(
                new Datos(dsl), new ReembolsosPendientesRepositorio(), new PagoRepositorio(), CANALES);
        for (UUID quien : new UUID[] {pago, otra}) {
            var fila = comoServicio(() -> pendientes.listar(null, null, 100, delCargo(quien))).items().stream()
                    .filter(f -> f.pendiente().reembolsoId().equals(reembolso))
                    .findFirst()
                    .orElseThrow();
            assertThat(fila.loPago()).isEqualTo(quien.equals(pago));
        }
    }

    private CU19RechazarReembolso rechazoCU() {
        return new CU19RechazarReembolso(
                new Datos(dsl),
                new PagoRepositorio(),
                new ObligacionRepositorio(),
                new RechazoDeReembolsoRepositorio(),
                new AuditoriaRepositorio(),
                Reloj.delSistema(),
                interesCU,
                transaccion.getTransactionManager());
    }

    private CU19AprobarReembolso aprobacion(TitularDeLaCuota grupos) {
        var datos = new Datos(dsl);
        var obligaciones = new ObligacionRepositorio();
        return new CU19AprobarReembolso(
                datos,
                new PagoRepositorio(),
                obligaciones,
                new InteresEnElReembolso(
                        datos, transaccion.getTransactionManager(), new PagoRepositorio(), obligaciones, grupos),
                CANALES,
                new Outbox("aportes"),
                new AuditoriaRepositorio(),
                new DevolucionDeUnPago(obligaciones, BaseDeCalendario.mora(Reloj.delSistema())),
                Reloj.delSistema(),
                transaccion.getTransactionManager());
    }

    private UUID pagar(UUID obligacionId, UUID quien) {
        return transaccion
                .execute(t -> cobroCU.acreditar(
                        new EntradaCobro(
                                "cob-" + UUID.randomUUID(),
                                obligacionId,
                                bob("100.00"),
                                bob("0.00"),
                                "BILLETERA_MOVIL",
                                "ref-" + UUID.randomUUID(),
                                Optional.empty(),
                                true),
                        contextoDe(quien)))
                .pagoId();
    }

    private UUID pedirPor(UUID quien, UUID delPago) {
        return transaccion
                .execute(t -> reembolsoCU.solicitar(
                        new EntradaReembolso(
                                delPago,
                                bob("100.00"),
                                "DUPLICADO",
                                UUID.randomUUID().toString()),
                        contextoDe(quien)))
                .reembolsoId();
    }
}
