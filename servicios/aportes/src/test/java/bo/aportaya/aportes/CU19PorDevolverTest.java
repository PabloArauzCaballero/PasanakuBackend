package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.Resultado;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.SalidaEjecucion;
import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre;
import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre.AporteCerrado;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.ConsultarPlataformaDePagos;
import bo.aportaya.aportes.infraestructura.AprobacionDeReembolsoRepositorio.PorDevolver;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.CierreDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.PlataformaDePagosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-19 · un reembolso figura hecho solo si la plata vuelve: el de una cuota que no se pago con saldo queda por devolver. */
class CU19PorDevolverTest extends BaseDeReversaDeAporte {

    private Caso pagadaPor(String canal) {
        UUID usuario = fixtura.usuario();
        var cuota = fixtura.obligacion(usuario, "500.00", 10);
        var ctx = contextoDe(usuario);
        var cobro = transaccion.execute(t -> cobroCU.acreditar(
                new EntradaCobro(
                        "cob-" + UUID.randomUUID(),
                        cuota.id(),
                        bob("500.00"),
                        bob("0.00"),
                        canal,
                        "ref-" + UUID.randomUUID(),
                        Optional.empty(),
                        true),
                ctx));
        return new Caso(usuario, cuota.id(), cobro.pagoId(), ctx);
    }

    private UUID pedir(Caso c, String monto) {
        return transaccion
                .execute(t -> reembolsoCU.solicitar(
                        new EntradaReembolso(c.pago(), bob(monto), "DUPLICADO", "pd-" + UUID.randomUUID()),
                        contextoDe(fixtura.usuario())))
                .reembolsoId();
    }

    private SalidaEjecucion aprobar(UUID reembolso, ContextoSesion quien) {
        return transaccion.execute(t -> reembolsoCU.aprobar(reembolso, quien));
    }

    private ContextoSesion alguien() {
        return contextoDe(fixtura.usuario());
    }

    private static String estado(UUID reembolso) {
        return new PagoRepositorio().verReembolso(dsl, reembolso).orElseThrow().estado();
    }

    private List<UUID> porDevolver() {
        var consulta = new ConsultarPlataformaDePagos(new Datos(dsl), new PlataformaDePagosRepositorio());
        return transaccion.execute(t -> consulta.reembolsosPorDevolver(Optional.empty(), 100, alguien()).items().stream()
                .map(PorDevolver::reembolsoId)
                .toList());
    }

    private Integer cerrarElGrupo(Caso c) {
        var seguir = new CU19SeguirElCierre(
                new Datos(dsl),
                new PagoRepositorio(),
                new ObligacionRepositorio(),
                new CierreDeAportesRepositorio(),
                consumidos,
                new AuditoriaRepositorio(),
                Reloj.delSistema());
        return transaccion.execute(t -> seguir.cerrado(new AporteCerrado(UUID.randomUUID(), c.pago())));
    }

    private int enLaAlarma(int horas) {
        return contar("SELECT cuantos::int FROM aportes.fn_ops_reembolsos_por_devolver(?)", horas);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"QR_INTEROPERABLE", "TRANSFERENCIA_BANCARIA"})
    @DisplayName(
            "Dada una cuota que no se pagó con saldo · Cuando se aprueba su reembolso · Entonces queda por devolver, la cuota sigue pagada y nadie recibe el aviso de que se hizo")
    void quedaPorDevolver(String canal) {
        Caso c = pagadaPor(canal);
        UUID reembolso = pedir(c, "200.00");
        var aprobador = alguien();

        var salida = aprobar(reembolso, aprobador);

        assertThat(salida.estado()).isEqualTo("APROBADO");
        assertThat(salida.estadoObligacion()).isEqualTo("PAGADO");
        assertThat(estado(reembolso)).isEqualTo("APROBADO");
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("500.00");
        assertThat(eventos("aportes.reembolso_ejecutado", reembolso)).isZero();
        assertThat(porDevolver()).contains(reembolso);

        // reintento: la misma respuesta y ninguna fila nueva
        assertThat(aprobar(reembolso, aprobador)).isEqualTo(salida);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.historial_estado_reembolso WHERE reembolso_id = ?",
                        reembolso))
                .isEqualTo(1);
        assertThat(catchThrowableOfType(ErrorDeNegocio.class, () -> aprobar(reembolso, alguien()))
                        .codigo()
                        .toString())
                .isEqualTo("AP-CU19-03");
    }

    @Test
    @DisplayName("cuadre: la pagada con saldo sigue igual: vuelve sola, la cuota se vuelve a deber y no queda por devolver")
    void conSaldo() {
        Caso c = pagadaPor("BILLETERA_MOVIL");
        UUID reembolso = pedir(c, "500.00");

        assertThat(aprobar(reembolso, alguien()).estado()).isEqualTo("EJECUTADO");

        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("0.00");
        assertThat(eventos("aportes.reembolso_ejecutado", reembolso)).isEqualTo(1);
        assertThat(porDevolver()).doesNotContain(reembolso);
    }

    @Test
    @DisplayName("rechaza pedir de nuevo lo que ya está por devolver: cuenta contra el importe del pago")
    void cuentaContraElPago() {
        Caso c = pagadaPor("QR_INTEROPERABLE");
        aprobar(pedir(c, "400.00"), alguien());

        assertThat(catchThrowableOfType(ErrorDeNegocio.class, () -> pedir(c, "100.01"))
                        .codigo()
                        .toString())
                .isEqualTo("AP-CU19-02");
        assertThat(estado(pedir(c, "100.00"))).isEqualTo("SOLICITADO");
    }

    @Test
    @DisplayName("cuadre: la reversa del pago no le devuelve nada a la persona: el reembolso sigue por devolver, y la cuota se debe una sola vez")
    void laReversaNoLoEsconde() {
        Caso c = pagadaPor("QR_INTEROPERABLE");
        UUID reembolso = pedir(c, "200.00");
        aprobar(reembolso, alguien());

        assertThat(revertir(reversoDelPago(c.pago(), c.obligacion(), "500.00")).resultado())
                .isEqualTo(Resultado.REVERTIDO);

        assertThat(estado(reembolso)).isEqualTo("APROBADO");
        assertThat(porDevolver()).contains(reembolso);
        assertThat(eventos("aportes.reembolso_atendido_por_reversa", reembolso)).isZero();
        assertThat(estadoDe(c.obligacion())).isEqualTo("PENDIENTE");
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("cuadre: si la plata vuelve al terminar el grupo, lo que estaba por devolver se cierra sin tocar la cuota")
    void vuelveAlCierre() {
        Caso c = pagadaPor("QR_INTEROPERABLE");
        UUID reembolso = pedir(c, "200.00");
        aprobar(reembolso, alguien());

        assertThat(cerrarElGrupo(c)).isEqualTo(1);
        assertThat(cerrarElGrupo(c)).as("el mismo cierre otra vez").isZero();

        assertThat(estado(reembolso)).isEqualTo("RECHAZADO");
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("500.00");
        assertThat(porDevolver()).doesNotContain(reembolso);
    }

    @Test
    @DisplayName("concurrencia: aprobar mientras el grupo reparte nunca deja por devolver lo que ya volvió")
    void aprobarMientrasCierra() throws Exception {
        try (var hilos = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for (int vuelta = 0; vuelta < 20; vuelta++) {
                Caso c = pagadaPor("QR_INTEROPERABLE");
                UUID reembolso = pedir(c, "200.00");
                var quien = alguien();
                var largada = new java.util.concurrent.CyclicBarrier(2);
                var aprueba = hilos.submit(() -> {
                    largada.await();
                    return catchThrowableOfType(ErrorDeNegocio.class, () -> aprobar(reembolso, quien));
                });
                var cierra = hilos.submit(() -> {
                    largada.await();
                    return cerrarElGrupo(c);
                });

                assertThat(cierra.get()).isEqualTo(1);
                aprueba.get();
                assertThat(estado(reembolso)).isEqualTo("RECHAZADO");
                assertThat(porDevolver()).doesNotContain(reembolso);
            }
        }
    }

    @Test
    @DisplayName("cuadre: la lista va del más viejo al más nuevo y sigue sin repetir ni saltear")
    void porPaginas() {
        UUID uno = pedir(pagadaPor("QR_INTEROPERABLE"), "10.00");
        UUID dos = pedir(pagadaPor("QR_INTEROPERABLE"), "20.00");
        aprobar(uno, alguien());
        aprobar(dos, alguien());
        var consulta = new ConsultarPlataformaDePagos(new Datos(dsl), new PlataformaDePagosRepositorio());

        var vistos = new java.util.ArrayList<UUID>();
        var pagina = transaccion.execute(t -> consulta.reembolsosPorDevolver(Optional.empty(), 1, alguien()));
        pagina.items().forEach(r -> vistos.add(r.reembolsoId()));
        while (pagina.proximo().isPresent()) {
            var desde = pagina.proximo();
            pagina = transaccion.execute(t -> consulta.reembolsosPorDevolver(desde, 1, alguien()));
            pagina.items().forEach(r -> vistos.add(r.reembolsoId()));
        }

        assertThat(vistos).doesNotHaveDuplicates().containsSubsequence(uno, dos);
    }

    @Test
    @DisplayName("cuadre: la alarma cuenta lo que lleva más de las horas pedidas, y nada más reciente")
    void alarma() {
        int antes = enLaAlarma(0);
        int viejos = enLaAlarma(24);
        aprobar(pedir(pagadaPor("QR_INTEROPERABLE"), "200.00"), alguien());

        assertThat(enLaAlarma(0)).isEqualTo(antes + 1);
        assertThat(enLaAlarma(24)).isEqualTo(viejos);
    }
}
