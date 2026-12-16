package fr.paris.lutece.e2e.tests.macro.data;

/**
 * Jeu de donnees pour l'export des reponses depuis la multivue.
 *
 * <p>{@code format} = format d'export cible ("CSV", "PDF"), propose par le menu « Exporter » de la multivue
 * filtree sur le formulaire. L'export est asynchrone (plugin filegenerator) : {@code timeoutSeconds} borne
 * l'attente de la ligne « Génération terminée » dans « Mes demandes de fichiers ». {@code expectedState} : en CSV,
 * valeur attendue de la colonne « État » sur chaque ligne exportee (vide sans workflow) ; {@code null} quand l'appelant
 * ne la connait pas (non verifiee). Le PDF n'a pas de colonne « État » : un etat attendu y est refuse.</p>
 */
public record ExportDataSet(String format, int timeoutSeconds, String expectedState) {

    public ExportDataSet {
        if (format == null || format.isBlank()) {
            throw new IllegalArgumentException("Format d'export attendu (CSV, PDF)");
        }
        if (timeoutSeconds <= 0) {
            throw new IllegalArgumentException("Delai de generation strictement positif attendu");
        }
        if (expectedState != null && !"CSV".equals(format)) {
            throw new IllegalArgumentException("Etat attendu verifiable en CSV seulement");
        }
    }

    /** Delai par defaut de generation du fichier : la generation est d'ordinaire achevee a la premiere relecture. */
    private static final int DEFAULT_TIMEOUT_SECONDS = 60;

    public static ExportDataSet csv() {
        return new ExportDataSet("CSV", DEFAULT_TIMEOUT_SECONDS, null);
    }

    public static ExportDataSet pdf() {
        return new ExportDataSet("PDF", DEFAULT_TIMEOUT_SECONDS, null);
    }

    public static ExportDataSet defaults() {
        return csv();
    }

    public ExportDataSet withTimeoutSeconds(int seconds) {
        return new ExportDataSet(format, seconds, expectedState);
    }

    /** Meme export, chaque ligne du CSV devant porter l'etat {@code state} (vide sans workflow). */
    public ExportDataSet withState(String state) {
        return new ExportDataSet(format, timeoutSeconds, state == null ? "" : state);
    }
}
