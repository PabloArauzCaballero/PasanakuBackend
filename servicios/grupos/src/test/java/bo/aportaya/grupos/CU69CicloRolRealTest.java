package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.CU137AsignarOrdenPorCalificacion;
import bo.aportaya.grupos.aplicacion.CU69FirmarReglamento;
import bo.aportaya.grupos.aplicacion.CU69IniciarGrupo;
import bo.aportaya.grupos.aplicacion.ConsultarDetalleDelGrupo;
import bo.aportaya.grupos.aplicacion.InterruptoresDeGrupos;
import bo.aportaya.grupos.infraestructura.AdmisionRepositorio;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.grupos.infraestructura.IndicadoresComercialesRepositorio;
import bo.aportaya.grupos.infraestructura.SorteoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-6 (B-04b) · el tramo firma → conformacion → turnos → detalle con el ROL REAL del servicio ({@code svc_grupos},
 * miembro de {@code rol_aplicacion}, RLS forzada sobre {@code grupos.participante} y {@code grupos.solicitud_ingreso}).
 * El resto de las pruebas de este tramo corre como el dueno de la base, que ignora las politicas de fila: asi se escapo
 * #555. Datos sinteticos.
 *
 * <p>EJEC-11 (merge de nice-mayer, ADR-059): firmar ya no conforma ni hay sorteo que comprometer; el unico paso a
 * CONFORMADO es el inicio del organizador (CU-69), que asigna el orden por calificacion (CU-137). Las dos pruebas del
 * tramo recorren ese camino con el mismo rol real; {@code transparencia} es el doble declarado
 * {@link DobleDeCalificaciones} (todos sin historial: desempata el sorteo verificable de P-19).
 */
class CU69CicloRolRealTest extends BaseDeCU60 {

    private static final String HASH = "e".repeat(64);

    private CU69FirmarReglamento firma;
    private CU69IniciarGrupo inicio;
    private ConsultarDetalleDelGrupo detalle;
    private UUID grupo;
    private final List<UUID> usuarios = new ArrayList<>();

    @BeforeEach
    void preparar() {
        firma = new CU69FirmarReglamento(new Datos(dsl), Reloj.delSistema());
        inicio = new CU69IniciarGrupo(
                new Datos(dsl),
                new AdmisionRepositorio(),
                new CalendarioDelGrupoRepositorio(),
                Reloj.delSistema(),
                new Outbox("grupos"),
                75,
                transaccion,
                new DobleDeCalificaciones(),
                new CU137AsignarOrdenPorCalificacion(new Outbox("grupos"), new SorteoRepositorio(), Ids.seguros()),
                10);
        detalle = new ConsultarDetalleDelGrupo(new Datos(dsl), new InterruptoresDeGrupos("true", "true"));
        grupo = fixtura.grupoConformado(3);
        dslFixtura.execute("UPDATE grupos.grupo SET estado = 'ABIERTO_A_INSCRIPCION' WHERE id = ?", grupo);
        dslFixtura.execute(
                """
                INSERT INTO grupos.reglamento_grupo
                  (grupo_id, version, contenido, hash_contenido, clausulas_mora, clausulas_abandono, vigente_desde,
                   redactado_por)
                VALUES (?, 1, 'Reglamento de prueba.', ?, 'Recargo.', 'Retiro.', now(), ?)
                """,
                grupo,
                HASH,
                organizador);
        usuarios.clear();
        for (int numero = 1; numero <= 3; numero++) {
            UUID usuario = numero == 1 ? organizador : fixtura.usuario();
            UUID participante = UUID.randomUUID();
            dslFixtura.execute(
                    """
                    INSERT INTO grupos.participante
                      (id, grupo_id, usuario_id, alias, estado, es_organizador, fecha_ingreso,
                       reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                    VALUES (?, ?, ?, ?, 'ACEPTADO_PENDIENTE_FIRMA', ?, now(), 0, 0, 0)
                    """,
                    participante,
                    grupo,
                    usuario,
                    "Integrante " + numero,
                    numero == 1);
            dslFixtura.execute(
                    """
                    INSERT INTO grupos.cupo (id, grupo_id, numero, participante_id, estado, fraccion, asignado_en)
                    VALUES (gen_random_uuid(), ?, ?, ?, 'RESERVADO', 1.00, now())
                    """,
                    grupo,
                    (short) numero,
                    participante);
            usuarios.add(usuario);
        }
    }

    private static ContextoSesion participante(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private ContextoSesion organizadorComoTal() {
        return ContextoSesion.de(
                organizador, "ORGANIZADOR", new Traza(UUID.randomUUID().toString()));
    }

    /** El caso de uso, en la transaccion de la prueba, con el rol con el que corre el servicio desplegado. */
    private static <T> T comoServicio(Supplier<T> casoDeUso) {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return casoDeUso.get();
        });
    }

    @Test
    @DisplayName(
            "rls: EJEC-6 · control: con svc_grupos y SIN contexto de sesion, la politica de fila oculta los participantes")
    void sinContextoLaPoliticaOcultaLasFilas() {
        String consulta = "SELECT count(*)::int FROM grupos.participante WHERE grupo_id = ?";
        // Si esto diera 3, el rol no estaria aplicando RLS y el resto de la clase no probaria nada.
        assertThat(comoServicio(() -> dsl.fetchOne(consulta, grupo).get(0, Integer.class)))
                .isZero();
        assertThat(dslFixtura.fetchOne(consulta, grupo).get(0, Integer.class)).isEqualTo(3);
        // REV-6 R6-06.1: y el rol con el que corre es de verdad el del servicio, sin privilegio que saltee la RLS.
        assertThat(comoServicio(() -> dsl.fetchOne(
                                """
                                SELECT current_user || '/super=' || r.rolsuper || '/bypassrls=' || r.rolbypassrls
                                  FROM pg_roles r WHERE r.rolname = current_user
                                """)
                        .get(0, String.class)))
                .isEqualTo("svc_grupos/super=false/bypassrls=false");
    }

    @Test
    @DisplayName("rls: EJEC-6 · con svc_grupos, las tres firmas dejan el grupo listo y el inicio lo conforma con un "
            + "periodo por cupo (ADR-059)")
    void firmasConformanConElRolReal() {
        comoServicio(() -> firma.firmar(grupo, HASH, "127.0.0.1", participante(usuarios.get(1))));
        comoServicio(() -> firma.firmar(grupo, HASH, "127.0.0.1", participante(usuarios.get(2))));
        var ultima = comoServicio(() -> firma.firmar(grupo, HASH, "127.0.0.1", participante(usuarios.get(0))));

        assertThat(ultima.estadoDelGrupo()).isEqualTo("ABIERTO_A_INSCRIPCION");
        var iniciado = comoServicio(() -> inicio.iniciar(grupo, UUID.randomUUID(), organizadorComoTal()));

        assertThat(iniciado.estado()).isEqualTo("CONFORMADO");
        assertThat(dslFixtura
                        .fetchOne("SELECT count(*)::int FROM grupos.periodo WHERE grupo_id = ?", grupo)
                        .get(0, Integer.class))
                .isEqualTo(3);
    }

    @Test
    @DisplayName(
            "rls: EJEC-6 · con svc_grupos, el organizador inicia, el orden sale de la calificacion y cada integrante ve"
                    + " su turno")
    void sorteoYDetalleConElRolReal() {
        for (UUID usuario : usuarios) {
            comoServicio(() -> firma.firmar(grupo, HASH, "127.0.0.1", participante(usuario)));
        }

        comoServicio(() -> inicio.iniciar(grupo, UUID.randomUUID(), organizadorComoTal()));

        assertThat(turnosDe(grupo)).isEqualTo(3);
        // P-19: sin historial, desempata el sorteo verificable, que queda REVELADO.
        UUID desempate = dslFixtura
                .fetchOne("SELECT id FROM grupos.sorteo_turnos WHERE grupo_id = ?", grupo)
                .get(0, UUID.class);
        assertThat(estadoDelSorteo(desempate)).isEqualTo("REVELADO");
        // Un integrante que NO creo el grupo ve las tres filas del ciclo, no solo la suya: la politica de fila le deja
        // ver solo su participante, y el detalle se lee con el contexto interno del servicio.
        var d = comoServicio(() -> detalle.consultar(grupo, participante(usuarios.get(2))));
        assertThat(d.integrantes())
                .extracting(ConsultarDetalleDelGrupo.Integrante::turno)
                .containsExactlyInAnyOrder(1, 2, 3);
        assertThat(d.integrantes())
                .extracting(ConsultarDetalleDelGrupo.Integrante::nombre)
                .containsExactly("Integrante 1", "Integrante 2", "Integrante 3");
    }

    @Test
    @DisplayName(
            "cuadre: un grupo iniciado figura empezado en su detalle, y sus personas y su plata entran en los tableros")
    void iniciadoSeVeYSeCuenta() {
        // Completo y con gente, pero sin calendario: no empezo y no cuenta, ni antes ni despues.
        fixtura.participantesConCupo(fixtura.grupoConformado(3), 3);
        for (UUID usuario : usuarios) {
            comoServicio(() -> firma.firmar(grupo, HASH, "127.0.0.1", participante(usuario)));
        }
        assertThat(comoServicio(() -> detalle.consultar(grupo, participante(usuarios.get(1))))
                        .inicio()
                        .iniciado())
                .isFalse();
        // Quien organiza es el mismo en toda la suite y el tablero cuenta personas distintas: que no figure ya por otro
        // grupo.
        dslFixtura.execute(
                """
                UPDATE grupos.grupo SET estado = 'CANCELADO' WHERE id <> ? AND estado <> 'CANCELADO'
                   AND id IN (SELECT grupo_id FROM grupos.participante WHERE usuario_id = ?)
                """,
                grupo,
                organizador);
        long personas = tablero(indicadores::activos);
        var plata = tablero(x -> indicadores.volumenComprometido(x, "BOB"));

        comoServicio(() -> inicio.iniciar(grupo, UUID.randomUUID(), organizadorComoTal()));

        var d = comoServicio(() -> detalle.consultar(grupo, participante(usuarios.get(1))));
        assertThat(d.estado()).as("el estado no cambia").isEqualTo("CONFORMADO");
        assertThat(d.inicio().iniciado()).isTrue();
        assertThat(tablero(indicadores::activos) - personas).isEqualTo(3);
        var despues = tablero(x -> indicadores.volumenComprometido(x, "BOB"));
        assertThat(despues.casos() - plata.casos()).isEqualTo(1);
        // 3 cupos x 500,00 x 3 periodos que faltan.
        assertThat(despues.total().subtract(plata.total())).isEqualByComparingTo("4500.00");
    }

    private final IndicadoresComercialesRepositorio indicadores = new IndicadoresComercialesRepositorio();

    private static <T> T tablero(Function<DSLContext, T> consulta) {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return comoServicio(() -> new Datos(dsl).conContexto(sistema, consulta));
    }
}
