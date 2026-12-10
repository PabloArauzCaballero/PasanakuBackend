package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision.SalidaDevolucion;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-02 · R-TAR-18 · la devolucion de comision con {@code Idempotency-Key}: la misma clave sobre el mismo devengo es la
 * misma devolucion — mismo id, una sola fila, una sola nota, un solo evento — y con otra peticion se rechaza.
 */
class CU33IdempotenciaTest extends BaseDeTarifas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    /** Un devengo cobrado por Bs 18, con su factura VALIDADA (para que haya nota de credito). */
    private UUID devengoCobrado() {
        UUID tarifario = fixtura.tarifarioVigente("TAR-" + corto());
        UUID hecho = fixtura.hechoGenerador("ENTREGA-" + corto());
        UUID redondeo = fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO");
        UUID concepto = fixtura.conceptoPorcentual(
                tarifario,
                hecho,
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0030",
                null,
                null,
                false,
                false);
        fixtura.activar(tarifario);
        UUID usuario = fixtura.usuario();
        UUID devengo = facturacion.devengoCobrado(concepto, tarifario, usuario, "18.00", "2026-08");
        facturacion.factura(devengo, usuario, facturacion.datosDeFacturacion(usuario), "18.00", "VALIDADA", null);
        return devengo;
    }

    private EntradaDevolucion entrada(UUID devengo, String monto, UUID autorizadaPor, String clave) {
        return new EntradaDevolucion(
                devengo,
                "RECLAMO_PROCEDENTE",
                "Reclamo dado por procedente",
                bob(monto),
                "ABONO_BILLETERA",
                Optional.empty(),
                autorizadaPor,
                clave);
    }

    private SalidaDevolucion devolver(EntradaDevolucion e, ContextoSesion quien) {
        return transaccion.execute(t -> devolverEnDosPasos(e, quien));
    }

    private int filas(UUID devengo) {
        return contar("SELECT count(*)::int FROM tarifas.devolucion_comision WHERE devengo_id = ?", devengo);
    }

    private int notas(UUID devengo) {
        return contar(
                """
                SELECT count(*)::int FROM tarifas.nota_credito_debito n
                  JOIN tarifas.devolucion_comision d ON d.id = n.devolucion_comision_id
                 WHERE d.devengo_id = ?
                """,
                devengo);
    }

    private int eventos(UUID devolucionId) {
        return contar(
                """
                SELECT count(*)::int FROM tarifas.evento_dominio
                 WHERE tipo = 'tarifas.comision_devuelta' AND agregado_id = ?
                """,
                devolucionId);
    }

    @Test
    @DisplayName(
            "reintento en serie: la misma clave dos veces devuelve el mismo devolucionId, una fila, una nota y un evento")
    void reintentoEnSerie() {
        UUID devengo = devengoCobrado();
        ContextoSesion soporte = contextoDe(fixtura.usuario());
        var pedido = entrada(devengo, "10.00", soporte.usuarioId(), "devol-serie-" + corto());

        var primera = devolver(pedido, soporte);
        var segunda = devolver(pedido, soporte);

        assertThat(segunda.devolucionId()).isEqualTo(primera.devolucionId());
        assertThat(segunda.notaCreditoId()).isNotNull().isEqualTo(primera.notaCreditoId());
        assertThat(segunda.cuf()).isEqualTo(primera.cuf());
        assertThat(segunda.devolucionTotal()).isFalse().isEqualTo(primera.devolucionTotal());
        assertThat(segunda.disponibleRestante()).isEqualTo(bob("8.00"));
        assertThat(filas(devengo)).isEqualTo(1);
        assertThat(notas(devengo)).isEqualTo(1);
        assertThat(eventos(primera.devolucionId())).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.devolucion_comision WHERE devengo_id = ? AND clave_idempotencia = ?",
                        devengo,
                        pedido.claveIdempotencia()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: la devolucion TOTAL reintentada sigue siendo total y no choca con el tope de lo cobrado")
    void reintentoDeLaTotal() {
        UUID devengo = devengoCobrado();
        ContextoSesion soporte = contextoDe(fixtura.usuario());
        var pedido = entrada(devengo, "18.00", soporte.usuarioId(), "devol-total-" + corto());

        var primera = devolver(pedido, soporte);
        var segunda = devolver(pedido, soporte);

        assertThat(primera.devolucionTotal()).isTrue();
        assertThat(segunda.devolucionId()).isEqualTo(primera.devolucionId());
        assertThat(segunda.devolucionTotal()).isTrue();
        assertThat(segunda.disponibleRestante()).isEqualTo(bob("0.00"));
        assertThat(filas(devengo)).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: ocho envios simultaneos con la misma clave dejan una sola devolucion y un solo id")
    void reintentoConcurrente() throws Exception {
        UUID devengo = devengoCobrado();
        ContextoSesion soporte = contextoDe(fixtura.usuario());
        var pedido = entrada(devengo, "5.00", soporte.usuarioId(), "devol-paralela-" + corto());
        Set<UUID> ids = ConcurrentHashMap.newKeySet();
        List<Callable<Void>> tareas = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tareas.add(() -> {
                ids.add(devolver(pedido, soporte).devolucionId());
                return null;
            });
        }
        var hilos = Executors.newFixedThreadPool(8);
        try {
            for (var f : hilos.invokeAll(tareas)) {
                f.get();
            }
        } finally {
            hilos.shutdown();
        }

        assertThat(ids).hasSize(1);
        assertThat(filas(devengo)).isEqualTo(1);
        assertThat(notas(devengo)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza la misma clave con otro monto o con otra persona (AP-CU33-01): no es un reintento y no crea nada")
    void rechazaLaClaveConOtraPeticion() {
        UUID devengo = devengoCobrado();
        ContextoSesion soporte = contextoDe(fixtura.usuario());
        String clave = "devol-otra-" + corto();
        devolver(entrada(devengo, "10.00", soporte.usuarioId(), clave), soporte);

        assertThatThrownBy(() -> devolver(entrada(devengo, "3.00", soporte.usuarioId(), clave), soporte))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("ya identifica otra devolucion")
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU33-01"));
        // Otra PERSONA que solicita con la misma clave tampoco es un reintento (el solicitante es el actor del token).
        ContextoSesion otraPersona = contextoDe(fixtura.usuario());
        assertThatThrownBy(() -> devolver(entrada(devengo, "10.00", soporte.usuarioId(), clave), otraPersona))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("ya identifica otra devolucion");
        assertThat(filas(devengo)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza la misma clave con otro motivo, forma, detalle o reclamo (AP-CU33-01, R1-05): no es el mismo"
            + " pedido")
    void rechazaLaClaveConOtroCampo() {
        UUID devengo = devengoCobrado();
        ContextoSesion soporte = contextoDe(fixtura.usuario());
        String clave = "devol-campos-" + corto();
        var original = entrada(devengo, "10.00", soporte.usuarioId(), clave);
        devolver(original, soporte);

        var variantes = List.of(
                new EntradaDevolucion(
                        devengo,
                        "ERROR_DE_TARIFA",
                        original.detalle(),
                        original.monto(),
                        original.forma(),
                        original.reclamoId(),
                        original.autorizadaPor(),
                        clave),
                new EntradaDevolucion(
                        devengo,
                        original.motivo(),
                        original.detalle(),
                        original.monto(),
                        "NOTA_CREDITO",
                        original.reclamoId(),
                        original.autorizadaPor(),
                        clave),
                new EntradaDevolucion(
                        devengo,
                        original.motivo(),
                        "Otro detalle",
                        original.monto(),
                        original.forma(),
                        original.reclamoId(),
                        original.autorizadaPor(),
                        clave),
                new EntradaDevolucion(
                        devengo,
                        original.motivo(),
                        original.detalle(),
                        original.monto(),
                        original.forma(),
                        Optional.of(UUID.randomUUID()),
                        original.autorizadaPor(),
                        clave));
        for (var otra : variantes) {
            assertThatThrownBy(() -> devolver(otra, soporte))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("ya identifica otra devolucion");
        }
        assertThat(filas(devengo)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza una devolucion sin clave de idempotencia antes de abrir nada (R1-02)")
    void rechazaSinClave() {
        UUID devengo = devengoCobrado();
        ContextoSesion soporte = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> devolver(entrada(devengo, "10.00", soporte.usuarioId(), null), soporte))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exige su clave");
        assertThatThrownBy(() -> devolver(entrada(devengo, "10.00", soporte.usuarioId(), " "), soporte))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(filas(devengo)).isZero();
    }

    @Test
    @DisplayName("reintento: la misma clave sobre OTRO devengo no es un reintento, es otra devolucion (R-TAR-18)")
    void mismaClaveEnOtroDevengo() {
        UUID uno = devengoCobrado();
        UUID otro = devengoCobrado();
        ContextoSesion soporte = contextoDe(fixtura.usuario());
        String clave = "devol-compartida-" + corto();

        var a = devolver(entrada(uno, "4.00", soporte.usuarioId(), clave), soporte);
        var b = devolver(entrada(otro, "4.00", soporte.usuarioId(), clave), soporte);

        assertThat(a.devolucionId()).isNotEqualTo(b.devolucionId());
        assertThat(filas(uno)).isEqualTo(1);
        assertThat(filas(otro)).isEqualTo(1);
    }
}
