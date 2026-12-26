package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.ImagenDeAnuncio;
import bo.aportaya.publicidad.dominio.SubastaDelEspacio;
import bo.aportaya.publicidad.dominio.SubastaDelEspacio.Candidato;
import bo.aportaya.publicidad.infraestructura.CampanaRepositorio.Espacio;
import bo.aportaya.publicidad.infraestructura.CandidatosRepositorio;
import bo.aportaya.publicidad.infraestructura.CandidatosRepositorio.EnCarrera;
import bo.aportaya.publicidad.infraestructura.EntregaRepositorio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-113, paso 1 · que anuncio le toca a esta persona en este espacio: fechas, publico, tope por persona, cupo del espacio
 * y, entre los que quedan, la subasta.
 */
@Component
public class EleccionDeAnuncio {

    private final CandidatosRepositorio candidatos;
    private final Reloj reloj;

    public EleccionDeAnuncio(CandidatosRepositorio candidatos, Reloj reloj) {
        this.candidatos = candidatos;
        this.reloj = reloj;
    }

    /**
     * El cupo es de ANUNCIOS que se turnan, no de vistas: los que ya ocupan lugar siguen, y uno nuevo espera a que se
     * libere. Contarlo por vistas dejaba mudo un espacio de cupo 1 despues de la primera.
     *
     * <p>{@code reloj.hoy()} y no la fecha de {@code ahora}: el presupuesto DIARIO de un anunciante boliviano se agota
     * con el dia boliviano. {@code ahora} esta en UTC, asi que entre las 20:00 y la medianoche de La Paz daba el dia
     * siguiente y el presupuesto del dia arrancaba de cero cuatro horas antes de tiempo.
     */
    Eleccion elegir(DSLContext dsl, Espacio espacio, CU113EntregarAnuncio.Entrada entrada, OffsetDateTime ahora) {
        var vivos = candidatos.vivos(dsl, espacio.id(), ahora, reloj.hoy());
        var suyos = vivos.stream()
                .filter(c -> c.candidato().puedeEntregar())
                .filter(c -> lePuedeTocar(dsl, c, entrada))
                .toList();
        boolean lleno = vivos.stream().filter(EnCarrera::ocupaLugar).count() >= espacio.capacidadMaximaSimultanea();
        var ganador = SubastaDelEspacio.ganador(suyos.stream()
                .filter(c -> !lleno || c.ocupaLugar())
                .map(EnCarrera::candidato)
                .toList());
        boolean esperando = lleno && !suyos.isEmpty();
        var sueltan = vivos.stream()
                .filter(c -> c.enEntrega() && !c.ocupaLugar())
                .map(c -> c.candidato().anuncioId())
                .toList();
        return new Eleccion(
                ganador, vivos.stream().map(EnCarrera::candidato).toList(), sueltan, ganador.isEmpty() && esperando);
    }

    /** Lo que se le puede cobrar a un toque, con el conjunto, la campana y la cuenta bloqueados. */
    BigDecimal quedaParaUnToque(DSLContext dsl, EntregaRepositorio.Origen origen, LocalDate dia) {
        return candidatos.quedaParaUnToque(dsl, origen, dia);
    }

    /** El publico elegido, el tope por persona y, si lo pide la app, que haya una imagen propia para mostrar. */
    private boolean lePuedeTocar(DSLContext dsl, EnCarrera c, CU113EntregarAnuncio.Entrada entrada) {
        UUID persona = entrada.usuarioId();
        // Un criterio que no se sabe comprobar no se muestra a nadie: mostrarlo a todos seria cobrar por otro publico.
        if (c.publico().isEmpty() || (entrada.desdeLaApp() && !ImagenDeAnuncio.esPropia(c.recurso()))) {
            return false;
        }
        var publico = c.publico().get();
        if (persona == null && publico.usaElHistorialDeCompras()) {
            return false;
        }
        if (!publico.incluye(entrada.plataforma(), () -> candidatos.comproEnLaTienda(dsl, persona))) {
            return false;
        }
        return persona == null
                || c.topePorPersonaDia()
                        .map(tope ->
                                candidatos.vistasDeHoy(dsl, c.candidato().conjuntoId(), persona, reloj.hoy()) < tope)
                        .orElse(true);
    }

    /**
     * @param sueltanLugar los que ya no pueden pagar otra vista en el mes y dejan su lugar
     * @param hayUnoEsperando no se muestra nada, pero hay uno que podria si el espacio tuviera lugar
     */
    record Eleccion(
            Optional<Candidato> ganador, List<Candidato> vivos, List<UUID> sueltanLugar, boolean hayUnoEsperando) {}
}
