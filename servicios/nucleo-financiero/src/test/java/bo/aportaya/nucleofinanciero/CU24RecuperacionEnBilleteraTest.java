package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarRecuperacionDelFondo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldoDelFondo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.Resultado;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.MasaDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Modelo A · el pago de una deuda con el fondo: asiento y billetera juntos, y el saldo del fondo que se le informa a
 * {@code garantia} sumado desde el mayor. Contra PostgreSQL real; datos sinteticos.
 */
class CU24RecuperacionEnBilleteraTest extends BaseDeEntregas {

    private static AsentarRecuperacionDelFondo recuperaciones;
    private static ConsultarSaldoDelFondo saldos;

    @BeforeAll
    static void armarRecuperacion() {
        String s = SufijoUnico.nuevo();
        contable.cuentaDeMovimiento("CQ.BOB." + s, "ACTIVO", "DEUDORA", "BOB");
        MAPEO.put("CAJA_CUSTODIA_POR_LIQUIDAR.BOB", "CQ.BOB." + s);
        CuentasLogicas logicas = (l, m) -> Optional.ofNullable(MAPEO.get(l + "." + m.name()));
        recuperaciones = new AsentarRecuperacionDelFondo(
                new Datos(dsl),
                soloAsiento,
                new CuentaBilleteraRepositorio(),
                new DestinoRepositorio(),
                new CuentasDeSistemaRepositorio(),
                libroReal,
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                puente);
        saldos = new ConsultarSaldoDelFondo(new Datos(dsl), new MasaDelGrupoRepositorio(), logicas);
    }

    private static EventoRecibido abono(UUID pago, UUID deuda, UUID grupo, String monto) {
        var carga = JSON.createObjectNode()
                .put("grupoId", grupo.toString())
                .put("deudaId", deuda.toString())
                .put("pagoId", pago.toString())
                .put("monto", monto)
                .put("moneda", "BOB");
        var partidas = carga.putObject("asiento")
                .put("origenTipo", "COBRO_CXC")
                .put("origenId", pago.toString())
                .putArray("partidas");
        partida(partidas.addObject(), "CAJA_CUSTODIA_POR_LIQUIDAR", monto, "0.00");
        partida(partidas.addObject(), "CUENTA_POR_COBRAR_AL_MOROSO", "0.00", monto);
        return new EventoRecibido(UUID.randomUUID(), AsentarRecuperacionDelFondo.EVENTO, UUID.randomUUID(), carga);
    }

    private static Resultado recuperar(EventoRecibido e) {
        return conRolReal(() -> recuperaciones.procesar(e));
    }

    private BigDecimal segunElMayor(UUID grupo) {
        var ctx = ContextoSesion.de(
                UUID.randomUUID(),
                "SERVICIO_GARANTIA",
                new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> saldos.de(grupo, Moneda.BOB, ctx)).monto();
    }

    /** Un fondo con 80.00 que cubrio 50.00: el libro neto y la billetera quedan en 30.00. */
    private Aporte fondoQueCubrio() {
        var a = conPozo("450.00");
        alFondo(a, "80.00");
        entregar(cobertura(UUID.randomUUID(), a.grupo(), "50.00"));
        return a;
    }

    @Test
    @DisplayName(
            "cuadre: despues de cubrir, el saldo del libro es el de la billetera del fondo, no el de la cuenta sola")
    void saldoNeto() {
        var a = fondoQueCubrio();
        assertThat(segunElMayor(a.grupo()))
                .isEqualByComparingTo("30.00")
                .isEqualByComparingTo(saldoDelFondo(a.grupo()));
    }

    @Test
    @DisplayName("cuadre: el pago de la deuda asienta y mueve la billetera del fondo una sola vez, aunque llegue dos")
    void unaSolaVez() {
        var a = fondoQueCubrio();
        UUID pago = UUID.randomUUID();
        UUID deuda = UUID.randomUUID();
        var evento = abono(pago, deuda, a.grupo(), "20.00");

        assertThat(recuperar(evento)).isEqualTo(Resultado.REGISTRADO);
        assertThat(recuperar(evento)).isEqualTo(Resultado.DUPLICADO);
        assertThat(recuperar(abono(pago, deuda, a.grupo(), "20.00"))).isEqualTo(Resultado.DUPLICADO);

        assertThat(saldoDelFondo(a.grupo()))
                .isEqualByComparingTo("50.00")
                .isEqualByComparingTo(segunElMayor(a.grupo()));
        assertThat(asientosDe(pago)).isEqualTo(1);
        Asentado.exigir(
                dsl,
                dsl.fetchOne(
                                "SELECT id FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = ?",
                                "deuda-abonada:" + pago + ":" + deuda)
                        .get(0, UUID.class));
    }

    @Test
    @DisplayName("concurrencia: el mismo pago por cuatro hilos deja un asiento y un movimiento")
    void carrera() {
        var a = fondoQueCubrio();
        UUID pago = UUID.randomUUID();
        UUID deuda = UUID.randomUUID();
        var fallos = IntStream.range(0, 4)
                .mapToObj(i -> CompletableFuture.supplyAsync(
                        () -> catchThrowable(() -> recuperar(abono(pago, deuda, a.grupo(), "20.00")))))
                .toList()
                .stream()
                .map(CompletableFuture::join)
                .filter(Objects::nonNull)
                .toList();
        assertThat(fallos).isEmpty();
        assertThat(saldoDelFondo(a.grupo())).isEqualByComparingTo("50.00");
        assertThat(asientosDe(pago)).isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre: un mismo pago que salda dos deudas mueve las dos")
    void dosDeudasUnPago() {
        var a = fondoQueCubrio();
        UUID pago = UUID.randomUUID();
        recuperar(abono(pago, UUID.randomUUID(), a.grupo(), "20.00"));
        recuperar(abono(pago, UUID.randomUUID(), a.grupo(), "30.00"));
        assertThat(saldoDelFondo(a.grupo()))
                .isEqualByComparingTo("80.00")
                .isEqualByComparingTo(segunElMayor(a.grupo()));
    }

    @Test
    @DisplayName("cuadre: una partida devuelta sale del fondo a la billetera de quien pago, con su asiento, una vez")
    void partidaDevuelta() {
        var a = fondoQueCubrio();
        UUID partida = UUID.randomUUID();
        var carga = JSON.createObjectNode()
                .put("grupoId", a.grupo().toString())
                .put("partidaId", partida.toString())
                .put("usuarioId", a.usuario().toString())
                .put("bolsillo", "FONDO")
                .put("monto", "10.00")
                .put("moneda", "BOB");
        var partidas = carga.putObject("asiento")
                .put("origenTipo", "AJUSTE")
                .put("origenId", partida.toString())
                .putArray("partidas");
        partida(partidas.addObject(), "FONDO_DEL_GRUPO", "10.00", "0.00");
        partida(partidas.addObject(), "SALDO_USUARIOS", "0.00", "10.00");
        var evento = new EventoRecibido(
                UUID.randomUUID(), AsentarRecuperacionDelFondo.PARTIDA_DEVUELTA, UUID.randomUUID(), carga);

        assertThat(recuperar(evento)).isEqualTo(Resultado.REGISTRADO);
        assertThat(recuperar(evento)).isEqualTo(Resultado.DUPLICADO);

        assertThat(saldoDelFondo(a.grupo()))
                .isEqualByComparingTo("20.00")
                .isEqualByComparingTo(segunElMayor(a.grupo()));
        assertThat(asientosDe(partida)).isEqualTo(1);
        Asentado.exigir(
                dsl,
                dsl.fetchOne(
                                "SELECT id FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = ?",
                                "partida-devuelta:" + partida)
                        .get(0, UUID.class));
        dsl.fetch(
                        """
                        SELECT c.codigo, m.debe, m.haber FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                          JOIN nucleo_financiero.asiento_contable s ON s.id = m.asiento_id
                         WHERE s.origen_id = ?
                        """,
                        partida)
                .forEach(r -> System.out.println(
                        "ASIENTO-PARTIDA-MAYOR " + r.get(0) + " debe=" + r.get(1) + " haber=" + r.get(2)));
    }

    @Test
    @DisplayName("rechaza: el fondo de un grupo no informa ni recibe lo de otro")
    void cadaGrupoLoSuyo() {
        var a = fondoQueCubrio();
        var b = fondoQueCubrio();
        recuperar(abono(UUID.randomUUID(), UUID.randomUUID(), a.grupo(), "20.00"));
        assertThat(segunElMayor(b.grupo())).isEqualByComparingTo("30.00");
        assertThat(saldoDelFondo(b.grupo())).isEqualByComparingTo("30.00");
    }

    @Test
    @DisplayName("rechaza: otra identidad no lee el saldo del fondo")
    void otraIdentidad() {
        var a = fondoQueCubrio();
        var ctx = ContextoSesion.de(
                UUID.randomUUID(),
                "SERVICIO_APORTES",
                new Traza(UUID.randomUUID().toString()));
        assertThat(catchThrowable(() -> transaccion.execute(t -> saldos.de(a.grupo(), Moneda.BOB, ctx))))
                .hasMessageContaining("SERVICIO_GARANTIA");
    }
}
