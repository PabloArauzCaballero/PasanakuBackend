package bo.aportaya.cumplimiento.dominio;

import java.time.LocalDate;
import java.util.UUID;

/** CU-56 · un plan de continuidad para elegirlo por el nombre de su proceso, con lo que se comprometio a cumplir. */
public record PlanDeContinuidad(UUID id, String proceso, int rtoMinutos, int rpoMinutos, LocalDate proximaPrueba) {}
