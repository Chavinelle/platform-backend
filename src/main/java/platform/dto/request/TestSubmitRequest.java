package platform.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Dernières réponses, enregistrées avant la remise (rien ne se perd entre deux sauvegardes automatiques). */
public record TestSubmitRequest(@Size(max = 50) List<@Valid TestAnswerInput> answers) {}
