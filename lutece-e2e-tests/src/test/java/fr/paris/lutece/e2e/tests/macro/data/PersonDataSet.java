package fr.paris.lutece.e2e.tests.macro.data;

import java.util.ArrayList;
import java.util.List;

/**
 * Une personne saisie dans une iteration du groupe « Personnes » : nom, prenom, date (jj/mm/aaaa) et case « Allergie »
 * (« Oui » cochee, chaine vide non cochee) ; une chaine vide est une valeur non renseignee.
 *
 * <p>Jeux de la recette LUT-35161 : des dates toutes distinctes, pour qu'une colonne mal rangee dans l'export CSV se
 * voie a sa valeur. Le prenom accentue « Léa » eprouve aussi l'encodage du fichier. Un texte ou une date laisses vides
 * sont tout de meme postes ({@code nIt<k>_attribute<id>=}) et enregistres vides : ils ne mettent pas a l'epreuve le
 * rangement par position. Une case non cochee, elle, ne poste rien ; sa reponse n'a aucune valeur exportable
 * ({@code CSVDataLine.responseToIterationsStrings} rend une liste vide), cas que l'export d'avant 2cdff916 sautait en
 * decalant les iterations suivantes : {@link #bernardAlice()} la laisse decochee,
 * {@link #robertZoe()} la coche a l'iteration suivante.</p>
 */
public record PersonDataSet(String nom, String prenom, String date, String allergie) {

    /** Titres des questions du groupe, dans l'ordre ou elles y sont rangees. */
    public static final String NOM = "Nom";
    public static final String PRENOM = "Prénom";
    public static final String DATE = "Date";
    /** Case a cocher a un seul choix, ajoutee au groupe apres la premiere reponse (voir IterationFormProvisioning). */
    public static final String ALLERGIE = "Allergie";
    /** Libelle de l'unique choix de « Allergie ». */
    public static final String OUI = "Oui";
    public static final List<String> QUESTIONS = List.of(NOM, PRENOM, DATE, ALLERGIE);

    public PersonDataSet {
        if (nom == null || prenom == null || date == null || !(date.isEmpty() || date.matches("\\d{2}/\\d{2}/\\d{4}"))
            || !("".equals(allergie) || OUI.equals(allergie))) {
            throw new IllegalArgumentException("Nom, prenom, date jj/mm/aaaa (ou vide) et allergie « Oui » ou vide attendus");
        }
    }

    public static PersonDataSet martinCharlie() {
        return new PersonDataSet("Martin", "Charlie", "12/01/1990", "");
    }

    public static PersonDataSet durandCamille() {
        return new PersonDataSet("Durand", "Camille", "23/02/1985", "");
    }

    public static PersonDataSet petitLea() {
        return new PersonDataSet("Petit", "Léa", "05/03/2001", "");
    }

    /** Durand, prenom non renseigne. */
    public static PersonDataSet durandSansPrenom() {
        return new PersonDataSet("Durand", "", "23/02/1985", "");
    }

    /** Petit Léa, date non renseignee. */
    public static PersonDataSet petitLeaSansDate() {
        return new PersonDataSet("Petit", "Léa", "", "");
    }

    /** Bernard Alice, « Allergie » non cochee. */
    public static PersonDataSet bernardAlice() {
        return new PersonDataSet("Bernard", "Alice", "30/06/1970", "");
    }

    /** Robert Zoé, « Allergie » cochee. */
    public static PersonDataSet robertZoe() {
        return new PersonDataSet("Robert", "Zoé", "01/12/1999", OUI);
    }

    /** Valeurs dans l'ordre de {@link #QUESTIONS} (chaine vide pour une valeur non renseignee). */
    public List<String> values() {
        return List.of(nom, prenom, date, allergie);
    }

    /**
     * Les saisies de cette personne dans l'iteration {@code iteration} (a partir de 1) ; une valeur vide n'est pas
     * saisie.
     *
     * @param iteration rang de l'iteration
     * @return nom, prenom, date, allergie, sauf les valeurs vides
     */
    public List<IterationFieldDataSet> fields(int iteration) {
        List<IterationFieldDataSet> fields = new ArrayList<>();
        List<String> values = values();
        for (int q = 0; q < QUESTIONS.size(); q++) {
            if (!values.get(q).isEmpty()) {
                fields.add(IterationFieldDataSet.of(QUESTIONS.get(q), iteration, values.get(q)));
            }
        }
        return List.copyOf(fields);
    }
}
