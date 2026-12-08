package fr.paris.lutece.e2e.tests.macro.forms;

import fr.paris.lutece.e2e.tests.macro.Evidence;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsExportSupport;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.suites.SkipIsFailureExtension;
import fr.paris.lutece.e2e.tests.macro.data.CsvExportDataSet;
import fr.paris.lutece.e2e.tests.macro.data.DossierDataSet;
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

import java.nio.file.Path;
import java.util.List;

/**
 * Brique macro : exporter en CSV les reponses du formulaire courant, depuis la multivue filtree sur ce formulaire.
 *
 * <p>Chemin reel et attente : {@link FormsExportSupport#export} (menu « Exporter », entree {@code forms.csvExport},
 * export asynchrone par filegenerator, ligne « Génération terminée » de « Mes demandes de fichiers », telechargement).
 * Le fichier livre est un {@code .zip} a une entree {@code .csv} sur le banc ({@code forms.export.csv.zip=true}) ou un
 * {@code .csv} : les deux sont acceptes.</p>
 *
 * <p>Effet prouve sur le fichier, jamais sur le message « Votre demande est en cours de traitement », que le serveur
 * affiche meme quand il ne genere rien : un fichier nouveau (difference des {@code file_id}), achevee, decrit « Export
 * des réponses au format CSV » ; un CSV lisible dont l'en-tete commence par les colonnes communes ; exactement une
 * ligne par reponse listee dans la multivue au moment de la demande, chacune nommant le formulaire courant ; si le
 * jeu porte un etat attendu ({@code ExportDataSet.withState}), la colonne « État » de chaque ligne lui est egale. Le
 * detail des colonnes est l'affaire de {@code VerifyCsvExport}.</p>
 *
 * <p>Lit : {@code ctx.formId}, {@code ctx.formTitle}. Ecrit : {@code ctx.lastExportedCsv} (CSV extrait sous
 * {@code target/forms-export/}), ajoute le fichier a {@code ctx.exportFileIds} (nettoyage).</p>
 */
@Epic("Forms")
@Feature("Export")
@Story("Exporter les reponses en CSV")
@Tag("macro")
@Tag("forms")
@Tag("brick")
// Un saut d'une brique amont (Publish, OpenFormFO, ValidateSummary gardent des Assumptions) est un echec du standalone.
@ExtendWith(SkipIsFailureExtension.class)
public class ExportResponsesCsvMacroTest extends MacroTest {

    static final String CSV_FORMAT = "forms.csvExport";
    static final String CSV_DESCRIPTION = "Export des réponses au format CSV";

    @Step("Exporter en CSV les reponses du formulaire")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, ExportDataSet data) {
        Assertions.assertEquals("CSV", data.format(), "Cette brique n'exporte qu'en CSV ; le PDF passe par ExportResponses");
        FormsExportSupport.ExportedFile file = FormsExportSupport.export(ctx, CSV_FORMAT, CSV_DESCRIPTION, data.timeoutSeconds());
        ctx.lastExportedCsv = verifyCsvFile(ctx, file);
        if (data.expectedState() != null) {
            verifyStates(ctx.lastExportedCsv, data.expectedState());
        }
    }

    /** Chaque ligne de reponses du CSV porte {@code state} en colonne « État » (4e colonne commune). */
    public static void verifyStates(Path csv, String state) {
        List<List<String>> rows;
        try {
            rows = FormsExportSupport.parseStrictCsv(FormsExportSupport.utf8Text(java.nio.file.Files.readAllBytes(csv)));
        } catch (java.io.IOException e) {
            Assertions.fail("CSV exporte illisible : " + csv + " : " + e.getMessage());
            return;
        }
        int column = CsvExportDataSet.COMMON_HEADERS.indexOf("État");
        Assertions.assertEquals("État", rows.get(0).get(column), "Colonne « État » de l'en-tete");
        List<String> states = rows.subList(1, rows.size()).stream().map(line -> line.get(column)).toList();
        Assertions.assertFalse(states.isEmpty(), "Le CSV doit compter au moins une ligne de reponse");
        Assertions.assertEquals(java.util.Collections.nCopies(states.size(), state), states,
            "Colonne « État » de chaque ligne du CSV");
    }

    /**
     * Extrait le CSV du fichier livre, l'ecrit sous {@code target/forms-export/} et exige : en-tete commencant par les
     * colonnes communes, une ligne par reponse listee a la demande, chacune nommant le formulaire du contexte.
     *
     * @return le chemin du CSV extrait
     */
    public static Path verifyCsvFile(FormsContext ctx, FormsExportSupport.ExportedFile file) {
        byte[] csv = FormsExportSupport.csvBytes(file);
        String name = file.fileName().replaceFirst("\\.zip$", ".csv");
        Path path = FormsExportSupport.save(name, csv);
        String text = FormsExportSupport.utf8Text(csv);
        Evidence.texte("Export CSV " + name, text);

        List<List<String>> rows = FormsExportSupport.parseStrictCsv(text);
        Assertions.assertFalse(rows.isEmpty(), "Le CSV exporte doit avoir un en-tete");
        List<String> header = rows.get(0);
        Assertions.assertTrue(header.size() >= CsvExportDataSet.COMMON_HEADERS.size()
                && header.subList(0, CsvExportDataSet.COMMON_HEADERS.size()).equals(CsvExportDataSet.COMMON_HEADERS),
            "L'en-tete du CSV doit commencer par " + CsvExportDataSet.COMMON_HEADERS + " : " + header);
        List<List<String>> lines = rows.subList(1, rows.size());
        Assertions.assertEquals(file.responseIds().size(), lines.size(), "Une ligne par reponse listee dans la multivue "
            + file.responseIds() + " ; lignes : " + lines);
        for (List<String> line : lines) {
            Assertions.assertEquals(header.size(), line.size(), "Chaque ligne doit avoir autant de cellules que l'en-tete : " + line);
            Assertions.assertEquals(ctx.formTitle, line.get(0), "Colonne « Formulaire » de la ligne " + line);
        }
        return path;
    }

    @Test
    @DisplayName("Exporter en CSV le dossier Martin (3 personnes), case Allergie ajoutee ensuite : fichier, etat et cellules relus")
    void standaloneExportResponsesCsv() {
        FormsContext ctx = newLoggedInContext();
        try {
            IterationFormProvisioning.form(ctx, true);
            IterationFormProvisioning.submitDefault(ctx);
            IterationFormProvisioning.addAllergie(ctx, true);
            run(ctx, ExportDataSet.csv().withState(""));
            // Valeurs relues dans leurs cellules.
            VerifyCsvExportMacroTest.run(ctx, CsvExportDataSet.of(3, DossierDataSet.familleMartin()));
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
