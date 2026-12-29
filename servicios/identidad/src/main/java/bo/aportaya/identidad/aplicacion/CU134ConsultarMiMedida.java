package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.CausalDeMedida;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.identidad.infraestructura.TextosDeMedidaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.Optional;

/**
 * CU-134 (regla 91.4) · lo que la persona necesita para defenderse de la medida sobre SU cuenta: que expediente es, por que
 * causal, en que punto esta y hasta cuando puede contestar.
 *
 * <p>Lo que lee sale de {@link LoQueLeeLaPersona}: nunca el motivo escrito, las evidencias ni quien decidio. Y si la cuenta esta frenada por otra cosa, o por
 * una causal que no esta en {@link #seDice}, la respuesta es la misma que si no hubiera ninguna medida: decir «hay algo que no
 * te podemos contar» ya es contarlo.
 */
final class CU134ConsultarMiMedida {

    /** Lista cerrada: una causal nueva nace sin decirse hasta que alguien decida que se puede. */
    static boolean seDice(String causal) {
        return CausalDeMedida.del(causal)
                .map(c -> switch (c) {
                    case CUENTA_COMPROMETIDA,
                            FRAUDE_CON_EVIDENCIA,
                            ABUSO_CONTRA_PARTICIPANTES,
                            CUENTA_DUPLICADA_O_DE_TERCERO -> true;
                })
                .orElse(false);
    }

    private final Datos datos;
    private final MedidasDeCuentaRepositorio medidas;

    CU134ConsultarMiMedida(Datos datos, MedidasDeCuentaRepositorio medidas) {
        this.datos = datos;
        this.medidas = medidas;
    }

    Optional<CU134ConsultarParticipante.MiMedida> ejecutar(ContextoSesion ctx) {
        // La politica de fila solo muestra expedientes al personal: aqui lee el proceso, filtrando por el titular del
        // token.
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> medidas.enCursoDelTitular(dsl, ctx.usuarioId())
                        .filter(e -> seDice(e.causal()))
                        .map(e -> {
                            var textos = new TextosDeMedidaRepositorio().de(dsl, e.id());
                            return new CU134ConsultarParticipante.MiMedida(
                                    e.paraLaTitular(textos),
                                    medidas.tieneDescargoDesde(dsl, e.id(), ReglasDelTexto.ultimoAprobado(textos)),
                                    LoQueLeeLaPersona.visibles(textos));
                        })));
    }
}
