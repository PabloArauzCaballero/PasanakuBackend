package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU137AsignarOrdenPorCalificacion;
import bo.aportaya.grupos.aplicacion.CU69FirmarReglamento;
import bo.aportaya.grupos.aplicacion.CU69IniciarGrupo;
import bo.aportaya.grupos.aplicacion.ConsultarDetalleDelGrupo;
import bo.aportaya.grupos.aplicacion.InterruptoresDeGrupos;
import bo.aportaya.grupos.infraestructura.AdmisionRepositorio;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-69 · Firmar el reglamento, conformar el grupo y sortear (2026-10-20), de punta a punta sobre PostgreSQL real:
 * tres integrantes pendientes firman, el grupo se conforma con su calendario, el organizador sortea y el detalle
 * muestra a cada uno con su turno. Datos sinteticos.
 */
class CU69FirmaYSorteoTest extends BaseDeCU60 {

    private static final String HASH = "c".repeat(64);

    private CU69FirmarReglamento firma;
    private ConsultarDetalleDelGrupo detalle;
    private UUID grupo;
    private final List<UUID> usuarios = new ArrayList<>();

    @BeforeEach
    void preparar() {
        firma = new CU69FirmarReglamento(new Datos(dsl), Reloj.delSistema());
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
        String[] nombres = {"Rosa Quispe", "Juan Mamani", "Ana Choque"};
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
                    nombres[numero - 1],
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

    private ContextoSesion de(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private CU69FirmarReglamento.Firmado firmar(UUID usuario) {
        return transaccion.execute(e -> firma.firmar(grupo, HASH, "127.0.0.1", de(usuario)));
    }

    private int periodos() {
        return dslFixtura
                .fetchOne("SELECT count(*)::int FROM grupos.periodo WHERE grupo_id = ?", grupo)
                .get(0, Integer.class);
    }

    @Test
    @DisplayName("Dado un integrante aceptado que todavia no firmo · Cuando firma el reglamento vigente · "
            + "Entonces queda ACTIVO, su cupo OCUPADO y el detalle lo muestra FIRMADO")
    void firmarDejaActivoYOcupado() {
        var f = firmar(usuarios.get(1));

        assertThat(f.estadoDelGrupo()).isEqualTo("ABIERTO_A_INSCRIPCION");
        var d = transaccion.execute(e -> detalle.consultar(grupo, de(usuarios.get(1))));
        assertThat(d.integrantes())
                .extracting(ConsultarDetalleDelGrupo.Integrante::estado)
                .containsExactly("PENDIENTE_FIRMA", "FIRMADO", "PENDIENTE_FIRMA");
        assertThat(d.integrantes())
                .extracting(ConsultarDetalleDelGrupo.Integrante::nombre)
                .containsExactly("Rosa Quispe", "Juan Mamani", "Ana Choque");
        assertThat(d.debeFirmar()).isFalse();
    }

    @Test
    @DisplayName("Dado un grupo con todos sus cupos reservados · Cuando firma el ultimo integrante · "
            + "Entonces el grupo sigue ABIERTO_A_INSCRIPCION sin periodos ni turnos y queda listo para que el "
            + "organizador lo inicie")
    void laUltimaFirmaDejaElGrupoListoParaIniciar() {
        firmar(usuarios.get(1));
        firmar(usuarios.get(2));
        var ultima = firmar(usuarios.get(0));

        // ADR-059: firmar no conforma; el unico paso a CONFORMADO es el inicio, que fija el orden por calificacion.
        assertThat(ultima.estadoDelGrupo()).isEqualTo("ABIERTO_A_INSCRIPCION");
        assertThat(periodos()).isZero();
        assertThat(turnosDe(grupo)).isZero();
        var d = transaccion.execute(e -> detalle.consultar(grupo, de(organizador)));
        assertThat(d.ordenDeCobro()).as("sin turnos hasta /inicio").isNull();
        assertThat(d.inicio().firmados()).isEqualTo(3);
        assertThat(d.inicio().reservados()).isZero();
        // Repetir la firma no repite nada.
        firmar(usuarios.get(0));
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT count(*)::int FROM grupos.aceptacion_reglamento a JOIN grupos.participante p ON p.id = a.participante_id WHERE p.grupo_id = ?",
                                grupo)
                        .get(0, Integer.class))
                .isEqualTo(3);
    }

    @Test
    @DisplayName("Dado un grupo con todas las firmas · Cuando el organizador lo inicia · "
            + "Entonces cada integrante tiene un turno distinto en el detalle y el criterio es la calificacion")
    void elInicioAsignaLosTurnos() {
        firmar(usuarios.get(0));
        firmar(usuarios.get(1));
        firmar(usuarios.get(2));
        var inicio = new CU69IniciarGrupo(
                new Datos(dsl),
                new AdmisionRepositorio(),
                new CalendarioDelGrupoRepositorio(),
                Reloj.delSistema(),
                new Outbox("grupos"),
                75,
                transaccion,
                new DobleDeCalificaciones(),
                new CU137AsignarOrdenPorCalificacion(
                        new Outbox("grupos"),
                        new bo.aportaya.grupos.infraestructura.SorteoRepositorio(),
                        bo.aportaya.plataforma.dominio.Ids.seguros()),
                10);

        transaccion.execute(e -> inicio.iniciar(
                grupo,
                UUID.randomUUID(),
                ContextoSesion.de(
                        organizador, "ORGANIZADOR", new Traza(UUID.randomUUID().toString()))));

        assertThat(turnosDe(grupo)).isEqualTo(3);
        var d = transaccion.execute(e -> detalle.consultar(grupo, de(usuarios.get(2))));
        assertThat(d.integrantes())
                .extracting(ConsultarDetalleDelGrupo.Integrante::turno)
                .containsExactlyInAnyOrder(1, 2, 3);
        assertThat(d.ordenDeCobro().criterio()).isEqualTo("CALIFICACION");
        // P-19: el inicio deja revelado el sorteo verificable que desempata a quienes no tienen historial.
        assertThat(d.sorteoId())
                .isEqualTo(dslFixtura
                        .fetchOne(
                                "SELECT id FROM grupos.sorteo_turnos WHERE grupo_id = ? AND estado = 'REVELADO'", grupo)
                        .get(0, UUID.class));
        assertThat(d.sorteoEstado()).isEqualTo("REVELADO");
    }

    @Test
    void firmarOtroTextoNoFirma() {
        assertThatThrownBy(() ->
                        transaccion.execute(e -> firma.firmar(grupo, "d".repeat(64), "127.0.0.1", de(usuarios.get(1)))))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU69-05"));
    }

    @Test
    void quienNoEsIntegranteNiFirmaNiVeElDetalle() {
        UUID ajeno = fixtura.usuario();
        assertThatThrownBy(() -> firmar(ajeno))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU69-13"));
        assertThatThrownBy(() -> transaccion.execute(e -> detalle.consultar(grupo, de(ajeno))))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU69-14"));
    }
}
