package fr.paris.lutece.e2e.tests.macro.data;

/**
 * Etat attendu d'un groupe repetable en front office.
 *
 * @param groupIndex         index du groupe dans {@code ctx.groups}
 * @param expectedIterations nombre exact d'iterations affichees
 * @param canAdd             vrai si le bouton d'ajout d'une iteration doit etre propose (dans la derniere iteration)
 * @param canRemove          vrai si chaque iteration doit proposer son bouton de retrait
 */
public record IterationStateDataSet(int groupIndex, int expectedIterations, boolean canAdd, boolean canRemove) {

    public IterationStateDataSet {
        if (groupIndex < 0 || expectedIterations < 1) {
            throw new IllegalArgumentException("Index de groupe >= 0 et au moins une iteration attendus");
        }
    }

    /** Etat du premier groupe du contexte. */
    public static IterationStateDataSet of(int expectedIterations, boolean canAdd, boolean canRemove) {
        return new IterationStateDataSet(0, expectedIterations, canAdd, canRemove);
    }

    /** Groupe borne 2..4 a l'ouverture : 2 iterations, ajout possible, aucun retrait. */
    public static IterationStateDataSet defaults() {
        return of(2, true, false);
    }

    /** Meme etat, sur un autre groupe du contexte. */
    public IterationStateDataSet onGroup(int index) {
        return new IterationStateDataSet(index, expectedIterations, canAdd, canRemove);
    }
}
