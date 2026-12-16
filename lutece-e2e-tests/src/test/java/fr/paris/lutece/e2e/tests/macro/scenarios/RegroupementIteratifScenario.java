package fr.paris.lutece.e2e.tests.macro.scenarios;

import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.data.*;
import fr.paris.lutece.e2e.tests.macro.forms.*;
import io.qameta.allure.Step;

/**
 * Formulaire a regroupement repetable : une etape, la question « Dossier » a la racine, le groupe « Personnes » de
 * deux a quatre iterations qui range Nom, Prénom et Date, puis « Observations » a la racine, apres le groupe.
 *
 * <p>Fragment de scenario reutilisable (recette LUT-35161) : une suite qui eprouve l'export, le detail BO ou la saisie
 * FO d'un groupe itere s'appuie sur ce formulaire et sur ses jeux {@link DossierDataSet} sans le redecrire. Les deux
 * questions hors groupe ne sont pas decoratives : elles encadrent les colonnes iterees de l'export, et une serie mal
 * bornee ou decalee d'une colonne deplace l'une ou l'autre.</p>
 */
public final class RegroupementIteratifScenario {

    public static final String FORMULAIRE = "Composition du foyer";

    public static final String ETAPE = "Personnes du foyer";

    public static final String GROUPE = "Personnes";

    public static final int ITERATIONS_MIN = 2;

    public static final int ITERATIONS_MAX = 4;


    public static final String Q_DOSSIER = DossierDataSet.DOSSIER;

    public static final String Q_NOM = PersonDataSet.NOM;

    public static final String Q_PRENOM = PersonDataSet.PRENOM;

    public static final String Q_DATE = PersonDataSet.DATE;

    public static final String Q_OBSERVATIONS = DossierDataSet.OBSERVATIONS;

    /** Case a cocher ajoutee au groupe apres la premiere reponse, voir {@link #ajouterLaCaseAllergie}. */
    public static final String Q_ALLERGIE = PersonDataSet.ALLERGIE;

    /** Unique choix de {@link #Q_ALLERGIE}. */
    public static final String CHOIX_OUI = PersonDataSet.OUI;


    private RegroupementIteratifScenario() {
    }

    /**
     * Construit et publie le formulaire, ses cinq questions exportables en CSV.
     *
     * <p>Le groupe est cree avec ses bornes 2..4 et relu par sa brique : c'est le minimum qui fixe le nombre de blocs a
     * l'ouverture du FO, et le maximum qui borne l'ajout. Les trois questions de la personne sont rangees une a une en
     * derniere position du groupe, dans l'ordre Nom, Prénom, Date : cet ordre est celui des colonnes de chaque serie
     * de l'export, il ne doit rien au hasard. « Observations » redescend ensuite a la racine, apres le groupe. Enfin
     * les questions sont rendues exportables avant publication : une question creee en BO ne l'est pas par defaut, et
     * l'export ne porterait que les colonnes communes, sans rien prouver du rangement.</p>
     *
     * @param forms contexte formulaire frais, administrateur connecte
     * @return le meme contexte, formulaire publie
     */
    @Step("Construire le formulaire a regroupement repetable de 2 a 4 personnes, questions exportables")
    public static FormsContext construire(FormsContext forms) {
        CreateFormMacroTest.run(forms, FormDataSet.defaults().withTitle(FORMULAIRE));
        CreateStepMacroTest.run(forms, StepDataSet.finalStep(ETAPE));
        AddQuestionMacroTest.run(forms, QuestionDataSet.of(QuestionType.TEXT, Q_DOSSIER));
        AddQuestionMacroTest.run(forms, QuestionDataSet.of(QuestionType.TEXT, Q_NOM));
        AddQuestionMacroTest.run(forms, QuestionDataSet.of(QuestionType.TEXT, Q_PRENOM));
        AddQuestionMacroTest.run(forms, QuestionDataSet.of(QuestionType.DATE, Q_DATE));
        AddQuestionMacroTest.run(forms, QuestionDataSet.of(QuestionType.TEXT, Q_OBSERVATIONS));
        VerifyQuestionsListedMacroTest.run(forms);

        CreateGroupMacroTest.run(forms, GroupDataSet.repeatable(GROUPE, ITERATIONS_MIN, ITERATIONS_MAX));
        MoveQuestionMacroTest.run(forms, MoveQuestionDataSet.toGroup(indexQuestion(forms, Q_NOM), 0, 0));
        MoveQuestionMacroTest.run(forms, MoveQuestionDataSet.toGroup(indexQuestion(forms, Q_PRENOM), 0, 0));
        MoveQuestionMacroTest.run(forms, MoveQuestionDataSet.toGroup(indexQuestion(forms, Q_DATE), 0, 0));
        MoveQuestionMacroTest.run(forms, MoveQuestionDataSet.toStep(indexQuestion(forms, Q_OBSERVATIONS), 0));

        SetQuestionsExportableMacroTest.run(forms, new ExportableQuestionsDataSet(DossierDataSet.INITIAL_QUESTIONS));
        PublishFormMacroTest.run(forms, PublishDataSet.defaults());
        return forms;
    }

    /**
     * Depose en front office un dossier qui depasse le minimum d'iterations, en ajoutant les blocs manquants.
     *
     * <p>Les blocs sont verifies avant et apres chaque ajout. A l'ouverture : exactement le minimum, un bouton d'ajout,
     * aucun bouton de retrait — c'est la seule preuve FO que le minimum est applique, le serveur refusant en silence
     * un retrait sous le minimum. Apres chaque ajout : un bloc de plus, retrait desormais propose, ajout propose tant
     * que le maximum n'est pas atteint. Les blocs sont ajoutes avant toute saisie, parce que l'ajout recharge le
     * formulaire. Le recapitulatif valide, la reponse est retrouvee en BO dans la multivue : le FO renvoie vers un
     * formulaire vierge et ne distingue pas un enregistrement d'un echec silencieux.</p>
     *
     * @param forms   contexte dont le formulaire est publie et n'a pas encore ete ouvert en FO
     * @param dossier reponse de plus de {@link #ITERATIONS_MIN} et d'au plus {@link #ITERATIONS_MAX} personnes
     * @return l'id de la reponse enregistree
     */
    @Step("Deposer en front office le dossier '{dossier.dossier}' en ajoutant des iterations au-dela du minimum")
    public static int deposerEnAjoutantDesIterations(FormsContext forms, DossierDataSet dossier) {
        if (dossier.count() <= ITERATIONS_MIN || dossier.count() > ITERATIONS_MAX) {
            throw new IllegalArgumentException("Dossier de " + (ITERATIONS_MIN + 1) + " a " + ITERATIONS_MAX
                + " personnes attendu : " + dossier.count());
        }
        OpenFormFOMacroTest.run(forms);
        VerifyIterationsFOMacroTest.run(forms, IterationStateDataSet.of(ITERATIONS_MIN, true, false));
        for (int iterations = ITERATIONS_MIN + 1; iterations <= dossier.count(); iterations++) {
            AddIterationFOMacroTest.run(forms);
            VerifyIterationsFOMacroTest.run(forms, IterationStateDataSet.of(iterations, iterations < ITERATIONS_MAX, true));
        }
        for (IterationFieldDataSet champ : dossier.fields()) {
            FillIterationFieldFOMacroTest.run(forms, champ);
        }
        GoToSummaryFOMacroTest.run(forms);
        ValidateSummaryFOMacroTest.run(forms);
        VerifyResponseRecordedMacroTest.run(forms, ResponseCheckDataSet.of(1));
        return forms.lastResponseId;
    }

    /**
     * Ajoute au groupe, formulaire publie et deja repondu, la case a cocher « Allergie » a un seul choix « Oui »,
     * rangee en dernier dans le groupe et exportable.
     *
     * <p>L'ajout apres une premiere reponse est voulu : cette reponse n'a aucune ligne pour la question, dont le plus
     * grand numero d'iteration enregistre sera donc celui de la reponse suivante. Une colonne « Allergie (k) » au-dela
     * n'existe que si l'export compte les series par groupe, et non question par question.</p>
     *
     * @param forms contexte dont le formulaire a ete construit par {@link #construire}
     * @return le meme contexte
     */
    @Step("Ajouter au groupe la case a cocher 'Allergie', exportable, apres une premiere reponse")
    public static FormsContext ajouterLaCaseAllergie(FormsContext forms) {
        AddQuestionMacroTest.run(forms, QuestionDataSet.of(QuestionType.CHECKBOX, Q_ALLERGIE));
        AddQuestionChoicesMacroTest.run(forms, QuestionChoicesDataSet.of(Q_ALLERGIE, CHOIX_OUI));
        MoveQuestionMacroTest.run(forms, MoveQuestionDataSet.toGroup(indexQuestion(forms, Q_ALLERGIE), 0, 0));
        SetQuestionsExportableMacroTest.run(forms, ExportableQuestionsDataSet.of(Q_ALLERGIE));
        return forms;
    }

    /**
     * Depose en front office un dossier sur le formulaire modifie apres une premiere reponse.
     *
     * <p>Le formulaire est ouvert en nouvelle saisie, par le lien de la liste FO des formulaires ({@code init=true}) :
     * la session FO garde l'arbre de l'etape charge a la premiere ouverture, et une question ajoutee ensuite n'est
     * rendue qu'ainsi. La brique d'ouverture prouve que la page reflete la structure actuelle relue en BO, la case
     * comprise. Les blocs sont ensuite verifies comme a la premiere saisie : exactement le minimum, ajout propose,
     * retrait absent ; puis un bloc de plus par ajout, avant toute saisie. Le recapitulatif valide, la reponse est
     * retrouvee en BO dans la multivue.</p>
     *
     * @param forms   contexte dont le formulaire est publie
     * @param dossier reponse, de {@link #ITERATIONS_MIN} a {@link #ITERATIONS_MAX} personnes
     * @return l'id de la reponse enregistree
     */
    @Step("Deposer en front office le dossier '{dossier.dossier}' sur le formulaire modifie (nouvelle saisie)")
    public static int deposerSurLeFormulaireModifie(FormsContext forms, DossierDataSet dossier) {
        if (dossier.count() < ITERATIONS_MIN || dossier.count() > ITERATIONS_MAX) {
            throw new IllegalArgumentException("Dossier de " + ITERATIONS_MIN + " a " + ITERATIONS_MAX
                + " personnes attendu : " + dossier.count());
        }
        OpenFormNewEntryFOMacroTest.run(forms);
        VerifyIterationsFOMacroTest.run(forms, IterationStateDataSet.of(ITERATIONS_MIN, true, false));
        for (int iterations = ITERATIONS_MIN + 1; iterations <= dossier.count(); iterations++) {
            AddIterationFOMacroTest.run(forms);
            VerifyIterationsFOMacroTest.run(forms, IterationStateDataSet.of(iterations, iterations < ITERATIONS_MAX, true));
        }
        for (IterationFieldDataSet champ : dossier.fields()) {
            FillIterationFieldFOMacroTest.run(forms, champ);
        }
        GoToSummaryFOMacroTest.run(forms);
        ValidateSummaryFOMacroTest.run(forms);
        VerifyResponseRecordedMacroTest.run(forms, ResponseCheckDataSet.of(1));
        return forms.lastResponseId;
    }

    /**
     * Relit en BO le detail d'une reponse, iteration par iteration.
     *
     * <p>Chaque valeur est attendue a sa ligne {@code <question>_<iteration>} : une valeur rangee dans la mauvaise
     * iteration, ou une iteration en trop, est un ecart. C'est l'etat enregistre que l'export lira ; le verifier ici
     * separe un defaut de saisie d'un defaut d'export.</p>
     *
     * @param forms      contexte formulaire courant
     * @param reponseId  id de la reponse, rendu par une etape de depot
     * @param dossier    valeurs attendues
     */
    @Step("Verifier en back office le detail de la reponse du dossier '{dossier.dossier}'")
    public static void verifierLeDetail(FormsContext forms, int reponseId, DossierDataSet dossier) {
        // La brique relit ctx.lastResponseId : on y designe la reponse a relire.
        forms.lastResponseId = reponseId;
        VerifyIteratedResponseValuesMacroTest.run(forms, dossier);
    }

    /**
     * Exporte en CSV les reponses depuis la multivue filtree sur le formulaire, puis verifie le fichier.
     *
     * <p>L'en-tete est attendu a l'egalite, serie par serie (« Nom (1) ; Prénom (1) ; Date (1) ; Allergie (1) ; Nom (2)
     * … »), encadre par « Dossier » et « Observations » : c'est le rangement corrige par LUT-35161, l'ancien rangeait
     * par question. Chaque ligne est attendue cellule par cellule, vides comprises : une reponse plus courte que les
     * autres doit garder ses cellules a leur position, et une case non cochee ne doit pas faire glisser la suivante.
     * La colonne « État » est attendue vide, le formulaire n'ayant pas de workflow.</p>
     *
     * @param forms    contexte formulaire courant
     * @param series   plus grand nombre d'iterations soumises parmi les dossiers
     * @param dossiers reponses attendues dans l'export, toutes celles du formulaire
     */
    @Step("Exporter les reponses en CSV et verifier leur rangement iteration par iteration")
    public static void exporterEtVerifierLeCsv(FormsContext forms, int series, DossierDataSet... dossiers) {
        ExportResponsesCsvMacroTest.run(forms, ExportDataSet.csv().withState(""));
        VerifyCsvExportMacroTest.run(forms, CsvExportDataSet.of(series, dossiers));
    }

    /**
     * Position d'une question dans le contexte, par son titre.
     *
     * @param forms contexte formulaire courant
     * @param titre titre de la question
     * @return sa position dans {@code forms.questions}
     */
    private static int indexQuestion(FormsContext forms, String titre) {
        for (int i = 0; i < forms.questions.size(); i++) {
            if (titre.equals(forms.questions.get(i).title)) {
                return i;
            }
        }
        throw new IllegalStateException("Question '" + titre + "' absente du contexte");
    }
}
