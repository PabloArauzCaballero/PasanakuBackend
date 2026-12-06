package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario.EntradaRegistro;
import bo.aportaya.identidad.aplicacion.RevisionPorVerificacionKyc;
import bo.aportaya.identidad.aplicacion.RevisionPorVerificacionKyc.Resultado;
import bo.aportaya.identidad.aplicacion.RevisionPorVerificacionKyc.VerificacionIniciada;
import bo.aportaya.identidad.dominio.AperturaDeCuenta;
import bo.aportaya.identidad.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-01 sin documento y la parte de identidad del CU-02 diferido (2026-10-17): la cuenta se abre para conocer la app y
 * la verificacion se inicia despues, cuando la persona quiere operar con dinero.
 *
 * <p>H4.S3.M4: enviar el documento es de {@code kyc} (sus casos —vigencia, AP-CU01-12, AP-CU01-03— viven en
 * {@code servicios/kyc/.../CU01IniciarVerificacionTest}). kyc publica {@code kyc.verificacion_iniciada} y aca se prueba
 * lo que identidad hace con ese hecho: pasar la cuenta a {@code PENDIENTE_VERIFICACION}, una sola vez.
 */
class CU01AltaSinDocumentoTest extends BaseDeCU01 {

    private static RevisionPorVerificacionKyc revision;

    @BeforeAll
    static void armarRevision() {
        revision = new RevisionPorVerificacionKyc(new Datos(dsl), new RegistroRepositorio());
    }

    private EntradaRegistro sinDocumento(String telefono) {
        var base = entrada(telefono, "0000000", true, true);
        return new EntradaRegistro(
                base.telefonoE164(),
                base.nombres(),
                base.apellidos(),
                base.fechaNacimiento(),
                base.correo(),
                base.canalVerificacion(),
                base.verificacionCorreoId(),
                null,
                null,
                base.contrasena(),
                base.aceptaContratos(),
                base.licenciaHabilitaBilletera(),
                base.ip(),
                base.agente());
    }

    private UUID abrirSinDocumento(String telefono) {
        return transaccion
                .execute(e -> registrarUsuario.ejecutar(sinDocumento(telefono), contexto()))
                .usuarioId();
    }

    private Resultado avisoDeKyc(UUID evento, UUID usuario) {
        return transaccion.execute(e -> revision.aplicar(
                new VerificacionIniciada(evento, UUID.randomUUID(), UUID.randomUUID(), usuario, "BASICO")));
    }

    private String estadoDe(UUID usuario) {
        return dsl.fetchOne("SELECT estado FROM identidad.usuario WHERE id = ?", usuario)
                .get(0, String.class);
    }

    @Test
    @DisplayName(
            "Dado un alta sin documento · Cuando se crea · Entonces la cuenta queda INCOMPLETO_KYC, con credencial y sin documento ni verificacion")
    void altaSinDocumento() {
        var salida = transaccion.execute(e -> registrarUsuario.ejecutar(sinDocumento("+59177090001"), contexto()));

        assertThat(salida.estado()).isEqualTo(AperturaDeCuenta.INCOMPLETO_KYC);
        assertThat(estadoDe(salida.usuarioId())).isEqualTo("INCOMPLETO_KYC");
        assertThat(hashDeLaCredencial(salida.usuarioId())).isPresent();
        // H4.S3.M4: el documento y la verificacion son de kyc; sin documento, a kyc no se le registra nada.
        assertThat(kyc.tieneDocumentoDe(salida.usuarioId())).isFalse();
    }

    @Test
    @DisplayName(
            "Dada una cuenta sin documento · Cuando kyc avisa que abrio su verificacion · Entonces pasa a PENDIENTE_VERIFICACION")
    void kycAvisaQueInicioLaVerificacion() {
        UUID usuario = abrirSinDocumento("+59177090002");

        assertThat(avisoDeKyc(UUID.randomUUID(), usuario)).isEqualTo(Resultado.EN_REVISION);

        assertThat(estadoDe(usuario)).isEqualTo("PENDIENTE_VERIFICACION");
    }

    @Test
    @DisplayName("evento duplicado · el mismo aviso dos veces pasa la cuenta una sola vez y el segundo es DUPLICADO")
    void elMismoAvisoDosVeces() {
        UUID usuario = abrirSinDocumento("+59177090003");
        UUID evento = UUID.randomUUID();

        assertThat(avisoDeKyc(evento, usuario)).isEqualTo(Resultado.EN_REVISION);
        assertThat(avisoDeKyc(evento, usuario)).isEqualTo(Resultado.DUPLICADO);
        assertThat(estadoDe(usuario)).isEqualTo("PENDIENTE_VERIFICACION");
    }

    @Test
    @DisplayName(
            "fuera de orden · un aviso sobre una cuenta que no esta INCOMPLETO_KYC no la toca (precondicion en el UPDATE)")
    void cuentaQueNoEstaIncompleta() {
        var salida = registrar("+59177090004", "9090904");
        assertThat(estadoDe(salida.usuarioId())).isEqualTo("PENDIENTE_VERIFICACION");
        transaccion.execute(e ->
                dsl.execute("UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?", salida.usuarioId()));

        assertThat(avisoDeKyc(UUID.randomUUID(), salida.usuarioId())).isEqualTo(Resultado.SIN_CAMBIO);
        assertThat(estadoDe(salida.usuarioId())).isEqualTo("SUSPENDIDO");
    }

    @Test
    @DisplayName("rechaza: un aviso con un nivel fuera del pacto, antes de tocar nada")
    void nivelFueraDelPacto() {
        UUID usuario = abrirSinDocumento("+59177090005");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new VerificacionIniciada(
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), usuario, "PLATINO"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(estadoDe(usuario)).isEqualTo("INCOMPLETO_KYC");
    }
}
