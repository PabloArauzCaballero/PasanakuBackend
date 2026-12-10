package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.kyc.aplicacion.AnotarFotoEnExpediente;
import bo.aportaya.kyc.aplicacion.CU02IniciarVerificacion;
import bo.aportaya.kyc.dominio.DocumentoDeIdentidad;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.kyc.aplicacion.CU02GuardarFotoDelExpediente.Cara;
import bo.aportaya.kyc.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F1.L4.M20 · IDCU-SEG-086, contra PostgreSQL real: una foto solo entra mientras el expediente no
 * tiene decision; despues de APROBADA, RECHAZADA o VENCIDA la evidencia anterior queda intacta.
 * Datos sinteticos (regla 97.6).
 */
class CUEvidenciaInmutableTest {

    private static DSLContext dsl;
    private static TransactionTemplate transaccion;
    private static AnotarFotoEnExpediente anotar;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        anotar = new AnotarFotoEnExpediente(new ExpedienteRepositorio(), new Datos(dsl));
        ExpedientesDePrueba.usar(dsl);
    }

    private static bo.aportaya.kyc.aplicacion.AperturaDelExpediente apertura() {
        return new bo.aportaya.kyc.aplicacion.AperturaDelExpediente(
                new RegistroRepositorio(),
                new bo.aportaya.kyc.aplicacion.AvisoDeVerificacionIniciada(
                        new bo.aportaya.plataforma.mensajeria.Outbox("kyc")));
    }

    /** Un documento sintetico vigente con un numero que nadie mas tiene. */
    private static DocumentoDeIdentidad carnetNuevo() {
        String numero = String.valueOf(10_000_000 + (Math.abs(UUID.randomUUID().hashCode()) % 80_000_000));
        return DocumentoDeIdentidad.de(
                DocumentoDeIdentidad.Tipo.CI,
                numero,
                "pimienta-de-prueba",
                "BO",
                "LP",
                java.time.LocalDate.now().plusYears(4));
    }

    private static ArchivoGuardado foto(UUID usuario, String cara) {
        return new ArchivoGuardado(
                ClaveObjeto.de(ExpedientesDePrueba.clave(usuario, cara)), "h".repeat(64), "image/jpeg", 10);
    }

    private void subir(UUID usuario, Cara cara) {
        transaccion.execute(e -> {
            anotar.ejecutar(
                    usuario,
                    cara,
                    foto(usuario, cara.name().toLowerCase()),
                    UUID.randomUUID().toString());
            return null;
        });
    }

    private String selfieDe(UUID usuario) {
        return (String) dsl.fetchValue("SELECT url_selfie FROM kyc.verificacion_kyc WHERE usuario_id = ?", usuario);
    }

    private String anversoDe(UUID usuario) {
        return (String) dsl.fetchValue("SELECT url_anverso FROM kyc.documento_identidad WHERE usuario_id = ?", usuario);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDIENTE", "EN_REVISION"})
    @DisplayName("Dado un expediente sin decisión · Cuando se sube una foto · Entonces se guarda")
    void sinDecisionAcepta(String estado) {
        UUID usuario = ExpedientesDePrueba.usuario();
        ExpedientesDePrueba.expediente(usuario, estado, true);

        subir(usuario, Cara.SELFIE);
        subir(usuario, Cara.ANVERSO);

        assertThat(selfieDe(usuario)).isNotNull();
        assertThat(anversoDe(usuario)).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"APROBADA", "RECHAZADA", "VENCIDA"})
    @DisplayName(
            "Dado un expediente ya decidido · Cuando se sube una foto (de la verificación o del documento) · Entonces se rechaza y la foto anterior queda intacta")
    void decididoRechaza(String estado) {
        UUID usuario = ExpedientesDePrueba.usuario();
        ExpedientesDePrueba.expediente(usuario, "PENDIENTE", true);
        subir(usuario, Cara.SELFIE);
        subir(usuario, Cara.ANVERSO);
        String selfieAntes = selfieDe(usuario);
        String anversoAntes = anversoDe(usuario);
        dsl.execute("UPDATE kyc.verificacion_kyc SET estado = ? WHERE usuario_id = ?", estado, usuario);

        for (Cara cara : new Cara[] {Cara.SELFIE, Cara.PERFIL_IZQUIERDO, Cara.ANVERSO, Cara.REVERSO}) {
            assertThatThrownBy(() -> subir(usuario, cara))
                    .isInstanceOfSatisfying(
                            ConflictoDeEstado.class, e -> assertThat(e.codigo()).isEqualTo(CodigoError.de(1, 8)));
        }

        assertThat(selfieDe(usuario)).isEqualTo(selfieAntes);
        assertThat(anversoDe(usuario)).isEqualTo(anversoAntes);
        // Y no se agrego NI UNA fila de evidencia: las dos que habia (selfie y anverso) siguen siendo las unicas.
        assertThat(fotosDe(usuario)).isEqualTo(2);
    }

    private long fotosDe(UUID usuario) {
        return dsl.fetchCount(
                DSL.table(DSL.name("kyc", "foto_expediente")),
                DSL.field(DSL.name("usuario_id"), UUID.class).eq(usuario));
    }

    @Test
    @DisplayName(
            "Dado un expediente sin decision · Cuando se sube la misma cara dos veces · Entonces son DOS filas de evidencia (append-only) y el puntero vigente es la ultima")
    void cadaFotoEsUnaFila() {
        UUID usuario = ExpedientesDePrueba.usuario();
        ExpedientesDePrueba.expediente(usuario, "EN_REVISION", true);

        subir(usuario, Cara.SELFIE);
        String primera = selfieDe(usuario);
        subir(usuario, Cara.SELFIE);

        assertThat(fotosDe(usuario)).isEqualTo(2);
        assertThat(selfieDe(usuario)).isNotEqualTo(primera);
    }

    @Test
    @DisplayName(
            "Dada una foto ya guardada · Cuando alguien intenta un UPDATE o un DELETE directo sobre foto_expediente · Entonces el trigger append-only lo bloquea")
    void elTriggerBloqueaUpdateYDelete() {
        UUID usuario = ExpedientesDePrueba.usuario();
        ExpedientesDePrueba.expediente(usuario, "EN_REVISION", true);
        subir(usuario, Cara.ANVERSO);

        assertThatThrownBy(() -> dsl.execute(
                        "UPDATE kyc.foto_expediente SET clave_objeto = 'otra' WHERE usuario_id = ?", usuario))
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> dsl.execute("DELETE FROM kyc.foto_expediente WHERE usuario_id = ?", usuario))
                .hasMessageContaining("append-only");
        assertThat(fotosDe(usuario)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una verificacion RECHAZADA · Cuando la persona recaptura · Entonces se abre una verificacion NUEVA, las fotos nuevas son de ella y la rechazada conserva las suyas intactas")
    void laRecapturaAbreUnaVerificacionNueva() {
        UUID usuario = ExpedientesDePrueba.usuario();
        UUID vieja = ExpedientesDePrueba.expediente(usuario, "EN_REVISION", true);
        subir(usuario, Cara.SELFIE);
        String selfieVieja = (String) dsl.fetchValue(
                "SELECT clave_objeto FROM kyc.foto_expediente WHERE verificacion_id = ? AND cara = 'SELFIE'", vieja);
        dsl.execute("UPDATE kyc.verificacion_kyc SET estado = 'RECHAZADA' WHERE id = ?", vieja);
        // Sigue rechazando fotos sobre la rechazada (409) hasta que se abra la nueva.
        assertThatThrownBy(() -> subir(usuario, Cara.SELFIE)).isInstanceOf(ConflictoDeEstado.class);

        var iniciar = new CU02IniciarVerificacion(
                new Datos(dsl),
                new RegistroRepositorio(),
                apertura(),
                Reloj.delSistema());
        UUID nueva = transaccion.execute(e -> iniciar.ejecutar(
                usuario, carnetNuevo(), "cifrado", UUID.randomUUID().toString()));

        assertThat(nueva).isNotEqualTo(vieja);
        subir(usuario, Cara.SELFIE);
        assertThat(dsl.fetchCount(
                        DSL.table(DSL.name("kyc", "foto_expediente")),
                        DSL.field(DSL.name("verificacion_id"), UUID.class).eq(nueva)))
                .isEqualTo(1);
        // La rechazada conserva su foto y su estado.
        assertThat(dsl.fetchValue(
                        "SELECT clave_objeto FROM kyc.foto_expediente WHERE verificacion_id = ? AND cara = 'SELFIE'",
                        vieja))
                .isEqualTo(selfieVieja);
        assertThat(dsl.fetchValue("SELECT estado FROM kyc.verificacion_kyc WHERE id = ?", vieja))
                .isEqualTo("RECHAZADA");
    }

    @Test
    @DisplayName(
            "Dada una verificacion APROBADA o en curso · Cuando se intenta una recaptura · Entonces VERIFICACION_YA_INICIADA (AP-CU01-12): no se abre otra")
    void noSeRecapturaLoAprobadoNiLoAbierto() {
        for (String estado : new String[] {"APROBADA", "EN_REVISION"}) {
            UUID usuario = ExpedientesDePrueba.usuario();
            ExpedientesDePrueba.expediente(usuario, estado, true);
            var iniciar = new CU02IniciarVerificacion(
                    new Datos(dsl),
                    new RegistroRepositorio(),
                    apertura(),
                    Reloj.delSistema());
            assertThatThrownBy(() -> transaccion.execute(e -> iniciar.ejecutar(
                            usuario,
                            carnetNuevo(),
                            "cifrado",
                            UUID.randomUUID().toString())))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class, e -> assertThat(e.codigo()).isEqualTo(CodigoError.de(1, 12)));
        }
    }

    @Test
    @DisplayName(
            "Dado alguien sin expediente · Cuando se sube una foto · Entonces sigue el mensaje de siempre, no el de «ya resuelto»")
    void sinExpedienteConservaSuMensaje() {
        UUID usuario = ExpedientesDePrueba.usuario();

        assertThatThrownBy(() -> subir(usuario, Cara.SELFIE))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeDominio.class)
                .hasMessageContaining("Todavia no hay un expediente");
    }
}
