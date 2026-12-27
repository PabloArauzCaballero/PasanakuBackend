package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU102CuentaDeProveedor;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaPago;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Caso;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.EntradaAnulacion;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Resultado;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import bo.aportaya.erp.dominio.CuentaBancaria;
import bo.aportaya.erp.infraestructura.CuentasDeProveedorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CifradorSimetrico;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-102 · la cuenta bancaria del proveedor (R-CTB-60), con {@code svc_erp} y PostgreSQL real. Valores sinteticos. */
class CU102CuentaDeProveedorTest extends EscenarioDeAnulacion {

    private static final String LLAVE = "llave-de-prueba-de-cuentas-de-proveedor-0001";
    private static final String NUMERO = "10009998887777";
    private static final CuentaBancaria.Datos BANCO =
            new CuentaBancaria.Datos("Banco de Prueba", "CORRIENTE", "BOB", "Alta de la cuenta");

    private final CU102CuentaDeProveedor cuentas = caso(LLAVE, "PT24H");

    private static CU102CuentaDeProveedor caso(String llave, String espera) {
        return new CU102CuentaDeProveedor(
                new Datos(dsl), new CuentasDeProveedorRepositorio(), Reloj.delSistema(), llave, 1, espera);
    }

    private static <T> T conSuRol(Callable<T> accion) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_erp");
            try {
                return accion.call();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private UUID proponer(String numero, ContextoSesion quien) {
        return conSuRol(() -> cuentas.proponer(proveedor, BANCO, numero, quien));
    }

    private void responder(UUID cuenta, boolean confirmar, ContextoSesion quien) {
        conSuRol(() -> {
            cuentas.resolver(proveedor, cuenta, confirmar, quien);
            return null;
        });
    }

    private List<CuentaBancaria> lista(ContextoSesion quien) {
        return conSuRol(() -> cuentas.consultar(proveedor, quien));
    }

    private void pasoLaEspera(UUID cuenta) {
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            dslFixtura.execute(
                    """
                    UPDATE erp.resolucion_de_cuenta_de_proveedor
                       SET resuelta_en = resuelta_en - interval '25 hours', pagable_desde = pagable_desde - interval '25 hours'
                     WHERE cuenta_de_proveedor_id = ?
                    """,
                    cuenta);
        });
    }

    private static void rechazaCon(String codigo, ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOf(ErrorDeNegocio.class).satisfies(e -> assertThat(
                        ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo(codigo));
    }

    @Test
    @DisplayName("Dada una cuenta nueva propuesta por Ana · Cuando la confirma Ana · Entonces el sistema devuelve"
            + " MISMA_PERSONA_EN_LA_CUENTA; con otra persona queda confirmada y empieza la espera")
    void dosPersonas() {
        UUID cuenta = proponer(NUMERO, cargador);
        assertThat(lista(cargador)).singleElement().satisfies(c -> {
            assertThat(c.estado()).isEqualTo("PENDIENTE");
            assertThat(c.propuestaPorLaSesion()).isTrue();
            assertThat(c.enmascarado()).isEqualTo("****7777");
        });
        rechazaCon("AP-CU102-11", () -> proponer("22223333", aprobador));
        rechazaCon("AP-CU102-12", () -> responder(cuenta, true, cargador));
        responder(cuenta, true, aprobador);
        rechazaCon("AP-CU102-13", () -> responder(cuenta, false, aprobador));
        assertThat(lista(aprobador)).singleElement().satisfies(c -> {
            assertThat(c.estado()).isEqualTo("EN_ESPERA");
            assertThat(c.pagableDesde().orElseThrow())
                    .isAfter(OffsetDateTime.now().plus(Duration.ofHours(23)));
        });
    }

    @Test
    @DisplayName(
            "Dada una cuenta confirmada que todavía espera · Cuando Tesorería paga al proveedor · Entonces el sistema"
                    + " devuelve PROVEEDOR_EN_ESPERA y no queda pago; cumplida la espera, se paga")
    void espera() {
        UUID factura = aprobada(factura("100.00", enPeriodo(3))).facturaId();
        UUID cuenta = proponer(NUMERO, cargador);
        assertThat(pagar(pago(factura, "10.00"))).as("una propuesta no frena").isEqualTo("PAGADA_PARCIAL");
        responder(cuenta, true, confirma);

        rechazaCon("AP-CU103-17", () -> pagar(pago(factura, "20.00")));
        assertThat(contar("SELECT count(*)::int FROM erp.pago_a_proveedor WHERE factura_proveedor_id = ?", factura))
                .isEqualTo(1);
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.pago_a_proveedor (id, factura_proveedor_id, monto, moneda, fecha_pago, forma_pago,
                               numero_comprobante, autorizado_por, clave_idempotencia)
                        VALUES (gen_random_uuid(), ?, 20, 'BOB', now(), 'TRANSFERENCIA', 'TRF-SIN-ESPERA', ?, gen_random_uuid())
                        """,
                        factura,
                        tesoreria.usuarioId()))
                .contains("R-CTB-60");

        pasoLaEspera(cuenta);
        assertThat(pagar(pago(factura, "90.00"))).isEqualTo("PAGADA");
        assertThat(lista(tesoreria).get(0).estado()).isEqualTo("VIGENTE");
    }

    @Test
    @DisplayName(
            "Dado un proveedor con su cuenta vigente · Cuando se confirma otra · Entonces la anterior queda reemplazada, no se"
                    + " borra, y la espera empieza de nuevo; si se descarta, sigue la de antes")
    void cambio() {
        UUID primera = proponer(NUMERO, cargador);
        responder(primera, true, aprobador);
        pasoLaEspera(primera);
        UUID descartada = proponer("55556666", cargador);
        responder(descartada, false, cargador);
        assertThat(lista(cargador)).extracting(CuentaBancaria::estado).containsExactly("DESCARTADA", "VIGENTE");

        UUID segunda = proponer("33334444", aprobador);
        responder(segunda, true, cargador);
        assertThat(lista(cargador))
                .extracting(CuentaBancaria::estado)
                .containsExactly("EN_ESPERA", "DESCARTADA", "REEMPLAZADA");
    }

    @Test
    @DisplayName(
            "Dada una cuenta con su número · Cuando se guarda · Entonces queda cifrada, atada a su fila, y nadie recibe más que"
                    + " sus últimos cuatro dígitos")
    void cifrada() {
        UUID cuenta = proponer(NUMERO, cargador);
        var fila = dslFixtura.fetchOne("SELECT * FROM erp.cuenta_de_proveedor WHERE id = ?", cuenta);
        String cifrado = fila.get("numero_cuenta_cifrado", String.class);
        assertThat(fila.toString()).doesNotContain(NUMERO);
        assertThat(CifradorSimetrico.descifrar(cifrado, LLAVE, cuenta.toString()))
                .isEqualTo(NUMERO);
        assertThatThrownBy(() -> CifradorSimetrico.descifrar(
                        cifrado, LLAVE, UUID.randomUUID().toString()))
                .isInstanceOf(SecurityException.class);
        assertThat(lista(cargador).toString()).doesNotContain(NUMERO).doesNotContain(cifrado);
    }

    @Test
    @DisplayName(
            "Dado un número que no es de una cuenta, o un tercero que no es proveedor · Cuando se propone · Entonces el sistema"
                    + " devuelve CUENTA_NO_ADMITIDA")
    void noAdmitidas() {
        for (String malo : List.of("12345", "123456789012345678901", "1234-5678", "")) {
            rechazaCon("AP-CU102-10", () -> proponer(malo, cargador));
        }
        UUID cliente = fixtura.tercero("CLIENTE", "NIT-CLI-" + anio);
        rechazaCon("AP-CU102-10", () -> conSuRol(() -> cuentas.proponer(cliente, BANCO, NUMERO, cargador)));
        rechazaCon("AP-CU102-13", () -> responder(UUID.randomUUID(), true, aprobador));
        UUID cuenta = proponer(NUMERO, cargador);
        UUID otro = fixtura.tercero("PROVEEDOR", "NIT-OTR-" + anio);
        rechazaCon(
                "AP-CU102-13",
                () -> conSuRol(() -> {
                    cuentas.resolver(otro, cuenta, true, aprobador);
                    return null;
                }));
    }

    @Test
    @DisplayName(
            "Dado un servidor sin la llave o sin la espera definida · Cuando se carga o se confirma una cuenta · Entonces el"
                    + " sistema devuelve CUENTAS_NO_DISPONIBLES y no escribe; descartar se puede")
    void sinConfigurar() {
        assertThatThrownBy(() -> conSuRol(() -> caso("", "PT24H").proponer(proveedor, BANCO, NUMERO, cargador)))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThat(lista(cargador)).isEmpty();
        UUID cuenta = proponer(NUMERO, cargador);
        var sinEspera = caso(LLAVE, "");
        assertThatThrownBy(() ->
                        transaccion.executeWithoutResult(t -> sinEspera.resolver(proveedor, cuenta, true, aprobador)))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThat(lista(cargador).get(0).estado()).isEqualTo("PENDIENTE");
        transaccion.executeWithoutResult(t -> sinEspera.resolver(proveedor, cuenta, false, aprobador));
        assertThatThrownBy(() -> caso("corta", "PT24H")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> caso(LLAVE, "PT0S")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("concurrencia: seis propuestas a la vez para un proveedor dejan una sola")
    void aLaVez() throws Exception {
        List<Callable<Boolean>> pedidos = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            String numero = "7000000" + i;
            pedidos.add(() -> {
                try {
                    proponer(numero, cargador);
                    return true;
                } catch (ErrorDeNegocio yaHay) {
                    return false;
                }
            });
        }
        int entraron = 0;
        try (var hilos = Executors.newFixedThreadPool(6)) {
            for (var r : hilos.invokeAll(pedidos)) {
                entraron += r.get() ? 1 : 0;
            }
        }
        assertThat(entraron).isEqualTo(1);
        assertThat(lista(cargador)).hasSize(1);
    }

    @Test
    @DisplayName(
            "compensa: volver a cargar un pago anulado por un dato equivocado no espera, porque esa plata ya salió")
    void pagoCorregido() {
        UUID factura = aprobada(factura("100.00", enPeriodo(3))).facturaId();
        pagar(pago(factura, "40.00"));
        UUID malCargado = pagoDe(factura);
        transaccion.execute(t -> cu210.pedir(
                new EntradaAnulacion(
                        Tipo.PAGO, malCargado, "Importe mal", Optional.of(Caso.DATO_EQUIVOCADO), Optional.empty()),
                pide));
        resolver(Tipo.PAGO, malCargado, Resultado.CONFIRMADA, confirma);
        UUID cuenta = proponer(NUMERO, cargador);
        responder(cuenta, true, aprobador);

        String comprobante = dslFixtura
                .fetchOne("SELECT numero_comprobante FROM erp.pago_a_proveedor WHERE id = ?", malCargado)
                .get(0, String.class);
        assertThat(pagar(new EntradaPago(
                        factura,
                        new BigDecimal("45.00"),
                        "BOB",
                        "TRANSFERENCIA",
                        comprobante,
                        UUID.randomUUID(),
                        true)))
                .isEqualTo("PAGADA_PARCIAL");
        rechazaCon("AP-CU103-17", () -> pagar(pago(factura, "5.00")));
    }

    @Test
    @DisplayName(
            "rechaza por R-CTB-60: la base no guarda un número en claro, ni una confirmación de la misma persona o sin espera")
    void laBase() {
        String alta =
                """
                INSERT INTO erp.cuenta_de_proveedor (id, tercero_comercial_id, entidad_financiera, tipo_cuenta,
                       numero_cuenta_cifrado, version_llave, numero_enmascarado, moneda, motivo, propuesta_por, propuesta_en)
                VALUES (gen_random_uuid(), ?, 'Banco', 'AHORRO', ?, 1, ?, 'BOB', 'x', ?, now())
                """;
        assertThat(rechazaLaBase(alta, proveedor, NUMERO, "****7777", cargador.usuarioId()))
                .contains("sin_claro");
        assertThat(rechazaLaBase(alta, proveedor, "enc:v1:x", NUMERO, cargador.usuarioId()))
                .contains("sin_claro");
        UUID cuenta = proponer(NUMERO, cargador);
        String respuesta =
                """
                INSERT INTO erp.resolucion_de_cuenta_de_proveedor
                       (id, cuenta_de_proveedor_id, resultado, resuelta_por, resuelta_en, pagable_desde)
                VALUES (gen_random_uuid(), ?, 'CONFIRMADA', ?, now(), now() + ?::interval)
                """;
        assertThat(rechazaLaBase(respuesta, cuenta, cargador.usuarioId(), "1 day"))
                .contains("R-CTB-60/MISMA_PERSONA");
        assertThat(rechazaLaBase(respuesta, cuenta, aprobador.usuarioId(), "0 seconds"))
                .contains("ck_resolucion_de_cuenta_espera");
        assertThat(rechazaLaBase(
                        "UPDATE erp.cuenta_de_proveedor SET numero_enmascarado = '****0000' WHERE id = ?", cuenta))
                .isNotEmpty();
    }
}
