package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.CU159GestionarIncidente;
import bo.aportaya.auditoria.aplicacion.CU159GestionarIncidente.Avanzar;
import bo.aportaya.auditoria.aplicacion.CU159GestionarIncidente.Declarar;
import bo.aportaya.auditoria.dominio.IncidenteOperativo;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.GestionDeIncidentesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-159 against real Postgres: each stage change and its bitacora row, the race and the refusals. Synthetic data. */
class CU159Test extends BaseDeAuditoria {

    private final CU159GestionarIncidente cu159 = new CU159GestionarIncidente(
            new Datos(dsl),
            new GestionDeIncidentesRepositorio(),
            new BitacoraRepositorio(),
            Reloj.delSistema(),
            new ObjectMapper());

    private IncidenteOperativo declarar() {
        return transaccion.execute(s -> cu159.declarar(
                new Declarar("Cobros lentos (sintetico)", "SEV2", "aportes", "Latencia alta sintetica de prueba", 40),
                contexto()));
    }

    private IncidenteOperativo avanzar(UUID id, String desde, String hacia, String causa) {
        return transaccion.execute(s -> cu159.avanzar(
                id,
                new Avanzar(desde, hacia, "nota de prueba", Optional.ofNullable(causa), Optional.empty()),
                contexto()));
    }

    private static int rastros(UUID id) {
        return dslFixtura
                .fetchOne(
                        """
                        select count(*)::int as n from comun.bitacora_evento
                         where entidad = 'incidente_operativo' and entidad_id = ?
                        """,
                        id)
                .get("n", Integer.class);
    }

    private static String codigoDe(Throwable t) {
        return ((ErrorDeNegocio) t).codigo().valor();
    }

    @Test
    @DisplayName(
            "Dado una persona con INCIDENTE_GESTIONAR · Cuando declara un incidente SEV2 sobre aportes · Entonces existe"
                    + " incidente_operativo en DETECTADO con codigo INC- · Y la bitácora tiene una fila CREACION de ese incidente")
    void declara() {
        var nuevo = declarar();
        assertThat(nuevo.estado()).isEqualTo("DETECTADO");
        assertThat(nuevo.codigo()).matches("INC-\\d{8}-[0-9A-F]{4}");
        assertThat(nuevo.resueltoEn()).isEmpty();
        assertThat(rastros(nuevo.id())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un incidente declarado · Cuando se lo avanza por mitigado, post mortem con causa raíz y resuelto ·"
                    + " Entonces queda RESUELTO con resuelto_en · Y la bitácora tiene una fila por cada paso")
    void recorridoCompleto() {
        UUID id = declarar().id();
        avanzar(id, "DETECTADO", "MITIGADO", null);
        avanzar(id, "MITIGADO", "POST_MORTEM", "Pool de conexiones agotado (sintetico)");
        var resuelto = avanzar(id, "POST_MORTEM", "RESUELTO", null);
        assertThat(resuelto.estado()).isEqualTo("RESUELTO");
        assertThat(resuelto.resueltoEn()).isPresent();
        assertThat(rastros(id)).isEqualTo(4);
    }

    @Test
    @DisplayName("Dado un incidente en DETECTADO · Cuando se pide pasarlo a POST_MORTEM · Entonces responde 422"
            + " ETAPA_NO_ADMITIDA y sigue en DETECTADO")
    void salto() {
        UUID id = declarar().id();
        assertThatThrownBy(() -> avanzar(id, "DETECTADO", "POST_MORTEM", "causa sintetica larga"))
                .satisfies(t -> assertThat(codigoDe(t)).isEqualTo("AP-CU159-01"));
        assertThat(rastros(id)).isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un incidente en MITIGADO · Cuando se pide POST_MORTEM sin causa raíz · Entonces responde 422"
            + " CAUSA_RAIZ_REQUERIDA")
    void sinCausa() {
        UUID id = declarar().id();
        avanzar(id, "DETECTADO", "MITIGADO", null);
        assertThatThrownBy(() -> avanzar(id, "MITIGADO", "POST_MORTEM", null))
                .satisfies(t -> assertThat(codigoDe(t)).isEqualTo("AP-CU159-02"));
    }

    @Test
    @DisplayName("concurrencia · otra persona ya lo movio: 409 AP-CU159-03 y la bitacora no suma")
    void carrera() {
        UUID id = declarar().id();
        avanzar(id, "DETECTADO", "MITIGADO", null);
        assertThatThrownBy(() -> avanzar(id, "DETECTADO", "MITIGADO", null)).satisfies(t -> {
            assertThat(codigoDe(t)).isEqualTo("AP-CU159-03");
            assertThat(((ErrorDeNegocio) t).estadoHttp()).isEqualTo(409);
        });
        assertThat(rastros(id)).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dado un identificador que no corresponde a ningún incidente · Cuando se pide avanzarlo · Entonces responde"
                    + " 404 INCIDENTE_INEXISTENTE")
    void inexistente() {
        assertThatThrownBy(() -> avanzar(UUID.randomUUID(), "DETECTADO", "MITIGADO", null))
                .satisfies(t -> {
                    assertThat(codigoDe(t)).isEqualTo("AP-CU159-04");
                    assertThat(((ErrorDeNegocio) t).estadoHttp()).isEqualTo(404);
                });
    }

    @Test
    @DisplayName("rechaza · R-AUD-01 la fila de bitacora de un paso no se puede editar ni borrar")
    void bitacoraSellada() {
        UUID id = declarar().id();
        assertThatThrownBy(() ->
                        dslFixtura.execute("update comun.bitacora_evento set motivo = 'x' where entidad_id = ?", id))
                .hasMessageContaining("R-AUD-01");
        assertThatThrownBy(() -> dslFixtura.execute("delete from comun.bitacora_evento where entidad_id = ?", id))
                .hasMessageContaining("R-AUD-01");
    }
}
