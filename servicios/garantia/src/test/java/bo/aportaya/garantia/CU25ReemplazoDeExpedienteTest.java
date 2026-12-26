package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.SalidaDeclaracion;
import bo.aportaya.garantia.aplicacion.ExpedienteDeLaCuota;
import bo.aportaya.garantia.dominio.MotivoDeAnulacion;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ReemplazoDeExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-GAR-23 · otro expediente por la misma cuota, solo si el anterior se anulo por error nuestro. PostgreSQL real, rol real. */
class CU25ReemplazoDeExpedienteTest extends BaseDeGarantia {

    private final ReemplazoDeExpedientes reemplazos = new ReemplazoDeExpedientes();
    private final ExpedienteRepositorio expedientes = new ExpedienteRepositorio();

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Caso(UUID usuario, FixturaDeGarantia.Escenario escenario) {}

    private Caso caso() {
        UUID usuario = fixtura.usuario();
        return new Caso(usuario, fixtura.escenario(usuario));
    }

    private SalidaDeclaracion declarar(Caso c) {
        var e = c.escenario();
        return transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        c.usuario(),
                        e.participanteId(),
                        e.grupoId(),
                        e.periodoId(),
                        e.cupoId(),
                        e.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUDITORIA_INTERNA",
                        Dinero.de("300.00", Moneda.BOB),
                        30,
                        false,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
    }

    private void anular(UUID expediente) {
        transaccion.executeWithoutResult(
                t -> new Datos(dsl).conContexto(ComoElServicio.operador(contextoDe(fixtura.usuario())), d -> {
                    reemplazos.anular(
                            d,
                            expedientes.ver(d, expediente).orElseThrow(),
                            expedientes.estadoCorriente(d, expediente),
                            MotivoDeAnulacion.YA_NO_SE_DEBIA,
                            java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC));
                    return null;
                }));
    }

    private boolean yaTiene(Caso c) {
        return transaccion.execute(t -> new ExpedienteDeLaCuota(new Datos(dsl), expedientes)
                .existe(c.escenario().obligacionId(), ComoElServicio.operador(contextoDe(fixtura.usuario()))));
    }

    /** Una fila igual a otra, salvo su id, su codigo y a cual reemplaza: directo contra la base, sin el caso de uso. */
    private void copiar(UUID de, UUID reemplazaA) {
        transaccionDelDueno.executeWithoutResult(t -> dslFixtura.execute(
                """
                INSERT INTO garantia.registro_incumplimiento
                SELECT (jsonb_populate_record(r, jsonb_build_object('id', gen_random_uuid(),
                        'codigo_expediente', 'X-' || substr(gen_random_uuid()::text, 1, 12), 'reemplaza_a_id', ?::uuid))).*
                  FROM garantia.registro_incumplimiento r WHERE r.id = ?
                """,
                reemplazaA,
                de));
    }

    @Test
    @DisplayName(
            "Dado un expediente que se anuló por error nuestro · Cuando la misma cuota se vuelve a declarar · Entonces se abre "
                    + "otro con número, plazo y aviso nuevos que lo reemplaza, y no cuenta como reincidencia")
    void reemplazaAlAnulado() {
        var c = caso();
        var primero = declarar(c);
        assertThat(yaTiene(c)).isTrue();
        anular(primero.expedienteId());
        assertThat(yaTiene(c)).isFalse();

        var segundo = declarar(c);

        assertThat(segundo.esNuevo()).isTrue();
        assertThat(segundo.expedienteId()).isNotEqualTo(primero.expedienteId());
        assertThat(segundo.codigoExpediente()).isNotEqualTo(primero.codigoExpediente());
        var fila = dslFixtura.fetchOne(
                "SELECT reemplaza_a_id, es_reincidencia FROM garantia.registro_incumplimiento WHERE id = ?",
                segundo.expedienteId());
        assertThat(fila.get("reemplaza_a_id", UUID.class)).isEqualTo(primero.expedienteId());
        assertThat(fila.get("es_reincidencia", Boolean.class)).isFalse();
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.incumplimiento_declarado' AND agregado_id = ?",
                        segundo.expedienteId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.constancia_aviso_expediente WHERE registro_id = ?",
                        segundo.expedienteId()))
                .as("su plazo corre desde su propio aviso")
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.evidencia_incumplimiento WHERE registro_id = ?",
                        primero.expedienteId()))
                .as("las pruebas del primero siguen ahí")
                .isEqualTo(1);

        var otraVez = declarar(c);
        assertThat(otraVez.esNuevo()).as("el vivo es el segundo").isFalse();
        assertThat(otraVez.expedienteId()).isEqualTo(segundo.expedienteId());
    }

    @Test
    @DisplayName(
            "rechaza abrir otro si el primero se cerró por descargo aceptado: nadie responde dos veces por lo mismo")
    void elCerradoPorDescargoNoSeReemplaza() {
        var c = caso();
        var primero = declarar(c);
        transaccion.executeWithoutResult(t -> {
            expedienteCU.presentarDescargo(
                    new EntradaDescargo(primero.expedienteId(), "Pague en termino, adjunto el comprobante", "[]"),
                    contextoDe(c.usuario()));
            expedienteCU.resolverDescargo(
                    new EntradaResolucion(primero.expedienteId(), true, "Se comprobo el pago"),
                    ComoElServicio.operador(contextoDe(fixtura.usuario())));
        });

        assertThat(yaTiene(c)).isTrue();
        assertThat(declarar(c).expedienteId()).isEqualTo(primero.expedienteId());
        assertThatThrownBy(() -> copiar(primero.expedienteId(), primero.expedienteId()))
                .hasMessageContaining("R-GAR-23");
    }

    @Test
    @DisplayName(
            "rechaza en la base: dos primeros, dos reemplazos del mismo, el de otra persona y un anulado de antes, sin motivo")
    void laBaseNoDejaDosVivos() {
        var c = caso();
        var primero = declarar(c);
        assertThatThrownBy(() -> copiar(primero.expedienteId(), null))
                .hasMessageContaining("uq_registro_incumplimiento_primero");
        assertThatThrownBy(() -> copiar(primero.expedienteId(), primero.expedienteId()))
                .as("todavia esta vivo")
                .hasMessageContaining("R-GAR-23");

        anular(primero.expedienteId());
        var ajeno = declarar(caso());
        assertThatThrownBy(() -> copiar(ajeno.expedienteId(), primero.expedienteId()))
                .hasMessageContaining("R-GAR-23");
        declarar(c);
        assertThatThrownBy(() -> copiar(primero.expedienteId(), primero.expedienteId()))
                .hasMessageContaining("uq_registro_incumplimiento_reemplaza_a_id");

        var otro = caso();
        var deAntes = declarar(otro);
        dslFixtura.execute(
                """
                INSERT INTO garantia.historial_estado_incumplimiento
                    (id, registro_id, estado_anterior, estado_nuevo, motivo, es_automatico, fecha_hora)
                VALUES (gen_random_uuid(), ?, 'NOTIFICADO', 'ANULADO_POR_ERROR', 'de antes', true, now())
                """,
                deAntes.expedienteId());
        assertThat(declarar(otro).esNuevo()).isFalse();
    }
}
