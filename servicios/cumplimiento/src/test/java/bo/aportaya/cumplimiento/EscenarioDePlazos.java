package bo.aportaya.cumplimiento;

import bo.aportaya.cumplimiento.aplicacion.ConsultarPlazos;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Cursor;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Tipo;
import bo.aportaya.cumplimiento.infraestructura.PlazosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/** Lo comun a las pruebas de plazos (R-UIF-24), con el rol del servicio. Numeros sinteticos. Hoy es el 2030-06-15, a mediodia. */
abstract class EscenarioDePlazos extends BaseDeCumplimiento {

    protected static final Instant HOY = Instant.parse("2030-06-15T16:00:00Z");

    private final PlazosRepositorio plazos = new PlazosRepositorio();
    protected CasosConPlazo casos;

    @BeforeEach
    void preparar() {
        casos = new CasosConPlazo(dslFixtura, fixtura);
        casos.limpiar();
        numeros(Optional.of(24));
    }

    @AfterEach
    void limpiar() {
        casos.limpiar();
    }

    protected void numeros(Optional<Integer> horas) {
        transaccion.executeWithoutResult(t -> {
            for (Tipo tipo : Tipo.values()) {
                plazos.configurar(
                        dsl,
                        tipo,
                        5,
                        tipo == Tipo.ALERTA_SIN_ANALISTA ? horas : Optional.empty(),
                        LocalDate.of(2030, 6, 15),
                        OffsetDateTime.parse("2030-06-15T12:00:00-04:00"));
            }
        });
    }

    protected ConsultarPlazos.Pagina pagina(Instant ahora, Optional<Cursor> desde, int limite) {
        var ctx = ContextoSesion.de(
                UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        var consulta = new ConsultarPlazos(new Datos(dsl), plazos, Reloj.fijo(ahora));
        return transaccion.execute(t -> consulta.pagina(desde, limite, ctx));
    }

    protected List<PlazoDeCumplimiento> de(Tipo tipo, Instant ahora) {
        return pagina(ahora, Optional.empty(), 100).items().stream()
                .filter(p -> p.tipo() == tipo)
                .toList();
    }

    protected int alarma(String situacion) {
        return contar(
                "SELECT cuantos::int FROM aportes.fn_ops_plazos_de_cumplimiento() WHERE situacion = ?", situacion);
    }
}
