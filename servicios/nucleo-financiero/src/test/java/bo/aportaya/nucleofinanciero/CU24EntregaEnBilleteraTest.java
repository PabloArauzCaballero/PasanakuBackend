package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeEntregas;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeEntregas.Resultado;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeReembolsos;
import bo.aportaya.nucleofinanciero.aplicacion.ReembolsoEjecutado;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.AporteAplicadoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.EntregasSinBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * La entrega saca el pozo de la billetera del grupo. Antes solo bajaba el mayor, y un reembolso posterior se pagaba con plata
 * que ya habia salido. El productor ({@code entregas}) es un doble de contrato. Datos sinteticos.
 */
class CU24EntregaEnBilleteraTest extends BaseDeAportes {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static ConsumoDeEntregas entregas;
    private static ConsumoDeAsientos soloAsiento;
    private static ConsumoDeReembolsos reembolsos;

    @BeforeAll
    static void armarEntregas() {
        String s = UUID.randomUUID().toString().substring(0, 6);
        contable.cuentaDeMovimiento("CU.BOB." + s, "ACTIVO", "DEUDORA", "BOB");
        contable.cuentaDeMovimiento("FG.BOB." + s, "PASIVO", "ACREEDORA", "BOB");
        MAPEO.put("POZO_GRUPO.BOB", MAPEO.get("SALDO_GRUPOS.BOB")); // la misma cuenta, como en application.yml
        MAPEO.put("DESEMBOLSO_CONFIRMADO.BOB", "CU.BOB." + s);
        MAPEO.put("FONDO_DE_GARANTIA.BOB", "FG.BOB." + s);
        CuentasLogicas logicas = (l, m) -> Optional.ofNullable(MAPEO.get(l + "." + m.name()));
        var registrar = new CU24RegistrarAsiento(
                new CuentaContableRepositorio(),
                new AsientoRepositorio(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema());
        soloAsiento = new ConsumoDeAsientos(
                new Datos(dsl), registrar, new AsientoRepositorio(), new CuentaContableRepositorio(), logicas);
        entregas = new ConsumoDeEntregas(
                new Datos(dsl),
                soloAsiento,
                new AsientoRepositorio(),
                new CuentaContableRepositorio(),
                logicas,
                new CuentaBilleteraRepositorio(),
                new DestinoRepositorio(),
                new EntregasSinBilleteraRepositorio(),
                libroReal,
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                puente);
        reembolsos = new ConsumoDeReembolsos(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                libroReal,
                new AporteAplicadoRepositorio(),
                registrar,
                new AsientoRepositorio(),
                new CuentaContableRepositorio(),
                Reloj.delSistema());
    }

    private static EventoRecibido entrega(UUID entregaId, UUID grupo, String neto, String alFondo) {
        BigDecimal bolsa = new BigDecimal(neto).add(new BigDecimal(alFondo));
        var carga = JSON.createObjectNode().put("entregaId", entregaId.toString());
        if (grupo != null) {
            carga.put("grupoId", grupo.toString());
        }
        var partidas = carga.putObject("asiento")
                .put("origenTipo", "ENTREGA")
                .put("origenId", entregaId.toString())
                .putArray("partidas");
        partida(partidas.addObject(), "POZO_GRUPO", bolsa.toPlainString(), "0.00");
        partida(partidas.addObject(), "DESEMBOLSO_CONFIRMADO", "0.00", neto);
        if (new BigDecimal(alFondo).signum() > 0) {
            partida(partidas.addObject(), "FONDO_DE_GARANTIA", "0.00", alFondo);
        }
        return new EventoRecibido(UUID.randomUUID(), ConsumoDeEntregas.TIPO_DE_EVENTO, UUID.randomUUID(), carga);
    }

    private static void partida(
            com.fasterxml.jackson.databind.node.ObjectNode p, String cuenta, String debe, String haber) {
        p.put("cuenta", cuenta).put("debe", debe).put("haber", haber).put("moneda", "BOB");
    }

    /** Con {@code svc_nucleo_financiero} y sus politicas de fila, no con el dueño de la base. */
    private static <T> T conRolReal(java.util.function.Supplier<T> accion) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_nucleo_financiero");
            return accion.get();
        });
    }

    private static ConsumoDeEntregas.Salida entregar(EventoRecibido e) {
        return conRolReal(() -> entregas.procesar(e));
    }

    private static java.util.List<UUID> sinBilletera() {
        return conRolReal(() -> entregas.sinBilletera(1000));
    }

    private Aporte conPozo(String cuota) {
        var a = aporte("1000.00");
        procesar(cobrado(a, cuota));
        return a;
    }

    private int asientosDe(UUID entregaId) {
        return contar("SELECT count(*) FROM nucleo_financiero.asiento_contable WHERE origen_id = ?", entregaId);
    }

    private static ReembolsoEjecutado reembolso(
            bo.aportaya.nucleofinanciero.aplicacion.AporteCobrado cobro, String monto) {
        return new ReembolsoEjecutado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                cobro.pagoId(),
                cobro.obligacionId(),
                cobro.grupoId(),
                Dinero.de(monto, Moneda.BOB),
                cobro.canal());
    }

    @Test
    @DisplayName("cuota, entrega y reembolso: el reembolso no se paga con la plata que ya se entrego")
    void elReembolsoNoUsaPlataEntregada() {
        var a = aporte("1000.00");
        var cobro = cobrado(a, "500.00");
        procesar(cobro);
        entregar(entrega(UUID.randomUUID(), a.grupo(), "500.00", "0.00"));

        Throwable rechazo =
                catchThrowable(() -> transaccion.execute(t -> reembolsos.procesar(reembolso(cobro, "200.00"))));

        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("500.00");
        assertThat(rechazo).isNotNull();
        assertThat(codigo(rechazo)).isEqualTo("AP-CU12-01");
    }

    @Test
    @DisplayName(
            "billetera y mayor bajan lo mismo, enlazados; el mismo evento, u otro por la misma entrega, no repite nada")
    void unaSolaVez() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        BigDecimal mayorAntes = saldoDelMayor(MAPEO.get("POZO_GRUPO.BOB"));
        var evento = entrega(id, a.grupo(), "300.00", "0.00");

        var primera = entregar(evento);
        var segunda = entregar(evento);
        var otroMensaje = entregar(entrega(id, a.grupo(), "300.00", "0.00"));

        assertThat(primera.resultado()).isEqualTo(Resultado.APLICADA);
        assertThat(segunda.resultado()).isEqualTo(Resultado.YA_APLICADA);
        assertThat(otroMensaje.resultado()).isEqualTo(Resultado.YA_APLICADA);
        assertThat(asientosDe(id)).isEqualTo(1);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("200.00");
        assertThat(saldoDelMayor(MAPEO.get("POZO_GRUPO.BOB")).subtract(mayorAntes))
                .isEqualByComparingTo("-300.00");
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE id = ? AND asiento_contable_id = ? AND tipo = 'ENTREGA_DE_FONDO' AND monto_total = 300",
                        primera.transaccionId().orElseThrow(),
                        primera.asientoId().orElseThrow()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("entrega que repone el fondo: el grupo baja la bolsa entera y el fondo sube su parte")
    void conReposicionDelFondo() {
        var a = conPozo("500.00");
        entregar(entrega(UUID.randomUUID(), a.grupo(), "450.00", "50.00"));

        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        UUID fondo = new DestinoRepositorio()
                .cuentaDelFondoDelGrupoEn(dsl, a.grupo(), "BOB")
                .orElseThrow();
        assertThat(saldoDelLibro(fondo)).isEqualByComparingTo("50.00");
    }

    @Test
    @DisplayName("si la cuota todavia no llego, no queda ni asiento ni movimiento; al llegar, el reintento entra")
    void sinPozoTodavia() {
        var a = aporte("1000.00");
        UUID id = UUID.randomUUID();
        var evento = entrega(id, a.grupo(), "500.00", "0.00");

        Throwable rechazo = catchThrowable(() -> entregar(evento));
        assertThat(codigo(rechazo)).isEqualTo("AP-CU12-01");
        assertThat(asientosDe(id)).isZero();
        assertThat(marcas(evento.eventoId())).isZero();

        procesar(cobrado(a, "500.00"));
        assertThat(entregar(evento).resultado()).isEqualTo(Resultado.APLICADA);
        assertThat(asientosDe(id)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "entrega vieja, con asiento y sin movimiento: se completa una vez, enlazada a su asiento, sin asiento nuevo")
    void completaLasViejas() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        UUID asiento = transaccion
                .execute(t -> soloAsiento.procesar(entrega(id, a.grupo(), "500.00", "0.00")))
                .asientoId()
                .orElseThrow();
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("500.00");
        assertThat(sinBilletera()).contains(asiento);

        assertThat(conRolReal(() -> entregas.completar(asiento)).resultado()).isEqualTo(Resultado.APLICADA);
        assertThat(conRolReal(() -> entregas.completar(asiento)).resultado()).isEqualTo(Resultado.YA_APLICADA);

        assertThat(sinBilletera()).doesNotContain(asiento);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        assertThat(asientosDe(id)).isEqualTo(1);
    }

    @Test
    @DisplayName("una entrega cuyo asiento apunta al movimiento, y no a la entrega, no se toma por faltante")
    void conOtroEnlace() {
        var a = conPozo("500.00");
        var hecha = entregar(entrega(UUID.randomUUID(), a.grupo(), "100.00", "0.00"));
        UUID apuntaAlMovimiento = transaccion
                .execute(t -> soloAsiento.procesar(
                        entrega(hecha.transaccionId().orElseThrow(), a.grupo(), "100.00", "0.00")))
                .asientoId()
                .orElseThrow();
        assertThat(sinBilletera()).doesNotContain(apuntaAlMovimiento);
    }

    @Test
    @DisplayName("evento viejo sin grupo: se asienta igual y no se adivina la billetera")
    void sinGrupo() {
        UUID id = UUID.randomUUID();
        assertThat(entregar(entrega(id, null, "10.00", "0.00")).resultado()).isEqualTo(Resultado.SIN_GRUPO);
        assertThat(asientosDe(id)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia: entrega y reembolso a la vez por el mismo pozo; gana uno solo y nunca queda en negativo")
    void entregaYReembolsoALaVez() {
        for (int i = 0; i < 20; i++) {
            var a = aporte("1000.00");
            var cobro = cobrado(a, "500.00");
            procesar(cobro);
            var evento = entrega(UUID.randomUUID(), a.grupo(), "500.00", "0.00");

            var uno = CompletableFuture.supplyAsync(() -> catchThrowable(() -> entregar(evento)));
            var otro = CompletableFuture.supplyAsync(() ->
                    catchThrowable(() -> transaccion.execute(t -> reembolsos.procesar(reembolso(cobro, "500.00")))));

            var fallos = java.util.stream.Stream.of(uno.join(), otro.join())
                    .filter(java.util.Objects::nonNull)
                    .toList();
            assertThat(fallos).singleElement().satisfies(f -> assertThat(codigo(f))
                    .isEqualTo("AP-CU12-01"));
            assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        }
    }

    @Test
    @DisplayName("la base no admite una segunda salida por la misma entrega, aunque la clave sea otra")
    void laBaseLoSostiene() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        var hecha = entregar(entrega(id, a.grupo(), "100.00", "0.00"));
        Throwable rechazo = catchThrowable(() -> dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.transaccion_billetera
                    (tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal, clave_idempotencia, hash_registro)
                SELECT tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal, 'otra-clave-' || id, hash_registro
                  FROM nucleo_financiero.transaccion_billetera WHERE id = ?
                """,
                hecha.transaccionId().orElseThrow()));
        assertThat(rechazo).hasStackTraceContaining("uq_tx_entrega_origen");
    }
}
