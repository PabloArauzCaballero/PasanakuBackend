package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.CU69FirmarReglamento;
import bo.aportaya.grupos.aplicacion.ConsultarDetalleDelGrupo;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-6 (B-04b) · el tramo firma → conformacion → sorteo → detalle con el ROL REAL del servicio ({@code svc_grupos},
 * miembro de {@code rol_aplicacion}, RLS forzada sobre {@code grupos.participante} y {@code grupos.solicitud_ingreso}).
 * El resto de las pruebas de este tramo corre como el dueno de la base, que ignora las politicas de fila: asi se escapo
 * #555. Datos sinteticos.
 */
class CU69CicloRolRealTest extends BaseDeCU60 {

    private static final String HASH = "e".repeat(64);

    private CU69FirmarReglamento firma;
    private ConsultarDetalleDelGrupo detalle;
    private UUID grupo;
    private final List<UUID> usuarios = new ArrayList<>();

    @BeforeEach
    void preparar() {
        firma = new CU69FirmarReglamento(new Datos(dsl), new CalendarioDelGrupoRepositorio(), Reloj.delSistema());
        detalle = new ConsultarDetalleDelGrupo(new Datos(dsl));
        grupo = fixtura.grupoConformado(3);
        dsl.execute("UPDATE grupos.grupo SET estado = 'ABIERTO_A_INSCRIPCION' WHERE id = ?", grupo);
        dsl.execute(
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
            dsl.execute(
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
            dsl.execute(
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
        assertThat(dsl.fetchOne(consulta, grupo).get(0, Integer.class)).isEqualTo(3);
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
    @DisplayName("rls: EJEC-6 · con svc_grupos, las tres firmas conforman el grupo y arman un periodo por cupo")
    void firmasConformanConElRolReal() {
        comoServicio(() -> firma.firmar(grupo, HASH, "127.0.0.1", participante(usuarios.get(1))));
        comoServicio(() -> firma.firmar(grupo, HASH, "127.0.0.1", participante(usuarios.get(2))));
        var ultima = comoServicio(() -> firma.firmar(grupo, HASH, "127.0.0.1", participante(usuarios.get(0))));

        assertThat(ultima.grupoConformado()).isTrue();
        assertThat(dsl.fetchOne("SELECT count(*)::int FROM grupos.periodo WHERE grupo_id = ?", grupo)
                        .get(0, Integer.class))
                .isEqualTo(3);
    }

    @Test
    @DisplayName(
            "rls: EJEC-6 · con svc_grupos, el organizador compromete y revela el sorteo y cada integrante ve su turno")
    void sorteoYDetalleConElRolReal() {
        for (UUID usuario : usuarios) {
            comoServicio(() -> firma.firmar(grupo, HASH, "127.0.0.1", participante(usuario)));
        }

        var compromiso = comoServicio(() -> sortear.comprometer(grupo, List.of(), Optional.empty(), contexto()));
        var revelacion = comoServicio(() ->
                sortear.revelar(compromiso.sorteoId(), null, null, List.of(), null, Optional.empty(), contexto()));

        assertThat(revelacion.cuposEnOrden()).hasSize(3);
        assertThat(revelacion.verificado()).isTrue();
        assertThat(turnosDe(grupo)).isEqualTo(3);
        assertThat(estadoDelSorteo(compromiso.sorteoId())).isEqualTo("REVELADO");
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
}
