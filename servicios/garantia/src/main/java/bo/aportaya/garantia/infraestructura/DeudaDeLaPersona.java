package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.EstadoDelExpediente;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Cuanto debe la persona de una restriccion. «Sin deuda» se afirma solo cuando hay filas que lo demuestran.
 *
 * <p>Deuda viva es la de {@link DeudaRepositorio#VIVAS}; la CASTIGADA con saldo se informa aparte, como dada por
 * perdida. El expediente que origino la restriccion, si no tiene fila de deuda (no hubo cobertura del fondo), se mide
 * como lo hace CU-27 al restringir: por su monto involucrado; si ya esta cerrado, el importe queda sin confirmar.
 * Cualquier OTRO expediente abierto y sin fila deja el total sin confirmar: no se suma lo que todavia no esta firme.
 */
@Component
public class DeudaDeLaPersona {

    private static final Field<String> MONEDA = DSL.field(DSL.name("moneda"), String.class);
    private static final Field<String> ESTADO = DSL.field(DSL.name("estado"), String.class);
    private static final Field<BigDecimal> SALDO = DSL.field(DSL.name("saldo_actual"), BigDecimal.class);
    private static final Field<UUID> USUARIO = DSL.field(DSL.name("usuario_id"), UUID.class);
    private static final Field<UUID> REGISTRO = DSL.field(DSL.name("registro_id"), UUID.class);
    private static final String CASTIGADA = "CASTIGADA";

    private final ExpedienteRepositorio expedientes;

    public DeudaDeLaPersona(ExpedienteRepositorio expedientes) {
        this.expedientes = expedientes;
    }

    /**
     * @param viva lo que debe hoy, una suma por moneda
     * @param castigada lo dado por perdido que sigue con saldo, una suma por moneda
     * @param sinConfirmar hay (o puede haber) deuda cuyo importe no consta: no es «sin deuda»
     * @param sePuedePagar todo lo que debe consta y admite pago: hay deuda viva, sin castigada ni judicializada
     */
    public record Resumen(List<Dinero> viva, List<Dinero> castigada, boolean sinConfirmar, boolean sePuedePagar) {
        public Resumen {
            viva = List.copyOf(viva);
            castigada = List.copyOf(castigada);
        }
    }

    public Resumen de(DSLContext dsl, UUID usuarioId, UUID restriccionId) {
        return delOrigen(dsl, usuarioId, origenDe(dsl, restriccionId));
    }

    /** Lo mismo antes de que exista la restriccion: lo que debe visto desde el expediente que la originaria. */
    public Resumen delOrigen(DSLContext dsl, UUID usuarioId, UUID origen) {
        var tabla = DSL.table(DSL.name("garantia", "deuda_participante"));
        Map<Moneda, Dinero> vivas = new TreeMap<>();
        List<Dinero> castigadas = new ArrayList<>();
        var total = DSL.sum(SALDO).as("total");
        var estados = new ArrayList<>(DeudaRepositorio.VIVAS);
        estados.add(CASTIGADA);
        // Literal y no parametro: el mismo texto tiene que aparecer en SELECT y en GROUP BY.
        var esCastigada = ESTADO.eq(DSL.inline(CASTIGADA));
        var perdida = DSL.field(esCastigada).as("perdida");
        dsl.select(MONEDA, perdida, total)
                .from(tabla)
                .where(USUARIO.eq(usuarioId).and(SALDO.gt(BigDecimal.ZERO)).and(ESTADO.in(estados)))
                .groupBy(MONEDA, DSL.field(esCastigada))
                .orderBy(MONEDA)
                .forEach(f -> {
                    Dinero suma =
                            Dinero.de(f.get(total), Moneda.valueOf(f.get(MONEDA).trim()));
                    if (f.get(perdida)) {
                        castigadas.add(suma);
                    } else {
                        vivas.put(suma.moneda(), suma);
                    }
                });

        boolean sinConfirmar;
        if (origen == null) {
            sinConfirmar = !dsl.fetchExists(tabla, USUARIO.eq(usuarioId));
        } else if (dsl.fetchExists(tabla, REGISTRO.eq(origen))) {
            sinConfirmar = false;
        } else {
            var expediente = expedientes.ver(dsl, origen).orElseThrow();
            sinConfirmar = EstadoDelExpediente.esTerminal(expedientes.estadoCorriente(dsl, origen));
            if (!sinConfirmar) {
                Dinero monto = expediente.montoInvolucrado();
                vivas.merge(monto.moneda(), monto, Dinero::mas);
            }
        }
        sinConfirmar = sinConfirmar || hayOtroAbiertoSinFila(dsl, usuarioId, origen);
        boolean enJuicio = dsl.fetchExists(tabla, USUARIO.eq(usuarioId).and(ESTADO.eq("JUDICIALIZADA")));
        boolean sePuedePagar = !vivas.isEmpty() && castigadas.isEmpty() && !sinConfirmar && !enJuicio;
        return new Resumen(List.copyOf(vivas.values()), castigadas, sinConfirmar, sePuedePagar);
    }

    private boolean hayOtroAbiertoSinFila(DSLContext dsl, UUID usuarioId, UUID origen) {
        var id = DSL.field(DSL.name("registro_incumplimiento", "id"), UUID.class);
        var deuda = DSL.table(DSL.name("garantia", "deuda_participante"));
        var sinFila = dsl.select(id)
                .from(DSL.table(DSL.name("garantia", "registro_incumplimiento")))
                .where(DSL.field(DSL.name("registro_incumplimiento", "usuario_id"), UUID.class)
                        .eq(usuarioId)
                        .andNotExists(DSL.selectOne()
                                .from(deuda)
                                .where(DSL.field(DSL.name("deuda_participante", "registro_id"), UUID.class)
                                        .eq(id))))
                .fetch(id);
        return sinFila.stream()
                .filter(otro -> !otro.equals(origen))
                .anyMatch(otro -> !EstadoDelExpediente.esTerminal(expedientes.estadoCorriente(dsl, otro)));
    }

    private static UUID origenDe(DSLContext dsl, UUID restriccionId) {
        var origen = DSL.field(DSL.name("registro_origen_id"), UUID.class);
        return dsl.select(origen)
                .from(DSL.table(DSL.name("garantia", "lista_restriccion_interna")))
                .where(DSL.field(DSL.name("id"), UUID.class).eq(restriccionId))
                .fetchOne(origen);
    }
}
