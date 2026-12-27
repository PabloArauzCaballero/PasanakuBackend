package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino;
import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada;
import bo.aportaya.entregas.aplicacion.RevisarCuentaPorDecidir;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.LecturaDelBeneficiarioRepositorio;
import bo.aportaya.entregas.infraestructura.SegundoFactorDeCuentaDePrueba;
import bo.aportaya.entregas.infraestructura.VerificacionDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** CU-18 · P-25b · ayudantes de quien corrige una rechazada: con su codigo de verdad y el rol {@code svc_entregas}. */
abstract class BaseDeCorreccion extends BaseDeVerificacionPorOperador {

    private static final String AUD = EmisorDeEvidenciaDeOperador.AUD;
    protected static final EntradaRegistro CORREGIDA = con("Otro banco", "CORRIENTE", "USD");

    protected CuentaDestinoConfirmada confirmadas;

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

    /** Lo que ve un operador antes de decidir. */
    protected RevisarCuentaPorDecidir.Vista ver(UUID cuenta, ContextoSesion quien) {
        var revisar = new RevisarCuentaPorDecidir(
                new Datos(dsl),
                new VerificacionDeCuentaRepositorio(),
                new LecturaDelBeneficiarioRepositorio(),
                Reloj.delSistema());
        return comoServicio(() -> revisar.ver(cuenta, "10.0.0.9", quien));
    }

    protected int lecturas(UUID operador, UUID titular) {
        return contar(
                """
                SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?
                AND tipo_dato = 'CUENTA_BANCARIA'""",
                operador,
                titular);
    }

    protected static EntradaRegistro con(String banco, String tipo, String moneda) {
        return new EntradaRegistro(
                tipo, banco, "4055566677", "Titular Sintetico", "6100200", "Titular Sintetico", "6100200", moneda);
    }

    protected Cuenta rechazada() {
        Cuenta c = pendiente();
        var op = operador();
        decidir(c.cuentaId(), "RECHAZADA", evidencia(op, c.cuentaId()), "r-" + c.cuentaId(), op);
        return c;
    }

    protected String datos(UUID cuenta) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT concat_ws('/', entidad_financiera, tipo_cuenta, moneda, es_principal, estado_verificacion)
                        FROM entregas.cuenta_bancaria_beneficiario WHERE id = ?""",
                        cuenta)
                .get(0, String.class);
    }

    protected String confirmar(Cuenta c, EntradaRegistro entrada) {
        var acto = confirmadas.prepararRegistro(entrada, contextoDe(c.titularId()));
        assertThat(acto.hayQueConfirmar()).isTrue();
        return emisor.deCuenta(
                c.titularId(), "CUENTA_DESTINO", AUD, acto.ligadura().huella(), true, 300);
    }

    protected CU18RegistrarCuentaDestino.SalidaRegistro registrar(Cuenta c, EntradaRegistro entrada, String evidencia) {
        return confirmadas.registrar(entrada, Optional.ofNullable(evidencia), contextoDe(c.titularId()));
    }

    protected String intento(Cuenta c, EntradaRegistro entrada, String evidencia) {
        try {
            return registrar(c, entrada, evidencia).entidad();
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor();
        }
    }
}
