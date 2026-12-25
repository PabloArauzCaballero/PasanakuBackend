package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.CU130GobernarFichaDeTabla;
import bo.aportaya.auditoria.aplicacion.CU131RevisarColumna;
import bo.aportaya.auditoria.aplicacion.CatalogoDeDatosVigente;
import bo.aportaya.auditoria.aplicacion.CatalogoDeServiciosVigente;
import bo.aportaya.auditoria.aplicacion.ConsultarBitacora;
import bo.aportaya.auditoria.aplicacion.ConsultarCatalogoDeDatos;
import bo.aportaya.auditoria.aplicacion.ConsultarFichaDeServicio;
import bo.aportaya.auditoria.aplicacion.IncidentesDelServicio;
import bo.aportaya.auditoria.aplicacion.RegistroDeDisponibilidad;
import bo.aportaya.auditoria.aplicacion.SaludDeServicios;
import bo.aportaya.auditoria.dominio.SaludDeServicio;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.DisponibilidadRepositorio;
import bo.aportaya.auditoria.infraestructura.FichaGobiernoRepositorio;
import bo.aportaya.auditoria.infraestructura.IncidentesDelServicioRepositorio;
import bo.aportaya.auditoria.infraestructura.PoliticaRetencionRepositorio;
import bo.aportaya.auditoria.infraestructura.RevisionColumnaRepositorio;
import bo.aportaya.auditoria.infraestructura.SondaDeSalud;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-093 · lo que el personal lee en los tableros de sistemas y en la bitacora, con {@code svc_auditoria}. */
class CUTableroDeSistemasRolRealTest extends BaseDeAuditoria {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    @DisplayName("rls: el catalogo de datos se resume, se lista y se abre por tabla; una tabla inexistente sale vacia")
    void catalogoDeDatos() {
        var catalogo = catalogo();
        var sinFiltro = new ConsultarCatalogoDeDatos.Filtro(
                Optional.of("ticket_soporte"),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());

        ConsultarCatalogoDeDatos.Resumen resumen = transaccion.execute(t -> catalogo.resumen(contexto()));
        assertThat(resumen).isNotNull();
        assertThat(transaccion
                        .execute(t -> catalogo.tablas(sinFiltro, 1, 10, contexto()))
                        .items())
                .isNotEmpty();
        Optional<?> existente = transaccion.execute(t -> catalogo.tabla("auditoria", "ticket_soporte", contexto()));
        Optional<?> inexistente = transaccion.execute(t -> catalogo.tabla("auditoria", "no_existe", contexto()));
        assertThat(existente).isPresent();
        assertThat(inexistente).isEmpty();
    }

    @Test
    @DisplayName("rls: la salud trae la disponibilidad medida en la base y la ficha del servicio la muestra")
    void saludYFicha() {
        var registro = new RegistroDeDisponibilidad(new Datos(dsl), new DisponibilidadRepositorio());
        var medida = new SaludDeServicio("kyc", SaludDeServicio.Estado.ARRIBA, Optional.of(12L));
        transaccion.execute(t -> registro.registrar(List.of(medida), Instant.now()));
        var salud = new SaludDeServicios(sondaCon(medida), registro, Reloj.delSistema(), new BigDecimal("99.5"));
        var ficha = new ConsultarFichaDeServicio(
                new CatalogoDeServiciosVigente(MAPPER),
                salud,
                new IncidentesDelServicio(new Datos(dsl), new IncidentesDelServicioRepositorio(), 5));

        assertThat(transaccion.execute(t -> salud.consultar()).toString()).contains("kyc");
        Optional<?> kyc = transaccion.execute(t -> ficha.de("kyc", contexto()));
        Optional<?> ninguno = transaccion.execute(t -> ficha.de("no-existe", contexto()));
        assertThat(kyc).isPresent();
        assertThat(ninguno).isEmpty();
    }

    @Test
    @DisplayName("rls: un evento de la bitacora se abre por su id y deja rastro de quien lo leyo")
    void eventoDeLaBitacora() {
        UUID entidad = UUID.randomUUID();
        transaccion.execute(t -> new Datos(dsl).conContexto(contexto(), d -> {
            new BitacoraRepositorio()
                    .registrarCambioDeConfiguracion(
                            d,
                            "configuracion",
                            entidad,
                            OPERADOR,
                            "AUDITOR",
                            UUID.randomUUID(),
                            null,
                            "{\"clave\":\"valor\"}",
                            OffsetDateTime.now());
            return null;
        }));
        UUID evento =
                (UUID) dslFixtura.fetchValue("SELECT id FROM comun.bitacora_evento WHERE entidad_id = ?", entidad);
        long antes = rastros();
        var bitacora = new ConsultarBitacora(new Datos(dsl), new BitacoraRepositorio(), MAPPER);

        Optional<?> leido = transaccion.execute(t -> bitacora.buscarPorId(evento, contexto(), "10.0.0.8", false));
        Optional<?> inexistente =
                transaccion.execute(t -> bitacora.buscarPorId(UUID.randomUUID(), contexto(), "10.0.0.8", false));

        assertThat(leido).isPresent();
        assertThat(inexistente).isEmpty();
        assertThat(rastros()).isEqualTo(antes + 1);
    }

    private static ConsultarCatalogoDeDatos catalogo() {
        var vigente = new CatalogoDeDatosVigente(MAPPER);
        return new ConsultarCatalogoDeDatos(
                vigente,
                new CU130GobernarFichaDeTabla(
                        new Datos(dsl),
                        new FichaGobiernoRepositorio(),
                        new PoliticaRetencionRepositorio(),
                        new BitacoraRepositorio(),
                        vigente,
                        Reloj.delSistema(),
                        MAPPER),
                new CU131RevisarColumna(
                        new Datos(dsl),
                        new RevisionColumnaRepositorio(),
                        new BitacoraRepositorio(),
                        vigente,
                        Reloj.delSistema(),
                        MAPPER));
    }

    /** Doble declarado de la sonda HTTP: lo que se prueba es la base, no la red. */
    private static SondaDeSalud sondaCon(SaludDeServicio medida) {
        return new SondaDeSalud("", "http://%s", Duration.ofSeconds(1)) {
            @Override
            public List<SaludDeServicio> consultar() {
                return List.of(medida);
            }
        };
    }

    private static long rastros() {
        return (Long) dslFixtura.fetchValue(
                "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?", OPERADOR);
    }
}
