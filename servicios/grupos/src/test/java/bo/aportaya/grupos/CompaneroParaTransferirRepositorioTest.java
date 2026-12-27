package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.ConsultarDetalleDelGrupo;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.aplicacion.InterruptoresDeGrupos;
import bo.aportaya.grupos.dominio.Companero;
import bo.aportaya.grupos.infraestructura.CalendarioDeAportesRepositorio;
import bo.aportaya.grupos.infraestructura.ConsultasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-12 (condicion 159) · a quien se le quiere transferir, por su nombre o por su participacion, con {@code svc_grupos} y la
 * politica de fila de quien pregunta. Datos sinteticos.
 */
class CompaneroParaTransferirRepositorioTest extends BaseDeCU60 {

    private static final String REPETIDO = "Ana";

    private Consultas consultas;
    private UUID grupo;
    private UUID yo;

    @BeforeEach
    void preparar() {
        consultas = new Consultas(new Datos(dsl), new ConsultasRepositorio(), new CalendarioDeAportesRepositorio());
        grupo = fixtura.grupoConformado(4);
        yo = fixtura.usuario();
        participante(grupo, yo, "yo", "ACTIVO");
    }

    private UUID participante(UUID enGrupo, UUID usuario, String alias, String estado) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.participante
                  (id, grupo_id, usuario_id, alias, estado, es_organizador, fecha_ingreso,
                   reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                VALUES (?, ?, ?, ?, ?, false, now(), 0, 0, 0)
                """,
                id,
                enGrupo,
                usuario,
                alias,
                estado);
        return id;
    }

    private List<Companero> buscar(String alias, UUID participante) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return consultas.companeros(
                    Optional.ofNullable(alias),
                    Optional.ofNullable(participante),
                    ContextoSesion.de(
                            yo, "PARTICIPANTE", new Traza(UUID.randomUUID().toString())));
        });
    }

    @Test
    @DisplayName(
            "correcto · dos companeros con el mismo nombre son dos personas; elegida de la lista, es una y con su grupo")
    void nombreRepetido() {
        UUID una = fixtura.usuario();
        UUID suParticipacion = participante(grupo, una, REPETIDO, "ACTIVO");
        participante(grupo, fixtura.usuario(), REPETIDO, "ACTIVO");

        assertThat(buscar(REPETIDO, null)).hasSize(2);
        String nombreDelGrupo = dslFixtura
                .fetchOne("SELECT nombre FROM grupos.grupo WHERE id = ?", grupo)
                .get(0, String.class);
        assertThat(buscar(null, suParticipacion)).containsExactly(new Companero(una, REPETIDO, nombreDelGrupo));
    }

    @Test
    @DisplayName(
            "limite · la misma persona en dos grupos compartidos es una sola; una homonima de un grupo ajeno no cuenta")
    void unaSola() {
        UUID ella = fixtura.usuario();
        UUID otroGrupo = fixtura.grupoConformado(4);
        participante(otroGrupo, yo, "yo", "ACTIVO");
        participante(grupo, ella, REPETIDO, "ACTIVO");
        participante(otroGrupo, ella, REPETIDO, "ACTIVO");
        participante(fixtura.grupoConformado(4), fixtura.usuario(), REPETIDO, "ACTIVO");

        assertThat(buscar(REPETIDO, null)).singleElement().satisfies(c -> assertThat(c.usuarioId())
                .isEqualTo(ella));
    }

    @Test
    @DisplayName("rls · de un grupo ajeno, retirada, inexistente o yo misma: nadie, sin distinguirlas")
    void nadie() {
        UUID ajena = participante(fixtura.grupoConformado(4), fixtura.usuario(), "Ajena", "ACTIVO");
        UUID retirada = participante(grupo, fixtura.usuario(), "Retirada", "RETIRADO");
        UUID mia = dslFixtura
                .fetchOne("SELECT id FROM grupos.participante WHERE grupo_id = ? AND usuario_id = ?", grupo, yo)
                .get(0, UUID.class);

        for (UUID participacion : List.of(ajena, retirada, mia, UUID.randomUUID())) {
            assertThat(buscar(null, participacion)).isEmpty();
        }
        assertThat(buscar("Ajena", null)).isEmpty();
        assertThat(buscar("yo", null)).isEmpty();
    }

    @Test
    @DisplayName(
            "rls · la lista del grupo da la participacion de los demas y no la propia, y con ella se llega a esa persona")
    void desdeLaLista() {
        UUID conCupos = fixtura.grupoConformado(3);
        var integrantes = fixtura.participantesConCupo(conCupos, 2);
        yo = usuarioDe(integrantes.getFirst());
        var lista = transaccion.execute(t -> new ConsultarDetalleDelGrupo(
                        new Datos(dsl), new InterruptoresDeGrupos("true", "true"))
                .consultar(
                        conCupos,
                        ContextoSesion.de(
                                yo, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()))));

        var conParticipacion = lista.integrantes().stream()
                .filter(i -> i.participanteId() != null)
                .toList();
        assertThat(conParticipacion).singleElement().satisfies(i -> {
            assertThat(i.soyYo()).isFalse();
            assertThat(buscar(null, i.participanteId())).singleElement().satisfies(c -> assertThat(c.usuarioId())
                    .isEqualTo(usuarioDe(integrantes.get(1))));
        });
    }

    private static UUID usuarioDe(UUID participante) {
        return dslFixtura
                .fetchOne("SELECT usuario_id FROM grupos.participante WHERE id = ?", participante)
                .get(0, UUID.class);
    }

    /** Entro por CU-68 o por enlace: sin alias, con el nombre que puso al pedir entrar. */
    private UUID sinAlias(UUID usuario, String nombre) {
        UUID id = participante(grupo, usuario, null, "ACTIVO");
        dslFixtura.execute(
                """
                INSERT INTO grupos.solicitud_ingreso
                  (id, grupo_id, usuario_id, cupos_solicitados, estado, nombre_visible, revisada_por, fecha_solicitud, fecha_resolucion)
                VALUES (gen_random_uuid(), ?, ?, 1, 'APROBADA', ?, ?, now(), now())
                """,
                grupo,
                usuario,
                nombre,
                yo);
        return id;
    }

    @Test
    @DisplayName(
            "rechaza elegir entre dos que la lista muestra igual, aunque una no tenga alias; elegida de la lista, se ve su nombre")
    void unaSinAlias() {
        UUID verdadera = fixtura.usuario();
        UUID suParticipacion = sinAlias(verdadera, REPETIDO);
        assertThat(buscar(REPETIDO, null)).singleElement().satisfies(c -> {
            assertThat(c.usuarioId()).isEqualTo(verdadera);
            assertThat(c.nombreEnElGrupo()).isEqualTo(REPETIDO);
        });

        participante(grupo, fixtura.usuario(), REPETIDO, "ACTIVO");

        assertThat(buscar(REPETIDO, null)).hasSize(2);
        assertThat(buscar(null, suParticipacion)).singleElement().satisfies(c -> {
            assertThat(c.usuarioId()).isEqualTo(verdadera);
            assertThat(c.nombreEnElGrupo()).isEqualTo(REPETIDO);
        });
    }

    @Test
    @DisplayName("limite · mayusculas, tildes, espacios y signos no hacen otro nombre; una letra de mas, si")
    void parecidos() {
        participante(grupo, fixtura.usuario(), "Ana Perez", "ACTIVO");
        participante(grupo, fixtura.usuario(), "Ana Perezz", "ACTIVO");
        assertThat(buscar(" ana  pérez ", null)).hasSize(1);

        for (String parecido : List.of("ANA PEREZ", "Ana  Pérez", " Ana Perez.", "Ana\u200b Perez", "Ａna Perez")) {
            UUID impostora = participante(grupo, fixtura.usuario(), parecido, "ACTIVO");
            assertThat(buscar("Ana Perez", null)).as(parecido).hasSize(2);
            dslFixtura.execute("DELETE FROM grupos.participante WHERE id = ?", impostora);
        }
        // Sin letras latinas ni numeros se compara el texto tal cual.
        participante(grupo, fixtura.usuario(), "🌻", "ACTIVO");
        participante(grupo, fixtura.usuario(), "🌵", "ACTIVO");
        assertThat(buscar("🌻", null)).hasSize(1);
    }

    private void conCupo(UUID participante, int numero) {
        dslFixtura.execute(
                """
                INSERT INTO grupos.cupo (id, grupo_id, numero, participante_id, estado, fraccion, asignado_en)
                VALUES (gen_random_uuid(), ?, ?, ?, 'OCUPADO', 1.00, now())
                """,
                grupo,
                (short) numero,
                participante);
    }

    @Test
    @DisplayName(
            "rechaza · cuentan todas las que la lista muestra, tambien la que falta firmar o esta en mora; sola, todavia no es destino")
    void lasQueTodaviaNoReciben() {
        participante(grupo, fixtura.usuario(), REPETIDO, "ACTIVO");
        int numero = 1;
        for (String estado : List.of("ACEPTADO_PENDIENTE_FIRMA", "EN_MORA", "SUSPENDIDO")) {
            UUID otra = participante(grupo, fixtura.usuario(), REPETIDO, estado);
            conCupo(otra, numero++);
            assertThat(buscar(REPETIDO, null)).as(estado).hasSize(2);
            dslFixtura.execute("UPDATE grupos.participante SET alias = 'Beto' WHERE id = ?", otra);
            assertThat(buscar("Beto", null)).as(estado).isEmpty();
            dslFixtura.execute("UPDATE grupos.participante SET alias = 'Otro' WHERE id = ?", otra);
        }
    }
}
