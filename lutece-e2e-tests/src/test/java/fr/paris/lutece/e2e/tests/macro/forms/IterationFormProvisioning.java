package fr.paris.lutece.e2e.tests.macro.forms;

import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.data.DossierDataSet;
import fr.paris.lutece.e2e.tests.macro.data.ExportableQuestionsDataSet;
import fr.paris.lutece.e2e.tests.macro.data.FormDataSet;
import fr.paris.lutece.e2e.tests.macro.data.GroupDataSet;
import fr.paris.lutece.e2e.tests.macro.data.IterationFieldDataSet;
import fr.paris.lutece.e2e.tests.macro.data.MoveQuestionDataSet;
import fr.paris.lutece.e2e.tests.macro.data.PersonDataSet;
import fr.paris.lutece.e2e.tests.macro.data.PublishDataSet;
import fr.paris.lutece.e2e.tests.macro.data.QuestionChoicesDataSet;
import fr.paris.lutece.e2e.tests.macro.data.QuestionDataSet;
import fr.paris.lutece.e2e.tests.macro.data.QuestionType;
import fr.paris.lutece.e2e.tests.macro.data.ResponseCheckDataSet;
import fr.paris.lutece.e2e.tests.macro.data.StepDataSet;

/**
 * Auto-provisionnement partage des {@code standalone} des briques « groupe repetable et export CSV » (LUT-35161).
 *
 * <p>Pas une brique : un enchainement de briques amont avec leurs jeux, pour que chaque {@code standalone} parte du
 * meme formulaire que la recette, sans recopier vingt appels. Formulaire a une etape « Identite » : « Dossier »
 * (texte) a la racine, puis le groupe repetable « Personnes » de 2 a 4 iterations qui range Nom, Prénom (texte) et Date
 * (date) dans cet ordre, puis « Observations » (texte) a la racine, apres le groupe. Les deux questions hors groupe
 * encadrent les colonnes iterees de l'export. {@link #addAllergie} ajoute ensuite au groupe la
 * case a cocher « Allergie » (choix « Oui »), apres une premiere reponse : voir {@link DossierDataSet}. Ordre de
 * {@code ctx.questions} : {@link DossierDataSet#INITIAL_QUESTIONS}, puis « Allergie ».</p>
 */
public final class IterationFormProvisioning {

    private IterationFormProvisioning() {}

    /**
     * Construit et publie le formulaire de la recette.
     *
     * @param ctx        contexte frais (admin connecte)
     * @param exportable vrai pour rendre les cinq questions exportables en CSV avant publication
     */
    public static void form(FormsContext ctx, boolean exportable) {
        CreateFormMacroTest.run(ctx, FormDataSet.defaults().withTitle("Iterations CSV"));
        CreateStepMacroTest.run(ctx, StepDataSet.finalStep("Identite"));
        AddQuestionMacroTest.run(ctx, QuestionDataSet.of(QuestionType.TEXT, DossierDataSet.DOSSIER));
        AddQuestionMacroTest.run(ctx, QuestionDataSet.of(QuestionType.TEXT, PersonDataSet.NOM));
        AddQuestionMacroTest.run(ctx, QuestionDataSet.of(QuestionType.TEXT, PersonDataSet.PRENOM));
        AddQuestionMacroTest.run(ctx, QuestionDataSet.of(QuestionType.DATE, PersonDataSet.DATE));
        AddQuestionMacroTest.run(ctx, QuestionDataSet.of(QuestionType.TEXT, DossierDataSet.OBSERVATIONS));
        VerifyQuestionsListedMacroTest.run(ctx);
        CreateGroupMacroTest.run(ctx, GroupDataSet.repeatable("Personnes", 2, 4));
        for (int question = 1; question <= 3; question++) {
            MoveQuestionMacroTest.run(ctx, MoveQuestionDataSet.toGroup(question, 0, 0));
        }
        // « Observations » redescend en dernier a la racine, apres le groupe.
        MoveQuestionMacroTest.run(ctx, MoveQuestionDataSet.toStep(4, 0));
        if (exportable) {
            SetQuestionsExportableMacroTest.run(ctx, new ExportableQuestionsDataSet(DossierDataSet.INITIAL_QUESTIONS));
        }
        PublishFormMacroTest.run(ctx, PublishDataSet.defaults());
    }

    /**
     * Soumet en front office la reponse du dossier, et la retrouve dans la multivue ({@code ctx.lastResponseId}). Le
     * formulaire est ouvert en nouvelle saisie ({@link OpenFormNewEntryFOMacroTest}, lien {@code init=true} de la
     * liste FO) : une question ajoutee apres une premiere reponse n'est rendue qu'ainsi. Les iterations sont ajoutees
     * avant toute saisie : l'ajout recharge le formulaire.
     *
     * @param ctx     contexte dont le formulaire est publie
     * @param dossier reponse, de 2 a 4 personnes
     */
    public static void submit(FormsContext ctx, DossierDataSet dossier) {
        OpenFormNewEntryFOMacroTest.run(ctx);
        for (int i = 2; i < dossier.count(); i++) {
            AddIterationFOMacroTest.run(ctx);
        }
        for (IterationFieldDataSet field : dossier.fields()) {
            FillIterationFieldFOMacroTest.run(ctx, field);
        }
        GoToSummaryFOMacroTest.run(ctx);
        ValidateSummaryFOMacroTest.run(ctx);
        VerifyResponseRecordedMacroTest.run(ctx, ResponseCheckDataSet.of(1));
    }

    /** Famille Martin : trois personnes, un prenom intermediaire et une date vides. */
    public static void submitDefault(FormsContext ctx) {
        submit(ctx, DossierDataSet.familleMartin());
    }

    /**
     * Ajoute au groupe « Personnes », formulaire deja publie et repondu, la case a cocher « Allergie » a un seul choix
     * « Oui », rangee en dernier dans le groupe.
     *
     * @param ctx        contexte dont le formulaire a ete construit par {@link #form}
     * @param exportable vrai pour la rendre exportable
     */
    public static void addAllergie(FormsContext ctx, boolean exportable) {
        AddQuestionMacroTest.run(ctx, QuestionDataSet.of(QuestionType.CHECKBOX, PersonDataSet.ALLERGIE));
        AddQuestionChoicesMacroTest.run(ctx, QuestionChoicesDataSet.of(PersonDataSet.ALLERGIE, PersonDataSet.OUI));
        int index = ctx.questions.size() - 1;
        if (!PersonDataSet.ALLERGIE.equals(ctx.questions.get(index).title)) {
            throw new IllegalStateException("« Allergie » attendue en derniere question du contexte : " + ctx.questions.get(index).title);
        }
        MoveQuestionMacroTest.run(ctx, MoveQuestionDataSet.toGroup(index, 0, 0));
        if (exportable) {
            SetQuestionsExportableMacroTest.run(ctx, ExportableQuestionsDataSet.of(PersonDataSet.ALLERGIE));
        }
    }

    /**
     * Les deux reponses de la recette : famille Martin, puis ajout de « Allergie », puis famille Bernard.
     *
     * @param ctx        contexte dont le formulaire a ete construit par {@link #form}
     * @param exportable vrai pour rendre « Allergie » exportable
     */
    public static void submitMartinThenBernard(FormsContext ctx, boolean exportable) {
        submit(ctx, DossierDataSet.familleMartin());
        addAllergie(ctx, exportable);
        submit(ctx, DossierDataSet.familleBernard());
    }
}
