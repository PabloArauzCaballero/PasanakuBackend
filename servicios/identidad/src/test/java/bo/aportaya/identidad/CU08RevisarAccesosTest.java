package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU08RevisarAccesos;
import bo.aportaya.identidad.dominio.InformeDeAccesos.Fila;
import bo.aportaya.identidad.dominio.InformeDeAccesos.Seccion;
import bo.aportaya.identidad.infraestructura.InformeDeAccesosRepositorio;
import bo.aportaya.identidad.infraestructura.RevisionesDeAccesoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-08 · accesos sin uso y constancia de revision, contra PostgreSQL real con {@code svc_identidad}. */
class CU08RevisarAccesosTest extends BaseDeGobiernoCU08 {

    private static CU08RevisarAccesos revisar() {
        return new CU08RevisarAccesos(
                new Datos(dsl),
                new InformeDeAccesosRepositorio(),
                new RevisionesDeAccesoRepositorio(),
                Reloj.delSistema(),
                Duration.ofDays(30));
    }

    /** Un operador con un acceso dado hace {@code dias} dias. */
    private static UUID conAccesoDesde(int dias) {
        UUID persona = operador();
        fixtura.asignarRol(persona, rol("GU_B_LEER_A"), operador());
        semilla.execute(
                "UPDATE identidad.asignacion_rol SET otorgada_en = now() - make_interval(days => ?) WHERE usuario_id = ?",
                dias,
                persona);
        return persona;
    }

    private static void ingreso(UUID persona, int haceDias) {
        // R-SEG-10: un operador no abre sesion sin TOTP confirmado.
        if (semilla.fetchValue("SELECT 1 FROM identidad.factor_mfa WHERE usuario_id = ?", persona) == null) {
            fixtura.factor(persona, "TOTP", true, true);
        }
        fixtura.sesionAbierta(persona);
        semilla.execute(
                """
                UPDATE identidad.sesion
                   SET iniciada_en = now() - make_interval(days => ?), ultima_actividad_en = now() - make_interval(days => ?)
                 WHERE usuario_id = ? AND iniciada_en > now() - interval '1 minute'
                """,
                haceDias,
                haceDias,
                persona);
    }

    @Test
    @DisplayName(
            "Dados accesos con y sin ingresos recientes · Cuando se pide la seccion sin uso · Entonces estan solo los que no ingresan hace mas de 30 dias")
    void losSeparaPorUso() {
        enTransaccionQueSeDeshace(() -> {
            UUID nuncaYViejo = conAccesoDesde(40);
            UUID nuncaPeroReciente = conAccesoDesde(5);
            UUID dejoDeEntrar = conAccesoDesde(90);
            ingreso(dejoDeEntrar, 31);
            UUID entra = conAccesoDesde(90);
            ingreso(entra, 60);
            ingreso(entra, 2);

            var sinUso = informe.ejecutar(Seccion.SIN_USO, 1, 50, como(operador()), "10.0.0.8");

            assertThat(sinUso.filas()).extracting(Fila::usuarioId).containsExactlyInAnyOrder(nuncaYViejo, dejoDeEntrar);
            assertThat(sinUso.filas())
                    .filteredOn(f -> f.usuarioId().equals(nuncaYViejo))
                    .allMatch(f -> f.ultimoAccesoEn().isEmpty());
            assertThat(sinUso.filas())
                    .filteredOn(f -> f.usuarioId().equals(dejoDeEntrar))
                    .allMatch(f -> f.ultimoAccesoEn()
                            .orElseThrow()
                            .isBefore(OffsetDateTime.now().minusDays(30)));
            assertThat(sinUso.filas()).extracting(Fila::usuarioId).doesNotContain(nuncaPeroReciente, entra);
        });
    }

    @Test
    @DisplayName(
            "Dada una revision · Cuando se deja constancia dos veces con la misma clave · Entonces hay una sola, con quien la firmo y lo que conto el servidor")
    void constanciaUnaVez() {
        enTransaccionQueSeDeshace(() -> {
            conAccesoDesde(40);
            conAccesoDesde(5);
            UUID quien = operador();
            String clave = UUID.randomUUID().toString();

            var primera = revisar().registrar(Optional.of("  trimestre sintetico  "), clave, como(quien));
            var repetida = revisar().registrar(Optional.of("otra cosa"), clave, como(quien));

            assertThat(primera.esNueva()).isTrue();
            assertThat(repetida.esNueva()).isFalse();
            assertThat(repetida.revision().id()).isEqualTo(primera.revision().id());
            assertThat(primera.revision().revisadaPor()).isEqualTo(quien);
            assertThat(primera.revision().asignacionesVivas()).isEqualTo(2);
            assertThat(primera.revision().asignacionesSinUso()).isEqualTo(1);
            assertThat(primera.revision().observacion()).contains("trimestre sintetico");
            assertThat(revisar().ultimas(como(quien)))
                    .extracting(r -> r.id())
                    .contains(primera.revision().id());
        });
    }

    @Test
    @DisplayName(
            "Dado el rol del servicio · Cuando quiere cambiar, borrar o firmar por otra persona · Entonces la base lo rechaza")
    void noSeReescribeNiSeFirmaPorOtro() {
        rechaza((actor, otra) -> dsl.execute("UPDATE identidad.revision_de_acceso SET asignaciones_sin_uso = 0"));
        rechaza((actor, otra) -> dsl.execute("DELETE FROM identidad.revision_de_acceso"));
        rechaza((actor, otra) -> dsl.execute(CONSTANCIA, otra)).hasMessageContaining("R-SEG-37");
    }

    private static final String CONSTANCIA =
            """
            INSERT INTO identidad.revision_de_acceso (revisada_por, revisada_en, asignaciones_vivas, asignaciones_sin_uso,
                   dias_sin_uso, clave_idempotencia)
            VALUES (?, now(), 1, 0, 30, gen_random_uuid()::text)
            """;

    /** Con una constancia propia ya escrita (la que si se puede), lo que se intenta despues no pasa. */
    private static org.assertj.core.api.AbstractThrowableAssert<?, ?> rechaza(
            java.util.function.BiConsumer<UUID, UUID> intento) {
        return org.assertj.core.api.Assertions.assertThatThrownBy(() -> transaccion.execute(estado -> {
                    estado.setRollbackOnly();
                    UUID actor = fixtura.usuario(TelefonosDePrueba.unico());
                    UUID otra = fixtura.usuario(TelefonosDePrueba.unico());
                    dsl.execute(
                            "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', 'BACKOFFICE', true)",
                            actor.toString());
                    dsl.execute(CONSTANCIA, actor);
                    intento.accept(actor, otra);
                    return null;
                }))
                .isInstanceOf(DataAccessException.class);
    }
}
