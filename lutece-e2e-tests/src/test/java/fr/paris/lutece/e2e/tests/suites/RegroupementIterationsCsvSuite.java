package fr.paris.lutece.e2e.tests.suites;

import fr.paris.lutece.e2e.tests.macro.Evidence;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.macro.data.DossierDataSet;
import fr.paris.lutece.e2e.tests.macro.scenarios.RegroupementIteratifScenario;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Regroupement repetable et export CSV (LUT-35161) : les reponses d'un groupe itere sortent de l'export rangees
 * iteration par iteration.
 *
 * <p>Le defaut corrige rangeait les colonnes par question (« Nom (1) ; Nom (2) ; Nom (3) ; Prénom (1) … »). La suite
 * construit un formulaire dont le groupe « Personnes » (Nom, Prénom, Date, de deux a quatre iterations) est encadre par
 * deux questions hors groupe, y depose deux dossiers de longueurs differentes, et verifie l'export a la cellule pres.
 * Trois choix de donnees rendent le controle discriminant :</p>
 * <ol>
 *   <li><b>Deux longueurs</b> : la famille Martin a trois personnes, la famille Bernard deux. La ligne courte doit garder
 *       ses cellules de la troisieme serie vides, a leur place, sans faire glisser « Observations ».</li>
 *   <li><b>Une case non cochee suivie d'une case cochee</b> : « Allergie » n'est pas cochee pour Bernard Alice
 *       (iteration 1) et l'est pour Robert Zoé (iteration 2). Une case non cochee n'a aucune valeur exportable ;
 *       rangee en fin de liste, « Oui » glisserait dans « Allergie (1) ».</li>
 *   <li><b>Une question ajoutee apres la premiere reponse</b> : « Allergie » n'existe pas quand Martin repond. Son plus
 *       grand numero d'iteration enregistre est donc 2 ; « Allergie (3) » n'existe que si les series sont comptees par
 *       groupe, et non question par question.</li>
 * </ol>
 *
 * <p>La seconde soumission ouvre le FO en nouvelle saisie ({@code OpenFormNewEntryFOMacroTest}, lien {@code init=true}
 * de la liste FO) : sans elle, la session FO ne rend pas la question ajoutee
 * (voir {@link RegroupementIteratifScenario#deposerSurLeFormulaireModifie}).</p>
 *
 * <p>Execution :</p>
 * <pre>
 *   mvn -o test -pl lutece-e2e-tests -am \
 *     -Dtest='fr.paris.lutece.e2e.tests.suites.RegroupementIterationsCsvSuite' \
 *     -Dsurefire.failIfNoSpecifiedTests=false -Dlutece.base.url=http://localhost:18086/lutece \
 *     -Dtest.headless=true -Dtest.timeout=60000 -Dtest.admin.password.rotate=false \
 *     -Dmaven.test.failure.ignore=true
 * </pre>
 */
@Epic("Suites metier")
@Feature("Regroupement iteratif et export CSV")
@Tag("macro")
@Tag("suite")
@ExtendWith(SkipIsFailureExtension.class)
@DisplayName("Regroupement repetable de 2 a 4 personnes : deux dossiers, detail BO et export CSV range par iteration")
public class RegroupementIterationsCsvSuite extends MacroTest {

    @Test
    @Severity(SeverityLevel.CRITICAL)
    @Description("Construit un formulaire a groupe repetable de deux a quatre personnes, encadre par deux questions "
        + "hors groupe ; depose un dossier de trois personnes en ajoutant une iteration, ajoute au groupe une case a "
        + "cocher, puis depose un dossier de deux personnes. Verifie le detail BO de chaque reponse iteration par "
        + "iteration, puis l'export CSV : en-tete exact range serie par serie, et chaque ligne a la cellule pres, la "
        + "ligne courte alignee et la case cochee a sa position.")
    @DisplayName("Deux dossiers iteres, detail BO et export CSV range iteration par iteration")
    void exportCsvRangeParIteration() {
        Evidence.contexteDExecution(BASE_URL);

        String suffix = newSuffix();
        login();

        FormsContext forms = new FormsContext(page, BASE_URL, suffix);
        DossierDataSet martin = DossierDataSet.familleMartin();
        DossierDataSet bernard = DossierDataSet.familleBernard();
        try {
            RegroupementIteratifScenario.construire(forms);

            int reponseMartin = RegroupementIteratifScenario.deposerEnAjoutantDesIterations(forms, martin);
            RegroupementIteratifScenario.ajouterLaCaseAllergie(forms);
            int reponseBernard = RegroupementIteratifScenario.deposerSurLeFormulaireModifie(forms, bernard);

            RegroupementIteratifScenario.verifierLeDetail(forms, reponseMartin, martin);
            RegroupementIteratifScenario.verifierLeDetail(forms, reponseBernard, bernard);

            // Trois series : le plus grand nombre de personnes deposees (Martin), pas le maximum du groupe (4).
            RegroupementIteratifScenario.exporterEtVerifierLeCsv(forms, martin.count(), martin, bernard);
        } finally {
            // Fichiers d'export du contexte d'abord, puis le formulaire et ses reponses.
            FormsNonRegSupport.cleanup(forms);
        }
    }
}
