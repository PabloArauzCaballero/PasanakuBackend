package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.DobleDeNucleo.Ligada;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.EntradaCompra;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-139 · toda compra se confirma con el segundo factor. Decide nucleo (aca, su DOBLE con el contrato de E1: la evidencia
 * vale para UNA publicacion, UNA clave y UN importe, una sola vez); publicidad la pasa y traduce la respuesta.
 */
class CU139ConfirmacionDeCompraTest extends BaseDeCompras {

    private static final String EVIDENCIA = "evidencia-sintetica-de-prueba";

    @BeforeEach
    void exigirla() {
        nucleo.exigeConfirmacion = true;
    }

    private Vista comprarCon(String clave, String evidencia) {
        return cu139.comprar(
                new EntradaCompra(
                        oferta,
                        billetera,
                        new BigDecimal("120.00"),
                        "BOB",
                        Optional.empty(),
                        Optional.ofNullable(evidencia)),
                clave,
                contextoDe(comprador));
    }

    private void rechazada(String clave, String evidencia, String codigo) {
        assertThatThrownBy(() -> comprarCon(clave, evidencia))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo(codigo));
        assertThat(estadoPorClave(clave)).isEqualTo("RECHAZADA");
        assertThat(stockReservado(oferta)).as("la unidad vuelve a la venta").isZero();
        assertThat(nucleo.retenciones).as("sin saldo apartado").isEmpty();
    }

    @Test
    @DisplayName(
            "rechaza una compra sin la confirmación con segundo factor: AP-CU13-12, sin saldo apartado ni stock tomado")
    void sinEvidencia() {
        String clave = UUID.randomUUID().toString();
        rechazada(clave, null, "AP-CU13-12");
        rechazada(clave, " ", "AP-CU13-12");
        nucleo.evidencias.put(EVIDENCIA, new Ligada(oferta, clave, "120.00"));
        assertThat(comprarCon(clave, EVIDENCIA).estado())
                .as("la misma clave sirve al confirmar")
                .isEqualTo("RETENIDA");
        assertThat(stockReservado(oferta)).isEqualTo(1);
        assertThat(nucleo.retenciones).hasSize(1);
    }

    @Test
    @DisplayName(
            "Dada una compra sin la confirmación con segundo factor · Cuando llega a núcleo, que es quien sabe si la exige · Entonces publicidad pasa su respuesta")
    void convivencia() {
        nucleo.exigeConfirmacion = false;
        assertThat(comprarCon(UUID.randomUUID().toString(), null).estado()).isEqualTo("RETENIDA");
    }

    @Test
    @DisplayName("concurrencia: confirmar dos veces a la vez la compra que faltaba confirmar toma una sola unidad")
    void reabrirALaVez() throws Exception {
        String clave = UUID.randomUUID().toString();
        rechazada(clave, null, "AP-CU13-12");
        nucleo.evidencias.put(EVIDENCIA, new Ligada(oferta, clave, "120.00"));
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var a = hilos.submit(() -> comprarCon(clave, EVIDENCIA));
            var b = hilos.submit(() -> comprarCon(clave, EVIDENCIA));
            for (var envio : List.of(a, b)) {
                try {
                    envio.get();
                } catch (ExecutionException perdio) {
                    assertThat(perdio.getCause()).isInstanceOf(ErrorDeNegocio.class);
                }
            }
        }
        assertThat(comprarCon(clave, null).estado()).isEqualTo("RETENIDA");
        assertThat(stockReservado(oferta)).isEqualTo(1);
        assertThat(nucleo.retenciones).hasSize(1);
    }

    @Test
    @DisplayName(
            "rechaza reabrir la compra cuyo saldo llegó tarde y ya se devolvió: no queda apartada con una retención cerrada")
    void reabrirLaQueYaDevolvioSuSaldo() {
        String clave = UUID.randomUUID().toString();
        nucleo.evidencias.put("la-del-lento", new Ligada(oferta, clave, "120.00"));
        nucleo.enElMedio = () -> {
            nucleo.enElMedio = () -> {};
            assertThatThrownBy(() -> comprarCon(clave, null))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-12"));
        };
        assertThatThrownBy(() -> comprarCon(clave, "la-del-lento")).isInstanceOf(ErrorDeNegocio.class);
        assertThat(nucleo.liberaciones).as("el saldo del lento volvio").hasSize(1);

        nucleo.evidencias.put(EVIDENCIA, new Ligada(oferta, clave, "120.00"));
        assertThatThrownBy(() -> comprarCon(clave, EVIDENCIA))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-13"));
        assertThat(estadoPorClave(clave)).isEqualTo("RECHAZADA");
        assertThat(stockReservado(oferta)).isZero();
        assertThat(nucleo.liberaciones).as("y una sola vez").hasSize(1);
        String otra = UUID.randomUUID().toString();
        nucleo.evidencias.put(EVIDENCIA, new Ligada(oferta, otra, "120.00"));
        assertThat(comprarCon(otra, EVIDENCIA).estado())
                .as("empezando de nuevo, compra")
                .isEqualTo("RETENIDA");
    }

    @Test
    @DisplayName("reintento: si el producto se corrigió antes de confirmar, la compra guarda lo que se vende ahora")
    void reabrirCorregido() {
        String clave = UUID.randomUUID().toString();
        rechazada(clave, null, "AP-CU13-12");
        UUID corregida = fixtura.piezaAprobada(anuncianteDe(fixtura.socio("ACTIVO")));
        dslFixtura.execute(
                """
                UPDATE publicidad.pieza_creativa SET anunciante_id =
                       (SELECT c.anunciante_id FROM publicidad.publicacion_comercial p
                          JOIN publicidad.pieza_creativa c ON c.id = p.pieza_creativa_id WHERE p.id = ?)
                 WHERE id = ?
                """,
                oferta,
                corregida);
        dslFixtura.execute(
                "UPDATE publicidad.publicacion_comercial SET pieza_creativa_id = ? WHERE id = ?", corregida, oferta);
        nucleo.evidencias.put(EVIDENCIA, new Ligada(oferta, clave, "120.00"));

        var compra = comprarCon(clave, EVIDENCIA);

        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT pieza_creativa_id FROM publicidad.compra_a_aliado WHERE id = ?",
                                compra.compraId())
                        .get(0, UUID.class))
                .isEqualTo(corregida);
    }

    @Test
    @DisplayName("rechaza reabrir la compra sin confirmar si la oferta se agotó: AP-CU139-03 y no toma stock")
    void reabrirAgotada() {
        String clave = UUID.randomUUID().toString();
        rechazada(clave, null, "AP-CU13-12");
        dslFixtura.execute("UPDATE publicidad.publicacion_comercial SET stock_total = 0 WHERE id = ?", oferta);
        nucleo.evidencias.put(EVIDENCIA, new Ligada(oferta, clave, "120.00"));
        rechazada(clave, EVIDENCIA, "AP-CU139-03");
    }

    @Test
    @DisplayName("rechaza una confirmación vencida, de otra compra o con otro importe: AP-CU13-13, sin saldo apartado")
    void evidenciaQueNoSirve() {
        rechazada(UUID.randomUUID().toString(), "vencida", "AP-CU13-13");
        String clave = UUID.randomUUID().toString();
        nucleo.evidencias.put(EVIDENCIA, new Ligada(oferta, "la-clave-de-otra-compra", "120.00"));
        rechazada(clave, EVIDENCIA, "AP-CU13-13");
        clave = UUID.randomUUID().toString();
        nucleo.evidencias.put(EVIDENCIA, new Ligada(oferta, clave, "12.00"));
        rechazada(clave, EVIDENCIA, "AP-CU13-13");
        clave = UUID.randomUUID().toString();
        nucleo.evidencias.put(EVIDENCIA, new Ligada(UUID.randomUUID(), clave, "120.00"));
        rechazada(clave, EVIDENCIA, "AP-CU13-13");
    }

    @Test
    @DisplayName(
            "reintento idéntico de una compra confirmada devuelve la misma compra sin otra evidencia ni otra retención")
    void reintento() {
        String clave = UUID.randomUUID().toString();
        nucleo.evidencias.put(EVIDENCIA, new Ligada(oferta, clave, "120.00"));
        Vista una = comprarCon(clave, EVIDENCIA);
        Vista otra = comprarCon(clave, null);
        assertThat(una.estado()).isEqualTo("RETENIDA");
        assertThat(otra).isEqualTo(una);
        assertThat(nucleo.retenciones).hasSize(1);
        assertThat(nucleo.apartados).singleElement().satisfies(a -> {
            assertThat(a.publicacionId()).isEqualTo(oferta);
            assertThat(a.claveDeCompra())
                    .as("la clave de la persona, no la derivada")
                    .isEqualTo(clave);
            assertThat(a.toString()).doesNotContain(EVIDENCIA);
        });
    }

    @Test
    @DisplayName("reintento con núcleo caído: la compra queda pendiente y la misma confirmación la termina")
    void nucleoCaido() {
        String clave = UUID.randomUUID().toString();
        nucleo.evidencias.put(EVIDENCIA, new Ligada(oferta, clave, "120.00"));
        nucleo.exigeConfirmacion = false;
        nucleo.alRetener = Resultado.NO_DISPONIBLE;
        assertThatThrownBy(() -> comprarCon(clave, EVIDENCIA)).isInstanceOf(BilleteraNoDisponible.class);
        assertThat(estadoPorClave(clave)).isEqualTo("PENDIENTE_RETENCION");
        nucleo.exigeConfirmacion = true;
        nucleo.alRetener = Resultado.HECHO;
        assertThat(comprarCon(clave, EVIDENCIA).estado()).isEqualTo("RETENIDA");
        assertThat(nucleo.apartados).hasSize(2);
        assertThat(nucleo.apartados.get(1))
                .as("el reintento pide lo mismo, vencimiento incluido: con otro cuerpo nucleo lo rechaza")
                .isEqualTo(nucleo.apartados.get(0));
    }

    @Test
    @DisplayName("rechaza guardar o mostrar la confirmación: no está en ninguna columna de la compra ni en su texto")
    void noSeGuarda() {
        String clave = UUID.randomUUID().toString();
        nucleo.evidencias.put(EVIDENCIA, new Ligada(oferta, clave, "120.00"));
        comprarCon(clave, EVIDENCIA);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT to_jsonb(c)::text FROM publicidad.compra_a_aliado c WHERE clave_idempotencia = ?",
                                clave)
                        .get(0, String.class))
                .doesNotContain(EVIDENCIA);
        assertThat(new EntradaCompra(oferta, billetera, BigDecimal.TEN, "BOB", Optional.empty(), Optional.of(EVIDENCIA))
                        .toString())
                .doesNotContain(EVIDENCIA);
    }

    @Test
    @DisplayName("reintento de una compra RECHAZADA con la misma clave: el mismo 422 que la primera vez, no un 201")
    void repetirUnaRechazada() {
        nucleo.exigeConfirmacion = false;
        nucleo.alRetener = Resultado.SALDO_INSUFICIENTE;
        String clave = UUID.randomUUID().toString();
        for (int vez = 0; vez < 2; vez++) {
            assertThatThrownBy(() -> comprarCon(clave, EVIDENCIA))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-04"));
        }
        assertThat(nucleo.clavesDeRetencion)
                .as("a nucleo se le pregunto una vez")
                .hasSize(1);
    }
}
