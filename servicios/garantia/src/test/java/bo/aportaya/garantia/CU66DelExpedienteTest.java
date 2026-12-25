package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante.EntradaReemplazo;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante.SalidaReemplazo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-66 · quien entra, que cupo y cuantos a la vez (R-GAR-40, R-GAR-41). Datos SINTETICOS. */
class CU66DelExpedienteTest extends BaseDeGarantia {

    private UUID moroso;
    private FixturaDeGarantia.Escenario escenario;
    private UUID expediente;
    private ContextoSesion organizador;
    private UUID entrante;

    @BeforeEach
    void armarCaso() {
        moroso = fixtura.usuario();
        escenario = fixtura.escenario(moroso);
        organizador = contextoDe(fixtura.usuario());
        expediente = declarar(escenario);
        entrante = fixtura.otroParticipante(escenario.grupoId());
    }

    @AfterEach
    void limpiar() {
        gruposCaido = false;
        fixtura.limpiar();
    }

    private UUID declarar(FixturaDeGarantia.Escenario e) {
        return transaccion
                .execute(t -> expedienteCU.declarar(
                        new EntradaDeclaracion(
                                "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                                usuarioDe(e.participanteId()),
                                e.participanteId(),
                                e.grupoId(),
                                e.periodoId(),
                                e.cupoId(),
                                e.obligacionId(),
                                "APORTE_IMPAGO",
                                "GRAVE",
                                "AUTOMATICO_VENCIMIENTO",
                                Dinero.de("300.00", Moneda.BOB),
                                31,
                                true,
                                "ACTA_ACUERDO",
                                "Constancia sintetica",
                                null,
                                null),
                        ComoElServicio.operador(organizador)))
                .expedienteId();
    }

    private static UUID usuarioDe(UUID participante) {
        return dslFixtura
                .fetchOne("SELECT usuario_id FROM grupos.participante WHERE id = ?", participante)
                .get("usuario_id", UUID.class);
    }

    private SalidaReemplazo proponer(UUID cupo, UUID quienEntra, ContextoSesion quien) {
        return transaccion.execute(t -> propuestaCU.proponer(
                new EntradaReemplazo(expediente, cupo, quienEntra, Dinero.de("0.00", Moneda.BOB), true), quien));
    }

    private UUID proponer() {
        return proponer(escenario.cupoId(), entrante, organizador).reemplazoId();
    }

    private ContextoSesion operador() {
        return ComoElServicio.operador(contextoDe(fixtura.usuario()));
    }

    private static void rechaza(String codigo, org.assertj.core.api.ThrowableAssert.ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().toString())
                .isEqualTo(codigo));
    }

    private boolean descartar(UUID reemplazo, ContextoSesion quien) {
        return Boolean.TRUE.equals(
                transaccion.execute(t -> reemplazoCU.descartar(reemplazo, "La persona ya no quiere entrar", quien)));
    }

    private int enCurso() {
        return contar(
                "SELECT count(*) FROM garantia.reemplazo_participante WHERE registro_id = ? AND estado <> 'FALLIDO'",
                expediente);
    }

    private static String estado(UUID reemplazo) {
        return dslFixtura
                .fetchOne("SELECT estado FROM garantia.reemplazo_participante WHERE id = ?", reemplazo)
                .get("estado", String.class);
    }

    @Test
    @DisplayName(
            "rechaza que quien sale o quien entra proponga, apruebe, descarte o ejecute su propio reemplazo (AP-CU66-08), también en la base")
    void nadieDecideLoSuyo() {
        ContextoSesion quienEntra = ComoElServicio.operador(contextoDe(usuarioDe(entrante)));
        ContextoSesion quienSale = ComoElServicio.operador(contextoDe(moroso));
        for (ContextoSesion parte : List.of(quienEntra, quienSale)) {
            rechaza("AP-CU66-08", () -> proponer(escenario.cupoId(), entrante, parte));
        }
        assertThat(enCurso()).isZero();
        UUID reemplazo = proponer();
        for (ContextoSesion parte : List.of(quienEntra, quienSale)) {
            rechaza("AP-CU66-08", () -> transaccion.execute(t -> reemplazoCU.aprobar(reemplazo, parte)));
            rechaza(
                    "AP-CU66-08",
                    () -> transaccion.execute(t -> reemplazoCU.descartar(reemplazo, "Motivo de prueba", parte)));
            assertThat(rechazaLaBase(
                            "UPDATE garantia.reemplazo_participante SET estado = 'APROBADO', aprobado_por = ?, aprobado_en = now() WHERE id = ?",
                            parte.usuarioId(),
                            reemplazo))
                    .contains("R-GAR-40");
        }
        transaccion.execute(t -> reemplazoCU.aprobar(reemplazo, operador()));
        for (ContextoSesion parte : List.of(quienEntra, quienSale)) {
            rechaza("AP-CU66-08", () -> transaccion.execute(t -> reemplazoCU.ejecutar(reemplazo, parte)));
            assertThat(rechazaLaBase(
                            "UPDATE garantia.reemplazo_participante SET estado = 'EJECUTADO', ejecutado_por = ? WHERE id = ?",
                            parte.usuarioId(),
                            reemplazo))
                    .contains("R-GAR-40");
        }
        assertThat(estado(reemplazo)).isEqualTo("APROBADO");
    }

    @Test
    @DisplayName(
            "rechaza un cupo que no es el del expediente (AP-CU66-11) y a quien no existe, es de otro grupo, no está al día o es la misma persona (AP-CU66-03)")
    void elCupoYQuienEntra() {
        var otroGrupo = fixtura.escenario(fixtura.usuario());
        rechaza("AP-CU66-11", () -> proponer(otroGrupo.cupoId(), entrante, organizador));
        rechaza("AP-CU66-03", () -> proponer(escenario.cupoId(), UUID.randomUUID(), organizador));
        rechaza("AP-CU66-03", () -> proponer(escenario.cupoId(), otroGrupo.participanteId(), organizador));
        UUID enMora = fixtura.otroParticipante(escenario.grupoId());
        dslFixtura.execute("UPDATE grupos.participante SET estado = 'EN_MORA' WHERE id = ?", enMora);
        rechaza("AP-CU66-03", () -> proponer(escenario.cupoId(), enMora, organizador));
        // La misma persona, que salio y volvio a entrar con otra fila de participante: tampoco.
        dslFixtura.execute(
                "UPDATE grupos.participante SET estado = 'RETIRADO' WHERE id = ?", escenario.participanteId());
        UUID otraFila = fixtura.otroParticipante(escenario.grupoId());
        dslFixtura.execute("UPDATE grupos.participante SET usuario_id = ? WHERE id = ?", moroso, otraFila);
        rechaza("AP-CU66-03", () -> proponer(escenario.cupoId(), otraFila, organizador));
        assertThat(enCurso()).isZero();

        String insertar =
                """
                INSERT INTO garantia.reemplazo_participante
                    (grupo_id, cupo_id, registro_id, participante_saliente_id, participante_entrante_id, titular_entrante_id,
                     deuda_asumida_por_entrante, deuda_retenida_por_saliente, estado, fecha, propuesto_por)
                VALUES (?, ?, ?, ?, ?, ?, 0, 300, 'PROPUESTO', now(), ?)
                """;
        assertThat(rechazaLaBase(
                        insertar,
                        escenario.grupoId(),
                        otroGrupo.cupoId(),
                        expediente,
                        escenario.participanteId(),
                        entrante,
                        usuarioDe(entrante),
                        organizador.usuarioId()))
                .contains("R-GAR-41");
        assertThat(rechazaLaBase(
                        insertar,
                        escenario.grupoId(),
                        escenario.cupoId(),
                        expediente,
                        escenario.participanteId(),
                        entrante,
                        null,
                        organizador.usuarioId()))
                .contains("R-GAR-41");
        assertThat(rechazaLaBase(
                        insertar.replace("'PROPUESTO'", "'EJECUTADO'"),
                        escenario.grupoId(),
                        escenario.cupoId(),
                        expediente,
                        escenario.participanteId(),
                        entrante,
                        usuarioDe(entrante),
                        organizador.usuarioId()))
                .contains("R-GAR-40");
    }

    @Test
    @DisplayName("rechaza proponer si grupos no contesta quién entra (AP-CU66-06): 503, y no queda ninguna fila")
    void gruposNoContesta() {
        gruposCaido = true;
        assertThatThrownBy(this::proponer).isInstanceOfSatisfying(ServicioNoDisponible.class, e -> assertThat(
                        e.codigo().toString())
                .isEqualTo("AP-CU66-06"));
        assertThat(enCurso()).isZero();
    }

    @Test
    @DisplayName(
            "concurrencia: seis propuestas a la vez dejan una sola; la segunda se rechaza (AP-CU66-10) hasta que se descarta la primera")
    void unoEnCurso() {
        var intentos = IntStream.range(0, 6)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> {
                    try {
                        proponer();
                        return "propuesto";
                    } catch (ErrorDeNegocio e) {
                        return e.codigo().toString();
                    }
                }))
                .toList()
                .stream()
                .map(CompletableFuture::join)
                .toList();
        assertThat(intentos).filteredOn("propuesto"::equals).hasSize(1);
        assertThat(intentos).filteredOn("AP-CU66-10"::equals).hasSize(5);
        UUID primero = dslFixtura
                .fetchOne("SELECT id FROM garantia.reemplazo_participante WHERE registro_id = ?", expediente)
                .get("id", UUID.class);
        rechaza("AP-CU66-10", () -> proponer(escenario.cupoId(), null, organizador));

        ContextoSesion riesgos = operador();
        assertThat(descartar(primero, riesgos)).isTrue();
        assertThat(descartar(primero, riesgos)).isFalse();
        assertThat(rechazaLaBase(
                        "UPDATE garantia.reemplazo_participante SET estado = 'PROPUESTO' WHERE id = ?", primero))
                .contains("R-GAR-41");
        assertThat(contar(
                        "SELECT count(*) FROM comun.bitacora_evento WHERE entidad_id = ? AND actor_usuario_id = ? AND motivo LIKE '%ya no quiere entrar'",
                        primero, riesgos.usuarioId()))
                .isEqualTo(1);
        proponer();
        assertThat(enCurso()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza cambiar lo escrito en un reemplazo: ni quién lo propuso, ni quién lo aprobó, ni quién entra")
    void loEscritoNoCambia() {
        // Una busqueda termina cuando aparece el candidato; la propuesta es otra fila.
        UUID busqueda = proponer(escenario.cupoId(), null, organizador).reemplazoId();
        UUID reemplazo = proponer();
        assertThat(estado(busqueda)).isEqualTo("FALLIDO");
        transaccion.execute(t -> reemplazoCU.aprobar(reemplazo, operador()));
        for (String columna : List.of("propuesto_por", "aprobado_por", "titular_entrante_id")) {
            assertThat(rechazaLaBase(
                            "UPDATE garantia.reemplazo_participante SET %s = ? WHERE id = ?".formatted(columna),
                            fixtura.usuario(),
                            reemplazo))
                    .as(columna)
                    .contains("R-GAR-41");
        }
    }
}
