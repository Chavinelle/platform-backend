package platform.dto.response;

import java.util.List;

/**
 * Un référentiel : ses entrées (avec le nombre d'utilisations dans les données) et les valeurs libres
 * les plus fréquentes qui n'y figurent pas encore.
 */
public record ReferentialView(List<Item> items, List<FreeValue> freeValues) {

    public record Item(Long id, String label, boolean archived, long usage) {}

    /** {@code value} : une orthographe telle que saisie ; {@code variants} : nombre d'orthographes différentes. */
    public record FreeValue(String value, long count, int variants) {}
}
