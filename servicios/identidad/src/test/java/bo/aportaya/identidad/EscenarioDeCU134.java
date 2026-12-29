package bo.aportaya.identidad;

import bo.aportaya.identidad.aplicacion.CU134AvisarMedida;
import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134ExplicarMedida;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida.Evidencia;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida.Propuesta;
import bo.aportaya.identidad.aplicacion.CU134ResolverApelacion;
import bo.aportaya.identidad.dominio.AvisoDeMedida;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Hechos;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Relacion;
import bo.aportaya.identidad.dominio.puertos.EvidenciaDeStepUp;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.identidad.infraestructura.ParticipantesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-134 contra PostgreSQL real: el armado y las ayudas que comparten {@link CU134Test} y
 * {@link CU134ApelacionTest}. El segundo factor es un doble declarado del puerto {@link EvidenciaDeStepUp}:
 * acepta una sola evidencia conocida (la real se prueba en CU-08).
 */
abstract class EscenarioDeCU134 {

    static final String EVIDENCIA = "evidencia-step-up-de-prueba";

    static DSLContext dsl;
    static DSLContext siembra;
    static TransactionTemplate transaccion;
    static FixturaDeIdentidad fixtura;
    static CU134ConsultarParticipante consulta;
    static CU134GestionarMedida medidas;
    static CU134ExplicarMedida textos;
    static CU134ResolverApelacion apelaciones;
    static CU134AvisarMedida avisos;
    private static final List<UUID> CREADAS = new ArrayList<>();

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_identidad");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        siembra = TransaccionesDePrueba.siembra(fuente);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        fixtura = new FixturaDeIdentidad(siembra);
        Datos datos = new Datos(dsl);
        EvidenciaDeStepUp stepUp = (actor, evidencia, acto, recurso) -> EVIDENCIA.equals(evidencia);
        var repo = new MedidasDeCuentaRepositorio();
        consulta = new CU134ConsultarParticipante(
                datos, new ParticipantesRepositorio(), repo, stepUp, Reloj.delSistema(), Avisos.deIdentidad(), 120, 30);
        medidas = new CU134GestionarMedida(
                datos, repo, new AccesosRepositorio(), stepUp, new Outbox("identidad"), Reloj.delSistema());
        textos = new CU134ExplicarMedida(
                datos, repo, new AccesosRepositorio(), stepUp, new Outbox("identidad"), Reloj.delSistema());
        apelaciones = new CU134ResolverApelacion(
                datos, repo, new AccesosRepositorio(), stepUp, new Outbox("identidad"), Reloj.delSistema());
        avisos = new CU134AvisarMedida(
                datos, repo, new AccesosRepositorio(), stepUp, new Outbox("identidad"), Reloj.delSistema(), false);
        // Sinteticos: la base de prueba no trae las semillas, y sin feriados del anio el plazo no se calcula.
        siembra.execute(
                """
                INSERT INTO catalogo.dia_no_habil (fecha, descripcion, alcance)
                SELECT make_date(anio, 1, 1), 'Feriado sintetico de prueba', 'NACIONAL'
                  FROM generate_series(extract(year FROM now())::int - 1, extract(year FROM now())::int + 2) AS anio
                 WHERE NOT EXISTS (SELECT 1 FROM catalogo.dia_no_habil d WHERE d.fecha = make_date(anio, 1, 1))
                """);
        siembra.execute(
                """
                INSERT INTO identidad.politica_medida_cuenta
                    (version, plazo_descargo_dias_habiles, plazo_apelacion_dias_habiles,
                     plazo_resolucion_apelacion_dias_habiles, prescribe_en_meses,
                     duracion_maxima_suspension_dias, fuente, vigente_desde)
                VALUES ('prueba-cu134', 5, 5, 10, 12, 90, 'prueba sintetica', now() - interval '1 day')
                ON CONFLICT (version) DO NOTHING
                """);
    }

    static UUID persona() {
        UUID id = fixtura.usuario(TelefonosDePrueba.unico());
        CREADAS.add(id);
        return id;
    }

    /** La base de prueba es compartida y el piloto tiene cupo de personas: lo que se crea aca no lo ocupa despues. */
    @AfterAll
    static void liberarElPiloto() {
        CREADAS.forEach(id -> dsl.execute("UPDATE identidad.usuario SET estado = 'ELIMINADO' WHERE id = ?", id));
        CREADAS.clear();
    }

    static AvisoDeMedida visto(OffsetDateTime cuando) {
        return new AvisoDeMedida(UUID.randomUUID(), AvisoDeMedida.Hecho.VISTO_EN_BANDEJA, Optional.empty(), cuando);
    }

    static ContextoSesion notificaciones() {
        return ContextoSesion.de(
                persona(),
                "SERVICIO_NOTIFICACIONES",
                new Traza(UUID.randomUUID().toString()));
    }

    static ContextoSesion como(UUID usuario) {
        return ContextoSesion.de(
                usuario, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    static CU134GestionarMedida.Vista proponer(UUID por, UUID sobre, String causal, String medida, boolean cautelar) {
        return proponerConClave(
                por, sobre, causal, medida, cautelar, UUID.randomUUID().toString());
    }

    static CU134GestionarMedida.Vista proponerConClave(
            UUID por, UUID sobre, String causal, String medida, boolean cautelar, String clave) {
        return transaccion.execute(e -> medidas.proponer(
                sobre,
                new Propuesta(
                        causal,
                        medida,
                        cautelar,
                        "Hallazgo documentado por el equipo de prevencion de fraude en la revision semanal.",
                        List.of(new Evidencia("Captura de los intentos de acceso", null)),
                        Optional.empty(),
                        Optional.empty()),
                clave,
                como(por)));
    }

    static final String HECHOS =
            "El 12 de diciembre se cambio el telefono de tu cuenta y se pidieron tres retiros en una hora.";
    static final String RAZONES =
            "Los retiros salieron desde un telefono que no reconociste y no pudimos comprobar que fueras vos.";

    /** Lo que hace falta antes de avisar: alguien escribe los hechos y otra persona los aprueba. */
    static void explicar(UUID expediente, UUID analista, Hechos hechos) {
        transaccion.execute(e -> textos.escribir(expediente, hechos, como(analista)));
        transaccion.execute(e -> textos.revisar(expediente, true, null, como(persona())));
    }

    static CU134GestionarMedida.Vista avisar(UUID expediente, UUID analista) {
        explicar(expediente, analista, new Hechos(Relacion.NINGUNA, HECHOS));
        return transaccion.execute(e -> avisos.registrar(expediente, visto(OffsetDateTime.now()), notificaciones()));
    }

    static CU134GestionarMedida.Vista decidir(UUID por, UUID expediente, String resultado) {
        return transaccion.execute(e -> medidas.decidir(
                expediente,
                resultado,
                "La evidencia del sistema y el descargo se ponderaron y sostienen la medida propuesta.",
                Optional.of(RAZONES).filter(r -> "CONFIRMADA".equals(resultado)),
                EVIDENCIA,
                como(por)));
    }

    static UUID expedienteDecidido(UUID analista, UUID responsable, UUID participante) {
        UUID id = proponer(analista, participante, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", true)
                .expediente()
                .id();
        avisar(id, analista);
        transaccion.execute(e -> medidas.descargo(
                id, "Presento mi descargo con los comprobantes de mis pagos.", List.of(), como(participante)));
        decidir(responsable, id, "CONFIRMADA");
        return id;
    }

    static String estadoDe(UUID usuario) {
        return siembra.fetchValue("SELECT estado FROM identidad.usuario WHERE id = ?", usuario)
                .toString();
    }

    static String telefonoDe(UUID usuario) {
        return siembra.fetchValue("SELECT telefono_e164 FROM identidad.usuario WHERE id = ?", usuario)
                .toString();
    }

    static int filasDeDinero() {
        return siembra.fetchSingle(
                        """
                        SELECT (SELECT count(*) FROM aportes.obligacion_aporte)
                             + (SELECT count(*) FROM entregas.entrega_fondo)
                             + (SELECT count(*) FROM grupos.cupo)
                        """)
                .get(0, Integer.class);
    }

    static String rechazaLaBase(String sql, Object... valores) {
        try {
            transaccion.execute(estado -> {
                TransaccionesDePrueba.comoDueno(siembra).execute(sql, valores);
                estado.setRollbackOnly();
                return null;
            });
            return "";
        } catch (RuntimeException e) {
            Throwable raiz = e;
            while (raiz.getCause() != null && raiz.getCause() != raiz) {
                raiz = raiz.getCause();
            }
            return String.valueOf(raiz.getMessage());
        }
    }
}
