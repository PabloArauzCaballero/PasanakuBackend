package bo.aportaya.nucleofinanciero.dominio;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Los negocios y los grupos con billetera en una operacion: los que hay que comprobar, o los ya comprobados como ajenos. */
public record Ajenos(Set<UUID> negocios, Set<UUID> grupos) {

    public static final Ajenos NINGUNO = new Ajenos(Set.of(), Set.of());

    public static Ajenos de(List<TitularDeBilletera> titulares) {
        return new Ajenos(
                recoger(titulares, TitularDeBilletera::socioId), recoger(titulares, TitularDeBilletera::grupoId));
    }

    /** Si la billetera es de un negocio o de un grupo que nadie comprobo. */
    public boolean falta(TitularDeBilletera t) {
        return (t.socioId() != null && !negocios.contains(t.socioId()))
                || (t.grupoId() != null && !grupos.contains(t.grupoId()));
    }

    private static Set<UUID> recoger(List<TitularDeBilletera> titulares, Function<TitularDeBilletera, UUID> dueno) {
        return titulares.stream().map(dueno).filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
    }
}
