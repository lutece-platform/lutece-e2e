package fr.paris.lutece.e2e.tests.macro.forms;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import fr.paris.lutece.e2e.tests.macro.Evidence;
import fr.paris.lutece.e2e.tests.macro.FormsContext;
import fr.paris.lutece.e2e.tests.macro.FormsNonRegSupport;
import fr.paris.lutece.e2e.tests.macro.MacroSupport;
import fr.paris.lutece.e2e.tests.macro.MacroTest;
import fr.paris.lutece.e2e.tests.macro.data.ExportableQuestionsDataSet;
import fr.paris.lutece.e2e.tests.macro.data.FormDataSet;
import fr.paris.lutece.e2e.tests.macro.data.PersonDataSet;
import fr.paris.lutece.e2e.tests.macro.data.QuestionDataSet;
import fr.paris.lutece.e2e.tests.macro.data.QuestionType;
import fr.paris.lutece.e2e.tests.macro.data.StepDataSet;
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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Brique macro : rendre des questions exportables en CSV.
 *
 * <p>Chemin reel : ecran {@code ManageFormExport.jsp?view=manageExport&id_form=F}, onglet « Configuration des
 * questions exportables » ({@code a#export-2-tab}), interrupteur {@code #exportable_<idQuestion>} de chaque question.
 * Un clic sur l'interrupteur suit son {@code data-query} (action {@code modifyExportableQuestion}, token compris) et
 * recharge l'ecran sur {@code ...activeTabPannel2=true#exportable_<id>} ; aucun message n'est rendu.</p>
 *
 * <p>Effet prouve sur l'etat persiste : l'ecran est rouvert a neuf, et chaque interrupteur vise est coche. Une question
 * deja exportable n'est pas basculee (un clic la rendrait non exportable). Pourquoi cette brique : une question creee
 * en back-office n'est pas exportable par defaut, et l'export CSV ne porte alors que les colonnes communes (releve du
 * 2026-12-07, premier export de l'exploration).</p>
 *
 * <p>Lit : {@code ctx.formId}, ids de {@code ctx.questions} (resolus par {@code VerifyQuestionsListed}). Ecrit : rien.</p>
 */
@Epic("Forms")
@Feature("Export")
@Story("Rendre des questions exportables en CSV")
@Tag("macro")
@Tag("forms")
@Tag("brick")
public class SetQuestionsExportableMacroTest extends MacroTest {

    @Step("Rendre exportables en CSV les questions {data.questions}")
    public static void run(@Param(excluded = true, mode = Parameter.Mode.HIDDEN) FormsContext ctx, ExportableQuestionsDataSet data) {
        Assertions.assertTrue(ctx.formId > 0, "Un formulaire doit exister (ctx.formId)");
        Map<String, Integer> ids = new LinkedHashMap<>();
        for (String title : data.questions()) {
            ids.put(title, questionId(ctx, title));
        }
        Page page = ctx.page;
        for (Map.Entry<String, Integer> question : ids.entrySet()) {
            Locator toggle = openExportableTab(ctx).locator("#exportable_" + question.getValue());
            Assertions.assertEquals(1, toggle.count(), "Interrupteur d'export de la question '" + question.getKey() + "' ("
                + question.getValue() + ") attendu sur l'ecran d'export du formulaire " + ctx.formId);
            if (toggle.isChecked()) {
                continue;
            }
            toggle.click();
            page.waitForURL(Pattern.compile(".*ManageFormExport\\.jsp\\?.*activeTabPannel2=true#exportable_" + question.getValue() + "$"));
            page.waitForLoadState();
        }

        verifyExportable(ctx, ids);
    }

    /** Rouvre a neuf l'ecran d'export et exige chaque question (titre -> id) cochee exportable. */
    public static void verifyExportable(FormsContext ctx, Map<String, Integer> ids) {
        Locator tab = openExportableTab(ctx);
        Evidence.capture(ctx.page, "Questions exportables du formulaire " + ctx.formId);
        for (Map.Entry<String, Integer> question : ids.entrySet()) {
            Assertions.assertTrue(tab.locator("#exportable_" + question.getValue()).isChecked(),
                "La question '" + question.getKey() + "' (" + question.getValue() + ") doit etre exportable apres rechargement");
        }
    }

    /** Id de la question de titre exact {@code title} dans le contexte ; un seul attendu, resolu. */
    public static int questionId(FormsContext ctx, String title) {
        List<FormsContext.QuestionRef> matching = ctx.questions.stream().filter(q -> title.equals(q.title)).toList();
        Assertions.assertEquals(1, matching.size(), "Une seule question '" + title + "' attendue dans le contexte");
        Assertions.assertTrue(matching.get(0).id > 0, "L'id de la question '" + title + "' doit etre resolu (VerifyQuestionsListed)");
        return matching.get(0).id;
    }

    /** Ouvre a neuf l'ecran d'export du formulaire sur l'onglet des questions exportables ; rend le panneau de l'onglet. */
    private static Locator openExportableTab(FormsContext ctx) {
        MacroSupport.navigate(ctx, MacroSupport.FORMS + "ManageFormExport.jsp?view=manageExport&id_form=" + ctx.formId);
        Locator tabLink = ctx.page.locator("a#export-2-tab");
        MacroSupport.exigerVisible(tabLink, "L'ecran d'export du formulaire " + ctx.formId
            + " doit proposer l'onglet des questions exportables (url " + ctx.page.url() + ")");
        tabLink.click();
        Locator panel = ctx.page.locator("#export-2");
        MacroSupport.exigerVisible(panel.locator("#export_all"), "L'onglet des questions exportables doit s'afficher");
        return panel;
    }

    @Test
    @DisplayName("Rendre Nom, Prénom et Date exportables en CSV")
    void standaloneSetQuestionsExportable() {
        FormsContext ctx = newLoggedInContext();
        try {
            CreateFormMacroTest.run(ctx, FormDataSet.defaults());
            CreateStepMacroTest.run(ctx, StepDataSet.finalStep("Etape unique"));
            AddQuestionMacroTest.run(ctx, QuestionDataSet.of(QuestionType.TEXT, PersonDataSet.NOM));
            AddQuestionMacroTest.run(ctx, QuestionDataSet.of(QuestionType.TEXT, PersonDataSet.PRENOM));
            AddQuestionMacroTest.run(ctx, QuestionDataSet.of(QuestionType.DATE, PersonDataSet.DATE));
            VerifyQuestionsListedMacroTest.run(ctx);
            run(ctx, ExportableQuestionsDataSet.defaults());
        } finally {
            FormsNonRegSupport.cleanup(ctx);
        }
    }
}
