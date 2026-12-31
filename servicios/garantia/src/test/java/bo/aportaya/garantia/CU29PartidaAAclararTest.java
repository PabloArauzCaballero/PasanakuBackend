package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.garantia.aplicacion.AnotarElAporteAlFondo;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo.Vuelta;
import bo.aportaya.garantia.aplicacion.ResolverPartidasAAclarar;
import bo.aportaya.garantia.aplicacion.ResolverPartidasAAclarar.Resultado;
import bo.aportaya.garantia.infraestructura.AporteDelFondoRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaDeLaCuotaRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.PartidasAAclarar;
import bo.aportaya.garantia.infraestructura.PasosDePartidaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Modelo A · una partida a aclarar vuelve a quien la pago, con dos personas. Grupos es un doble. Datos sinteticos. */
class CU29PartidaAAclararTest extends BaseDeCobertura {

    private final UUID titular = fixtura.usuario();
    private final ContextoSesion tesoreria = persona("TESORERIA");
    private final ContextoSesion contabilidad = persona("CONTABILIDAD");

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private ContextoSesion persona(String rol) {
        return ContextoSesion.de(
                fixtura.usuario(), rol, new Traza(UUID.randomUUID().toString()));
    }

    private ResolverPartidasAAclarar resolutor() {
        return new ResolverPartidasAAclarar(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new PasosDePartidaRepositorio(),
                new FondoRepositorio(),
                participante -> Optional.of(titular),
                new Outbox("garantia"),
                Reloj.delSistema());
    }

    private ReintegrarAlFondo reintegros() {
        var porCuota = new DeudaDeLaCuotaRepositorio();
        return new ReintegrarAlFondo(
                new Datos(dsl),
                new DeudaRepositorio(),
                porCuota,
                new FondoRepositorio(),
                new Outbox("garantia"),
                Reloj.delSistema(),
                new AnotarElAporteAlFondo(
                        new Datos(dsl),
                        new FondoRepositorio(),
                        new AporteDelFondoRepositorio(),
                        porCuota,
                        Reloj.delSistema()));
    }

    /** Una reposicion de 80.00 sobre una deuda de 50.00: 30.00 quedan a aclarar. */
    private record Partida(Caso caso, UUID transaccionId, UUID id) {}

    private Partida conExcedente() {
        Caso c = caso("200.00");
        cubrir(cuota(c, "50.00", 1));
        UUID transaccionId = UUID.randomUUID();
        var vuelta = new Vuelta(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.grupo(),
                c.obligacion(),
                transaccionId,
                c.participante(),
                Dinero.de("80.00", Moneda.BOB));
        transaccion.execute(t -> reintegros().reposicion(vuelta));
        UUID id = dslFixtura
                .fetchOne(
                        "SELECT id FROM garantia.movimiento_fondo WHERE clave_idempotencia = ?",
                        "ACLARAR|" + transaccionId)
                .get(0, UUID.class);
        return new Partida(c, transaccionId, id);
    }

    private int eventos(UUID partidaId) {
        return contar(
                "SELECT count(*) FROM garantia.evento_dominio WHERE tipo = ? AND payload ->> 'partidaId' = ?",
                ResolverPartidasAAclarar.EVENTO,
                partidaId.toString());
    }

    private String enElFondo(Caso c) {
        return new PartidasAAclarar()
                .enElFondo(
                        dslFixtura,
                        new FondoRepositorio().bloquear(dslFixtura, c.fondo()).orElseThrow())
                .toString();
    }

    @Test
    @DisplayName("cuadre: con dos personas sale una orden por lo anotado, con su asiento, y deja de estar pendiente")
    void correcto() {
        var p = conExcedente();
        assertThat(enElFondo(p.caso())).isEqualTo("30.00");

        assertThat(resolutor().proponer(p.id(), "pago de mas", tesoreria)).isEqualTo(Resultado.HECHO);
        assertThat(resolutor().autorizar(p.id(), "revisado", contabilidad)).isEqualTo(Resultado.HECHO);

        var carga = dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM garantia.evento_dominio WHERE payload ->> 'partidaId' = ?",
                        p.id().toString())
                .get(0, String.class);
        System.out.println("ASIENTO-PARTIDA " + carga);
        assertThat(carga)
                .contains("CUENTA_POR_COBRAR_AL_MOROSO", "SALDO_USUARIOS", "30.00", "FONDO", titular.toString());
        assertThat(enElFondo(p.caso())).isEqualTo("0.00");
        assertThat(saldo(p.caso())).isEqualByComparingTo("200.00");
        assertThat(resolutor().pendientes(tesoreria)).noneMatch(x -> x.id().equals(p.id()));
    }

    @Test
    @DisplayName("reintento: repetir cada firma no agrega filas ni ordenes")
    void repetido() {
        var p = conExcedente();
        resolutor().proponer(p.id(), "pago de mas", tesoreria);
        assertThat(resolutor().proponer(p.id(), "pago de mas", tesoreria)).isEqualTo(Resultado.YA_ESTABA);
        resolutor().autorizar(p.id(), "revisado", contabilidad);
        assertThat(resolutor().autorizar(p.id(), "revisado", contabilidad)).isEqualTo(Resultado.YA_ESTABA);
        assertThat(eventos(p.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: cuatro autorizaciones a la vez ordenan una sola devolucion")
    void carrera() {
        var p = conExcedente();
        resolutor().proponer(p.id(), "pago de mas", tesoreria);
        var fallos = IntStream.range(0, 4)
                .mapToObj(i -> CompletableFuture.supplyAsync(
                        () -> catchThrowable(() -> resolutor().autorizar(p.id(), "revisado", contabilidad))))
                .toList()
                .stream()
                .map(CompletableFuture::join)
                .filter(Objects::nonNull)
                .toList();
        assertThat(fallos).isEmpty();
        assertThat(eventos(p.id())).isEqualTo(1);
    }

    private boolean mia(ContextoSesion quien, UUID partidaId) {
        return resolutor().pendientes(quien).stream()
                .filter(x -> x.id().equals(partidaId))
                .findFirst()
                .orElseThrow()
                .propuestaPorMi();
    }

    @Test
    @DisplayName("rechaza por R-GAR-34: la misma persona, sin propuesta, sin motivo o a favor propio")
    void unaSolaPersona() {
        var p = conExcedente();
        assertThatThrownBy(() -> resolutor().autorizar(p.id(), "revisado", contabilidad))
                .hasMessageContaining("nadie propuso");
        assertThatThrownBy(() -> resolutor().proponer(p.id(), " ", tesoreria)).hasMessageContaining("motivo");
        resolutor().proponer(p.id(), "pago de mas", tesoreria);
        assertThat(mia(tesoreria, p.id())).isTrue();
        assertThat(mia(contabilidad, p.id())).isFalse();
        assertThatThrownBy(() -> resolutor().autorizar(p.id(), "revisado", tesoreria))
                .hasMessageContaining("no la autoriza");
        var elMismo = ContextoSesion.de(titular, "CONTABILIDAD", contabilidad.traza());
        assertThatThrownBy(() -> resolutor().autorizar(p.id(), "revisado", elMismo))
                .hasMessageContaining("a su favor");
        assertThat(eventos(p.id())).isZero();
        // Y la base tampoco lo deja, se escriba desde donde se escriba.
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO garantia.paso_de_partida
                          (movimiento_fondo_id, paso, actor_id, motivo, registrado_en)
                        VALUES (?, 'AUTORIZADA', ?, 'x', now())
                        """,
                        p.id(),
                        tesoreria.usuarioId()))
                .hasMessageContaining("R-GAR-34");
    }

    @Test
    @DisplayName("reintento: la reversa antes de autorizar la cierra")
    void reversaAntes() {
        var antes = conExcedente();
        resolutor().proponer(antes.id(), "pago de mas", tesoreria);
        reversar(antes);
        assertThatThrownBy(() -> resolutor().autorizar(antes.id(), "revisado", contabilidad))
                .hasMessageContaining("no esta pendiente");
    }

    @Test
    @DisplayName(
            "cuadre: la reversa de un cobro con la partida ya devuelta deshace el abono y deja la partida a la vista")
    void reversaDespues() {
        var p = conExcedente();
        resolutor().proponer(p.id(), "pago de mas", tesoreria);
        resolutor().autorizar(p.id(), "revisado", contabilidad);
        assertThat(saldo(p.caso())).isEqualByComparingTo("200.00");

        assertThat(reversar(p)).isEqualTo(ReintegrarAlFondo.Resultado.REVERTIDO);

        assertThat(saldo(p.caso())).isEqualByComparingTo("150.00");
        assertThat(saldoDeLaDeuda(p)).isEqualByComparingTo("50.00");
        assertThat(marcasDeDevueltaYReversada(p)).isEqualTo(1);
        assertThat(alarmaDePartidas("PARTIDA_DEVUELTA_REVERSADA")).isPositive();
    }

    @Test
    @DisplayName("concurrencia: la reversa y la autorizacion a la vez no pierden ni duplican el movimiento")
    void reversaYAutorizacionALaVez() {
        for (int vuelta = 0; vuelta < 4; vuelta++) {
            var p = conExcedente();
            resolutor().proponer(p.id(), "pago de mas", tesoreria);
            var autoriza = CompletableFuture.supplyAsync(
                    () -> catchThrowable(() -> resolutor().autorizar(p.id(), "revisado", contabilidad)));
            var reversa = CompletableFuture.supplyAsync(() -> catchThrowable(() -> reversar(p)));

            assertThat(reversa.join()).isNull();
            Throwable rechazo = autoriza.join();
            // Gana una de las dos: o se devolvio y queda anotado, o se anulo y la autorizacion se rechaza.
            if (rechazo == null) {
                assertThat(eventos(p.id())).isEqualTo(1);
                assertThat(marcasDeDevueltaYReversada(p)).isEqualTo(1);
            } else {
                assertThat(rechazo).hasMessageContaining("no esta pendiente");
                assertThat(eventos(p.id())).isZero();
                assertThat(marcasDeDevueltaYReversada(p)).isZero();
            }
            assertThat(saldoDeLaDeuda(p)).isEqualByComparingTo("50.00");
            assertThat(enElFondo(p.caso())).isEqualTo("0.00");
        }
    }

    private ReintegrarAlFondo.Resultado reversar(Partida p) {
        return transaccion.execute(t -> reintegros().reversar(UUID.randomUUID(), UUID.randomUUID(), p.transaccionId()));
    }

    private java.math.BigDecimal saldoDeLaDeuda(Partida p) {
        return dslFixtura
                .fetchOne(
                        "SELECT saldo_actual FROM garantia.deuda_participante WHERE participante_id = ?",
                        p.caso().participante())
                .get(0, java.math.BigDecimal.class);
    }

    private int marcasDeDevueltaYReversada(Partida p) {
        return contar(
                "SELECT count(*) FROM garantia.movimiento_fondo WHERE clave_idempotencia = ?",
                "REVERSADA_DEVUELTA|" + p.transaccionId());
    }

    private long alarmaDePartidas(String tipo) {
        return dslFixtura
                .fetchOne(
                        "SELECT count(*) FROM fn_ops_fondos_de_grupo_con_problema() AS a WHERE a::text LIKE ?",
                        "(" + tipo + ",%")
                .get(0, Long.class);
    }
}
