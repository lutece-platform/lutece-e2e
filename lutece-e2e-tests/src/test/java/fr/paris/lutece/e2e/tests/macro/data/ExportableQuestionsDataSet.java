package fr.paris.lutece.e2e.tests.macro.data;

import java.util.List;

/**
 * Questions a rendre exportables en CSV, designees par leur titre exact dans {@code ctx.questions}.
 *
 * <p>Une question creee en back-office n'est pas exportable par defaut (releve du 2026-12-07) : sans ce reglage,
 * l'export CSV ne porte que les colonnes communes (Formulaire, Créé le, Modifié le, État).</p>
 *
 * @param questions titres exacts des questions, dans l'ordre ou la brique les traite
 */
public record ExportableQuestionsDataSet(List<String> questions) {

    public ExportableQuestionsDataSet {
        if (questions == null || questions.isEmpty()) {
            throw new IllegalArgumentException("Au moins une question a rendre exportable");
        }
        questions = List.copyOf(questions);
    }

    public static ExportableQuestionsDataSet of(String... questions) {
        return new ExportableQuestionsDataSet(List.of(questions));
    }

    /** Les trois questions d'une personne : Nom, Prénom, Date. */
    public static ExportableQuestionsDataSet defaults() {
        return new ExportableQuestionsDataSet(List.of(PersonDataSet.NOM, PersonDataSet.PRENOM, PersonDataSet.DATE));
    }
}
