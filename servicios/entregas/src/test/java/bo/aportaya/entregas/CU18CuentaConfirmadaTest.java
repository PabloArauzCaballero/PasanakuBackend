package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.SegundoFactorDeCuentaDePrueba;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * CU-18 · decir donde se cobra pide el segundo factor. Con el rol real {@code svc_entregas} y el validador de produccion contra un
 * JWKS por HTTP. Doble declarado (regla 65): quien firma, en lugar de identidad; el texto firmado es el del pacto.
 */
class CU18CuentaConfirmadaTest extends BaseDeEntregas {

    private static final String AUD = EmisorDeEvidenciaDeOperador.AUD;
    private static EmisorDeEvidenciaDeOperador emisor;

    private final SimpleMeterRegistry medidor = new SimpleMeterRegistry();
    private final CuentaDestinoConfirmada confirmadas = con(true);
    private final UUID persona = fixtura.usuario();

    @BeforeAll
    static void emisor() {
        emisor = new EmisorDeEvidenciaDeOperador();
    }

    @AfterAll
    static void cerrar() {
        emisor.close();
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private CuentaDestinoConfirmada con(boolean exigir) {
        var decodificador =
                NimbusJwtDecoder.withJwkSetUri(emisor.jwksUri().toString()).build();
        return new CuentaDestinoConfirmada(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new CuentaDestinoRepositorio(),
                cuentaCU,
                SegundoFactorDeCuentaDePrueba.real(decodificador, AUD),
                PIMIENTA,
                VERSION_LLAVE,
                exigir,
                medidor);
    }

    private static ContextoSesion de(UUID quien) {
        return ContextoSesion.de(
                quien, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private static EntradaRegistro cuenta(String numero, String banco) {
        return new EntradaRegistro("AHORRO", banco, numero, "Luis Choque", "5123456", "Luis Choque", "5123456", "BOB");
    }

    private String evidencia(CuentaDestinoConfirmada.PorConfirmar acto) {
        return emisor.deCuenta(persona, "CUENTA_DESTINO", AUD, acto.ligadura().huella(), true, 300);
    }

    private UUID registrada(String numero) {
        var datos = cuenta(numero, "Banco");
        var acto = confirmadas.prepararRegistro(datos, de(persona));
        return confirmadas
                .registrar(datos, Optional.of(evidencia(acto)), de(persona))
                .cuentaId();
    }

    private UUID principal() {
        return dslFixtura
                .fetchOne(
                        "SELECT id FROM entregas.cuenta_bancaria_beneficiario WHERE usuario_id = ? AND es_principal",
                        persona)
                .get(0, UUID.class);
    }

    private int cuentas() {
        return dslFixtura
                .fetchOne(
                        "SELECT count(*)::int FROM entregas.cuenta_bancaria_beneficiario WHERE usuario_id = ?", persona)
                .get(0, Integer.class);
    }

    private static void rechaza(String codigo, org.assertj.core.api.ThrowableAssert.ThrowingCallable acto) {
        assertThatThrownBy(acto).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    @Test
    @DisplayName(
            "Dada una persona con sesión que dice dónde cobra · Cuando registra una cuenta sin confirmarla con su segundo factor · Entonces se rechaza con AP-CU18-17 y no queda ninguna cuenta · Y confirmada, viendo cuál es, se registra")
    void registrar() {
        var datos = cuenta("4077788899", "Banco");
        rechaza("AP-CU18-17", () -> confirmadas.registrar(datos, Optional.empty(), de(persona)));
        assertThat(cuentas()).isZero();

        var acto = confirmadas.prepararRegistro(datos, de(persona));
        assertThat(acto.hayQueConfirmar()).isTrue();
        assertThat(acto.numeroEnmascarado()).isEqualTo("******8899");
        assertThat(cuentas()).as("preparar no guarda nada").isZero();

        assertThat(confirmadas
                        .registrar(datos, Optional.of(evidencia(acto)), de(persona))
                        .esNueva())
                .isTrue();
        assertThat(cuentas()).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento · la cuenta que ya está se devuelve sin pedir el factor, y no se duplica")
    void repetida() {
        UUID id = registrada("4077788899");
        var datos = cuenta("4077788899", "Banco");
        assertThat(confirmadas.prepararRegistro(datos, de(persona)).hayQueConfirmar())
                .isFalse();
        var otra = confirmadas.registrar(datos, Optional.empty(), de(persona));
        assertThat(otra.cuentaId()).isEqualTo(id);
        assertThat(otra.esNueva()).isFalse();
        assertThat(cuentas()).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia · la misma cuenta confirmada seis veces a la vez queda una sola, y todas dicen cual")
    void aLaVez() throws Exception {
        var datos = cuenta("4077788899", "Banco");
        String evidencia = evidencia(confirmadas.prepararRegistro(datos, de(persona)));
        var ids = new HashSet<UUID>();
        try (var hilos = Executors.newFixedThreadPool(6)) {
            Callable<UUID> uno = () -> confirmadas
                    .registrar(datos, Optional.of(evidencia), de(persona))
                    .cuentaId();
            for (var f : hilos.invokeAll(Collections.nCopies(6, uno))) {
                ids.add(f.get());
            }
        }
        assertThat(ids).hasSize(1);
        assertThat(cuentas()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · evidencia vencida, sin MFA, ajena, de otra cuenta, de otro banco, de otro acto, de otro servicio o mal firmada: AP-CU18-18 y nada guardado")
    void evidenciasQueNoValen() {
        var datos = cuenta("4077788899", "Banco");
        String huella =
                confirmadas.prepararRegistro(datos, de(persona)).ligadura().huella();
        String deOtraCuenta = confirmadas
                .prepararRegistro(cuenta("4077788800", "Banco"), de(persona))
                .ligadura()
                .huella();
        String deOtroBanco = confirmadas
                .prepararRegistro(cuenta("4077788899", "Otro banco"), de(persona))
                .ligadura()
                .huella();
        for (String mala : List.of(
                emisor.deCuenta(persona, "CUENTA_DESTINO", AUD, huella, true, -5),
                emisor.deCuenta(persona, "CUENTA_DESTINO", AUD, huella, false, 300),
                emisor.deCuenta(fixtura.usuario(), "CUENTA_DESTINO", AUD, huella, true, 300),
                emisor.deCuenta(persona, "CUENTA_DESTINO", AUD, deOtraCuenta, true, 300),
                emisor.deCuenta(persona, "CUENTA_DESTINO", AUD, deOtroBanco, true, 300),
                emisor.deCuenta(persona, "CUENTA_DESTINO", AUD, null, true, 300),
                emisor.deCuenta(persona, "RETIRO", AUD, huella, true, 300),
                emisor.deCuenta(persona, "ADMIN", AUD, huella, true, 300),
                emisor.deCuenta(persona, "CUENTA_DESTINO", EmisorDeEvidenciaDeOperador.AUD_NUCLEO, huella, true, 300),
                emisor.deCuentaConFirmaAjena(persona, huella),
                "no-es-un-jwt",
                "")) {
            rechaza("AP-CU18-18", () -> confirmadas.registrar(datos, Optional.of(mala), de(persona)));
        }
        assertThat(cuentas()).isZero();
    }

    @Test
    @DisplayName(
            "rechaza · elegir en qué cuenta se cobra también se confirma, y la confirmación no sirve si la principal ya es otra")
    void principalConfirmada() {
        UUID primera = registrada("4077788801");
        UUID segunda = registrada("4077788802");
        UUID tercera = registrada("4077788803");
        rechaza("AP-CU18-17", () -> confirmadas.designarPrincipal(segunda, Optional.empty(), de(persona)));
        String paraTercera = evidencia(confirmadas.prepararPrincipal(tercera, de(persona)));
        rechaza("AP-CU18-18", () -> confirmadas.designarPrincipal(segunda, Optional.of(paraTercera), de(persona)));
        assertThat(principal()).isEqualTo(primera);

        String paraSegunda = evidencia(confirmadas.prepararPrincipal(segunda, de(persona)));
        assertThat(confirmadas.designarPrincipal(segunda, Optional.of(paraSegunda), de(persona)))
                .isTrue();
        assertThat(principal()).isEqualTo(segunda);
        // Se confirmo «la tercera en vez de la primera»: la principal cambio, asi que hay que mirar de nuevo.
        rechaza("AP-CU18-18", () -> confirmadas.designarPrincipal(tercera, Optional.of(paraTercera), de(persona)));
        // Ya es la principal: no hay nada que cambiar ni que confirmar.
        assertThat(confirmadas.designarPrincipal(segunda, Optional.empty(), de(persona)))
                .isTrue();
        assertThat(principal()).isEqualTo(segunda);
    }

    @Test
    @DisplayName("rechaza · la cuenta de otra persona responde igual que la que no existe (AP-CU18-04)")
    void ajena() {
        UUID id = registrada("4077788899");
        UUID otra = fixtura.usuario();
        for (UUID cual : List.of(id, UUID.randomUUID())) {
            rechaza("AP-CU18-04", () -> confirmadas.prepararPrincipal(cual, de(otra)));
            rechaza("AP-CU18-04", () -> confirmadas.designarPrincipal(cual, Optional.empty(), de(otra)));
        }
    }

    @Test
    @DisplayName("rechaza · con el máximo de cuentas se avisa al preparar (AP-CU18-06), antes de pedir el código")
    void maximoDeCuentas() {
        for (int i = 0; i < MAXIMO_DE_CUENTAS; i++) {
            registrada("407778880" + i);
        }
        rechaza("AP-CU18-06", () -> confirmadas.prepararRegistro(cuenta("4077788899", "Banco"), de(persona)));
        // Una que ya esta no ocupa otro lugar.
        assertThat(confirmadas
                        .prepararRegistro(cuenta("4077788800", "Banco"), de(persona))
                        .hayQueConfirmar())
                .isFalse();
    }

    @Test
    @DisplayName("rechaza · volver a pedir una cuenta rechazada también se confirma")
    void rechazada() {
        UUID id = registrada("4077788899");
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = 'RECHAZADA' WHERE id = ?", id);
        var datos = cuenta("4077788899", "Banco");
        rechaza("AP-CU18-17", () -> confirmadas.registrar(datos, Optional.empty(), de(persona)));
        var acto = confirmadas.prepararRegistro(datos, de(persona));
        assertThat(confirmadas
                        .registrar(datos, Optional.of(evidencia(acto)), de(persona))
                        .estado())
                .isEqualTo("EN_REVISION");
    }

    @Test
    @DisplayName("rechaza · con el interruptor de convivencia apagado se perdona que falte, nunca una que no vale")
    void convivencia() {
        var apagada = con(false);
        var datos = cuenta("4077788899", "Banco");
        String vencida = emisor.deCuenta(
                persona,
                "CUENTA_DESTINO",
                AUD,
                apagada.prepararRegistro(datos, de(persona)).ligadura().huella(),
                true,
                -5);
        rechaza("AP-CU18-18", () -> apagada.registrar(datos, Optional.of(vencida), de(persona)));
        assertThat(apagada.registrar(datos, Optional.empty(), de(persona)).esNueva())
                .isTrue();
    }
}
