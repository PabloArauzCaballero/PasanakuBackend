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
    @DisplayName("correcto · declarar deja DETECTADO con codigo INC- y una fila CREACION en la bitacora")
    void declara() {
        var nuevo = declarar();
        assertThat(nuevo.estado()).isEqualTo("DETECTADO");
        assertThat(nuevo.codigo()).matches("INC-\\d{8}-[0-9A-F]{4}");
        assertThat(nuevo.resueltoEn()).isEmpty();
        assertThat(rastros(nuevo.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("correcto · recorre las cuatro etapas; resuelto fija resuelto_en; una fila de bitacora por paso")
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
    @DisplayName("invalido · saltar una etapa: AP-CU159-01 y sigue en DETECTADO")
    void salto() {
        UUID id = declarar().id();
        assertThatThrownBy(() -> avanzar(id, "DETECTADO", "POST_MORTEM", "causa sintetica larga"))
                .satisfies(t -> assertThat(codigoDe(t)).isEqualTo("AP-CU159-01"));
        assertThat(rastros(id)).isEqualTo(1);
    }

    @Test
    @DisplayName("invalido · post mortem sin causa raiz: AP-CU159-02")
    void sinCausa() {
        UUID id = declarar().id();
        avanzar(id, "DETECTADO", "MITIGADO", null);
        assertThatThrownBy(() -> avanzar(id, "MITIGADO", "POST_MORTEM", null))
                .satisfies(t -> assertThat(codigoDe(t)).isEqualTo("AP-CU159-02"));
    }

    @Test
    @DisplayName("limite · otra persona ya lo movio: 409 AP-CU159-03 y la bitacora no suma")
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
    @DisplayName("invalido · un id que no existe: 404 AP-CU159-04")
    void inexistente() {
        assertThatThrownBy(() -> avanzar(UUID.randomUUID(), "DETECTADO", "MITIGADO", null))
                .satisfies(t -> {
                    assertThat(codigoDe(t)).isEqualTo("AP-CU159-04");
                    assertThat(((ErrorDeNegocio) t).estadoHttp()).isEqualTo(404);
                });
    }
}
