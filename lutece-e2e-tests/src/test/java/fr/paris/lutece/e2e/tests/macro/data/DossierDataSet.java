package fr.paris.lutece.e2e.tests.macro.data;

import java.util.ArrayList;
import java.util.List;

/**
 * Une reponse complete au formulaire de la recette LUT-35161 : la question « Dossier » avant le groupe repetable
 * « Personnes », une personne par iteration, puis la question « Observations » apres le groupe.
 *
 * <p>Les deux questions hors groupe encadrent les colonnes iterees de l'export : une serie mal bornee ou decalee d'une
 * colonne deplace « Observations » ou la premiere colonne iteree, ce que l'egalite stricte des cellules refuse
 *. La reponse a deux personnes garde ses cellules vides dans la troisieme serie.</p>
 *
 * <p>Rangement par position : dans {@link #familleBernard()}, « Allergie » n'est pas
 * cochee a l'iteration 1 et l'est a l'iteration 2. Une case non cochee n'a aucune valeur exportable ; l'export d'avant
 * 2cdff916 l'aurait sautee et range « Oui » dans « Allergie (1) ». Les valeurs vides de texte ou de date (prenom de
 * Durand, date de Petit) sont enregistrees vides et ne prouvent rien de ce point de vue.</p>
 *
 * <p>Maximum par groupe (constat 2) : « Allergie » est ajoutee au groupe apres la reponse {@link #familleMartin()}
 * (trois iterations), qui n'a donc aucune reponse a cette question. Son plus grand numero d'iteration enregistre est
 * celui de Bernard (2) : la colonne « Allergie (3) » n'existe que par le maximum du groupe
 * ({@code CSVHeader.getMaxIterations}).</p>
 *
 * @param dossier      valeur de « Dossier »
 * @param persons      personnes, une par iteration, dans l'ordre de saisie
 * @param observations valeur de « Observations »
 */
public record DossierDataSet(String dossier, IteratedResponseDataSet persons, String observations) {

    public static final String DOSSIER = "Dossier";
    public static final String OBSERVATIONS = "Observations";

    /** Titres des questions de l'etape, dans l'ordre du formulaire (racine, groupe, racine), « Allergie » comprise. */
    public static final List<String> QUESTIONS = List.of(DOSSIER, PersonDataSet.NOM, PersonDataSet.PRENOM, PersonDataSet.DATE,
        PersonDataSet.ALLERGIE, OBSERVATIONS);

    /** Questions creees avec le formulaire, avant toute reponse : toutes sauf « Allergie ». */
    public static final List<String> INITIAL_QUESTIONS = List.of(DOSSIER, PersonDataSet.NOM, PersonDataSet.PRENOM,
        PersonDataSet.DATE, OBSERVATIONS);

    public DossierDataSet {
        if (dossier == null || dossier.isEmpty() || persons == null || observations == null || observations.isEmpty()
            || !PersonDataSet.QUESTIONS.equals(persons.questions())) {
            throw new IllegalArgumentException("Dossier, personnes du groupe « Personnes » et observations attendus");
        }
    }

    public static DossierDataSet of(String dossier, String observations, PersonDataSet... persons) {
        return new DossierDataSet(dossier, IteratedResponseDataSet.of(persons), observations);
    }

    /**
     * Famille Martin : trois personnes, le prenom de Durand et la date de Petit Léa non renseignes ; soumise avant
     * l'ajout de « Allergie », donc sans aucune reponse a cette question.
     */
    public static DossierDataSet familleMartin() {
        return of("Famille Martin", "Trois personnes", PersonDataSet.martinCharlie(), PersonDataSet.durandSansPrenom(),
            PersonDataSet.petitLeaSansDate());
    }

    /** Famille Bernard : deux personnes, « Allergie » non cochee pour Bernard Alice puis cochee pour Robert Zoé. */
    public static DossierDataSet familleBernard() {
        return of("Famille Bernard", "Deux personnes", PersonDataSet.bernardAlice(), PersonDataSet.robertZoe());
    }

    public static DossierDataSet defaults() {
        return familleMartin();
    }

    /** Nombre d'iterations du groupe. */
    public int count() {
        return persons.count();
    }

    /** Saisies FO, dans l'ordre de la page : « Dossier », chaque personne par iteration (valeurs vides omises), « Observations ». */
    public List<IterationFieldDataSet> fields() {
        List<IterationFieldDataSet> fields = new ArrayList<>();
        fields.add(IterationFieldDataSet.outsideGroup(DOSSIER, dossier));
        for (int k = 0; k < persons.count(); k++) {
            List<String> values = persons.iterations().get(k);
            for (int q = 0; q < values.size(); q++) {
                if (!values.get(q).isEmpty()) {
                    fields.add(IterationFieldDataSet.of(persons.questions().get(q), k + 1, values.get(q)));
                }
            }
        }
        fields.add(IterationFieldDataSet.outsideGroup(OBSERVATIONS, observations));
        return List.copyOf(fields);
    }

    /**
     * Cellules attendues de cette reponse apres les colonnes communes du CSV : « Dossier », puis {@code series} series
     * de valeurs du groupe (vides au-dela de ses iterations), puis « Observations ».
     */
    public List<String> csvCells(int series) {
        if (series < persons.count()) {
            throw new IllegalArgumentException("Au moins " + persons.count() + " series de colonnes attendues");
        }
        List<String> cells = new ArrayList<>();
        cells.add(dossier);
        for (int k = 0; k < series; k++) {
            for (int q = 0; q < persons.questions().size(); q++) {
                cells.add(k < persons.count() ? persons.iterations().get(k).get(q) : "");
            }
        }
        cells.add(observations);
        return List.copyOf(cells);
    }

    /** En-tetes attendus apres les colonnes communes, pour {@code series} series de colonnes du groupe. */
    public static List<String> csvHeaders(int series) {
        List<String> headers = new ArrayList<>();
        headers.add(DOSSIER);
        for (int k = 1; k <= series; k++) {
            for (String question : PersonDataSet.QUESTIONS) {
                headers.add(question + " (" + k + ")");
            }
        }
        headers.add(OBSERVATIONS);
        return List.copyOf(headers);
    }
}
