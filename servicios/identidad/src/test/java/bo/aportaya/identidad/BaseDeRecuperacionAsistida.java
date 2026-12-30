package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.aplicacion.CU09DecidirRecuperacionAsistida;
import bo.aportaya.identidad.aplicacion.CU09FrenarRecuperacionAsistida;
import bo.aportaya.identidad.aplicacion.CU09RecuperarConAyuda;
import bo.aportaya.identidad.aplicacion.RastroDeRecuperacionAsistida;
import bo.aportaya.identidad.aplicacion.ReglasDeGobierno;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio;
import bo.aportaya.identidad.infraestructura.FirmasDeRecuperacionRepositorio;
import bo.aportaya.identidad.infraestructura.ProteccionDeVerificacionCorreo;
import bo.aportaya.identidad.infraestructura.RecuperacionAsistidaRepositorio;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.identidad.web.generado.modelo.RecuperacionAsistida;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.archivos.ContenidoEntrante;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;

/**
 * CU-09 §4b contra PostgreSQL real y con el rol {@code svc_identidad}. Dobles declarados: el almacen de fotos, el correo y la
 * evidencia del segundo factor (tiene sus propias pruebas).
 */
abstract class BaseDeRecuperacionAsistida extends BaseDeClaveOlvidada {

    protected static final List<String> CARAS = List.of("ANVERSO", "REVERSO", "SELFIE");

    protected CU09RecuperarConAyuda ayuda;
    protected CU09DecidirRecuperacionAsistida equipo;
    protected CU09FrenarRecuperacionAsistida freno;
    protected bo.aportaya.identidad.aplicacion.VencerRecuperacionesAsistidas vencimiento;
    protected AlmacenDeArchivos almacen;
    /** Lo que declara quien pide en los pedidos que arma la prueba. */
    protected boolean perdioAutenticador;

    /** Lo que declara quien firma en las pruebas: que vio a la persona en vivo. */
    protected boolean enVivo;

    protected UUID ana;
    protected UUID beto;

    @BeforeEach
    void armarAsistida() {
        almacen = mock(AlmacenDeArchivos.class);
        when(almacen.guardar(any(), any(), any()))
                .thenAnswer(i -> new ArchivoGuardado(
                        ClaveObjeto.de("s3://identidad/" + UUID.randomUUID() + "/foto-" + UUID.randomUUID()),
                        "0".repeat(64),
                        "image/jpeg",
                        10));
        var datos = new Datos(dsl);
        var secretos = new SecretoDeInvitacion(PEPPER);
        var expedientes = new RecuperacionAsistidaRepositorio();
        var rastro = new RastroDeRecuperacionAsistida(new Outbox("identidad"));
        ayuda = new CU09RecuperarConAyuda(
                datos,
                servicio,
                new UsuarioRepositorio(),
                expedientes,
                new ClaveOlvidadaRepositorio(secretos),
                codigoAsistido,
                new ProteccionDeVerificacionCorreo(PEPPER),
                secretos,
                new bo.aportaya.identidad.aplicacion.CorreoDelPedidoAsistido(correo, cupo(datos)),
                new bo.aportaya.identidad.aplicacion.SubidaDeFotoAsistida(datos, servicio, expedientes, almacen, 5),
                reloj,
                new bo.aportaya.identidad.aplicacion.TopesDeRecuperacionAsistida(expedientes, 3, 50, 5, 1000),
                new bo.aportaya.identidad.infraestructura.CierreDeRecuperacionesRepositorio(),
                new bo.aportaya.identidad.infraestructura.PersonaQueRecuperaRepositorio(),
                Duration.ofDays(90),
                Duration.ofDays(7),
                0);
        equipo = new CU09DecidirRecuperacionAsistida(
                datos,
                new FirmasDeRecuperacionRepositorio(),
                rastro,
                mock(ReglasDeGobierno.class),
                new bo.aportaya.identidad.infraestructura.AccesoRepositorio(),
                new bo.aportaya.identidad.infraestructura.CredencialRepositorio(),
                new bo.aportaya.identidad.infraestructura.CierreDeRecuperacionesRepositorio(),
                new bo.aportaya.identidad.infraestructura.RetencionPorRecuperacionRepositorio(),
                almacen,
                reloj,
                ESPERA);
        freno = new CU09FrenarRecuperacionAsistida(
                datos,
                new bo.aportaya.identidad.infraestructura.CierreDeRecuperacionesRepositorio(),
                new bo.aportaya.identidad.infraestructura.AccesoRepositorio(),
                new bo.aportaya.identidad.infraestructura.RetencionPorRecuperacionRepositorio(),
                rastro,
                reloj,
                Duration.ofDays(90),
                Duration.ofDays(7));
        vencimiento = new bo.aportaya.identidad.aplicacion.VencerRecuperacionesAsistidas(
                datos,
                servicio,
                new bo.aportaya.identidad.infraestructura.CierreDeRecuperacionesRepositorio(),
                new bo.aportaya.identidad.infraestructura.RetencionPorRecuperacionRepositorio(),
                rastro,
                almacen,
                reloj,
                Duration.ofDays(7),
                Duration.ofDays(90));
        ana = persona().id();
        beto = persona().id();
    }

    protected record Pedido(UUID id, String credencial, String correoNuevo) {}

    protected Pedido correoConfirmado(String identificador) {
        return correoConfirmado(identificador, "nuevo-" + UUID.randomUUID() + "@ejemplo.test");
    }

    protected Pedido correoConfirmado(String identificador, String correoNuevo) {
        UUID id = UUID.randomUUID();
        ayuda.solicitar(
                new CU09RecuperarConAyuda.Solicitud(id, identificador, correoNuevo, perdioAutenticador, null),
                origen());
        String credencial =
                ayuda.confirmarCorreo(id, correo.ultimo().codigo(), origen()).orElseThrow();
        return new Pedido(id, credencial, correoNuevo);
    }

    protected Pedido enRevision(Persona duenia) {
        return enRevision(duenia.telefono());
    }

    protected Pedido enRevision(String identificador) {
        return enRevision(identificador, "nuevo-" + UUID.randomUUID() + "@ejemplo.test");
    }

    protected Pedido enRevision(String identificador, String correoNuevo) {
        Pedido p = correoConfirmado(identificador, correoNuevo);
        CARAS.forEach(cara -> ayuda.subirFoto(p.id, p.credencial, cara, foto(), origen()));
        ayuda.enviar(p.id, p.credencial, origen());
        return p;
    }

    protected Pedido aprobado(Persona duenia) {
        Pedido p = enRevision(duenia);
        verificar(p.id, ana);
        aprobar(p.id, beto);
        return p;
    }

    protected RecuperacionAsistida verificar(UUID id, UUID quien) {
        return servicio.execute(t -> equipo.verificar(id, "Las fotos coinciden", enVivo, "evidencia", operador(quien)));
    }

    protected RecuperacionAsistida aprobar(UUID id, UUID quien) {
        return servicio.execute(
                t -> equipo.aprobar(id, "Revisado el expediente", enVivo, "evidencia", operador(quien)));
    }

    protected java.util.Optional<java.time.OffsetDateTime> enEspera(Persona quien) {
        return servicio.execute(t -> freno.enEspera(como(quien.id())));
    }

    protected int frenar(Persona quien) {
        return servicio.execute(t -> freno.frenar(como(quien.id()))).frenadas();
    }

    protected List<UUID> ids() {
        return servicio
                .execute(t -> equipo.listar("EN_REVISION", 100, null, null, operador(ana), "127.0.0.1"))
                .getItems()
                .stream()
                .map(RecuperacionAsistida::getId)
                .toList();
    }

    protected static ContextoSesion operador(UUID quien) {
        return ContextoSesion.de(quien, "SOPORTE", new Traza(UUID.randomUUID().toString()));
    }

    protected static ContenidoEntrante foto() {
        return new ContenidoEntrante(new ByteArrayInputStream(new byte[10]), 10, "foto.jpg");
    }

    protected static String correoDe(UUID usuario) {
        return siembra.fetchValue("SELECT correo FROM identidad.usuario WHERE id = ?", usuario)
                .toString();
    }

    protected static int avisosDeEspera(UUID usuario) {
        return siembra.fetch(
                        """
                        SELECT 1 FROM identidad.evento_dominio WHERE agregado_id = ?
                         AND tipo = 'identidad.recuperacion_en_espera'
                         AND payload->>'eventoNotificable' = 'RECUPERACION_ASISTIDA_EN_ESPERA'
                        """,
                        usuario)
                .size();
    }

    protected static void rechaza(String codigo, ThrowingCallable acto) {
        assertThatThrownBy(acto).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }
}
