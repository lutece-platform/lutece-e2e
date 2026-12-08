package fr.paris.lutece.e2e.tests.macro.data;

/**
 * Cible un groupe du contexte, avec ce qu'il faut y changer.
 *
 * @param groupIndex   index du groupe dans {@code ctx.groups}
 * @param newTitle     nouveau titre (la brique y ajoute le suffixe d'execution) ; null = titre inchange ; ignore
 *                     pour la suppression
 * @param iterationMin nouveau nombre minimum d'iterations ; null = inchange
 * @param iterationMax nouveau nombre maximum d'iterations (0 = illimite) ; null = inchange
 */
public record GroupModifyDataSet(int groupIndex, String newTitle, Integer iterationMin, Integer iterationMax) {

    public static GroupModifyDataSet of(int groupIndex, String newTitle) {
        return new GroupModifyDataSet(groupIndex, newTitle, null, null);
    }

    public static GroupModifyDataSet target(int groupIndex) {
        return new GroupModifyDataSet(groupIndex, null, null, null);
    }

    /**
     * Change les bornes d'iteration du groupe sans toucher a son titre.
     *
     * @param groupIndex   index du groupe dans {@code ctx.groups}
     * @param iterationMin nouveau minimum
     * @param iterationMax nouveau maximum (0 = illimite)
     * @return le jeu de donnees correspondant
     */
    public static GroupModifyDataSet iterations(int groupIndex, int iterationMin, int iterationMax) {
        return new GroupModifyDataSet(groupIndex, null, iterationMin, iterationMax);
    }

    /** Vrai si le jeu change les bornes d'iteration. */
    public boolean changesIterations() {
        return iterationMin != null || iterationMax != null;
    }
}
