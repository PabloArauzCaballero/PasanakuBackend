package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino;
import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.SegundoFactorDeCuentaDePrueba;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** CU-18 · P-25b · quien cargo mal el banco lo corrige cuando le rechazan la cuenta. Base real, con el rol {@code svc_entregas}. */
class CU18CorregirUnaRechazadaTest extends BaseDeVerificacionPorOperador {

    private static final String AUD = EmisorDeEvidenciaDeOperador.AUD;
    private static final EntradaRegistro CORREGIDA = con("Otro banco", "CORRIENTE", "USD");

    private CuentaDestinoConfirmada confirmadas;

    @BeforeEach
    void conSegundoFactor() {
        var decodificador =
                NimbusJwtDecoder.withJwkSetUri(emisor.jwksUri().toString()).build();
        confirmadas = new CuentaDestinoConfirmada(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new CuentaDestinoRepositorio(),
                cuentaCU,
                SegundoFactorDeCuentaDePrueba.real(decodificador, AUD),
                PIMIENTA,
                VERSION_LLAVE,
                true,
                new SimpleMeterRegistry());
    }

    private static EntradaRegistro con(String banco, String tipo, String moneda) {
        return new EntradaRegistro(
                tipo, banco, "4055566677", "Titular Sintetico", "6100200", "Titular Sintetico", "6100200", moneda);
    }

    private Cuenta rechazada() {
        Cuenta c = pendiente();
        var op = operador();
        decidir(c.cuentaId(), "RECHAZADA", evidencia(op, c.cuentaId()), "r-" + c.cuentaId(), op);
        return c;
    }

    private String datos(UUID cuenta) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT concat_ws('/', entidad_financiera, tipo_cuenta, moneda, es_principal, estado_verificacion)
                        FROM entregas.cuenta_bancaria_beneficiario WHERE id = ?""",
                        cuenta)
                .get(0, String.class);
    }

    private String confirmar(Cuenta c, EntradaRegistro entrada) {
        var acto = confirmadas.prepararRegistro(entrada, contextoDe(c.titularId()));
        assertThat(acto.hayQueConfirmar()).isTrue();
        return emisor.deCuenta(
                c.titularId(), "CUENTA_DESTINO", AUD, acto.ligadura().huella(), true, 300);
    }

    private CU18RegistrarCuentaDestino.SalidaRegistro registrar(Cuenta c, EntradaRegistro entrada, String evidencia) {
        return confirmadas.registrar(entrada, Optional.ofNullable(evidencia), contextoDe(c.titularId()));
    }

    @Test
    @DisplayName(
            "Dada mi cuenta RECHAZADA con el banco mal escrito · Cuando la registro de nuevo con los datos corregidos"
                    + " y mi código · Entonces es la misma cuenta, con los datos nuevos y EN_REVISION · Y lo de antes queda en la"
                    + " bitácora")
    void corregirVaARevision() {
        Cuenta c = rechazada();
        UUID id = c.cuentaId();
        assertThat(datos(id)).isEqualTo("Banco/AHORRO/BOB/t/RECHAZADA");
        var acto = confirmadas.prepararRegistro(CORREGIDA, contextoDe(c.titularId()));
        assertThat(acto.entidad()).as("se confirma el banco corregido").isEqualTo("Otro banco");

        // Sin codigo, o con el de los datos de antes, no cambia nada.
        falla(() -> registrar(c, CORREGIDA, null), "AP-CU18-17");
        String deLaDeAntes = confirmar(c, con("Banco", "AHORRO", "BOB"));
        falla(() -> registrar(c, CORREGIDA, deLaDeAntes), "AP-CU18-18");
        assertThat(datos(id)).isEqualTo("Banco/AHORRO/BOB/t/RECHAZADA");

        var salida = registrar(c, CORREGIDA, confirmar(c, CORREGIDA));
        assertThat(salida.cuentaId()).isEqualTo(id);
        assertThat(salida.estado()).isEqualTo("EN_REVISION");
        assertThat(salida.entidad()).isEqualTo("Otro banco");
        assertThat(datos(id)).isEqualTo("Otro banco/CORRIENTE/USD/t/EN_REVISION");
        assertThat(contar(
                        """
                        SELECT count(*) FROM comun.bitacora_evento WHERE entidad_id = ? AND actor_usuario_id = ?
                        AND valor_anterior @> '{"entidad_financiera":"Banco","tipo_cuenta":"AHORRO","moneda":"BOB"}'
                        AND valor_nuevo @> '{"entidad_financiera":"Otro banco","estado_verificacion":"EN_REVISION"}'""",
                        id,
                        c.titularId()))
                .isEqualTo(1);
        assertThat(eventos(id, "entregas.cuenta_destino_revision_pedida")).isEqualTo(1);
        assertThat(eventosConDatosDeLaCuenta(id, "entregas.cuenta_destino_revision_pedida"))
                .isZero();

        // La decide otro operador, y verificada tampoco cobra antes del enfriamiento (91.3.3).
        var otro = operador();
        var decision = decidir(id, "VERIFICADA", evidencia(otro, id), "v-" + id, otro);
        assertThat(decision.disponibleDesde()).isNotNull();
        assertThat(comoServicio(() -> cuentaCU.disponibilidad(id, contextoDe(c.titularId())))
                        .disponible())
                .isFalse();
        falla(() -> registrar(c, con("Banco", "AHORRO", "BOB"), null), "AP-CU18-19");
        assertThat(datos(id)).isEqualTo("Otro banco/CORRIENTE/USD/t/VERIFICADA");
    }

    @Test
    @DisplayName(
            "rechaza · con otros datos, una PENDIENTE, EN_REVISION o VERIFICADA no se corrige: AP-CU18-19 y nada cambia")
    void soloUnaRechazada() {
        Cuenta pendiente = pendiente();
        Cuenta verificada = pendiente();
        var op = operador();
        decidir(
                verificada.cuentaId(),
                "VERIFICADA",
                evidencia(op, verificada.cuentaId()),
                "v-" + verificada.cuentaId(),
                op);
        Cuenta enRevision = rechazada();
        reRegistrar(enRevision);
        for (Cuenta c : List.of(pendiente, verificada, enRevision)) {
            String antes = datos(c.cuentaId());
            falla(() -> confirmadas.prepararRegistro(CORREGIDA, contextoDe(c.titularId())), "AP-CU18-19");
            falla(() -> registrar(c, CORREGIDA, null), "AP-CU18-19");
            falla(() -> comoServicio(() -> cuentaCU.registrar(CORREGIDA, contextoDe(c.titularId()))), "AP-CU18-19");
            assertThat(datos(c.cuentaId())).isEqualTo(antes);
        }
    }

    @Test
    @DisplayName("concurrencia · dos correcciones distintas a la vez: queda una entera, y la otra recibe AP-CU18-19")
    void aLaVez() throws Exception {
        Cuenta c = rechazada();
        var una = con("Banco uno", "CORRIENTE", "BOB");
        var otra = con("Banco dos", "AHORRO", "USD");
        String deUna = confirmar(c, una);
        String deOtra = confirmar(c, otra);
        List<Callable<String>> pedidos = List.of(
                () -> intento(c, una, deUna),
                () -> intento(c, otra, deOtra),
                () -> intento(c, una, deUna),
                () -> intento(c, otra, deOtra));
        var salieron = new ArrayList<String>();
        try (var hilos = Executors.newFixedThreadPool(4)) {
            for (var f : hilos.invokeAll(pedidos)) {
                salieron.add(f.get());
            }
        }
        boolean ganoUna = salieron.contains("Banco uno");
        assertThat(datos(c.cuentaId()))
                .isEqualTo(ganoUna ? "Banco uno/CORRIENTE/BOB/t/EN_REVISION" : "Banco dos/AHORRO/USD/t/EN_REVISION");
        assertThat(salieron)
                .containsExactlyInAnyOrder(
                        ganoUna ? "Banco uno" : "Banco dos",
                        ganoUna ? "Banco uno" : "Banco dos",
                        "AP-CU18-19",
                        "AP-CU18-19");
        assertThat(eventos(c.cuentaId(), "entregas.cuenta_destino_revision_pedida"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "reintento · el banco con espacio duro o letras de ancho completo es el mismo: se revisa sin reescribirlo")
    void mismoBancoConOtrosCaracteres() {
        Cuenta c = rechazada();
        var igual = con("\u00A0\uFF22anco\u00A0", "AHORRO", "BOB");
        assertThat(registrar(c, igual, confirmar(c, igual)).entidad()).isEqualTo("Banco");
        assertThat(datos(c.cuentaId())).isEqualTo("Banco/AHORRO/BOB/t/EN_REVISION");
        assertThat(registrar(c, igual, null).entidad()).isEqualTo("Banco");
    }

    private String intento(Cuenta c, EntradaRegistro entrada, String evidencia) {
        try {
            return registrar(c, entrada, evidencia).entidad();
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor();
        }
    }
}
