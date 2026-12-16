package fr.paris.lutece.e2e.tests.macro.forms;

import fr.paris.lutece.e2e.tests.macro.Evidence;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsExportSupport;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.suites.SkipIsFailureExtension;
import fr.paris.lutece.e2e.tests.macro.data.CsvExportDataSet;
import fr.paris.lutece.e2e.tests.macro.data.ExportDataSet;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Param;
import io.qameta.allure.Step;
import io.qameta.allure.Story;
import io.qameta.allure.model.Parameter;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Brique de verification : contenu et format de l'export CSV des reponses (recette LUT-35161).
 *
 * <p>Lit le CSV deja extrait par {@code ExportResponsesCsv} ({@code ctx.lastExportedCsv}) et prouve :</p>
 * <ul>
 *   <li>format : UTF-8 avec marque d'ordre d'octets ({@code EF BB BF}), UTF-8 valide (le prenom « Léa » et les en-tetes
 *   accentues le mettent a l'epreuve), fins de ligne LF, chaque cellule entre guillemets et suivie de {@code ;}
 *   ({@link FormsExportSupport#parseStrictCsv}) ;</li>
 *   <li>en-tete <b>exact</b> : colonnes communes, « Dossier », puis « Nom (1) ; Prénom (1) ; Date (1) ; Nom (2) … »,
 *   iteration par iteration, puis « Observations ». C'est l'objet du correctif 83eaa5f3 : avant lui, les colonnes
 *   etaient regroupees par question (« Nom (1) ; Nom (2) ; Nom (3) ; Prénom (1) … »), ce que l'egalite stricte refuse.
 *   Les questions hors groupe encadrent les series : une serie mal bornee les deplace ;</li>
 *   <li>exactement autant de lignes que de reponses attendues, et chaque reponse attendue retrouvee par son contenu
 *   (aucune colonne ne porte l'id de reponse) dans exactement une ligne, distincte de celles des autres : formulaire,
 *   dates de creation et de modification ({@code jj/mm/aaaa}), etat, et chaque cellule des questions egale a l'attendu,
 *   cellules vides comprises (valeurs non renseignees, case « Allergie » non cochee suivie d'une case cochee, series au-dela des iterations d'une reponse, colonnes « Allergie (k) » dues au seul maximum du groupe). Une valeur decalee
 *   d'une colonne echoue donc a sa ligne (contre-epreuve du 2026-12-07).</li>
 * </ul>
 *
 * <p>Lit : {@code ctx.lastExportedCsv}, {@code ctx.formTitle}. Ecrit : rien.</p>
 */
@Epic("Forms")
@Feature("Export")
@Story("Verifier l'export CSV des reponses")
@Tag("macro")
@Tag("forms")
@Tag("brick")
// Un saut d'une brique amont (Publish, OpenFormFO, ValidateSummary gardent des Assumptions) est un echec du standalone.
@ExtendWith(SkipIsFailureExtension.class)
public class VerifyCsvExportMacroTest extends MacroTest {

    @Step("Verifier l'en-tete, le format et les lignes des reponses dans l'export CSV")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, CsvExportDataSet data) {
        Assertions.assertNotNull(ctx.lastExportedCsv, "Un export CSV doit avoir ete extrait (ExportResponsesCsv)");
        byte[] content;
        try {
            content = Files.readAllBytes(ctx.lastExportedCsv);
        } catch (IOException e) {
            Assertions.fail("CSV exporte illisible : " + ctx.lastExportedCsv + " : " + e.getMessage());
            return;
        }
        Assertions.assertTrue(FormsExportSupport.hasUtf8Bom(content), "Le CSV exporte doit commencer par la marque UTF-8 EF BB BF");
        String text = FormsExportSupport.utf8Text(content);
        Evidence.texte("CSV verifie " + ctx.lastExportedCsv.getFileName(), text);
        List<List<String>> rows = FormsExportSupport.parseStrictCsv(text);
        Assertions.assertFalse(rows.isEmpty(), "Le CSV exporte doit avoir un en-tete");

        List<String> expectedHeaders = data.expectedHeaders();
        Assertions.assertEquals(expectedHeaders, rows.get(0), "En-tete du CSV, colonnes rangees iteration par iteration");

        int common = CsvExportDataSet.COMMON_HEADERS.size();
        List<List<String>> lines = rows.subList(1, rows.size());
        Assertions.assertEquals(data.rows().size(), lines.size(), "Nombre de lignes de reponses du CSV ; lignes : " + lines);
        Set<Integer> used = new HashSet<>();
        List<String> gaps = new ArrayList<>();
        for (List<String> expected : data.rows()) {
            List<Integer> matching = new ArrayList<>();
            for (int i = 0; i < lines.size(); i++) {
                List<String> line = lines.get(i);
                if (line.size() == expectedHeaders.size()
                    && ctx.formTitle.equals(line.get(0))
                    && line.get(1).matches("\\d{2}/\\d{2}/\\d{4}")
                    && line.get(2).matches("\\d{2}/\\d{2}/\\d{4}")
                    && data.state().equals(line.get(3))
                    && line.subList(common, line.size()).equals(expected)) {
                    matching.add(i);
                }
            }
            if (matching.size() != 1 || !used.add(matching.get(0))) {
                gaps.add(matching.size() + " ligne(s) " + matching + " pour " + expected);
            }
        }
        Assertions.assertTrue(gaps.isEmpty(), "Chaque reponse attendue doit correspondre a exactement une ligne du CSV (formulaire « "
            + ctx.formTitle + " », etat « " + data.state() + " ») : " + gaps + " ; lignes : " + lines);
    }

    @Test
    @DisplayName("Export CSV des dossiers Martin (3 personnes) et Bernard (2 personnes, Allergie decochee puis cochee) : en-tete et lignes exacts")
    void standaloneVerifyCsvExport() {
        FormsContext ctx = newLoggedInContext();
        try {
            IterationFormProvisioning.form(ctx, true);
            IterationFormProvisioning.submitMartinThenBernard(ctx, true);
            ExportResponsesCsvMacroTest.run(ctx, ExportDataSet.csv());
            run(ctx, CsvExportDataSet.defaults());
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
