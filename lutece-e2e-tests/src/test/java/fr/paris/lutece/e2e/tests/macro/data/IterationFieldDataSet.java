package fr.paris.lutece.e2e.tests.macro.data;

/**
 * Valeur a saisir en front office dans une question d'un groupe repetable, pour une iteration donnee, ou dans une
 * question hors groupe de la meme etape.
 *
 * <p>{@code iteration} est compte a partir de 1, comme les legendes du front office (« Personnes », « Personnes
 * (2) »…) et les colonnes du CSV (« Nom (1) », « Nom (2) »…). Pour une question de type date, {@code value} est la
 * date telle que l'usager la lit, {@code jj/mm/aaaa}. {@code groupIndex} : index dans {@code ctx.groups} du groupe
 * auquel la question appartient ({@code 0} par defaut), ou {@link #OUTSIDE_GROUP} pour une question rangee a la racine
 * de l'etape (iteration 1 seulement).</p>
 *
 * @param question   titre exact de la question dans {@code ctx.questions}
 * @param iteration  rang de l'iteration, a partir de 1
 * @param value      valeur saisie
 * @param groupIndex index du groupe dans {@code ctx.groups}, ou {@link #OUTSIDE_GROUP}
 */
public record IterationFieldDataSet(String question, int iteration, String value, int groupIndex) {

    /** La question n'appartient a aucun groupe. */
    public static final int OUTSIDE_GROUP = -1;

    public IterationFieldDataSet {
        if (question == null || question.isBlank() || iteration < 1 || value == null || groupIndex < OUTSIDE_GROUP
            || (groupIndex == OUTSIDE_GROUP && iteration != 1)) {
            throw new IllegalArgumentException("Question, iteration (a partir de 1, 1 hors groupe), valeur et groupe attendus");
        }
    }

    /** Question du premier groupe du contexte. */
    public static IterationFieldDataSet of(String question, int iteration, String value) {
        return new IterationFieldDataSet(question, iteration, value, 0);
    }

    /** Question rangee a la racine de l'etape, hors de tout groupe. */
    public static IterationFieldDataSet outsideGroup(String question, String value) {
        return new IterationFieldDataSet(question, 1, value, OUTSIDE_GROUP);
    }

    /** Meme saisie, dans le groupe {@code index} du contexte. */
    public IterationFieldDataSet onGroup(int index) {
        return new IterationFieldDataSet(question, iteration, value, index);
    }

    /** Nom de Martin Charlie dans la premiere iteration. */
    public static IterationFieldDataSet defaults() {
        return PersonDataSet.martinCharlie().fields(1).get(0);
    }
}
