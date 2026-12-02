package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador;
import bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador.Entrada;
import bo.aportaya.entregas.aplicacion.ExigenciaDeStepUp;
import bo.aportaya.entregas.infraestructura.EvidenciaDeStepUpJwt;
import bo.aportaya.entregas.infraestructura.EvidenciaStepUpRepositorio;
import bo.aportaya.entregas.infraestructura.VerificacionDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * P-25 · ayudantes compartidos de las pruebas de la verificacion de cuentas por operador (rol real, base real,
 * validador de produccion; el emisor de la evidencia es un DOBLE declarado, regla 65).
 */
abstract class BaseDeVerificacionPorOperador extends BaseDeStepUp {

    protected static final String MOTIVO = "Comprobante bancario revisado: el titular coincide con el registro";
    protected CU18VerificarPorOperador verificacionCU;

    @BeforeEach
    void armarVerificacion() {
        var validador = new EvidenciaDeStepUpJwt(
                NimbusJwtDecoder.withJwkSetUri(emisor.jwksUri().toString()).build(), EmisorDeEvidenciaDeOperador.AUD);
        verificacionCU = new CU18VerificarPorOperador(
                new Datos(dsl),
                new VerificacionDeCuentaRepositorio(),
                new ExigenciaDeStepUp(validador, new EvidenciaStepUpRepositorio(), "2020-01-01T00:00:00Z"),
                new Outbox("entregas"),
                Reloj.delSistema(),
                Duration.ofHours(24));
    }

    record Cuenta(UUID cuentaId, UUID titularId) {}

    /** Una cuenta PENDIENTE registrada por su titular (participante). */
    Cuenta pendiente() {
        UUID titular = fixtura.usuario();
        var salida = comoServicio(() -> cuentaCU.registrar(
                new EntradaRegistro(
                        "AHORRO",
                        "Banco",
                        "4055566677",
                        "Titular Sintetico",
                        "6100200",
                        "Titular Sintetico",
                        "6100200",
                        "BOB"),
                contextoDe(titular)));
        return new Cuenta(salida.cuentaId(), titular);
    }

    static EmisorDeEvidenciaDeOperador.Firma verificar(UUID cuenta) {
        return new EmisorDeEvidenciaDeOperador.Firma("VERIFICAR_CUENTA_DESTINO", cuenta, null, null);
    }

    String evidencia(ContextoSesion quien, UUID cuenta) {
        return emisor.correcta(quien.usuarioId(), verificar(cuenta));
    }

    CU18VerificarPorOperador.Salida decidir(
            UUID cuenta, String decision, String evidencia, String clave, ContextoSesion quien) {
        return comoServicio(
                () -> verificacionCU.decidir(cuenta, new Entrada(decision, MOTIVO, evidencia), clave, quien));
    }

    void falla(Runnable acto, String codigo) {
        assertThatThrownBy(acto::run).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    String estado(UUID cuenta) {
        return dslFixtura
                .fetchOne("SELECT estado_verificacion FROM entregas.cuenta_bancaria_beneficiario WHERE id = ?", cuenta)
                .get(0, String.class);
    }

    int decisiones(UUID cuenta) {
        return contar("SELECT count(*) FROM entregas.verificacion_cuenta_destino WHERE cuenta_destino_id = ?", cuenta);
    }

    int bitacora(UUID cuenta) {
        return contar(
                """
                SELECT count(*) FROM comun.bitacora_evento WHERE entidad = 'cuenta_bancaria_beneficiario'
                AND entidad_id = ?""",
                cuenta);
    }

    int eventos(UUID cuenta, String tipo) {
        return contar("SELECT count(*) FROM entregas.evento_dominio WHERE tipo = ? AND agregado_id = ?", tipo, cuenta);
    }

    void nadaCambio(UUID cuenta) {
        assertThat(estado(cuenta)).isEqualTo("PENDIENTE");
        assertThat(decisiones(cuenta)).isZero();
        assertThat(bitacora(cuenta)).isZero();
    }
}
