package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.dominio.SubastaDelEspacio;
import bo.aportaya.publicidad.infraestructura.AnuncianteRepositorio;
import bo.aportaya.publicidad.infraestructura.CampanaRepositorio;
import bo.aportaya.publicidad.infraestructura.CandidatosRepositorio;
import bo.aportaya.publicidad.infraestructura.EntregaRepositorio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-113 · Entregar un anuncio y medir su desempeno.
 *
 * <p>**Nunca se entrega por encima del presupuesto autorizado.** Un anuncio cuyo
 * conjunto ya gasto lo del dia no compite, aunque puje mas que todos. Cuando no queda
 * ninguno elegible, el espacio no muestra publicidad — y eso no es un error: es el
 * comportamiento correcto, y por eso {@code anuncioId} viaja nulo en vez de fallar.
 *
 * <p>El gasto del dia no se guarda en una columna: se suma de las impresiones y los
 * clics. Una columna contador seria un candado sobre el conjunto, y aca las entregas
 * son concurrentes por definicion. El bloqueo va sobre la fila del conjunto que compite,
 * no sobre la campana entera.
 */
@Service
public class CU113EntregarAnuncio {

    /** El proceso del sistema con que corre este caso de uso. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a19");

    /** Un toque que no se cobra: la persona llega igual al anuncio y a quien anuncia no se le cobra. */
    private static final BigDecimal SIN_COSTO = BigDecimal.ZERO;

    private final Datos datos;
    private final EntregaRepositorio entregas;
    private final CandidatosRepositorio enCarrera;
    private final CampanaRepositorio campanas;
    private final AnuncianteRepositorio anunciantes;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU113EntregarAnuncio(
            Datos datos,
            EntregaRepositorio entregas,
            CandidatosRepositorio enCarrera,
            CampanaRepositorio campanas,
            AnuncianteRepositorio anunciantes,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.entregas = entregas;
        this.enCarrera = enCarrera;
        this.campanas = campanas;
        this.anunciantes = anunciantes;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /**
     * {@code impresion_anuncio} y {@code clic_anuncio} llevan politica de fila por el espectador: con el contexto de quien
     * opera, la base rechaza la impresion ajena y esconde lo ya gastado. La autorizacion la resolvio el controlador (el
     * permiso y {@link PropiedadDeAnunciante}); aca se trabaja como proceso del sistema, con la traza de la peticion.
     */
    private static ContextoSesion comoProceso(ContextoSesion ctx) {
        return ContextoSesion.deSistema(PROCESO, ctx.traza());
    }

    /** Programa un anuncio: la pieza tiene que estar aprobada (R-PUB-04). */
    @Transactional
    public UUID programar(UUID conjuntoId, UUID piezaId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> entregas.programarAnuncio(dsl, conjuntoId, piezaId));
    }

    @Transactional
    public Salida entregar(Entrada entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(comoProceso(ctx), dsl -> {
            // Reintento con la misma clave: la impresion ya cobrada, sin cobrar de nuevo (regla 91.1.4, R-PUB-15).
            if (entrada.claveIdempotencia() != null) {
                var previa = entregas.impresionDeLaClave(dsl, entrada.claveIdempotencia());
                if (previa.isPresent()) {
                    return new Salida(
                            previa.get().anuncioId(),
                            previa.get().id(),
                            previa.get().costo(),
                            null);
                }
            }
            var espacio = campanas.espacio(dsl, entrada.espacioPublicitarioId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(113, 1), "Ese espacio no existe."));
            if (!Boolean.TRUE.equals(espacio.activo())) {
                return Salida.sinAnuncio("ESPACIO_INACTIVO");
            }
            // AP-CU113-02 · el espacio tiene cupo finito y no se estira.
            if (entregas.enEntrega(dsl, espacio.id()) >= espacio.capacidadMaximaSimultanea()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(113, 2),
                        "El espacio %s ya esta en su capacidad maxima.".formatted(espacio.codigo()));
            }

            // `reloj.hoy()` y no `ahora.toLocalDate()`: el presupuesto DIARIO de un
            // anunciante boliviano se agota con el dia boliviano. `ahora` esta en UTC, asi
            // que entre las 20:00 y la medianoche de La Paz daba el dia siguiente y el
            // presupuesto del dia arrancaba de cero cuatro horas antes de tiempo.
            var candidatos = enCarrera.candidatos(dsl, espacio.id(), reloj.hoy());
            var ganador = SubastaDelEspacio.ganador(candidatos);
            if (ganador.isEmpty()) {
                // AP-CU113-01 · no es un error de cliente: el espacio no muestra nada.
                agotarLosQueNoLlegan(dsl, candidatos);
                return Salida.sinAnuncio("SIN_ANUNCIO_ELEGIBLE");
            }

            var elegido = ganador.get();
            var origen = entregas.origenDelConjunto(dsl, elegido.conjuntoId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(113, 1), "Ese conjunto no existe."));

            entregas.marcarEnEntrega(dsl, elegido.anuncioId(), ahora);
            BigDecimal costo = elegido.costoDeLaImpresion();
            var nueva = entregas.registrarImpresion(
                    dsl,
                    elegido.anuncioId(),
                    entrada.usuarioId(),
                    costo,
                    origen.moneda(),
                    entrada.claveIdempotencia(),
                    ahora);
            if (nueva.isEmpty()) {
                // Otra transaccion con la misma clave entro entre el SELECT y el INSERT: gano ella, no se cobra dos
                // veces.
                var ganadora = entregas.impresionDeLaClave(dsl, entrada.claveIdempotencia())
                        .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(113, 1), "Esa impresion no existe."));
                return new Salida(ganadora.anuncioId(), ganadora.id(), ganadora.costo(), null);
            }
            UUID impresionId = nueva.get();

            cargar(dsl, origen, costo, ahora);
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "publicidad.impresion_registrada",
                            "impresion_anuncio",
                            impresionId,
                            Map.of(
                                    "anuncioId", elegido.anuncioId().toString(),
                                    "costo", costo.toPlainString()),
                            UUID.fromString(ctx.traza().id())));

            return new Salida(elegido.anuncioId(), impresionId, costo, null);
        });
    }

    @Transactional
    public SalidaClic registrarClic(UUID impresionId, ContextoSesion ctx) {
        return registrarClic(impresionId, null, ctx);
    }

    /** Con clave de idempotencia (R-PUB-16): el reintento devuelve el clic ya cobrado y no vuelve a cargar. */
    @Transactional
    public SalidaClic registrarClic(UUID impresionId, String clave, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(comoProceso(ctx), dsl -> {
            if (clave != null) {
                var previo = entregas.clicDeLaClave(dsl, clave);
                if (previo.isPresent()) {
                    return new SalidaClic(previo.get().id(), previo.get().costo());
                }
            }
            var origen = entregas.origenDeLaImpresion(dsl, impresionId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(113, 1), "Esa impresion no existe."));
            BigDecimal costo = SubastaDelEspacio.costoDeClic(origen.modeloPuja(), origen.pujaMaxima());
            // Un toque que no entra en el dia, el total o el mes, o que repite una vista ya cobrada (R-PUB-44), se
            // guarda
            // sin costo: la persona llega igual. Primero lo que queda, que bloquea; lo segundo se lee ya sin carrera.
            var hoy = ahora.atZoneSameInstant(Reloj.ZONA).toLocalDate();
            if (costo.signum() > 0
                    && (costo.compareTo(enCarrera.quedaParaUnToque(dsl, origen, hoy)) > 0
                            || entregas.yaSeCobroUnToque(dsl, impresionId))) {
                costo = SIN_COSTO;
            }
            var nuevo = entregas.registrarClic(dsl, impresionId, ctx.usuarioId(), costo, origen.moneda(), clave, ahora);
            if (nuevo.isEmpty()) {
                var ganador = entregas.clicDeLaClave(dsl, clave)
                        .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(113, 1), "Ese clic no existe."));
                return new SalidaClic(ganador.id(), ganador.costo());
            }
            UUID clicId = nuevo.get();
            cargar(dsl, origen, costo, ahora);
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "publicidad.clic_registrado",
                            "clic_anuncio",
                            clicId,
                            Map.of(
                                    "impresionId", impresionId.toString(),
                                    "costo", costo.toPlainString()),
                            UUID.fromString(ctx.traza().id())));
            return new SalidaClic(clicId, costo);
        });
    }

    @Transactional
    public UUID registrarConversion(UUID clicId, UUID impresionId, String tipo, UUID referenciaId, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(comoProceso(ctx), dsl -> {
            UUID id = entregas.registrarConversion(dsl, clicId, impresionId, tipo, referenciaId, ahora);
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "publicidad.conversion_registrada",
                            "conversion_anuncio",
                            id,
                            Map.of("tipo", tipo),
                            UUID.fromString(ctx.traza().id())));
            return id;
        });
    }

    /**
     * Carga el costo a la campana y a la cuenta, y detiene lo que se quedo sin plata.
     *
     * <p>Cuando a la campana no le alcanza para nada mas, no se agota el dia: se
     * finaliza entera. Es la diferencia entre «hoy no muestro mas» y «esta campana
     * termino».
     */
    private void cargar(
            org.jooq.DSLContext dsl, EntregaRepositorio.Origen origen, BigDecimal costo, OffsetDateTime ahora) {
        if (costo.signum() == 0) {
            return;
        }
        // AP-CU113-03 · el tope se aplica en la escritura: sin presupuesto no hay cargo, y se responde 422, no 500.
        if (!campanas.sumarConsumo(dsl, origen.campanaId(), costo)) {
            throw new ErrorDeNegocio(CodigoError.de(113, 3), "La campana no tiene presupuesto para este cargo.");
        }
        // AP-CU113-04 · R-PUB-02: el limite es de la cuenta, y lo comparten todas sus campanas.
        if (!anunciantes.sumarConsumo(dsl, origen.cuentaPublicitariaId(), mesDe(ahora), costo)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(113, 4), "La cuenta llego a su limite mensual: este cargo no entra.");
        }
        campanas.finalizarSiNoAlcanza(dsl, origen.campanaId());
    }

    /** El mes de La Paz del instante con que se guarda el cargo: el mismo que mira la liquidacion. */
    private static YearMonth mesDe(OffsetDateTime instante) {
        return YearMonth.from(instante.atZoneSameInstant(Reloj.ZONA));
    }

    /** Los conjuntos que ya no pueden pagar ni una impresion mas dejan de estar ACTIVOS. */
    private void agotarLosQueNoLlegan(org.jooq.DSLContext dsl, java.util.List<SubastaDelEspacio.Candidato> candidatos) {
        candidatos.stream()
                .filter(c -> !c.alcanzaElDia())
                .map(SubastaDelEspacio.Candidato::conjuntoId)
                .distinct()
                .forEach(conjuntoId -> campanas.agotarConjunto(dsl, conjuntoId));
    }

    /** Sin clave, cada llamada es una vista nueva (dos vistas del mismo banner son dos impresiones). */
    public record Entrada(UUID espacioPublicitarioId, UUID usuarioId, String claveIdempotencia) {
        public Entrada(UUID espacioPublicitarioId, UUID usuarioId) {
            this(espacioPublicitarioId, usuarioId, null);
        }
    }

    public record Salida(UUID anuncioId, UUID impresionId, BigDecimal costo, String motivo) {

        static Salida sinAnuncio(String motivo) {
            return new Salida(null, null, BigDecimal.ZERO, motivo);
        }

        public Optional<UUID> anuncio() {
            return Optional.ofNullable(anuncioId);
        }
    }

    public record SalidaClic(UUID clicId, BigDecimal costo) {}
}
