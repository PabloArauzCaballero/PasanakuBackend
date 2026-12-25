package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.CompraNoEncontrada;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-167 · la entrega con codigo de un solo uso, contra PostgreSQL real con el rol del servicio y el doble declarado de
 * nucleo. El rol del negocio (ADMIN, VENTAS, ATENCION) se prueba en {@link CU167QuienConfirmaTest}.
 */
class CU167EntregarConCodigoTest extends BaseDeCompras {

    private Vista confirmarCon(Vista compra, String codigo) {
        return cu139.confirmarEntrega(
                compra.compraId(), codigo, UUID.randomUUID().toString(), contextoDe(representante));
    }

    private static String distinto(String codigo) {
        return codigo.startsWith("0") ? "1" + codigo.substring(1) : "0" + codigo.substring(1);
    }

    private int intentos(Vista compra) {
        return contar(
                "SELECT max(intentos) FROM publicidad.codigo_de_entrega WHERE compra_a_aliado_id = ?",
                compra.compraId());
    }

    @Test
    @DisplayName(
            "Dada una compra RETENIDA y el código que muestra quien compró · Cuando el negocio lo confirma dos veces con la misma clave · Entonces la compra queda PAGADA y se pagó una sola vez")
    void confirmaYPaga() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        String codigo = codigoDe(compra);
        String clave = UUID.randomUUID().toString();
        var primera = cu139.confirmarEntrega(compra.compraId(), codigo, clave, contextoDe(representante));
        var segunda = cu139.confirmarEntrega(compra.compraId(), codigo, clave, contextoDe(representante));
        assertThat(List.of(primera.estado(), segunda.estado())).containsOnly("PAGADA");
        assertThat(nucleo.pagos).hasSize(1);
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.compra_a_aliado WHERE id = ? AND entregada_por = ? AND entregada_en IS NOT NULL",
                        compra.compraId(),
                        representante))
                .isEqualTo(1);
        System.out.println("IDEMPOTENCIA | confirmarEntrega x2 misma clave -> " + primera.estado() + "/"
                + segunda.estado() + " pagos en nucleo=" + nucleo.pagos.size());
    }

    @Test
    @DisplayName(
            "Dado un código vigente que la persona muestra · Cuando el negocio lo escanea como QR o lo escribe con espacios · Entonces la entrega se confirma y el código no queda guardado en la base")
    void formasDelCodigo() {
        Vista porQr = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        var emitido = cu139.emitirCodigo(porQr.compraId(), contextoDe(comprador));
        assertThat(emitido.codigo()).matches("\\d{8}");
        assertThat(emitido.toString()).doesNotContain(emitido.codigo());
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.codigo_de_entrega WHERE compra_a_aliado_id = ? AND codigo_hash LIKE '%' || ? || '%'",
                        porQr.compraId(), emitido.codigo()))
                .isZero();
        assertThat(confirmarCon(porQr, emitido.contenidoQr()).estado()).isEqualTo("PAGADA");

        Vista conEspacios = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        String codigo = codigoDe(conEspacios);
        assertThat(confirmarCon(conEspacios, codigo.substring(0, 4) + " " + codigo.substring(4))
                        .estado())
                .isEqualTo("PAGADA");
    }

    @Test
    @DisplayName(
            "Dado un código vigente · Cuando el negocio ingresa uno distinto cinco veces · Entonces el código queda bloqueado, la compra sigue RETENIDA y el correcto ya no sirve")
    void bloqueaALosCinco() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        String codigo = codigoDe(compra);
        for (int i = 1; i <= 4; i++) {
            int restantes = 5 - i;
            assertThatThrownBy(() -> confirmarCon(compra, distinto(codigo)))
                    .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                        assertThat(e.codigo().valor()).isEqualTo("AP-CU167-02");
                        assertThat(e.detalle()).containsEntry("intentosRestantes", restantes);
                    });
        }
        assertThatThrownBy(() -> confirmarCon(compra, distinto(codigo)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU167-04"));
        assertThatThrownBy(() -> confirmarCon(compra, codigo))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU167-04"));
        assertThat(intentos(compra)).as("el rechazo confirma el intento").isEqualTo(5);
        assertThat(estado(compra.compraId())).isEqualTo("RETENIDA");
        assertThat(nucleo.pagos).isEmpty();

        // Con uno nuevo si se entrega: el bloqueo es del codigo, no de la compra.
        assertThat(confirmarCon(compra, codigoDe(compra)).estado()).isEqualTo("PAGADA");
    }

    @Test
    @DisplayName(
            "Dado un código que ya se usó · Cuando alguien lo ingresa en otra compra del mismo negocio · Entonces se rechaza y esa compra no cambia")
    void usadoNoSirveEnOtra() {
        Vista una = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        Vista otra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        var emitido = cu139.emitirCodigo(una.compraId(), contextoDe(comprador));
        confirmarCon(una, emitido.codigo());
        assertThatThrownBy(() -> confirmarCon(otra, emitido.codigo()))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU167-03"));
        codigoDe(otra);
        assertThatThrownBy(() -> confirmarCon(otra, emitido.contenidoQr()))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU167-02"));
        assertThat(estado(otra.compraId())).isEqualTo("RETENIDA");
        assertThat(nucleo.pagos).hasSize(1);
    }

    @Test
    @DisplayName("rechaza un código vencido, uno reemplazado por otro y la confirmación sin código (AP-CU167-03 / 02)")
    void vencidoAnuladoOAusente() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        for (String sinCodigo : new String[] {null, "", "12345678"}) {
            assertThatThrownBy(() -> confirmarCon(compra, sinCodigo))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU167-03"));
        }
        String viejo = codigoDe(compra);
        String nuevo = codigoDe(compra);
        if (!viejo.equals(nuevo)) {
            assertThatThrownBy(() -> confirmarCon(compra, viejo))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU167-02"));
        }
        // La vigencia no se puede mover desde el servicio (R-PUB-20): la fixtura lo hace como dueno, sin el trigger.
        dslFixtura.transaction(t -> {
            t.dsl().execute("SET LOCAL session_replication_role = replica");
            t.dsl()
                    .execute(
                            "UPDATE publicidad.codigo_de_entrega SET emitido_en = now() - interval '11 minutes', vence_en = now() - interval '1 minute' WHERE compra_a_aliado_id = ? AND anulado_en IS NULL",
                            compra.compraId());
        });
        assertThatThrownBy(() -> confirmarCon(compra, nuevo))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU167-03"));
        assertThat(estado(compra.compraId())).isEqualTo("RETENIDA");
    }

    @Test
    @DisplayName(
            "Dada una compra a la que le quedan dos minutos de retención · Cuando quien compró pide el código · Entonces el código vence con la compra, y una compra vencida ya no lo emite")
    void noPasaDelVencimientoDeLaCompra() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        dslFixtura.execute(
                "UPDATE publicidad.compra_a_aliado SET expira_en = now() + interval '2 minutes' WHERE id = ?",
                compra.compraId());
        var emitido = cu139.emitirCodigo(compra.compraId(), contextoDe(comprador));
        assertThat(Duration.between(java.time.OffsetDateTime.now(), emitido.venceEn()))
                .isLessThanOrEqualTo(Duration.ofMinutes(2));
        dslFixtura.execute(
                "UPDATE publicidad.compra_a_aliado SET expira_en = now() - interval '1 minute' WHERE id = ?",
                compra.compraId());
        assertThatThrownBy(() -> cu139.emitirCodigo(compra.compraId(), contextoDe(comprador)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU167-01"));
    }

    @Test
    @DisplayName("rechaza que el código lo pida alguien que no compró: ni el negocio ni otra persona (404)")
    void soloQuienCompro() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        for (UUID ajeno : List.of(representante, fixtura.usuario())) {
            assertThatThrownBy(() -> cu139.emitirCodigo(compra.compraId(), contextoDe(ajeno)))
                    .isInstanceOf(CompraNoEncontrada.class);
        }
        cu139.cancelar(compra.compraId(), UUID.randomUUID().toString(), contextoDe(comprador));
        assertThatThrownBy(() -> cu139.emitirCodigo(compra.compraId(), contextoDe(comprador)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU167-01"));
    }

    @Test
    @DisplayName("concurrencia: diez personas confirman a la vez con el mismo código y se paga una sola vez (R-PUB-08)")
    void confirmacionesSimultaneas() throws Exception {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        String codigo = codigoDe(compra);
        var listo = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(10);
        List<Future<String>> futuros = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            futuros.add(hilos.submit(() -> {
                listo.await();
                return confirmarCon(compra, codigo).estado();
            }));
        }
        listo.countDown();
        for (var f : futuros) {
            assertThat(f.get()).isEqualTo("PAGADA");
        }
        hilos.shutdown();
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.codigo_de_entrega WHERE compra_a_aliado_id = ? AND usado_en IS NOT NULL",
                        compra.compraId()))
                .isEqualTo(1);
        assertThat(nucleo.clavesDePago).as("una sola clave hacia nucleo").containsOnly(nucleo.clavesDePago.get(0));
        assertThat(nucleo.pagos).hasSize(1);
    }

    @Test
    @DisplayName(
            "Dada una entrega confirmada con núcleo caído · Cuando núcleo vuelve y corre el trabajo programado · Entonces la compra queda PAGADA sin que nadie la repita")
    void pagosPendientes() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        nucleo.alPagar = BilleteraDeCompras.Resultado.NO_DISPONIBLE;
        assertThatThrownBy(() -> confirmarCon(compra, codigoDe(compra))).isInstanceOf(BilleteraNoDisponible.class);
        assertThat(estado(compra.compraId())).isEqualTo("ENTREGA_CONFIRMADA");

        String claveDeEsta = nucleo.clavesDePago.get(0);
        int pedidos = nucleo.clavesDePago.size();
        cu139.retomar(500);
        assertThat(nucleo.clavesDePago)
                .as("todavia es reciente: la esta terminando quien la confirmo")
                .filteredOn(claveDeEsta::equals)
                .hasSize(pedidos);
        adelanto = Duration.ofMinutes(2);
        cu139.retomar(500);
        assertThat(estado(compra.compraId())).as("nucleo sigue caido").isEqualTo("ENTREGA_CONFIRMADA");
        nucleo.alPagar = BilleteraDeCompras.Resultado.HECHO;
        adelanto = Duration.ofMinutes(4);
        cu139.retomar(500);
        assertThat(estado(compra.compraId())).isEqualTo("PAGADA");
        // Otras pruebas de la misma base dejan entregas pendientes: se mira la clave de ESTA compra.
        assertThat(nucleo.clavesDePago).filteredOn(claveDeEsta::equals).hasSizeGreaterThanOrEqualTo(2);
        System.out.println("CAIDA | nucleo NO_DISPONIBLE -> ENTREGA_CONFIRMADA; el trabajo la termina -> PAGADA con la"
                + " misma clave hacia nucleo");
    }

    @Test
    @DisplayName("rechaza la base una entrega confirmada sin código usado (R-PUB-21) y dos códigos vigentes (R-PUB-20)")
    void laBaseLoExige() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        assertThat(rechazaLaBase(
                        "UPDATE publicidad.compra_a_aliado SET estado = 'ENTREGA_CONFIRMADA', entregada_en = now(), entregada_por = ? WHERE id = ?",
                        representante,
                        compra.compraId()))
                .contains("R-PUB-21");
        String codigo = codigoDe(compra);
        assertThat(rechazaLaBase(
                        "INSERT INTO publicidad.codigo_de_entrega (compra_a_aliado_id, codigo_hash, emitido_en, vence_en, intentos) VALUES (?, repeat('a', 64), now(), now() + interval '1 minute', 0)",
                        compra.compraId()))
                .contains("uq_codigo_de_entrega_vigente");
        confirmarCon(compra, codigo);
        assertThat(rechazaLaBase(
                        "UPDATE publicidad.codigo_de_entrega SET usado_en = NULL WHERE compra_a_aliado_id = ?",
                        compra.compraId()))
                .contains("R-PUB-20");
    }
}
