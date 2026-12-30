package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.AplicarLaCoberturaDelFondo;
import bo.aportaya.aportes.aplicacion.AplicarLaCoberturaDelFondo.Cobertura;
import bo.aportaya.aportes.aplicacion.AplicarLaCoberturaDelFondo.Resultado;
import bo.aportaya.aportes.aplicacion.AvisarReposicionPagada;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.CrearLaCuotaDelFondo;
import bo.aportaya.aportes.aplicacion.DescontarLaCompensacion;
import bo.aportaya.aportes.infraestructura.CoberturaEnLaCuotaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.RecaudoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-056 · la cuota que el fondo cubrio no se cobra otra vez, y lo que se le debe al fondo se cobra una sola. */
class CU21CoberturaDelFondoTest extends BaseDeAportes {

    private final CoberturaEnLaCuotaRepositorio coberturas = new CoberturaEnLaCuotaRepositorio();
    private final ObligacionRepositorio obligaciones = new ObligacionRepositorio();

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private AplicarLaCoberturaDelFondo caso() {
        return new AplicarLaCoberturaDelFondo(
                new Datos(dsl),
                obligaciones,
                coberturas,
                new RecaudoRepositorio(),
                consumidos,
                new Outbox("aportes"),
                Reloj.delSistema());
    }

    private Resultado aplicar(Cobertura c) {
        return transaccion.execute(t -> caso().aplicar(c));
    }

    private static Cobertura cobertura(UUID obligacionId, UUID grupoId, String monto) {
        return new Cobertura(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                grupoId,
                obligacionId,
                UUID.randomUUID(),
                Dinero.de(monto, Moneda.BOB));
    }

    private void pagar(UUID obligacionId, String monto, String clave, UUID usuario, boolean periodoAbierto) {
        transaccion.execute(t -> cobroCU.acreditar(
                new EntradaCobro(
                        clave,
                        obligacionId,
                        Dinero.de(monto, Moneda.BOB),
                        Dinero.de("0.00", Moneda.BOB),
                        "BILLETERA_MOVIL",
                        "ref-" + clave,
                        Optional.empty(),
                        periodoAbierto),
                contextoDe(usuario)));
    }

    private String cuota(UUID id) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT concat_ws(' ', estado, monto_pagado, monto_cubierto_garantia, saldo_pendiente)
                          FROM aportes.obligacion_aporte WHERE id = ?
                        """,
                        id)
                .get(0, String.class);
    }

    private UUID reposicionDe(UUID cuotaId) {
        return coberturas.reposicionDe(dslFixtura, cuotaId).orElseThrow();
    }

    private int eventos(String tipo) {
        return contar("SELECT count(*) FROM aportes.evento_dominio WHERE tipo = ?", tipo);
    }

    @Test
    @DisplayName("cuadre: la cuota cubierta no admite otro pago y nace la reposicion por lo cubierto")
    void cubre_yNoSePagaDosVeces() {
        var usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);

        assertThat(aplicar(cobertura(o.id(), o.grupoId(), "500.00"))).isEqualTo(Resultado.CUBIERTA);

        assertThat(cuota(o.id())).isEqualTo("CUBIERTO_POR_GARANTIA 0.00 500.00 0.00");
        assertThat(cuota(reposicionDe(o.id()))).isEqualTo("PENDIENTE 0.00 0.00 500.00");
        assertThatThrownBy(() -> pagar(o.id(), "500.00", "doble", usuario, true))
                .isInstanceOf(ErrorDeDominio.class);
        assertThat(cuota(o.id())).isEqualTo("CUBIERTO_POR_GARANTIA 0.00 500.00 0.00");
    }

    @Test
    @DisplayName("evento duplicado: el mismo aviso, o republicado con otro id, cubre una sola vez")
    void repetido() {
        var o = fixtura.obligacion(fixtura.usuario(), "500.00", -10);
        var aviso = cobertura(o.id(), o.grupoId(), "500.00");

        aplicar(aviso);

        assertThat(aplicar(aviso)).isEqualTo(Resultado.DUPLICADO);
        assertThat(aplicar(cobertura(o.id(), o.grupoId(), "500.00"))).isEqualTo(Resultado.DUPLICADO);
        assertThat(contar("SELECT count(*) FROM aportes.obligacion_aporte WHERE obligacion_origen_id = ?", o.id()))
                .isEqualTo(1);
        assertThat(eventos("aportes.cobertura_sobrante")).isZero();
    }

    @Test
    @DisplayName("concurrencia: cubrir y pagar la misma cuota a la vez nunca la cobra dos veces")
    void carrera() throws Exception {
        for (int i = 0; i < 8; i++) {
            var usuario = fixtura.usuario();
            var o = fixtura.obligacion(usuario, "500.00", -10);
            var salida = new CountDownLatch(1);
            var cubre = CompletableFuture.runAsync(() -> {
                esperar(salida);
                aplicar(cobertura(o.id(), o.grupoId(), "500.00"));
            });
            String clave = "carrera-" + i;
            var paga = CompletableFuture.runAsync(() -> {
                esperar(salida);
                pagar(o.id(), "500.00", clave, usuario, true);
            });
            salida.countDown();
            cubre.get();
            boolean pago = paga.handle((r, fallo) -> fallo == null).get();

            if (pago) {
                // Pago primero: la cobertura entera sobra y se avisa para que vuelva al fondo.
                assertThat(cuota(o.id())).isEqualTo("PAGADO 500.00 0.00 0.00");
                assertThat(coberturas.reposicionDe(dslFixtura, o.id())).isEmpty();
                assertThat(contar(
                                """
                                SELECT count(*) FROM aportes.evento_dominio
                                 WHERE tipo = 'aportes.cobertura_sobrante' AND payload->>'obligacionId' = ?
                                """,
                                o.id().toString()))
                        .isEqualTo(1);
            } else {
                assertThat(cuota(o.id())).isEqualTo("CUBIERTO_POR_GARANTIA 0.00 500.00 0.00");
                assertThat(cuota(reposicionDe(o.id()))).isEqualTo("PENDIENTE 0.00 0.00 500.00");
            }
        }
    }

    private static void esperar(CountDownLatch salida) {
        try {
            salida.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("cuadre: con un pago parcial previo, cubre lo que falta y devuelve el resto al fondo")
    void parcial() {
        var usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        pagar(o.id(), "200.00", "parte", usuario, true);

        assertThat(aplicar(cobertura(o.id(), o.grupoId(), "500.00"))).isEqualTo(Resultado.CUBIERTA_CON_SOBRANTE);

        assertThat(cuota(o.id())).isEqualTo("CUBIERTO_POR_GARANTIA 200.00 300.00 0.00");
        assertThat(cuota(reposicionDe(o.id()))).isEqualTo("PENDIENTE 0.00 0.00 300.00");
        assertThat(dslFixtura
                        .fetchOne(
                                """
                                SELECT payload->>'monto' FROM aportes.evento_dominio
                                 WHERE tipo = 'aportes.cobertura_sobrante'
                                """)
                        .get(0, String.class))
                .isEqualTo("200.00");
    }

    @Test
    @DisplayName("cuadre: la reposicion se paga con el periodo ya cerrado y avisa de que cuota era, una vez")
    void pagaLaReposicion() {
        var usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        aplicar(cobertura(o.id(), o.grupoId(), "500.00"));
        UUID reposicion = reposicionDe(o.id());

        pagar(reposicion, "500.00", "repone", usuario, false);

        var avisar =
                new AvisarReposicionPagada(new Datos(dsl), obligaciones, coberturas, consumidos, new Outbox("aportes"));
        var aplicada = new AvisarReposicionPagada.Aplicada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                reposicion,
                UUID.randomUUID(),
                UUID.randomUUID(),
                Dinero.de("500.00", Moneda.BOB));
        Boolean hecho1 = transaccion.execute(t -> avisar.avisar(aplicada));
        assertThat(hecho1).isTrue();
        Boolean hecho2 = transaccion.execute(t -> avisar.avisar(aplicada));
        assertThat(hecho2).isFalse();
        assertThat(eventos("aportes.reposicion_pagada")).isEqualTo(1);
        assertThat(cuota(reposicion)).startsWith("PAGADO 500.00");
    }

    @Test
    @DisplayName("cuadre: lo compensado al cierre del fondo ya no se le cobra a la persona, ni repetido")
    void compensada() {
        var usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        aplicar(cobertura(o.id(), o.grupoId(), "500.00"));
        var caso = new DescontarLaCompensacion(new Datos(dsl), obligaciones, coberturas, consumidos);
        var aviso = new DescontarLaCompensacion.Compensada(
                UUID.randomUUID(), UUID.randomUUID(), o.id(), Dinero.de("120.00", Moneda.BOB));

        Boolean hecho3 = transaccion.execute(t -> caso.descontar(aviso));
        assertThat(hecho3).isTrue();
        Boolean hecho4 = transaccion.execute(t -> caso.descontar(aviso));
        assertThat(hecho4).isFalse();

        assertThat(cuota(reposicionDe(o.id()))).isEqualTo("PENDIENTE 0.00 120.00 380.00");
    }

    @Test
    @DisplayName("evento duplicado: el aporte al fondo nace como concepto aparte una sola vez y avisa su cobro")
    void aporteAlFondo() {
        var usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        var datos = dslFixtura.fetchOne(
                "SELECT periodo_id, cupo_id, participante_id FROM aportes.obligacion_aporte WHERE id = ?", o.id());
        var cuotaDelFondo = new CrearLaCuotaDelFondo(new Datos(dsl), coberturas, consumidos);
        var aviso = new CrearLaCuotaDelFondo.Calculado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                o.grupoId(),
                datos.get(0, UUID.class),
                datos.get(1, UUID.class),
                datos.get(2, UUID.class),
                Dinero.de("10.00", Moneda.BOB),
                LocalDate.of(2027, 1, 5),
                LocalDate.of(2027, 1, 8));

        Boolean primera = transaccion.execute(t -> cuotaDelFondo.crear(aviso));
        Boolean segunda = transaccion.execute(t -> cuotaDelFondo.crear(aviso));

        assertThat(primera).isTrue();
        assertThat(segunda).isFalse();
        UUID delFondo = dslFixtura
                .fetchOne(
                        "SELECT id FROM aportes.obligacion_aporte WHERE grupo_id = ? AND tipo = ?",
                        o.grupoId(),
                        CoberturaEnLaCuotaRepositorio.APORTE_AL_FONDO)
                .get(0, UUID.class);
        assertThat(cuota(o.id())).isEqualTo("PENDIENTE 0.00 0.00 500.00");
        pagar(delFondo, "10.00", "al-fondo", usuario, true);

        var avisos =
                new AvisarReposicionPagada(new Datos(dsl), obligaciones, coberturas, consumidos, new Outbox("aportes"));
        var aplicada = new AvisarReposicionPagada.Aplicada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                delFondo,
                UUID.randomUUID(),
                UUID.randomUUID(),
                Dinero.de("10.00", Moneda.BOB));
        Boolean avisado = transaccion.execute(t -> avisos.avisarAporte(aplicada));
        Boolean repetido = transaccion.execute(t -> avisos.avisarAporte(aplicada));

        assertThat(avisado).isTrue();
        assertThat(repetido).isFalse();
        assertThat(eventos(AvisarReposicionPagada.APORTE_PAGADO)).isEqualTo(1);
    }
}
