package fr.paris.lutece.e2e.tests.macro.forms;

import fr.paris.lutece.e2e.tests.macro.Evidence;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsExportSupport;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.suites.SkipIsFailureExtension;
import fr.paris.lutece.e2e.tests.macro.data.ExportDataSet;
import fr.paris.lutece.e2e.tests.macro.data.IterationFieldDataSet;
import fr.paris.lutece.e2e.tests.macro.data.ExportableQuestionsDataSet;
import fr.paris.lutece.e2e.tests.macro.data.CsvExportDataSet;
import fr.paris.lutece.e2e.tests.macro.data.FormDataSet;
import fr.paris.lutece.e2e.tests.macro.data.PublishDataSet;
import fr.paris.lutece.e2e.tests.macro.data.QuestionDataSet;
import fr.paris.lutece.e2e.tests.macro.data.QuestionType;
import fr.paris.lutece.e2e.tests.macro.data.ResponseCheckDataSet;
import fr.paris.lutece.e2e.tests.macro.data.StepDataSet;
import io.qameta.allure.Param;
import io.qameta.allure.model.Parameter;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Step;
import io.qameta.allure.Story;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Brique macro : exporter les reponses du formulaire courant depuis la multivue, en CSV ou en PDF.
 *
 * <p>Jusqu'au 2026-12-07 cette brique ne prouvait rien : elle cliquait le premier controle « Exporter » visible (qui
 * n'ouvre que le menu), avalait l'echec du clic, et passait des que l'url contenait « forms » ; rejouee deux fois, elle
 * etait verte sans produire de fichier. Elle delegue desormais au chemin prouve (signature inchangee pour les
 * appelants) :</p>
 * <ul>
 *   <li>CSV : {@link ExportResponsesCsvMacroTest} (fichier nouveau et acheve dans « Mes demandes de fichiers », une
 *   ligne par reponse listee, chacune nommant le formulaire) ;</li>
 *   <li>PDF : meme moteur ({@link FormsExportSupport#export}, entree {@code forms.pdfExport}, description « Export des
 *   réponses au format PDF ») ; le fichier livre est un PDF ({@code %PDF-} en tete, {@code %%EOF} en fin) ou une archive
 *   dont chaque entree est un tel PDF ({@code PdfFileGenerator} : une archive quand il y a plusieurs fichiers ou
 *   {@code forms.export.pdf.zip=true}). <b>Le contenu du PDF n'est pas lu</b> : il faudrait une bibliotheque
 *   d'extraction de texte (PDFBox), absente des dependances du module ; dette inscrite dans l'inventaire ;</li>
 *   <li>tout autre format : echec explicite.</li>
 * </ul>
 *
 * <p>Le {@code standalone} CSV rend la question exportable et relit la valeur saisie dans sa cellule
 * ({@link VerifyCsvExportMacroTest}) : sans question exportable, le CSV n'a que les colonnes communes et un export qui
 * perdrait les reponses passerait.</p>
 *
 * <p>Lit : {@code ctx.formId}, {@code ctx.formTitle}. Ecrit : {@code ctx.exportFileIds} ; en CSV,
 * {@code ctx.lastExportedCsv}.</p>
 */
@Epic("Forms")
@Feature("Réponses")
@Story("Exporter les reponses")
@Tag("macro")
@Tag("forms")
@Tag("brick")
// Un saut d'une brique amont (Publish, OpenFormFO, ValidateSummary gardent des Assumptions) est un echec du standalone.
@ExtendWith(SkipIsFailureExtension.class)
public class ExportResponsesMacroTest extends MacroTest {

    static final String PDF_FORMAT = "forms.pdfExport";
    static final String PDF_DESCRIPTION = "Export des réponses au format PDF";

    @Step("Exporter les reponses depuis la multivue")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, ExportDataSet data) {
        switch (data.format()) {
            case "CSV" -> ExportResponsesCsvMacroTest.run(ctx, data);
            case "PDF" -> exportPdf(ctx, data);
            default -> Assertions.fail("Format d'export non pris en charge : " + data.format() + " (CSV ou PDF)");
        }
    }

    private static void exportPdf(FormsContext ctx, ExportDataSet data) {
        FormsExportSupport.ExportedFile file = FormsExportSupport.export(ctx, PDF_FORMAT, PDF_DESCRIPTION, data.timeoutSeconds());
        if (file.fileName().endsWith(".pdf")) {
            assertPdf(file.fileName(), file.content());
            return;
        }
        Assertions.assertTrue(file.fileName().endsWith(".zip"), "Export PDF attendu en .pdf ou .zip ; recu : " + file.fileName());
        Map<String, byte[]> entries = FormsExportSupport.unzip(file);
        Evidence.texte("Entrees de l'archive " + file.fileName(), entries.keySet().toString());
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            Assertions.assertTrue(entry.getKey().endsWith(".pdf"), "Entree non PDF dans l'archive " + file.fileName() + " : " + entry.getKey());
            assertPdf(entry.getKey(), entry.getValue());
        }
    }

    /** Un document PDF complet : en-tete {@code %PDF-} et marque de fin {@code %%EOF} dans ses derniers octets. */
    public static void assertPdf(String name, byte[] content) {
        String head = new String(content, 0, Math.min(5, content.length), StandardCharsets.ISO_8859_1);
        Assertions.assertEquals("%PDF-", head, "Le fichier " + name + " doit etre un PDF");
        String tail = new String(content, Math.max(0, content.length - 64), Math.min(64, content.length), StandardCharsets.ISO_8859_1);
        Assertions.assertTrue(tail.contains("%%EOF"), "Le PDF " + name + " doit etre complet (%%EOF en fin de fichier)");
    }

    @Test
    @DisplayName("Exporter les reponses en CSV (auto-provisionnement + reponse FO retrouvee)")
    void standaloneExportResponses() {
        FormsContext ctx = newLoggedInContext();
        try {
            provision(ctx);
            run(ctx, ExportDataSet.defaults().withState(""));
            VerifyCsvExportMacroTest.run(ctx, new CsvExportDataSet(List.of(QUESTION), List.of(List.of(ANSWER)), ""));
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }

    @Test
    @DisplayName("Exporter les reponses en PDF (auto-provisionnement + reponse FO retrouvee)")
    void standaloneExportResponsesPdf() {
        FormsContext ctx = newLoggedInContext();
        try {
            provision(ctx);
            run(ctx, ExportDataSet.pdf());
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }

    private static final String QUESTION = "Question texte";
    private static final String ANSWER = "Reponse a exporter";

    /** Formulaire a une question exportable, publie, et une reponse FO retrouvee dans la multivue. */
    private static void provision(FormsContext ctx) {
        CreateFormMacroTest.run(ctx, FormDataSet.defaults());
        CreateStepMacroTest.run(ctx, StepDataSet.finalStep("Etape unique"));
        AddQuestionMacroTest.run(ctx, QuestionDataSet.of(QuestionType.TEXT, QUESTION));
        SetQuestionsExportableMacroTest.run(ctx, ExportableQuestionsDataSet.of(QUESTION));
        PublishFormMacroTest.run(ctx, PublishDataSet.defaults());
        OpenFormFOMacroTest.run(ctx);
        FillIterationFieldFOMacroTest.run(ctx, IterationFieldDataSet.outsideGroup(QUESTION, ANSWER));
        GoToSummaryFOMacroTest.run(ctx);
        ValidateSummaryFOMacroTest.run(ctx);
        VerifyResponseRecordedMacroTest.run(ctx, ResponseCheckDataSet.defaults());
    }
}
