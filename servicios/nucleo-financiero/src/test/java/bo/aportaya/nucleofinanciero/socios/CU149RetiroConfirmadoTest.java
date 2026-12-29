package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeEvidenciaMfa;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.nucleofinanciero.infraestructura.EmisorDeEvidenciaDePrueba;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SegundoFactorStepUp;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio.EntradaCuenta;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149RetirarSaldoDelSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Condicion 108: el codigo del retiro de un negocio vale solo para ese importe, ese destino y esa clave. La firma se verifica de
 * verdad ({@link SegundoFactorStepUp}); el emisor es el doble declarado de identidad.
 */
class CU149RetiroConfirmadoTest extends BaseDeRetiroDeSocio {

    private EmisorDeEvidenciaDePrueba identidad;
    private SegundoFactorStepUp firmado;
    private CU149RetirarSaldoDelSocio exigente;
    private UUID destino;
    private String clave;

    @BeforeEach
    void firmaReal() {
        identidad = new EmisorDeEvidenciaDePrueba();
        firmado = new SegundoFactorStepUp(
                NimbusJwtDecoder.withJwkSetUri(identidad.jwksUri().toString()).build(),
                new ConsumoDeEvidenciaMfa(new Datos(dsl), new EvidenciaMfaConsumidaRepositorio(), Reloj.delSistema()));
        exigente = retiros(true, firmado, true);
        destino = cuentaLista();
        clave = UUID.randomUUID().toString();
    }

    @AfterEach
    void cerrar() {
        identidad.close();
    }

    private String codigoPara(String monto, UUID aDonde, String conClave) {
        return codigoPara(cuentaDelSocio, monto, aDonde, conClave);
    }

    private String codigoPara(UUID cuenta, String monto, UUID aDonde, String conClave) {
        var retiro = new LigaduraDeRetiro(cuenta, aDonde, Dinero.de(monto, Moneda.BOB), conClave);
        return identidad.ligada(admin.usuarioId(), UUID.randomUUID(), retiro.huella());
    }

    private void rechazado(CU149RetirarSaldoDelSocio cu, String monto, String codigo, String ap) {
        assertThatThrownBy(() -> retirar(cu, monto, codigo, clave))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().toString()).isEqualTo(ap));
    }

    private int ordenes() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?",
                cuentaDelSocio);
    }

    private int retenciones() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ?",
                cuentaDelSocio);
    }

    @Test
    @DisplayName(
            "Dado un código pedido para retirar 100.00 a la cuenta del negocio · Cuando el ADMIN lo usa para retirar"
                    + " 900.00 · Entonces recibe 422 AP-CU11-07 y nada se retiene")
    void otroRetiro() {
        rechazado(exigente, "900.00", codigoPara("100.00", destino, clave), "AP-CU11-07");
        rechazado(exigente, "100.00", codigoPara("100.00", UUID.randomUUID(), clave), "AP-CU11-07");
        rechazado(exigente, "100.00", codigoPara(UUID.randomUUID(), "100.00", destino, clave), "AP-CU11-07");
        rechazado(exigente, "100.00", codigoPara("100.00", destino, clave + "-2"), "AP-CU11-07");
        rechazado(exigente, "100.00", identidad.correcto(admin.usuarioId()), "AP-CU11-07");
        rechazado(exigente, "100.00", "123456", "AP-CU11-07");
        rechazado(exigente, "100.00", " ", "AP-CU11-02");

        assertThat(ordenes()).isZero();
        assertThat(retenciones()).isZero();
    }

    @Test
    @DisplayName(
            "reintento: el código de este retiro lo confirma una vez; repetir la clave devuelve la misma orden, y no"
                    + " sirve para otro")
    void unaVez() {
        String codigo = codigoPara("100.00", destino, clave);

        var primera = retirar(exigente, "100.00", codigo, clave);
        var repetida = retirar(exigente, "100.00", codigo, clave);
        assertThatThrownBy(() -> retirar(exigente, "100.00", codigo, clave + "-2"))
                .isInstanceOf(ErrorDeNegocio.class);

        assertThat(repetida.salida().ordenRetiroId()).isEqualTo(primera.salida().ordenRetiroId());
        assertThat(ordenes()).isEqualTo(1);
        assertThat(retenciones()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "reintento: el aviso de retiro igual no gasta el código; «es otro» sale con la misma clave y el mismo código, una vez")
    void esOtroConElMismoCodigo() {
        String antes = UUID.randomUUID().toString();
        retirar(exigente, "100.00", codigoPara("100.00", destino, antes), antes);
        String codigo = codigoPara("100.00", destino, clave);
        var importe = Dinero.de("100.00", Moneda.BOB);

        assertThatThrownBy(() -> exigente.solicitar(socio, importe, codigo, clave, false, admin))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU11-25"));
        var otro = exigente.solicitar(socio, importe, codigo, clave, true, admin);
        var repetido = exigente.solicitar(socio, importe, codigo, clave, true, admin);

        assertThat(repetido.salida().ordenRetiroId()).isEqualTo(otro.salida().ordenRetiroId());
        assertThat(ordenes()).isEqualTo(2);
    }

    @Test
    @DisplayName("concurrencia: dos envíos a la vez del mismo retiro con el mismo código dan la misma orden a los dos")
    void dosALaVez() {
        String codigo = codigoPara("100.00", destino, clave);

        var uno = CompletableFuture.supplyAsync(() -> retirar(exigente, "100.00", codigo, clave));
        var otro = CompletableFuture.supplyAsync(() -> retirar(exigente, "100.00", codigo, clave));

        assertThat(uno.join().salida().ordenRetiroId())
                .isEqualTo(otro.join().salida().ordenRetiroId());
        assertThat(ordenes()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia: envíos de la misma clave a la vez, unos con el código bueno y otros sin él: una orden, y ninguno se traba")
    void buenosYMalosALaVez() {
        for (var cu : List.of(exigente, retiros(true, conSuTransaccion(), false))) {
            String deEsta = UUID.randomUUID().toString();
            String bueno = codigoPara("10.00", destino, deEsta);
            int antes = ordenes();
            var envios = IntStream.range(0, 16)
                    .mapToObj(i -> CompletableFuture.supplyAsync(() -> {
                        try {
                            return retirar(cu, "10.00", i % 2 == 0 ? bueno : "123456", deEsta)
                                    .salida()
                                    .ordenRetiroId()
                                    .toString();
                        } catch (ErrorDeNegocio e) {
                            return e.codigo().valor();
                        }
                    }))
                    .toList();
            var vistos = envios.stream().map(CompletableFuture::join).collect(Collectors.toSet());

            assertThat(ordenes()).isEqualTo(antes + 1);
            assertThat(vistos).as("la orden, o «ese codigo no vale»").hasSizeBetween(1, 2);
            assertThat(vistos.stream().filter(v -> v.startsWith("AP-"))).allMatch("AP-CU11-07"::equals);
        }
    }

    @Test
    @DisplayName("compensa: si el retiro se rechaza por otro motivo, el código no se gasta y sirve cuando se puede")
    void noSePierde() {
        String codigo = codigoPara("100.00", destino, clave);
        enEnfriamiento();
        rechazado(exigente, "100.00", codigo, "AP-CU11-03");

        pasoElEnfriamiento(destino);

        assertThat(retirar(exigente, "100.00", codigo, clave).salida().estado()).isEqualTo("AUTORIZADA");
    }

    @Test
    @DisplayName(
            "rechaza si la cuenta del negocio cambia entre la confirmación y la orden: el código era para la anterior")
    void cambiaElDestino() {
        String codigo = codigoPara("100.00", destino, clave);
        SegundoFactor mientrasCambia = new SegundoFactor() {
            @Override
            public boolean verificado(UUID usuario, String factor) {
                return firmado.verificado(usuario, factor);
            }

            @Override
            public Optional<Evidencia> evidenciaPara(UUID usuario, String factor, LigaduraDeRetiro ligadura) {
                var valida = firmado.evidenciaPara(usuario, factor, ligadura);
                assertThat(valida).isPresent();
                otraCuentaLista();
                return valida;
            }
        };

        rechazado(retiros(true, mientrasCambia, true), "100.00", codigo, "AP-CU11-07");
        assertThat(ordenes()).isZero();
    }

    @Test
    @DisplayName("reintento: en la convivencia vale un código sin ligar, una vez; uno pedido para otro retiro, nunca")
    void convivencia() {
        var tolerante = retiros(true, conSuTransaccion(), false);
        String sinLigar = identidad.correcto(admin.usuarioId());

        rechazado(tolerante, "900.00", codigoPara("100.00", destino, clave), "AP-CU11-07");
        retirar(tolerante, "100.00", sinLigar, clave);
        assertThatThrownBy(() -> retirar(tolerante, "100.00", sinLigar, clave + "-2"))
                .isInstanceOf(ErrorDeNegocio.class);
        retirar(tolerante, "50.00", codigoPara("50.00", destino, clave + "-3"), clave + "-3");

        assertThat(ordenes()).isEqualTo(2);
    }

    /** {@code verificado} gasta el codigo en su propia transaccion: la abre el proxy de Spring, que aca no esta. */
    private SegundoFactor conSuTransaccion() {
        return new SegundoFactor() {
            @Override
            public boolean verificado(UUID usuario, String factor) {
                return Boolean.TRUE.equals(transaccion.execute(t -> firmado.verificado(usuario, factor)));
            }

            @Override
            public Optional<Evidencia> evidenciaPara(UUID usuario, String factor, LigaduraDeRetiro ligadura) {
                return firmado.evidenciaPara(usuario, factor, ligadura);
            }
        };
    }

    private void enEnfriamiento() {
        dslFixtura.execute(
                """
                UPDATE nucleo_financiero.instrumento_fondeo SET bloqueado_hasta = now() + interval '1 hour'
                WHERE id = ?
                """,
                destino);
    }

    private void otraCuentaLista() {
        var nueva = cuentaCU.registrar(
                socio,
                new EntradaCuenta("Banco Sintetico", numeroSintetico(), "Comercial Sintetica S.R.L.", "1020304050"),
                UUID.randomUUID().toString(),
                QuienOpera.OPERADOR,
                "token-sintetico",
                contextoDe(usuario()));
        cuentaCU.verificar(socio, true, UUID.randomUUID().toString(), contextoDe(usuario()));
        pasoElEnfriamiento(nueva.id());
    }
}
