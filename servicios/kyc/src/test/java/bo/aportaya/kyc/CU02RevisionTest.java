package bo.aportaya.kyc;

import static bo.aportaya.kyc.ExpedientesDePrueba.avisos;
import static bo.aportaya.kyc.ExpedientesDePrueba.clave;
import static bo.aportaya.kyc.ExpedientesDePrueba.contexto;
import static bo.aportaya.kyc.ExpedientesDePrueba.expediente;
import static bo.aportaya.kyc.ExpedientesDePrueba.expedienteCompleto;
import static bo.aportaya.kyc.ExpedientesDePrueba.persona;
import static bo.aportaya.kyc.ExpedientesDePrueba.usuario;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bo.aportaya.kyc.aplicacion.AvisoDeVerificacionResuelta;
import bo.aportaya.kyc.aplicacion.CU02RevisarExpediente;
import bo.aportaya.kyc.aplicacion.LecturasDelExpediente;
import bo.aportaya.kyc.infraestructura.RegistroDeAccesoRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.kyc.infraestructura.ResolucionRepositorio;
import bo.aportaya.kyc.infraestructura.RevisionRepositorio;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.archivos.ContenidoAlmacenado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * La cola, las fotos y la decision del portal de riesgo, contra PostgreSQL real.
 *
 * <p>H4.S3.M4: se mudo de identidad. Los datos del titular los da el doble {@link TitularesEnMemoria} (contrato de
 * {@code /usuarios/titulares/consulta}); la activacion de la cuenta ya no es de kyc y se reemplaza por el aviso
 * {@code kyc.verificacion_resuelta} en el outbox, que es lo que identidad consume para activarla.
 */
class CU02RevisionTest {
    private static DSLContext dsl;
    private static DSLContext dslFixtura;
    private static TransactionTemplate transaccion;
    private static RevisionRepositorio repositorio;
    private static final ObjectMapper JSON = new ObjectMapper();

    /** La IP de la peticion, que va a la bitacora de lectura (H4.S3.M5). Sintetica. */
    static final String IP = "192.0.2.10";

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_kyc");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        repositorio = new RevisionRepositorio();
        ExpedientesDePrueba.usar(dslFixtura);
    }

    static CU02RevisarExpediente caso(
            DSLContext dsl, TitularesEnMemoria titulares, AlmacenDeArchivos almacen, Reloj reloj) {
        var datos = new Datos(dsl);
        return new CU02RevisarExpediente(
                new LecturasDelExpediente(
                        new RevisionRepositorio(),
                        new RegistroRepositorio(),
                        new RegistroDeAccesoRepositorio(),
                        datos,
                        reloj),
                new RevisionRepositorio(),
                new ResolucionRepositorio(),
                new AvisoDeVerificacionResuelta(new Outbox("kyc")),
                titulares,
                almacen,
                datos,
                reloj);
    }

    /** Un repositorio suelto, con la sesion del portal de riesgo: sin sesion la politica de fila no deja ver nada. */
    private static <T> T comoOperador(java.util.function.Function<DSLContext, T> consulta) {
        var operador = ContextoSesion.de(
                UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> new Datos(dsl).conContexto(operador, consulta));
    }

    @Test
    void colaDistingueFotosCargadasDeRellenosYFiltraPorEstado() {
        var titulares = new TitularesEnMemoria();
        UUID usuario = titulares.conocido(persona(), "Ana", "Quispe", "ana@example.test");
        UUID verificacion = expediente(usuario, "PENDIENTE", true);
        String reverso = clave(usuario, "reverso");
        dslFixtura.execute(
                "UPDATE kyc.documento_identidad SET url_anverso = ?, url_reverso = ? WHERE usuario_id = ?",
                "local://documentos/relleno",
                reverso,
                usuario);
        String selfie = clave(usuario, "selfie");
        dslFixtura.execute("UPDATE kyc.verificacion_kyc SET url_selfie = ? WHERE id = ?", selfie, verificacion);
        UUID sinDocumento = titulares.conocido(persona(), "Luis", "Mamani");
        UUID otraVerificacion = expediente(sinDocumento, "EN_REVISION", false);
        var caso = caso(dsl, titulares, mock(AlmacenDeArchivos.class), Reloj.delSistema());
        ContextoSesion revisor = contexto(persona());

        var pendientes = transaccion.execute(e -> caso.cola("PENDIENTE", IP, revisor));
        var fila = pendientes.stream()
                .filter(it -> it.verificacionId().equals(verificacion))
                .findFirst()
                .orElseThrow();
        assertThat(fila.nombreCompleto()).isEqualTo("Ana Quispe");
        assertThat(fila.correo()).isEqualTo("ana@example.test");
        assertThat(fila.documento()).isEqualTo("CI LP");
        assertThat(fila.fotos()).containsExactly("REVERSO", "SELFIE");
        assertThat(pendientes).noneMatch(it -> it.verificacionId().equals(otraVerificacion));

        var todos = transaccion.execute(e -> caso.cola(null, IP, revisor));
        assertThat(todos)
                .anyMatch(it -> it.verificacionId().equals(otraVerificacion)
                        && it.documento() == null
                        && it.fotos().isEmpty());
        assertThatThrownBy(() -> comoOperador(contexto -> repositorio.claveDeFoto(contexto, verificacion, "ANVERSO")))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("no esta cargada");
        assertThat(CU02RevisionTest.<String>comoOperador(
                        contexto -> repositorio.claveDeFoto(contexto, verificacion, "REVERSO")))
                .isEqualTo(reverso);
        assertThat(CU02RevisionTest.<String>comoOperador(
                        contexto -> repositorio.claveDeFoto(contexto, verificacion, "SELFIE")))
                .isEqualTo(selfie);
        assertThatThrownBy(() -> comoOperador(contexto -> repositorio.claveDeFoto(contexto, verificacion, "LADO")))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("no existe");
        assertThatThrownBy(
                        () -> comoOperador(contexto -> repositorio.claveDeFoto(contexto, UUID.randomUUID(), "SELFIE")))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("expediente no existe");
    }

    /**
     * H4.S3.M4 (AMB-F10), los tres niveles del contrato con identidad: la cola entera se completa con UN pedido por lote
     * (correcto); el expediente cuyo titular identidad no conoce no se muestra, como hacia el INNER JOIN (limite); con
     * identidad caida la cola no sale a medias, sale AP-CU01-13 (invalido).
     */
    @Test
    void colaPideLosTitularesEnUnSoloLoteYDescartaLosQueIdentidadNoConoce() {
        var titulares = new TitularesEnMemoria();
        UUID conocido = titulares.conocido(persona(), "Rosa", "Condori");
        UUID vConocido = expediente(conocido, "EN_REVISION", true);
        UUID vHuerfano = expediente(usuario(), "EN_REVISION", true);
        var caso = caso(dsl, titulares, mock(AlmacenDeArchivos.class), Reloj.delSistema());
        ContextoSesion revisor = contexto(persona());

        var cola = transaccion.execute(e -> caso.cola("EN_REVISION", IP, revisor));

        assertThat(cola).anyMatch(it -> it.verificacionId().equals(vConocido));
        assertThat(cola).noneMatch(it -> it.verificacionId().equals(vHuerfano));
        assertThat(titulares.pedidos()).hasSize(1);
        assertThat(titulares.pedidos().get(0)).contains(conocido);

        titulares.caer();
        assertThatThrownBy(() -> transaccion.execute(e -> caso.cola("EN_REVISION", IP, revisor)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-13"));
    }

    @Test
    void fotoYContenidoSoloLeenLaClaveVerificadaDelExpediente() {
        UUID usuario = persona();
        UUID verificacion = expediente(usuario, "PENDIENTE", true);
        String anverso = clave(usuario, "anverso");
        dslFixtura.execute("UPDATE kyc.documento_identidad SET url_anverso = ? WHERE usuario_id = ?", anverso, usuario);
        ClaveObjeto objeto = ClaveObjeto.de(anverso);
        AlmacenDeArchivos almacen = mock(AlmacenDeArchivos.class);
        when(almacen.urlTemporal(objeto, Duration.ofMinutes(10))).thenReturn("https://foto-temporal");
        when(almacen.leer(objeto))
                .thenReturn(new ContenidoAlmacenado(new ByteArrayInputStream(new byte[] {1}), 1, "image/jpeg"));
        var caso = caso(dsl, new TitularesEnMemoria(), almacen, Reloj.fijo(Instant.parse("2026-09-24T12:00:00Z")));
        ContextoSesion contexto = contexto(persona());

        var enlace = transaccion.execute(estado -> caso.foto(verificacion, "ANVERSO", IP, contexto));
        assertThat(enlace.url()).isEqualTo("https://foto-temporal");
        assertThat(enlace.vigenteHasta().toInstant()).isEqualTo(Instant.parse("2026-09-24T12:10:00Z"));
        var contenido = transaccion.execute(estado -> caso.contenido(verificacion, "ANVERSO", IP, contexto));
        assertThat(contenido.bytes()).isEqualTo(1);
        verify(almacen).leer(objeto);
        assertThatThrownBy(() -> transaccion.execute(estado -> caso.foto(verificacion, "REVERSO", IP, contexto)))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("no esta cargada");
    }

    @Test
    void resolverRegistraRevisorYMotivoYRechazaDecisionesIncompletas() {
        var titulares = new TitularesEnMemoria();
        UUID titular = titulares.conocido(persona(), "Ana", "Quispe");
        UUID verificacion = expediente(titular, "PENDIENTE", false);
        UUID revisor = persona();
        ContextoSesion contexto = contexto(revisor);
        var caso =
                caso(dsl, titulares, mock(AlmacenDeArchivos.class), Reloj.fijo(Instant.parse("2026-09-24T12:00:00Z")));

        assertThatThrownBy(() -> caso.resolver(verificacion, "RECHAZAR", null, contexto))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("decir por que");
        assertThatThrownBy(() -> caso.resolver(verificacion, "RECHAZAR", " ", contexto))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("decir por que");
        transaccion.execute(estado -> {
            caso.resolver(verificacion, "RECHAZAR", "Foto ilegible", contexto);
            return null;
        });
        var rechazado = transaccion.execute(e -> caso.cola("RECHAZADA", IP, contexto)).stream()
                .filter(it -> it.verificacionId().equals(verificacion))
                .findFirst()
                .orElseThrow();
        assertThat(rechazado.motivoRechazo()).isEqualTo("Foto ilegible");
        assertThat(dslFixtura
                        .fetchOne("SELECT revisada_por FROM kyc.verificacion_kyc WHERE id = ?", verificacion)
                        .get(0, UUID.class))
                .isEqualTo(revisor);

        // Antes este mismo expediente se APROBABA despues de rechazado, sin fotos y sin
        // documento: el test fijaba justo lo que el contrato prohibe. Un expediente ya
        // resuelto no se vuelve a decidir (se pisaria quien lo reviso y cuando).
        assertThatThrownBy(() -> transaccion.execute(estado -> {
                    caso.resolver(verificacion, "APROBAR", null, contexto);
                    return null;
                }))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("ya fue resuelto");
        assertThat(dslFixtura.fetchValue("SELECT estado FROM kyc.verificacion_kyc WHERE id = ?", verificacion))
                .isEqualTo("RECHAZADA");
        assertThat(avisos(AvisoDeVerificacionResuelta.TIPO, verificacion))
                .as("el segundo intento se revierte entero, sin un segundo aviso")
                .isEqualTo(1);
        assertThatThrownBy(() -> transaccion.execute(estado -> {
                    caso.resolver(UUID.randomUUID(), "APROBAR", null, contexto);
                    return null;
                }))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("expediente no existe");
    }

    /**
     * Antes (identidad): aprobar activaba al usuario PENDIENTE y le asignaba PARTICIPANTE en la misma transaccion, y
     * rechazar no. Ahora la cuenta es de identidad: lo observable de kyc es el aviso {@code kyc.verificacion_resuelta}
     * que identidad consume para hacer exactamente eso (su prueba de consumidor, {@code CUActivacionPorKycTest}, cubre la
     * activacion, el rol y el reenvio). Se verifica UN aviso por decision, con la decision y el nivel que otorga.
     */
    @Test
    void aprobarElExpedienteActivaAlUsuarioPendienteYRechazarNo() throws Exception {
        UUID aprobado = persona();
        UUID rechazado = persona();
        // Aprobar exige las cinco fotos y un documento vigente (AP-CU01-09/10/11); rechazar no exige nada de eso.
        UUID vAprobada = expedienteCompleto(aprobado, "2030-01-01");
        UUID vRechazada = expediente(rechazado, "EN_REVISION", false);
        dslFixtura.execute("UPDATE kyc.verificacion_kyc SET nivel_solicitado = 'AVANZADO' WHERE id = ?", vAprobada);
        UUID revisor = persona();
        ContextoSesion contexto = contexto(revisor);
        var caso = caso(
                dsl,
                new TitularesEnMemoria(),
                mock(AlmacenDeArchivos.class),
                Reloj.fijo(Instant.parse("2026-09-24T12:00:00Z")));

        transaccion.execute(estado -> {
            caso.resolver(vAprobada, "APROBAR", null, contexto);
            caso.resolver(vRechazada, "RECHAZAR", "Documento ilegible", contexto);
            return null;
        });

        var deLaAprobacion = JSON.readTree(aviso(vAprobada));
        assertThat(deLaAprobacion.get("decision").asText()).isEqualTo("APROBADA");
        assertThat(deLaAprobacion.get("nivelKyc").asText()).isEqualTo("COMPLETO");
        assertThat(deLaAprobacion.get("usuarioId").asText()).isEqualTo(aprobado.toString());
        assertThat(deLaAprobacion.get("revisadaPor").asText()).isEqualTo(revisor.toString());
        var delRechazo = JSON.readTree(aviso(vRechazada));
        assertThat(delRechazo.get("decision").asText()).isEqualTo("RECHAZADA");
        assertThat(delRechazo.get("nivelKyc").asText()).isEqualTo("NINGUNO");
        assertThat(avisos(AvisoDeVerificacionResuelta.TIPO, vAprobada)).isEqualTo(1);
        assertThat(avisos(AvisoDeVerificacionResuelta.TIPO, vRechazada)).isEqualTo(1);
        // El documento se resuelve con el expediente: aprobar lo aprueba y su hash es el que lee el cotejo; rechazar
        // no.
        assertThat(dslFixtura.fetchValue("SELECT estado FROM kyc.documento_identidad WHERE usuario_id = ?", aprobado))
                .hasToString("APROBADA");
        var registro = new RegistroRepositorio();
        assertThat(CU02RevisionTest.<java.util.Optional<String>>comoOperador(
                        d -> registro.hashDelDocumento(d, aprobado)))
                .isPresent();
        assertThat(CU02RevisionTest.<java.util.Optional<String>>comoOperador(
                        d -> registro.hashDelDocumento(d, rechazado)))
                .isEmpty();
    }

    private static String aviso(UUID verificacion) {
        return dslFixtura
                .fetchValue(
                        "SELECT payload::text FROM kyc.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        AvisoDeVerificacionResuelta.TIPO,
                        verificacion)
                .toString();
    }
}
