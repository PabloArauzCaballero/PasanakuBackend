package bo.aportaya.cumplimiento.dominio;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** CU-55 · que tipos de datos se alcanzaron, nunca su valor, y desde cuando si se sabe. Es lo que lee la persona. */
public record AlcanceDelIncidente(List<String> tiposDeDato, Optional<LocalDate> desde) {

    public AlcanceDelIncidente {
        tiposDeDato = tiposDeDato.stream().distinct().sorted().toList();
    }
}
