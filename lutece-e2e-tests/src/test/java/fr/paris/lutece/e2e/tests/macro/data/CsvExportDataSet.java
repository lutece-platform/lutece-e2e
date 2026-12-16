package fr.paris.lutece.e2e.tests.macro.data;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * Contenu attendu de l'export CSV des reponses d'un formulaire a groupe repetable.
 *
 * <p>{@code columns} : en-tetes exacts apres les colonnes communes, dans l'ordre du fichier. {@code rows} : cellules
 * exactes de chaque reponse exportee apres les colonnes communes, une liste par reponse ; l'export doit en compter
 * exactement autant de lignes, et chaque ligne attendue doit correspondre a exactement une ligne du fichier (aucune
 * colonne ne porte l'id de reponse). {@code state} : valeur attendue de la colonne « État » (vide sans workflow).</p>
 *
 * <p>Le nombre de series de colonnes iterees vaut le plus grand nombre d'iterations <b>soumises</b> parmi les reponses
 * exportees, pas le maximum du groupe (releve du 2026-12-07).</p>
 */
public record CsvExportDataSet(List<String> columns, List<List<String>> rows, String state) {

    /** Colonnes communes a tout export CSV de reponses, avant les colonnes des questions. */
    public static final List<String> COMMON_HEADERS = List.of("Formulaire", "Créé le", "Modifié le", "État");

    public CsvExportDataSet {
        if (columns == null || columns.isEmpty() || rows == null || rows.isEmpty()) {
            throw new IllegalArgumentException("Colonnes et au moins une ligne attendues");
        }
        columns = List.copyOf(columns);
        List<List<String>> copy = new ArrayList<>();
        for (List<String> row : rows) {
            if (row.size() != columns.size()) {
                throw new IllegalArgumentException("Une cellule par colonne attendue : " + row);
            }
            copy.add(List.copyOf(row));
        }
        if (new HashSet<>(copy).size() != copy.size()) {
            throw new IllegalArgumentException("Lignes attendues distinctes, sinon aucune n'est identifiable : " + copy);
        }
        rows = List.copyOf(copy);
        state = state == null ? "" : state;
    }

    /**
     * Export des dossiers donnes, avec {@code series} series de colonnes du groupe.
     *
     * @param series   plus grand nombre d'iterations soumises parmi les dossiers exportes
     * @param dossiers reponses exportees
     */
    public static CsvExportDataSet of(int series, DossierDataSet... dossiers) {
        List<List<String>> rows = new ArrayList<>();
        for (DossierDataSet dossier : dossiers) {
            rows.add(dossier.csvCells(series));
        }
        return new CsvExportDataSet(DossierDataSet.csvHeaders(series), rows, "");
    }

    /** Famille Martin (trois personnes, un prenom intermediaire et une date vides) et famille Bernard (deux personnes) : trois series. */
    public static CsvExportDataSet defaults() {
        return of(3, DossierDataSet.familleMartin(), DossierDataSet.familleBernard());
    }

    public CsvExportDataSet withState(String expectedState) {
        return new CsvExportDataSet(columns, rows, expectedState);
    }

    /**
     * En-tete exact attendu : colonnes communes, puis les colonnes des questions, celles du groupe « titre (k) »
     * iteration par iteration (ordre corrige par LUT-35161).
     */
    public List<String> expectedHeaders() {
        List<String> headers = new ArrayList<>(COMMON_HEADERS);
        headers.addAll(columns);
        return headers;
    }
}
