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
 * perdida. Un expediente sin fila de deuda (no hubo cobertura del fondo) se mide como lo hace CU-27 al restringir: por
 * su monto involucrado; si ese expediente ya esta cerrado, el importe queda sin confirmar.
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
     */
    public record Resumen(List<Dinero> viva, List<Dinero> castigada, boolean sinConfirmar) {
        public Resumen {
            viva = List.copyOf(viva);
            castigada = List.copyOf(castigada);
        }
    }

    public Resumen de(DSLContext dsl, UUID usuarioId, UUID restriccionId) {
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

        var origen = origenDe(dsl, restriccionId);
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
        return new Resumen(List.copyOf(vivas.values()), castigadas, sinConfirmar);
    }

    private static UUID origenDe(DSLContext dsl, UUID restriccionId) {
        var origen = DSL.field(DSL.name("registro_origen_id"), UUID.class);
        return dsl.select(origen)
                .from(DSL.table(DSL.name("garantia", "lista_restriccion_interna")))
                .where(DSL.field(DSL.name("id"), UUID.class).eq(restriccionId))
                .fetchOne(origen);
    }
}
